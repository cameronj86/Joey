package fr.gaulupeau.apps.Poche.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.DatabaseUtils;
import android.database.SQLException;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.snackbar.Snackbar;

import org.greenrobot.greendao.Property;
import org.greenrobot.greendao.query.LazyList;
import org.greenrobot.greendao.query.QueryBuilder;
import org.greenrobot.greendao.query.WhereCondition;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.concurrent.Executors;
import java.util.concurrent.Executor;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Collections;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.DbConnection;
import fr.gaulupeau.apps.Poche.data.Excerpts;
import fr.gaulupeau.apps.Poche.data.ListAdapter;
import fr.gaulupeau.apps.Poche.data.dao.ArticleDao;
import fr.gaulupeau.apps.Poche.data.dao.ArticleTagsJoinDao;
import fr.gaulupeau.apps.Poche.data.dao.DaoSession;
import fr.gaulupeau.apps.Poche.data.dao.FtsDao;
import fr.gaulupeau.apps.Poche.data.dao.TagDao;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.data.dao.entities.ArticleTagsJoin;
import fr.gaulupeau.apps.Poche.stats.FailedSave;
import fr.gaulupeau.apps.Poche.data.dao.entities.Tag;
import fr.gaulupeau.apps.Poche.service.OperationsHelper;

import static fr.gaulupeau.apps.Poche.data.ListTypes.LIST_TYPE_ARCHIVED;
import static fr.gaulupeau.apps.Poche.data.ListTypes.LIST_TYPE_FAVORITES;
import static fr.gaulupeau.apps.Poche.data.ListTypes.LIST_TYPE_UNREAD;

public class ArticleListFragment extends RecyclerViewListFragment<Article, ListAdapter>
        implements ListAdapter.Callback {

    /** Implemented by the parent fragment. */
    interface SelectionListener {
        void onSelectionChanged(ArticleListFragment fragment);
    }

    enum ReadingTime { ANY, SHORT, MEDIUM, LONG }

    enum QuickPick { ALL, OLD, SAME_SITE, NEVER_OPENED }

    public interface OnFragmentInteractionListener {
        void onRecyclerViewListSwipeUpdate();
    }

    private static final String TAG = ArticleListFragment.class.getSimpleName();

    private static final String LIST_TYPE_PARAM = "list_type";
    private static final String TAG_PARAM = "tag";

    private static final int PER_PAGE_LIMIT = 30;

    private int listType;
    private String tagLabel;
    private boolean untagged;
    private List<Long> tagIDs;

    private OnFragmentInteractionListener host;

    private ArticleDao articleDao;
    private TagDao tagDao;

    private boolean forceContentUpdate;

    private ReadingTime readingTime = ReadingTime.ANY;
    private boolean withErrors;
    private Set<Long> articlesWithErrors = Collections.emptySet();

    /** About as many as fit on a screen. The excerpts of the others are loaded in the background. */
    private static final int EXCERPTS_AT_ONCE = 10;
    private static final Executor EXCERPT_EXECUTOR = Executors.newSingleThreadExecutor();

    private final Map<Long, String> excerpts = new ConcurrentHashMap<>();

    private boolean selecting;
    private final Map<Integer, Article> selection = new LinkedHashMap<>();

    public static ArticleListFragment newInstance(int listType, String tag) {
        ArticleListFragment fragment = new ArticleListFragment();

        Bundle args = new Bundle();
        args.putInt(LIST_TYPE_PARAM, listType);
        args.putString(TAG_PARAM, tag);
        fragment.setArguments(args);

        return fragment;
    }

    public ArticleListFragment() {}

    @Override
    public void onCreate(Bundle savedInstanceState) {
        Bundle arguments = getArguments();
        if (arguments != null) {
            listType = arguments.getInt(LIST_TYPE_PARAM, LIST_TYPE_UNREAD);
            tagLabel = arguments.getString(TAG_PARAM);
        }

        Log.v(TAG, "Fragment " + listType + " onCreate()");

        DaoSession daoSession = DbConnection.getSession();
        articleDao = daoSession.getArticleDao();
        tagDao = daoSession.getTagDao();

        setHasOptionsMenu(true);

        super.onCreate(savedInstanceState);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);

        // the list isn't the direct child of the refresh layout
        refreshLayout.setOnChildScrollUpCallback(
                (parent, child) -> recyclerView.canScrollVertically(-1));

        new ItemTouchHelper(new RowSwipeCallback(requireContext(), new RowSwipeCallback.Listener() {
            @Override
            public boolean canSwipe() {
                return !selecting;
            }

            @Override
            public void onSwiped(Article article) {
                toggleRead(article);
            }
        })).attachToRecyclerView(recyclerView);

        return view;
    }

    @Override
    protected LinearLayoutManager createLayoutManager() {
        int columns = getResources().getInteger(R.integer.library_columns);
        return new GridLayoutManager(getActivity(), columns);
    }

    @Override
    public void onPause() {
        super.onPause();

        listAdapter.cancelPendingClick();
    }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        super.onCreateOptionsMenu(menu, inflater);

        Log.v(TAG, "Fragment " + listType + " onCreateOptionsMenu()");

        inflater.inflate(R.menu.fragment_article_list, menu);
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);

        Log.v(TAG, "Fragment " + listType + " onAttach()");

        if (context instanceof OnFragmentInteractionListener) {
            host = (OnFragmentInteractionListener) context;
        }
    }

    @Override
    public void onDetach() {
        super.onDetach();

        Log.v(TAG, "Fragment " + listType + " onDetach()");

        host = null;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        Log.v(TAG, "Fragment " + listType + " onOptionsItemSelected()");

        if (item.getItemId() == R.id.menu_list_select) {
            if (selecting) stopSelection();
            else startSelection(null);
            return true;
        }

        if (item.getItemId() == R.id.menu_list_openRandomArticle) {
            openRandomArticle();
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    public void forceContentUpdate() {
        forceContentUpdate = true;
    }

    @Override
    protected ListAdapter createListAdapter(List<Article> list) {
        return new ListAdapter(App.getSettings(), list, this, listType);
    }

    @Override
    public void onArticleClick(Article article) {
        if (!selecting) {
            openArticle(article.getId());
            return;
        }

        if (selection.remove(article.getArticleId()) == null) {
            selection.put(article.getArticleId(), article);
        }
        notifyArticleChanged(article);
        notifySelectionChanged();
    }

    @Override
    public void onArticleDoubleClick(Article article) {
        boolean favorite = !Boolean.TRUE.equals(article.getFavorite());
        OperationsHelper.favoriteArticle(App.getInstance(), article.getArticleId(), favorite);

        article.setFavorite(favorite);
        if (listType == LIST_TYPE_FAVORITES && !favorite) {
            removeArticle(article);
        } else {
            notifyArticleChanged(article);
        }

        showUndo(favorite ? R.string.snackbar_favorited : R.string.snackbar_unfavorited,
                () -> OperationsHelper.favoriteArticle(App.getInstance(), article.getArticleId(), !favorite));
    }

    @Override
    public void onArticleLongClick(Article article) {
        if (selecting) {
            onArticleClick(article);
        } else {
            startSelection(article);
        }
    }

    @Override
    public boolean isSelecting() {
        return selecting;
    }

    @Override
    public boolean isSelected(Article article) {
        return selection.containsKey(article.getArticleId());
    }

    @Override
    public String getExcerpt(Article article) {
        String excerpt = excerpts.get(article.getId());
        if (excerpt == null) {
            loadExcerpts(Collections.singletonList(article.getId()));
            excerpt = excerpts.get(article.getId());
        }
        return FailedSave.isFailed(article, excerpt) ? getString(R.string.failedSave_excerpt) : excerpt;
    }

    private void toggleRead(Article article) {
        boolean archive = !Boolean.TRUE.equals(article.getArchive());
        OperationsHelper.archiveArticle(App.getInstance(), article.getArticleId(), archive);

        article.setArchive(archive);
        if (listType == LIST_TYPE_FAVORITES) {
            notifyArticleChanged(article);
        } else {
            removeArticle(article);
        }

        showUndo(archive ? R.string.snackbar_markedRead : R.string.snackbar_markedUnread,
                () -> OperationsHelper.archiveArticle(App.getInstance(), article.getArticleId(), !archive));
    }

    private int getPosition(Article article) {
        for (int i = 0; i < itemList.size(); i++) {
            if (itemList.get(i).getArticleId().equals(article.getArticleId())) return i;
        }
        return -1;
    }

    private void notifyArticleChanged(Article article) {
        int position = getPosition(article);
        if (position != -1) listAdapter.notifyItemChanged(position);
    }

    /** Doesn't wait for the database, which is changed in the background. */
    private void removeArticle(Article article) {
        int position = getPosition(article);
        if (position == -1) return;

        itemList.remove(position);
        listAdapter.notifyItemRemoved(position);
        resetScrollListener();
        updateEmptyView();
    }

    void showUndo(@StringRes int message, Runnable undo) {
        showUndo(getString(message), undo);
    }

    void showUndo(String message, Runnable undo) {
        View view = getView();
        if (view == null) return;

        int color = MaterialColors.getColor(view, R.attr.colorOnHighlight);
        Snackbar.make(view, message, Snackbar.LENGTH_LONG)
                .setBackgroundTint(MaterialColors.getColor(view, R.attr.colorHighlight))
                .setTextColor(color)
                .setActionTextColor(color)
                .setAction(R.string.action_undo, v -> undo.run())
                .show();
    }

    /** @param article the first selected article, or null to start with none */
    private void startSelection(Article article) {
        selecting = true;
        if (article != null) selection.put(article.getArticleId(), article);
        listAdapter.cancelPendingClick();
        listAdapter.notifyItemRangeChanged(0, itemList.size());
        notifySelectionChanged();
    }

    void stopSelection() {
        if (!selecting) return;

        selecting = false;
        selection.clear();
        listAdapter.notifyItemRangeChanged(0, itemList.size());
        notifySelectionChanged();
    }

    List<Article> getSelection() {
        return new ArrayList<>(selection.values());
    }

    int getListType() {
        return listType;
    }

    /** Replaces the selection with matching articles from the whole list, loaded or not. */
    void select(QuickPick quickPick) {
        QueryBuilder<Article> qb = getQueryBuilder();
        switch (quickPick) {
            case OLD:
                Calendar calendar = Calendar.getInstance();
                calendar.add(Calendar.MONTH, -6);
                qb.where(ArticleDao.Properties.CreationDate.lt(calendar.getTime()));
                break;

            case SAME_SITE:
                Set<String> sites = new HashSet<>();
                for (Article article : selection.values()) sites.add(article.getDomain());
                qb.where(ArticleDao.Properties.Domain.in(sites));
                break;

            case NEVER_OPENED:
                qb.whereOr(ArticleDao.Properties.ArticleProgress.isNull(),
                        ArticleDao.Properties.ArticleProgress.le(0));
                break;
        }

        selection.clear();
        for (Article article : list(qb)) selection.put(article.getArticleId(), article);

        listAdapter.notifyItemRangeChanged(0, itemList.size());
        notifySelectionChanged();
        if (selection.isEmpty()) {
            Toast.makeText(getActivity(), R.string.selection_noneFound, Toast.LENGTH_SHORT).show();
        }
    }

    private void notifySelectionChanged() {
        Fragment parent = getParentFragment();
        if (parent instanceof SelectionListener) {
            ((SelectionListener) parent).onSelectionChanged(this);
        }
    }

    void setReadingTime(ReadingTime readingTime) {
        if (this.readingTime == readingTime) return;

        this.readingTime = readingTime;
        reloadFromTop();
    }

    /** @param withErrors true to show only articles whose text the server probably couldn't get */
    void setWithErrors(boolean withErrors) {
        if (this.withErrors == withErrors) return;

        this.withErrors = withErrors;
        reloadFromTop();
    }

    void refreshRows() {
        if (listAdapter != null) listAdapter.notifyItemRangeChanged(0, itemList.size());
    }

    @Override
    protected void reloadFromTop() {
        stopSelection(); // it could contain articles that aren't in the list anymore

        super.reloadFromTop();
    }

    private void updateEmptyView() {
        View view = getView();
        if (view == null) return;

        TextView emptyView = view.findViewById(R.id.list_empty);
        emptyView.setVisibility(itemList.isEmpty() ? View.VISIBLE : View.GONE);
        emptyView.setText(withErrors ? R.string.list_empty_errors
                : readingTime == ReadingTime.ANY ? R.string.list_empty : R.string.list_empty_filtered);
    }

    @Override
    protected void resetContent() {
        untagged = false;
        tagIDs = null;

        if (getString(R.string.untagged).equals(tagLabel)) {
            untagged = true;
        } else if (tagLabel != null) {
            List<Tag> tags = tagDao.queryBuilder()
                    .where(TagDao.Properties.Label.eq(tagLabel))
                    .orderDesc(TagDao.Properties.Label)
                    .list();

            tagIDs = new ArrayList<>(tags.size());
            for (Tag t : tags) {
                tagIDs.add(t.getId());
            }
        }

        if (forceContentUpdate) excerpts.clear();
        if (withErrors) {
            articlesWithErrors = FailedSave.findSuspicious(DbConnection.getSession().getDatabase());
        }

        super.resetContent();

        forceContentUpdate = false;

        updateEmptyView();
    }

    @Override
    protected List<Article> getItems(int page) {
        QueryBuilder<Article> qb = getQueryBuilder()
                .limit(PER_PAGE_LIMIT);

        if (page > 0) {
            qb.offset(PER_PAGE_LIMIT * page);
        }

        List<Article> articles = list(qb);
        loadExcerptsOf(articles);
        return articles;
    }

    private void loadExcerptsOf(List<Article> articles) {
        List<Long> ids = new ArrayList<>();
        for (Article article : articles) {
            if (TextUtils.isEmpty(excerpts.get(article.getId()))) ids.add(article.getId());
        }
        if (ids.size() > EXCERPTS_AT_ONCE) {
            List<Long> later = new ArrayList<>(ids.subList(EXCERPTS_AT_ONCE, ids.size()));
            EXCERPT_EXECUTOR.execute(() -> {
                try {
                    loadExcerpts(later);
                } catch (RuntimeException e) { // such as when the database was closed
                    Log.w(TAG, "loadExcerpts() failed", e);
                }
            });
            ids = ids.subList(0, EXCERPTS_AT_ONCE);
        }
        loadExcerpts(ids);
    }

    private void loadExcerpts(Collection<Long> ids) {
        excerpts.putAll(Excerpts.load(DbConnection.getSession().getDatabase(), ids));
    }

    private List<Article> list(QueryBuilder<Article> qb) {
        try {
            return detachObjects(qb.list());
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("malformed MATCH expression")) {
                Log.i(TAG, "Ignoring \"malformed MATCH expression\" error from FTS", e);
                // the error is ignored, the user is presented with an empty list
                return new ArrayList<>();
            } else {
                throw e;
            }
        }
    }

    private QueryBuilder<Article> getQueryBuilder() {
        QueryBuilder<Article> qb = articleDao.queryBuilder()
                .where(ArticleDao.Properties.ArticleId.isNotNull());

        if (untagged) {
            qb.where(new WhereCondition.PropertyCondition(ArticleDao.Properties.Id, " NOT IN "
                    + "(select " + ArticleTagsJoinDao.Properties.ArticleId.columnName
                    + " from " + ArticleTagsJoinDao.TABLENAME + ")"));
        } else if (tagIDs != null && !tagIDs.isEmpty()) {
            // TODO: try subquery
            qb.join(ArticleTagsJoin.class, ArticleTagsJoinDao.Properties.ArticleId)
                    .where(ArticleTagsJoinDao.Properties.TagId.in(tagIDs));
        }

        switch (listType) {
            case LIST_TYPE_ARCHIVED:
                qb.where(ArticleDao.Properties.Archive.eq(true));
                break;

            case LIST_TYPE_FAVORITES:
                qb.where(ArticleDao.Properties.Favorite.eq(true));
                break;

            default:
                qb.where(ArticleDao.Properties.Archive.eq(false));
                break;
        }

        if (!TextUtils.isEmpty(searchQuery)) {
            qb.where(new WhereCondition.PropertyCondition(ArticleDao.Properties.Id, " IN (" +
                    FtsDao.getQueryString() + DatabaseUtils.sqlEscapeString(searchQuery) + ")"));
        }

        if (withErrors) {
            qb.where(new WhereCondition.PropertyCondition(ArticleDao.Properties.Id,
                    " IN (" + TextUtils.join(",", articlesWithErrors) + ")"));
        }

        if (readingTime != ReadingTime.ANY) {
            // the same rounding as in Article.getEstimatedReadingTime()
            String minutes = "ROUND(T.\"" + ArticleDao.Properties.EstimatedReadingTime.columnName
                    + "\" * 200.0 / " + App.getSettings().getReadingSpeed() + ")";
            qb.where(new WhereCondition.StringCondition(
                    readingTime == ReadingTime.SHORT ? minutes + " < 10"
                            : readingTime == ReadingTime.LONG ? minutes + " > 20"
                            : minutes + " BETWEEN 10 AND 20"));
        }

        Property date = listType == LIST_TYPE_ARCHIVED
                ? ArticleDao.Properties.ArchivedAt : ArticleDao.Properties.CreationDate;
        switch (sortOrder) {
            case SHORTEST:
                qb.orderAsc(ArticleDao.Properties.EstimatedReadingTime)
                        .orderDesc(date, ArticleDao.Properties.ArticleId);
                break;

            case ASC:
                qb.orderAsc(date, ArticleDao.Properties.ArticleId);
                break;

            case DESC:
                qb.orderDesc(date, ArticleDao.Properties.ArticleId);
                break;

            default:
                throw new IllegalStateException("Sort order not implemented: " + sortOrder);
        }

        return qb;
    }

    // removes articles from cache: necessary for DiffUtil to work
    private List<Article> detachObjects(List<Article> articles) {
        for (Article article : articles) {
            articleDao.detach(article);
        }

        return articles;
    }

    @Override
    protected void onSwipeRefresh() {
        if (host != null) host.onRecyclerViewListSwipeUpdate();
    }

    @Override
    protected DiffUtil.Callback getDiffUtilCallback(List<Article> oldItems, List<Article> newItems) {
        return new ArticleListDiffCallback(oldItems, newItems, forceContentUpdate);
    }

    private void openRandomArticle() {
        LazyList<Article> articles = getQueryBuilder().listLazyUncached();

        if (!articles.isEmpty()) {
            long id = articles.get(new Random().nextInt(articles.size())).getId();

            openArticle(id);
        } else {
            Toast.makeText(getActivity(), R.string.no_articles, Toast.LENGTH_SHORT).show();
        }

        articles.close();
    }

    // TODO: include more info (order, search query, tag)
    private void openArticle(long id) {
        Activity activity = getActivity();
        if (activity != null) {
            Intent intent = new Intent(activity, ReadArticleActivity.class);
            intent.putExtra(ReadArticleActivity.EXTRA_ID, id);

            switch (listType) {
                case LIST_TYPE_FAVORITES:
                    intent.putExtra(ReadArticleActivity.EXTRA_LIST_FAVORITES, true);
                    break;
                case LIST_TYPE_ARCHIVED:
                    intent.putExtra(ReadArticleActivity.EXTRA_LIST_ARCHIVED, true);
                    break;
                default:
                    intent.putExtra(ReadArticleActivity.EXTRA_LIST_ARCHIVED, false);
                    break;
            }

            startActivity(intent);
        }
    }

    private static class ArticleListDiffCallback extends DiffUtil.Callback {

        private List<Article> oldList;
        private List<Article> newList;
        private boolean forceContentUpdate;

        ArticleListDiffCallback(List<Article> oldList, List<Article> newList, boolean forceContentUpdate) {
            this.oldList = oldList;
            this.newList = newList;
            this.forceContentUpdate = forceContentUpdate;
        }

        @Override
        public int getOldListSize() {
            return oldList.size();
        }

        @Override
        public int getNewListSize() {
            return newList.size();
        }

        @Override
        public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
            return oldList.get(oldItemPosition).getArticleId().equals(
                    newList.get(newItemPosition).getArticleId());
        }

        @Override
        public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
            if (forceContentUpdate) return false;

            Article oldArticle = oldList.get(oldItemPosition);
            Article newArticle = newList.get(newItemPosition);

            return oldArticle.getArchive().equals(newArticle.getArchive())
                    && oldArticle.getFavorite().equals(newArticle.getFavorite())
                    && TextUtils.equals(oldArticle.getTitle(), newArticle.getTitle())
                    && TextUtils.equals(oldArticle.getDomain(), newArticle.getDomain())
                    && TextUtils.equals(oldArticle.getPreviewPictureURL(), newArticle.getPreviewPictureURL())
                    && oldArticle.getEstimatedReadingTime() == newArticle.getEstimatedReadingTime()
                    && Objects.equals(oldArticle.getArticleProgress(), newArticle.getArticleProgress());
        }

    }

}
