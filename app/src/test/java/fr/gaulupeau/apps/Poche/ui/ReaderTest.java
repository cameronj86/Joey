package fr.gaulupeau.apps.Poche.ui;

import android.content.Intent;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.WebView;
import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.RealObject;
import org.robolectric.fakes.RoboMenuItem;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowWebView;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.time.Duration;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.DbConnection;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.data.dao.entities.ArticleContent;
import fr.gaulupeau.apps.Poche.service.OperationsHelper;
import fr.gaulupeau.apps.Poche.service.workers.OperationsWorker;
import fr.gaulupeau.apps.Poche.stats.ReadingLog;
import fr.gaulupeau.apps.Poche.stats.ReadingSource;
import fr.gaulupeau.apps.Poche.stats.StatsReport;
import fr.gaulupeau.apps.Poche.ui.ReaderControls.Zone;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w800dp-h1280dp-port-mdpi", shadows = ReaderTest.TallWebView.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class ReaderTest {

    private static final long NEWEST = 1;
    private static final long MIDDLE = 2;
    private static final long OLDEST = 3;

    private ReadArticleActivity activity;
    private View frame;

    @Before
    public void setUp() {
        StringBuilder words = new StringBuilder();
        for (int i = 0; i < 100; i++) words.append("word ");

        for (long id = NEWEST; id <= OLDEST; id++) {
            Date date = new Date(1_700_000_000_000L - id * 1000);
            DbConnection.getSession().getArticleDao().insert(new Article(id, (int) id, "Title", "site.example",
                    "https://site.example/" + id, null, null, 5, "en", null, null, false, false,
                    date, date, null, null, false, null, 0., false, null));
            DbConnection.getSession().getArticleContentDao()
                    .insert(new ArticleContent(id, "<p>" + words + "</p>"));
        }
    }

    @After
    public void tearDown() {
        ReadingLog.getInstance().clear();
        OperationsHelper.wipeDB(App.getSettings());
        DbConnection.resetSession();
    }

    @Test
    public void zones() {
        assertEquals(Zone.SETTINGS, ReaderControls.getZone(400, 100, 800, 1280, 40));
        assertEquals(Zone.PAGE_UP, ReaderControls.getZone(100, 600, 800, 1280, 40));
        assertEquals(Zone.PAGE_DOWN, ReaderControls.getZone(700, 600, 800, 1280, 40));
        assertEquals(Zone.LAYOUT, ReaderControls.getZone(100, 1000, 800, 1280, 40));
        assertEquals(Zone.FOOTER, ReaderControls.getZone(100, 1260, 800, 1280, 40));
    }

    @Test
    public void footerStates() {
        assertEquals(1, ReaderControls.getNextFooterState(0, true));
        assertEquals(2, ReaderControls.getNextFooterState(0, false));
        assertEquals(2, ReaderControls.getNextFooterState(1, true));
        assertEquals(0, ReaderControls.getNextFooterState(2, true));
    }

    @Test
    public void longSwipeOpensNextArticle() {
        open(MIDDLE);
        swipe(700, 150);

        assertEquals(OLDEST, getOpenedId());
    }

    @Test
    public void longSwipeBackOpensPreviousArticle() {
        open(MIDDLE);
        swipe(100, 650);

        assertEquals(NEWEST, getOpenedId());
    }

    @Test
    public void rowFromHomeComesBeforeTheNewest() {
        long[] row = {OLDEST, MIDDLE};
        open(OLDEST, row);
        swipe(700, 150);
        assertEquals(MIDDLE, getOpenedId());

        open(MIDDLE, row);
        swipe(700, 150);
        Intent next = getStarted();
        assertEquals(NEWEST, next.getLongExtra(ReadArticleActivity.EXTRA_ID, -1));
        // so that there is a way back
        assertArrayEquals(new long[] {OLDEST, MIDDLE, NEWEST},
                next.getLongArrayExtra(ReadArticleActivity.EXTRA_ORDER));

        open(NEWEST, next.getLongArrayExtra(ReadArticleActivity.EXTRA_ORDER));
        swipe(100, 650);
        assertEquals(MIDDLE, getOpenedId());
    }

    @Test
    public void rowFromHomeSkipsReadArticles() {
        Article middle = DbConnection.getSession().getArticleDao().load(MIDDLE);
        middle.setArchive(true);
        DbConnection.getSession().getArticleDao().update(middle);

        open(NEWEST, NEWEST, MIDDLE, OLDEST);
        swipe(700, 150);
        assertEquals(OLDEST, getOpenedId());
    }

    @Test
    public void readArticlesFollowTheReadDate() {
        Date bulk = new Date(1_700_000_100_000L);
        setRead(OLDEST, new Date(1_700_000_200_000L));
        setRead(NEWEST, bulk);
        setRead(MIDDLE, bulk); // comes first, as in the list
        openFromRead(MIDDLE);
        swipe(700, 150);
        assertEquals(NEWEST, getOpenedId());

        openFromRead(MIDDLE);
        swipe(100, 650);
        assertEquals(OLDEST, getOpenedId());

        // marking it as unread keeps the way to the next one
        openFromRead(MIDDLE);
        new OperationsWorker(App.getInstance()).archiveArticle((int) MIDDLE, false);
        idle(100);
        swipe(700, 150);
        assertEquals(NEWEST, getOpenedId());
    }

    private static void setRead(long id, Date date) {
        Article article = DbConnection.getSession().getArticleDao().load(id);
        article.setArchive(true);
        article.setArchivedAt(date);
        article.update();
    }

    @Test
    public void shortSwipeOpensNothing() {
        open(MIDDLE);
        swipe(700, 450);

        assertNull(getStarted());
        assertEquals(0, frame.getTranslationX(), 0);
        assertEquals(View.GONE, activity.findViewById(R.id.reader_preview).getVisibility());
    }

    @Test
    public void swipePastLastArticleOpensNothing() {
        open(OLDEST);
        swipe(700, 100);

        assertNull(getStarted());
        assertEquals(0, frame.getTranslationX(), 0);
    }

    @Test
    public void swipeFromEdgeIsLeftToTheSystem() {
        open(MIDDLE);
        swipe(795, 100);

        assertNull(getStarted());
    }

    @Test
    public void readingToTheEndMarksAsReadOnce() {
        App.getSettings().setScreenScrollingSmooth(false); // nothing is drawn here, so no animations
        open(MIDDLE);
        load();
        idle(60_000);
        assertEquals(0, countRequests()); // still at the top

        activity.<NestedScrollView>findViewById(R.id.scroll).scrollTo(0, 100_000);
        idle(60_000);
        assertEquals(0, countRequests()); // skipped the middle

        activity.turnPage(true);
        idle(60_000);
        activity.turnPage(false);
        idle(5000);
        assertEquals(2, countRequests()); // saves the position, then marks as read

        idle(60_000);
        assertEquals(0, countRequests());
    }

    @Test
    public void failedSaveHasOtherWaysToReadIt() {
        ArticleContent content = DbConnection.getSession().getArticleContentDao().load(MIDDLE);
        content.setContent("wallabag can't retrieve contents for this article.");
        DbConnection.getSession().getArticleContentDao().update(content);
        open(MIDDLE);
        load();
        assertTrue(getPage().contains("failed-save/"));
        assertNull(activity.getReadingSession());

        click(FailedSavePage.URL_OPEN_HERE);
        Intent intent = getStarted();
        assertEquals("https://site.example/2", intent.getDataString());
        assertTrue(intent.hasExtra("android.support.customtabs.extra.SESSION"));

        click(FailedSavePage.URL_SHOW_SAVED);
        assertFalse(getPage().contains("failed-save/"));
        assertTrue(getPage().contains("retrieve contents"));
    }

    private String getPage() {
        return Shadows.shadowOf(activity.<WebView>findViewById(R.id.webViewContent))
                .getLastLoadDataWithBaseURL().data;
    }

    @SuppressWarnings("deprecation")
    private void click(String url) {
        WebView webView = activity.findViewById(R.id.webViewContent);
        Shadows.shadowOf(webView).getWebViewClient().shouldOverrideUrlLoading(webView, url);
    }

    @Test
    public void openedLinksAreLogged() throws Exception {
        open(MIDDLE);
        load();

        click("https://other.example/");
        ShadowDialog.getLatestDialog().dismiss(); // looked at the address only
        click("https://other.example/");
        clickItem(0); // open
        click("https://other.example/");
        clickItem(2); // copy
        click("https://other.example/");
        clickItem(3); // share
        Thread.sleep(2);
        click("https://site.example/" + MIDDLE); // the original
        Thread.sleep(2); // two at the same time would be taken for copies
        activity.onOptionsItemSelected(new RoboMenuItem(R.id.menuOpenOriginal));

        AtomicReference<StatsReport> report = new AtomicReference<>();
        ReadingLog.getInstance().getStats(ReadingSource.JOEY, StatsReport.Period.WEEK, 0,
                stats -> report.set(stats.report));
        while (report.get() == null) {
            Thread.sleep(5);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertEquals(3, report.get().links);
        assertTrue(report.get().skipped.isEmpty());
    }

    private static void clickItem(int position) {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        ListView list = ((AlertDialog) ShadowDialog.getLatestDialog()).getListView();
        list.performItemClick(null, position, position);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void quicklyTurnedPagesAddUp() {
        open(MIDDLE);
        load();
        NestedScrollView scrollView = activity.findViewById(R.id.scroll);
        int page = (int) (scrollView.getHeight() * App.getSettings().getScreenScrollingPercent() / 100);

        activity.turnPage(false);
        idle(100);
        activity.turnPage(false);
        idle(1000);
        assertEquals(2 * page, scrollView.getScrollY(), 2);
    }

    @Test
    public void layoutPanelClosesWithBack() {
        open(MIDDLE);
        View panel = activity.findViewById(R.id.reader_panel);
        tapBelowArticle(1000);
        assertEquals(View.VISIBLE, panel.getVisibility());

        activity.getOnBackPressedDispatcher().onBackPressed();
        assertEquals(View.GONE, panel.getVisibility());
        assertFalse(activity.isFinishing());
    }

    private void tapBelowArticle(float y) {
        activity.<NestedScrollView>findViewById(R.id.scroll).scrollTo(0, 100_000);
        idle(100);
        activity.findViewById(R.id.webViewContent).setBottom(0);
        long start = SystemClock.uptimeMillis();
        frame.dispatchTouchEvent(MotionEvent.obtain(start, start, MotionEvent.ACTION_DOWN, 400, y, 0));
        frame.dispatchTouchEvent(MotionEvent.obtain(start, start + 50, MotionEvent.ACTION_UP, 400, y, 0));
        idle(500);
    }

    private void load() {
        WebView webView = activity.findViewById(R.id.webViewContent);
        Shadows.shadowOf(webView).getWebViewClient().onPageFinished(webView, "");
        idle(100);
    }

    /** Services don't run here, so this counts what they were asked to do. */
    private static int countRequests() {
        int count = 0;
        while (Shadows.shadowOf(App.getInstance()).getNextStartedService() != null) count++;
        return count;
    }

    private void openFromRead(long id) {
        open(new Intent(App.getInstance(), ReadArticleActivity.class)
                .putExtra(ReadArticleActivity.EXTRA_ID, id)
                .putExtra(ReadArticleActivity.EXTRA_LIST_ARCHIVED, true));
    }

    private void open(long id, long... order) {
        Intent intent = new Intent(App.getInstance(), ReadArticleActivity.class)
                .putExtra(ReadArticleActivity.EXTRA_ID, id);
        if (order.length > 0) intent.putExtra(ReadArticleActivity.EXTRA_ORDER, order);
        open(intent);
    }

    private void open(Intent intent) {
        activity = Robolectric.buildActivity(ReadArticleActivity.class, intent).setup().get();
        frame = activity.findViewById(R.id.reader_frame);
        idle(100);
    }

    private void swipe(float from, float to) {
        long start = SystemClock.uptimeMillis();
        touch(start, MotionEvent.ACTION_DOWN, from);
        for (int i = 1; i <= 10; i++) {
            idle(20);
            touch(start, MotionEvent.ACTION_MOVE, from + (to - from) * i / 10);
        }
        touch(start, MotionEvent.ACTION_UP, to);
        idle(1000);
    }

    private void touch(long start, int action, float x) {
        frame.dispatchTouchEvent(
                MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, 600, 0));
    }

    private static void idle(long ms) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    private Intent getStarted() {
        return Shadows.shadowOf(activity).getNextStartedActivity();
    }

    private long getOpenedId() {
        return getStarted().getLongExtra(ReadArticleActivity.EXTRA_ID, -1);
    }

    /** Robolectric's WebView has no size. */
    @Implements(WebView.class)
    public static class TallWebView extends ShadowWebView {

        @RealObject
        private WebView webView;

        @Implementation
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            ReflectionHelpers.callInstanceMethod(View.class, webView, "setMeasuredDimension",
                    ClassParameter.from(int.class, View.MeasureSpec.getSize(widthMeasureSpec)),
                    ClassParameter.from(int.class, 5000));
        }

        @Implementation
        protected boolean setFrame(int left, int top, int right, int bottom) {
            return Shadow.directlyOn(webView, View.class, "setFrame",
                    ClassParameter.from(int.class, left), ClassParameter.from(int.class, top),
                    ClassParameter.from(int.class, right), ClassParameter.from(int.class, bottom));
        }
    }

}
