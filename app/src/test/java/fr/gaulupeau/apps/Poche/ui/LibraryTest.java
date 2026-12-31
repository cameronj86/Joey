package fr.gaulupeau.apps.Poche.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.os.Looper;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.viewpager.widget.ViewPager;

import com.google.android.material.tabs.TabLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.fakes.RoboMenuItem;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowDialog;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.DbConnection;
import fr.gaulupeau.apps.Poche.data.ListAdapter;
import fr.gaulupeau.apps.Poche.data.ListTypes;
import fr.gaulupeau.apps.Poche.data.Settings;
import fr.gaulupeau.apps.Poche.data.SyncSummary;
import fr.gaulupeau.apps.Poche.data.dao.ArticleContentDao;
import fr.gaulupeau.apps.Poche.data.dao.ArticleDao;
import fr.gaulupeau.apps.Poche.data.dao.DaoSession;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.data.dao.entities.ArticleContent;
import fr.gaulupeau.apps.Poche.data.dao.entities.Tag;
import fr.gaulupeau.apps.Poche.events.ActionResultEvent;
import fr.gaulupeau.apps.Poche.events.EventHelper;
import fr.gaulupeau.apps.Poche.events.FeedsChangedEvent;
import fr.gaulupeau.apps.Poche.service.ActionRequest;
import fr.gaulupeau.apps.Poche.service.ActionResult;
import fr.gaulupeau.apps.Poche.service.OperationsHelper;
import fr.gaulupeau.apps.Poche.service.workers.OperationsWorker;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF) // the app bundles the Android build of it, which a desktop JVM can't load
public class LibraryTest {

    private static final long DAY = 24 * 60 * 60 * 1000L;

    private ActivityController<MainActivity> controller;

    @Before
    public void setUp() {
        Settings settings = App.getSettings();
        settings.setFirstRun(false);
        settings.setConfigurationOk(true);
        settings.setFirstSyncDone(true);

        add(1, "Recent and long", "a.example", 25, 1, 0.5);
        add(2, "Old", "b.example", 8, 300, 0);
        add(3, "Middling", "a.example", 12, 2, 0);
    }

    @After
    public void tearDown() {
        if (controller != null) controller.pause().stop().destroy();
        OperationsHelper.wipeDB(App.getSettings());
        App.getSettings().setListSortOrder(Sortable.SortOrder.DESC);
    }

    @Test
    public void startsAtHomeAndGoesBackThere() {
        start();
        assertEquals(View.VISIBLE, view(R.id.app_bar).getVisibility());

        list().getChildAt(0).performLongClick();
        assertEquals(View.GONE, view(R.id.bottom_bar).getVisibility());
        controller.get().getOnBackPressedDispatcher().onBackPressed();
        assertEquals(View.VISIBLE, view(R.id.bottom_bar).getVisibility());

        controller.get().getOnBackPressedDispatcher().onBackPressed();
        idle(0);
        assertEquals(View.GONE, view(R.id.app_bar).getVisibility());
        assertEquals(View.VISIBLE, view(R.id.home_started).getVisibility());
        assertFalse(controller.get().isFinishing());

        controller.get().getOnBackPressedDispatcher().onBackPressed();
        assertTrue(controller.get().isFinishing());
    }

    @Test
    public void opensOnUnreadWithExcerpts() {
        start();

        assertEquals("[Recent and long, Middling, Old]", titles().toString());
        assertEquals("Text of 1", fragment().getExcerpt(article(1)));
    }

    @Test
    public void isKeptWhileAnotherScreenIsShown() {
        start();
        ArticleListFragment fragment = fragment();
        list().getChildAt(0).performLongClick();

        view(R.id.bottom_bar_stats).performClick();
        assertFalse(fragment.isSelecting());
        new OperationsWorker(App.getInstance()).archiveArticle(2, true);
        idle(200);
        view(R.id.bottom_bar_library).performClick();
        idle(200);

        assertSame(fragment, fragment());
        assertEquals("[Recent and long, Middling]", titles().toString());
    }

    @Test
    public void survivesRecreation() {
        start();
        view(R.id.bottom_bar_home).performClick();
        controller.recreate();
        idle(200);

        assertEquals(View.GONE, view(R.id.app_bar).getVisibility());
        view(R.id.bottom_bar_library).performClick();
        idle(200);
        assertTrue(list().isShown());
        assertEquals("[Recent and long, Middling, Old]", titles().toString());
    }

    @Test
    public void selectButtonIsAToggle() {
        start();
        MenuItem item = menuItem(R.id.menu_list_select);

        fragment().onOptionsItemSelected(item);
        assertTrue(fragment().isSelecting());
        fragment().onOptionsItemSelected(item);
        assertFalse(fragment().isSelecting());
    }

    @Test
    public void syncEndsWithWhatItDid() {
        start();
        Settings settings = App.getSettings();
        SyncSummary.add(settings, SyncSummary.Count.READ, 3);
        SyncSummary.add(settings, SyncSummary.Count.DELETED, 1);
        controller.get().onRecyclerViewListSwipeUpdate();
        idle(200);
        assertTrue(((SwipeRefreshLayout) fragment().getRefreshView()).isRefreshing());

        ActionRequest update = new ActionRequest(ActionRequest.Action.UPDATE_ARTICLES);
        update.setNextRequest(new ActionRequest(ActionRequest.Action.SWEEP_DELETED_ARTICLES));
        controller.get().onActionResultEvent(new ActionResultEvent(update, new ActionResult()));
        TextView summary = controller.get().findViewById(R.id.sync_summary);
        assertEquals(View.GONE, summary.getVisibility());

        controller.get().onActionResultEvent(
                new ActionResultEvent(update.getNextRequest(), new ActionResult()));
        idle(500);
        assertFalse(((SwipeRefreshLayout) fragment().getRefreshView()).isRefreshing());
        assertEquals("3 read synced · 1 deleted", summary.getText().toString());
        assertEquals(View.VISIBLE, summary.getVisibility());

        idle(4000);
        assertEquals(View.GONE, summary.getVisibility());
        assertEquals("Up to date", SyncSummary.take(controller.get(), settings));
    }

    @Test
    public void syncTellsWhyItFailed() {
        start();
        controller.get().onRecyclerViewListSwipeUpdate();
        ActionResult result = new ActionResult(ActionResult.ErrorType.TEMPORARY,
                new java.net.SocketTimeoutException("timeout"));
        controller.get().onActionResultEvent(new ActionResultEvent(
                new ActionRequest(ActionRequest.Action.UPDATE_ARTICLES), result));
        idle(500);

        TextView summary = controller.get().findViewById(R.id.sync_summary);
        assertEquals("Couldn't sync: the server took too long to answer · Details",
                summary.getText().toString());
        summary.performClick();
        idle(100);
        TextView message = ShadowDialog.getLatestDialog().findViewById(android.R.id.message);
        assertTrue(message.getText().toString().contains("SocketTimeoutException"));
    }

    @Test
    public void readTabIsSortedByReadDate() throws Exception {
        OperationsWorker worker = new OperationsWorker(App.getInstance());
        for (int id : new int[] {1, 2, 3}) {
            worker.archiveArticle(id, true);
            Thread.sleep(2);
        }
        start();
        controller.get().<ViewPager>findViewById(R.id.articles_list_pager)
                .setCurrentItem(ArticleListsPagerAdapter.positionByFeedType(FeedsChangedEvent.FeedType.ARCHIVE));
        idle(200);
        assertEquals("[Middling, Old, Recent and long]", titles(ListTypes.LIST_TYPE_ARCHIVED).toString());

        worker.archiveArticle(1, false);
        Thread.sleep(2);
        worker.archiveArticle(1, true);
        idle(200);
        assertEquals("[Recent and long, Middling, Old]", titles(ListTypes.LIST_TYPE_ARCHIVED).toString());
    }

    @Test
    public void sortsByLength() {
        App.getSettings().setListSortOrder(Sortable.SortOrder.SHORTEST);
        start();

        assertEquals("[Old, Middling, Recent and long]", titles().toString());
    }

    @Test
    public void filtersByReadingTime() {
        start();

        fragment().setReadingTime(ArticleListFragment.ReadingTime.SHORT);
        assertEquals("[Old]", titles().toString());
        fragment().setReadingTime(ArticleListFragment.ReadingTime.MEDIUM);
        assertEquals("[Middling]", titles().toString());
        fragment().setReadingTime(ArticleListFragment.ReadingTime.LONG);
        assertEquals("[Recent and long]", titles().toString());
    }

    @Test
    public void showsOnlyArticlesWithErrors() {
        for (int id : new int[]{4, 5, 6}) add(id, "Just a moment...", "c.example", 1, id, 0);
        add(7, "A short one", "c.example", 1, 7, 0);
        ArticleContentDao contentDao = DbConnection.getSession().getArticleContentDao();
        contentDao.update(new ArticleContent(article(7).getId(), "<p>A short text, but nothing is wrong.</p>"));
        new OperationsWorker(App.getInstance()).archiveArticle(6, true);
        start();
        ArticleListsFragment lists = (ArticleListsFragment) fragment().getParentFragment();

        lists.setWithErrors(true);
        assertEquals("[Just a moment..., Just a moment...]", titles().toString());
        list().getChildAt(0).performLongClick();
        view(R.id.selection_all).performClick();
        assertEquals("[4, 5]", selectedIds());
        assertEquals(View.VISIBLE, view(R.id.selection_redownload).getVisibility());
        assertEquals(View.GONE, view(R.id.selection_favorite).getVisibility());

        // the text arrives
        contentDao.update(new ArticleContent(article(4).getId(), "<p>A short text, but nothing is wrong.</p>"));
        DbConnection.getSession().clear();
        Article fixed = article(4);
        fixed.setTitle("Fixed");
        fixed.update();
        EventHelper.notifyAboutArticleChange(fixed, FeedsChangedEvent.ChangeType.CONTENT_CHANGED);
        fragment().stopSelection();
        idle(200);
        assertEquals("[Just a moment...]", titles().toString());

        view(R.id.bottom_bar_library).performClick();
        lists.setWithErrors(false);
        assertEquals(6, titles().size());
        list().getChildAt(0).performLongClick();
        assertEquals(View.GONE, view(R.id.selection_redownload).getVisibility());
        assertEquals(View.VISIBLE, view(R.id.selection_favorite).getVisibility());
    }

    @Test
    public void displayOptionsHaveTheErrorsFilter() {
        start();
        boolean[] chosen = new boolean[1];
        ViewGroup content = (ViewGroup) DisplayOptionsDialog.createContent(controller.get(),
                Sortable.SortOrder.DESC, ArticleListFragment.ReadingTime.ANY, order -> {}, time -> {},
                false, withErrors -> chosen[0] = withErrors, () -> {});
        for (int i = 0; i < content.getChildCount(); i++) {
            if (!(content.getChildAt(i) instanceof TabLayout)) continue;
            TabLayout tabs = (TabLayout) content.getChildAt(i);
            if ("With errors".contentEquals(tabs.getTabAt(1).getText())) tabs.getTabAt(1).select();
        }
        assertTrue(chosen[0]);
    }

    @Test
    public void quickPicksSelectFromTheWholeList() {
        start();

        list().getChildAt(0).performLongClick();
        assertEquals("[1]", selectedIds());
        assertEquals(View.VISIBLE, view(R.id.selection_actions).getVisibility());

        view(R.id.selection_sameSite).performClick();
        assertEquals("[1, 3]", selectedIds());
        view(R.id.selection_old).performClick();
        assertEquals("[2]", selectedIds());
        view(R.id.selection_neverOpened).performClick();
        assertEquals("[3, 2]", selectedIds());
        view(R.id.selection_all).performClick();
        assertEquals("[1, 3, 2]", selectedIds());

        controller.get().getOnBackPressedDispatcher().onBackPressed();
        assertFalse(fragment().isSelecting());
        assertEquals(View.GONE, view(R.id.selection_actions).getVisibility());
        assertFalse(controller.get().isFinishing());
    }

    @Test
    public void searchingEndsSelection() {
        start();

        list().getChildAt(0).performLongClick();
        fragment().setSearchQuery("nothing like this");

        assertFalse(fragment().isSelecting());
    }

    @Test
    public void tapOpensAfterTheTimeForASecondOne() {
        start();
        ShadowActivity activity = Shadows.shadowOf(controller.get());

        list().getChildAt(0).performClick();
        assertEquals(null, activity.getNextStartedActivity());

        idle(400);
        assertEquals(ReadArticleActivity.class.getName(),
                activity.getNextStartedActivity().getComponent().getClassName());
    }

    @Test
    public void doubleTapDoesNotOpen() {
        start();

        list().getChildAt(0).performClick();
        list().getChildAt(0).performClick();
        idle(400);

        assertEquals(null, Shadows.shadowOf(controller.get()).getNextStartedActivity());
        assertTrue(((ListAdapter.ViewHolder) list().getChildViewHolder(list().getChildAt(0)))
                .getArticle().getFavorite());
    }

    @Test
    public void listFollowsChangesAndKeepsLoadedPages() {
        for (int i = 10; i < 80; i++) add(i, "Article " + i, "c.example", 5, 1000 + i, 0);
        start();
        for (int page = 1; page <= 2; page++) {
            fragment().loadMore(page, 0);
            idle(10);
        }
        assertEquals(73, titles().size());

        new OperationsWorker(controller.get()).archiveArticle(1, true);
        idle(200);

        assertEquals(72, titles().size());
        assertFalse(titles().contains("Recent and long"));
    }

    @Test
    public void tagsSeveralArticles() {
        OperationsWorker worker = new OperationsWorker(App.getInstance());
        worker.changeTags(1, Arrays.asList("sea", "old"), Collections.emptySet());
        worker.changeTags(2, BulkTagDialog.parse(" sea, new tag,, "), Collections.emptySet());
        worker.changeTags(1, Collections.singleton("new tag"), Collections.singleton("old"));

        assertEquals("[new tag, sea]", tags(1));
        assertEquals("[new tag, sea]", tags(2));
        assertEquals("[]", tags(3));
        // each label is there only once
        assertEquals(3, DbConnection.getSession().getTagDao().count());
    }

    @Test
    public void tagDialogOpensForTheSelection() {
        start();
        list().getChildAt(0).performLongClick();
        view(R.id.selection_tag).performClick();
        idle(50);

        assertTrue(ShadowDialog.getLatestDialog().isShowing());
    }

    private String tags(int articleId) {
        Article article = article(articleId);
        article.resetTags();
        List<String> labels = new ArrayList<>();
        for (Tag tag : article.getTags()) labels.add(tag.getLabel());
        Collections.sort(labels);
        return labels.toString();
    }

    private void start() {
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        controller.get().findViewById(R.id.bottom_bar_library).performClick();
        idle(200);
    }

    private void idle(int millis) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }

    private ArticleListFragment fragment() {
        return fragment(ListTypes.LIST_TYPE_UNREAD);
    }

    private ArticleListFragment fragment(int listType) {
        for (androidx.fragment.app.Fragment fragment : controller.get().getSupportFragmentManager()
                .findFragmentByTag("fragment_article_lists").getChildFragmentManager().getFragments()) {
            if (((ArticleListFragment) fragment).getListType() == listType) return (ArticleListFragment) fragment;
        }
        throw new AssertionError("no list of type " + listType);
    }

    private RecyclerView list() {
        return fragment().recyclerView;
    }

    private MenuItem menuItem(int id) {
        return new RoboMenuItem(id);
    }

    private View view(int id) {
        return controller.get().findViewById(id);
    }

    private List<String> titles() {
        return titles(ListTypes.LIST_TYPE_UNREAD);
    }

    private List<String> titles(int listType) {
        List<String> titles = new ArrayList<>();
        for (Article article : fragment(listType).itemList) titles.add(article.getTitle());
        return titles;
    }

    private String selectedIds() {
        List<Integer> ids = new ArrayList<>();
        for (Article article : fragment().getSelection()) ids.add(article.getArticleId());
        return ids.toString();
    }

    private Article article(int articleId) {
        return DbConnection.getSession().getArticleDao().queryBuilder()
                .where(ArticleDao.Properties.ArticleId.eq(articleId)).unique();
    }

    private void add(int articleId, String title, String site, int minutes, int daysAgo, double progress) {
        Date date = new Date(System.currentTimeMillis() - daysAgo * DAY);
        DaoSession session = DbConnection.getSession();
        long id = session.getArticleDao().insert(new Article(null, articleId, title, site,
                "https://" + site + "/" + articleId, null, null, minutes, "en", null, null,
                false, false, date, date, null, null, false, null, progress, false, null));
        session.getArticleContentDao().insert(
                new ArticleContent(id, "<h1>Title</h1><p>Text of <b>" + articleId + "</b></p>"));
    }

}
