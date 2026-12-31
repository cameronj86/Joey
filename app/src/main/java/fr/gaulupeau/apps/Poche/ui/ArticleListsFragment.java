package fr.gaulupeau.apps.Poche.ui;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.PopupMenu;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.viewpager.widget.ViewPager;

import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.ListTypes;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.events.ArticlesChangedEvent;
import fr.gaulupeau.apps.Poche.events.FeedsChangedEvent;
import fr.gaulupeau.apps.Poche.network.WallabagConnection;
import fr.gaulupeau.apps.Poche.service.OperationsHelper;

public class ArticleListsFragment extends Fragment
        implements Sortable, Searchable, ArticleListFragment.SelectionListener {

    private static final String TAG = ArticleListsFragment.class.getSimpleName();

    private static final String PARAM_TAG = "tag";

    private static final String STATE_SORT_ORDER = "sort_order";
    private static final String STATE_SEARCH_QUERY = "search_query";

    private static final EnumSet<ArticlesChangedEvent.ChangeType> CHANGE_SET = EnumSet.of(
            ArticlesChangedEvent.ChangeType.UNSPECIFIED,
            ArticlesChangedEvent.ChangeType.ADDED,
            ArticlesChangedEvent.ChangeType.DELETED,
            ArticlesChangedEvent.ChangeType.FAVORITED,
            ArticlesChangedEvent.ChangeType.UNFAVORITED,
            ArticlesChangedEvent.ChangeType.ARCHIVED,
            ArticlesChangedEvent.ChangeType.UNARCHIVED,
            ArticlesChangedEvent.ChangeType.ARCHIVED_AT_CHANGED,
            ArticlesChangedEvent.ChangeType.CREATED_DATE_CHANGED,
            ArticlesChangedEvent.ChangeType.TITLE_CHANGED,
            ArticlesChangedEvent.ChangeType.CONTENT_CHANGED,
            ArticlesChangedEvent.ChangeType.DOMAIN_CHANGED,
            ArticlesChangedEvent.ChangeType.PREVIEW_PICTURE_URL_CHANGED,
            ArticlesChangedEvent.ChangeType.PROGRESS_CHANGED,
            ArticlesChangedEvent.ChangeType.ESTIMATED_READING_TIME_CHANGED);

    private static final EnumSet<ArticlesChangedEvent.ChangeType> CHANGE_SET_FORCE_CONTENT_UPDATE
            = EnumSet.of(ArticlesChangedEvent.ChangeType.ESTIMATED_READING_TIME_CHANGED,
                    ArticlesChangedEvent.ChangeType.CONTENT_CHANGED);

    private ArticleListsPagerAdapter adapter;
    private ViewPager viewPager;

    private Sortable.SortOrder sortOrder;
    private String searchQuery;
    private ArticleListFragment.ReadingTime readingTime = ArticleListFragment.ReadingTime.ANY;
    private boolean withErrors;

    private final ArticleActionsHelper articleActionsHelper = new ArticleActionsHelper();

    private final OnBackPressedCallback stopSelectionCallback = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            stopSelection();
        }
    };

    public static ArticleListsFragment newInstance(String tag) {
        ArticleListsFragment fragment = new ArticleListsFragment();

        Bundle args = new Bundle();
        args.putString(PARAM_TAG, tag);
        fragment.setArguments(args);

        return fragment;
    }

    private String tag;

    public ArticleListsFragment() {}

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (getArguments() != null) {
            tag = getArguments().getString(PARAM_TAG);
        }

        if (savedInstanceState != null) {
            Log.v(TAG, "onCreate() restoring state");

            if (sortOrder == null) {
                sortOrder = Sortable.SortOrder.values()[savedInstanceState.getInt(STATE_SORT_ORDER)];
            }
            if (searchQuery == null) {
                searchQuery = savedInstanceState.getString(STATE_SEARCH_QUERY);
            }
        }
        if (sortOrder == null) sortOrder = SortOrder.DESC;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_article_lists, container, false);

        adapter = new ArticleListsPagerAdapter(getChildFragmentManager(), tag);
        getChildFragmentManager().registerFragmentLifecycleCallbacks(new FragmentManager.FragmentLifecycleCallbacks() {
            @Override
            public void onFragmentCreated(@NonNull FragmentManager fm, @NonNull Fragment f, @Nullable Bundle savedInstanceState) {
                if (f instanceof ArticleListFragment)
                    setParametersToFragment((ArticleListFragment) f);
            }
        }, false);

        viewPager = view.findViewById(R.id.articles_list_pager);
        viewPager.setAdapter(adapter);
        viewPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                Log.v(TAG, "onPageSelected() position: " + position);

                setParametersToFragment(getCurrentFragment());
                updateAutoDeleteNote();
            }
        });

        TabLayout tabLayout = view.findViewById(R.id.articles_list_tab_layout);
        tabLayout.setupWithViewPager(viewPager);

        view.<TabSwipeLayout>findViewById(R.id.articles_list_tab_swipe).setOnSwipeListener(next ->
                viewPager.setCurrentItem(viewPager.getCurrentItem() + (next ? 1 : -1)));

        initSelectionViews(view);
        view.findViewById(R.id.auto_delete_change).setOnClickListener(v ->
                AutoDeleteDialog.show(requireContext(), () -> {
                    updateAutoDeleteNote();
                    ArticleListFragment fragment = getCurrentFragment();
                    if (fragment != null) fragment.refreshRows();
                }));

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        updateAutoDeleteNote();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) stopSelection();
    }

    private void updateAutoDeleteNote() {
        View view = getView();
        if (view == null) return;

        boolean visible = App.getSettings().getAutoDeleteDays() > 0 && viewPager.getCurrentItem()
                == ArticleListsPagerAdapter.positionByFeedType(FeedsChangedEvent.FeedType.ARCHIVE);
        view.findViewById(R.id.auto_delete_note).setVisibility(visible ? View.VISIBLE : View.GONE);
        view.<TextView>findViewById(R.id.auto_delete_text).setText(
                AutoDeleteDialog.getSummary(requireContext()));
    }

    private void initSelectionViews(View view) {
        view.findViewById(R.id.selection_close).setOnClickListener(v -> stopSelection());

        initQuickPick(view, R.id.selection_all, ArticleListFragment.QuickPick.ALL);
        initQuickPick(view, R.id.selection_old, ArticleListFragment.QuickPick.OLD);
        initQuickPick(view, R.id.selection_sameSite, ArticleListFragment.QuickPick.SAME_SITE);
        initQuickPick(view, R.id.selection_neverOpened, ArticleListFragment.QuickPick.NEVER_OPENED);

        view.findViewById(R.id.selection_read).setOnClickListener(v -> archiveSelection());
        view.findViewById(R.id.selection_favorite).setOnClickListener(v -> favoriteSelection());
        view.findViewById(R.id.selection_redownload).setOnClickListener(v -> redownloadSelection());
        view.findViewById(R.id.selection_tag).setOnClickListener(v -> BulkTagDialog.show(
                requireContext(), getSelection(), this::stopSelection));
        view.findViewById(R.id.selection_delete).setOnClickListener(v -> deleteSelection());
        view.findViewById(R.id.selection_more).setOnClickListener(this::showSelectionMenu);

        requireActivity().getOnBackPressedDispatcher()
                .addCallback(getViewLifecycleOwner(), stopSelectionCallback);
    }

    private void initQuickPick(View view, @IdRes int id, ArticleListFragment.QuickPick quickPick) {
        view.findViewById(id).setOnClickListener(v -> {
            ArticleListFragment fragment = getCurrentFragment();
            if (fragment != null) fragment.select(quickPick);
        });
    }

    @Override
    public void onSelectionChanged(ArticleListFragment fragment) {
        View view = getView();
        if (view == null || fragment != getCurrentFragment()) return;

        boolean selecting = fragment.isSelecting();
        List<Article> articles = fragment.getSelection();
        int count = articles.size();

        stopSelectionCallback.setEnabled(selecting);
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).setToolbarPinned(selecting);
        }
        view.findViewById(R.id.articles_list_tab_swipe)
                .setVisibility(selecting ? View.INVISIBLE : View.VISIBLE);
        view.findViewById(R.id.selection_bar).setVisibility(selecting ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.selection_actions).setVisibility(selecting ? View.VISIBLE : View.GONE);
        if (!selecting) return;

        view.<TextView>findViewById(R.id.selection_count).setText(
                getResources().getQuantityString(R.plurals.selection_count, count, count));

        TextView read = view.findViewById(R.id.selection_read);
        boolean archive = shouldArchive(articles);
        read.setText(archive ? R.string.action_read : R.string.action_unread);
        setTopIcon(read, archive ? R.drawable.ic_line_check : R.drawable.ic_line_undo);
        view.<TextView>findViewById(R.id.selection_favorite).setText(shouldFavorite(articles)
                ? R.string.action_favorite : R.string.action_unfavorite);

        view.findViewById(R.id.selection_favorite).setVisibility(withErrors ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.selection_redownload).setVisibility(withErrors ? View.VISIBLE : View.GONE);

        setEnabled(view, R.id.selection_sameSite, count > 0);
        setEnabled(view, R.id.selection_redownload, count > 0);
        setEnabled(view, R.id.selection_read, count > 0);
        setEnabled(view, R.id.selection_favorite, count > 0);
        setEnabled(view, R.id.selection_tag, count > 0);
        setEnabled(view, R.id.selection_delete, count > 0);
        setEnabled(view, R.id.selection_more, count == 1);
    }

    private void setTopIcon(TextView view, @DrawableRes int icon) {
        view.setCompoundDrawablesWithIntrinsicBounds(
                null, AppCompatResources.getDrawable(requireContext(), icon), null, null);
    }

    private void setEnabled(View parent, @IdRes int id, boolean enabled) {
        View view = parent.findViewById(id);
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1 : 0.4f);
    }

    private boolean shouldArchive(List<Article> articles) {
        ArticleListFragment fragment = getCurrentFragment();
        if (fragment != null && fragment.getListType() == ListTypes.LIST_TYPE_ARCHIVED) return false;

        for (Article article : articles) {
            if (!Boolean.TRUE.equals(article.getArchive())) return true;
        }
        return articles.isEmpty();
    }

    private boolean shouldFavorite(List<Article> articles) {
        for (Article article : articles) {
            if (!Boolean.TRUE.equals(article.getFavorite())) return true;
        }
        return articles.isEmpty();
    }

    private List<Article> getSelection() {
        ArticleListFragment fragment = getCurrentFragment();
        return fragment != null ? fragment.getSelection() : Collections.emptyList();
    }

    private void stopSelection() {
        ArticleListFragment fragment = getCurrentFragment();
        if (fragment != null) fragment.stopSelection();
    }

    private void archiveSelection() {
        List<Article> articles = getSelection();
        boolean archive = shouldArchive(articles);

        List<Integer> ids = new ArrayList<>();
        for (Article article : articles) {
            if (!Boolean.valueOf(archive).equals(article.getArchive())) ids.add(article.getArticleId());
        }

        changeSelection(archive ? R.string.snackbar_markedRead : R.string.snackbar_markedUnread,
                () -> OperationsHelper.archiveArticles(App.getInstance(), ids, archive),
                () -> OperationsHelper.archiveArticles(App.getInstance(), ids, !archive));
    }

    private void favoriteSelection() {
        List<Article> articles = getSelection();
        boolean favorite = shouldFavorite(articles);

        List<Integer> ids = new ArrayList<>();
        for (Article article : articles) {
            if (!Boolean.valueOf(favorite).equals(article.getFavorite())) ids.add(article.getArticleId());
        }

        changeSelection(favorite ? R.string.snackbar_favorited : R.string.snackbar_unfavorited,
                () -> OperationsHelper.favoriteArticles(App.getInstance(), ids, favorite),
                () -> OperationsHelper.favoriteArticles(App.getInstance(), ids, !favorite));
    }

    private void redownloadSelection() {
        List<Integer> ids = new ArrayList<>();
        for (Article article : getSelection()) ids.add(article.getArticleId());

        OperationsHelper.reloadArticles(App.getInstance(), ids);
        stopSelection();
        Toast.makeText(requireContext(), getResources().getQuantityString(
                WallabagConnection.isNetworkAvailable() ? R.plurals.redownload_started
                        : R.plurals.redownload_later, ids.size(), ids.size()), Toast.LENGTH_LONG).show();
    }

    private void changeSelection(@StringRes int message, Runnable change, Runnable undo) {
        ArticleListFragment fragment = getCurrentFragment();
        if (fragment == null) return;

        change.run();
        fragment.stopSelection();
        fragment.showUndo(message, undo);
    }

    private void deleteSelection() {
        List<Integer> ids = new ArrayList<>();
        for (Article article : getSelection()) ids.add(article.getArticleId());

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.d_deleteArticle_title)
                .setMessage(getResources().getQuantityString(
                        R.plurals.selection_delete_confirm, ids.size(), ids.size()))
                .setPositiveButton(R.string.menuDelete, (dialog, which) -> {
                    OperationsHelper.deleteArticles(App.getInstance(), ids);
                    stopSelection();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showSelectionMenu(View anchor) {
        List<Article> articles = getSelection();
        if (articles.size() != 1) return;
        Article article = articles.get(0);

        PopupMenu popupMenu = new PopupMenu(requireContext(), anchor);
        popupMenu.inflate(R.menu.article_list_context_menu);
        Menu menu = popupMenu.getMenu();
        // these have their own buttons
        menu.removeItem(R.id.menuArticleMarkAsRead);
        menu.removeItem(R.id.menuArticleMarkAsUnread);
        menu.removeItem(R.id.menuArticleFavorite);
        menu.removeItem(R.id.menuArticleUnfavorite);
        menu.removeItem(R.id.menuDelete);
        popupMenu.setOnMenuItemClickListener(item -> {
            boolean handled = articleActionsHelper
                    .handleContextItemSelected(requireActivity(), article, item);
            stopSelection();
            return handled;
        });
        popupMenu.show();
    }

    public void showDisplayOptions(DisplayOptionsDialog.SortListener sortListener) {
        DisplayOptionsDialog.show(requireContext(), sortOrder, readingTime, sortListener,
                readingTime -> {
                    this.readingTime = readingTime;
                    ArticleListFragment fragment = getCurrentFragment();
                    if (fragment != null) fragment.setReadingTime(readingTime);
                },
                withErrors, this::setWithErrors,
                () -> {
                    for (int i = 0; i < ArticleListsPagerAdapter.PAGES.length; i++) {
                        ArticleListFragment fragment = getFragment(i);
                        if (fragment != null) fragment.refreshRows();
                    }
                });
    }

    void setWithErrors(boolean withErrors) {
        this.withErrors = withErrors;
        ArticleListFragment fragment = getCurrentFragment();
        if (fragment != null) fragment.setWithErrors(withErrors);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        Log.v(TAG, "onSaveInstanceState()");

        if (sortOrder != null) outState.putInt(STATE_SORT_ORDER, sortOrder.ordinal());
        if (searchQuery != null) outState.putString(STATE_SEARCH_QUERY, searchQuery);
    }

    @Override
    public void setSortOrder(SortOrder sortOrder) {
        this.sortOrder = sortOrder;

        setSortOrder(getCurrentFragment(), sortOrder);
    }

    @Override
    public void setSearchQuery(String searchQuery) {
        this.searchQuery = searchQuery;

        setSearchQueryOnFragment(getCurrentFragment(), searchQuery);
    }

    public void onFeedsChangedEvent(FeedsChangedEvent event) {
        Log.d(TAG, "onFeedsChangedEvent()");

        invalidateLists(event);
    }

    private void setParametersToFragment(ArticleListFragment fragment) {
        Log.v(TAG, "setParametersToFragment() started");
        if (fragment == null) return;

        setSortOrder(fragment, sortOrder);
        setSearchQueryOnFragment(fragment, searchQuery);
        fragment.setReadingTime(readingTime);
        fragment.setWithErrors(withErrors);
    }

    private void setSortOrder(ArticleListFragment fragment,
                              Sortable.SortOrder sortOrder) {
        if (fragment != null) fragment.setSortOrder(sortOrder);
    }

    private void setSearchQueryOnFragment(ArticleListFragment fragment, String searchQuery) {
        if (fragment != null) fragment.setSearchQuery(searchQuery);
    }

    ArticleListFragment getCurrentFragment() {
        return adapter == null || viewPager == null ? null
                : adapter.getCachedFragment(viewPager.getCurrentItem());
    }

    private ArticleListFragment getFragment(int position) {
        return adapter != null ? adapter.getCachedFragment(position) : null;
    }

    private void invalidateLists(FeedsChangedEvent event) {
        if (event.containsAny(CHANGE_SET)) {
            updateAllLists(event.containsAny(CHANGE_SET_FORCE_CONTENT_UPDATE));
            return;
        }

        if (FeedsChangedEvent.containsAny(event.getMainFeedChanges(), CHANGE_SET)) {
            updateList(ArticleListsPagerAdapter.positionByFeedType(FeedsChangedEvent.FeedType.MAIN),
                    FeedsChangedEvent.containsAny(event.getMainFeedChanges(), CHANGE_SET_FORCE_CONTENT_UPDATE));
        }
        if (FeedsChangedEvent.containsAny(event.getFavoriteFeedChanges(), CHANGE_SET)) {
            updateList(ArticleListsPagerAdapter.positionByFeedType(FeedsChangedEvent.FeedType.FAVORITE),
                    FeedsChangedEvent.containsAny(event.getFavoriteFeedChanges(), CHANGE_SET_FORCE_CONTENT_UPDATE));
        }
        if (FeedsChangedEvent.containsAny(event.getArchiveFeedChanges(), CHANGE_SET)) {
            updateList(ArticleListsPagerAdapter.positionByFeedType(FeedsChangedEvent.FeedType.ARCHIVE),
                    FeedsChangedEvent.containsAny(event.getArchiveFeedChanges(), CHANGE_SET_FORCE_CONTENT_UPDATE));
        }
    }

    private void updateAllLists(boolean forceContentUpdate) {
        Log.d(TAG, "updateAllLists() started; forceContentUpdate: " + forceContentUpdate);

        for (int i = 0; i < ArticleListsPagerAdapter.PAGES.length; i++) {
            ArticleListFragment f = getFragment(i);
            if (f != null) {
                if (forceContentUpdate) f.forceContentUpdate();
                f.invalidateList();
            } else {
                Log.w(TAG, "updateAllLists() fragment is null; position: " + i);
            }
        }
    }

    private void updateList(int position, boolean forceContentUpdate) {
        Log.d(TAG, String.format("updateList() position: %d, forceContentUpdate: %s",
                position, forceContentUpdate));

        if (position != -1) {
            ArticleListFragment f = getFragment(position);
            if (f != null) {
                if (forceContentUpdate) f.forceContentUpdate();
                f.invalidateList();
            } else {
                Log.w(TAG, "updateList() fragment is null");
            }
        } else {
            updateAllLists(forceContentUpdate);
        }
    }

    public void scroll(boolean up) {
        ArticleListFragment currentFragment = getCurrentFragment();

        if (currentFragment != null && currentFragment.recyclerViewLayoutManager != null) {
            LinearLayoutManager listLayout = currentFragment.recyclerViewLayoutManager;

            int numberOfVisibleItems =
                    listLayout.findLastCompletelyVisibleItemPosition() -
                            listLayout.findFirstCompletelyVisibleItemPosition() + 1;

            int oldPositionOnTop = listLayout.findFirstCompletelyVisibleItemPosition();

            // scroll so that as many new articles are visible than possible with one overlap
            int newPositionOnTop;
            if (up) {
                newPositionOnTop = oldPositionOnTop - numberOfVisibleItems + 1;
            } else {
                newPositionOnTop = oldPositionOnTop + numberOfVisibleItems - 1;
            }

            if (newPositionOnTop >= listLayout.getItemCount()) {
                newPositionOnTop = listLayout.getItemCount() - numberOfVisibleItems - 1;
            } else if (newPositionOnTop < 0) {
                newPositionOnTop = 0;
            }

            Log.v(TAG, " scrolling to position: " + newPositionOnTop);

            listLayout.scrollToPositionWithOffset(newPositionOnTop, 0);
        }
    }

}
