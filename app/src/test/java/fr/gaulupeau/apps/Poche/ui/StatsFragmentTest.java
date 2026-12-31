package fr.gaulupeau.apps.Poche.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.tabs.TabLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.DbConnection;
import fr.gaulupeau.apps.Poche.data.Settings;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.data.dao.entities.ArticleContent;
import fr.gaulupeau.apps.Poche.service.OperationsHelper;
import fr.gaulupeau.apps.Poche.stats.FakeDocumentsProvider;
import fr.gaulupeau.apps.Poche.stats.ReadingLog;
import fr.gaulupeau.apps.Poche.stats.ReadingSession;
import fr.gaulupeau.apps.Poche.stats.ReadingSource;
import fr.gaulupeau.apps.Poche.stats.StatsReport;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w800dp-h1280dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
public class StatsFragmentTest {

    @Rule
    public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    private ActivityController<MainActivity> controller;

    @Before
    public void setUp() {
        Settings settings = App.getSettings();
        settings.setFirstRun(false);
        settings.setConfigurationOk(true);
        settings.setFirstSyncDone(true);
    }

    @After
    public void tearDown() throws Exception {
        controller.pause().stop().destroy();
        ReadingLog.getInstance().clear();
        waitForLog();
        OperationsHelper.wipeDB(App.getSettings());
    }

    @Test
    public void emptyHistory() throws Exception {
        start();

        assertEquals(View.VISIBLE, view(R.id.stats_empty).getVisibility());
        assertEquals(View.GONE, view(R.id.stats_reading).getVisibility());
        assertFalse(view(R.id.stats_earlier).isEnabled());
    }

    @Test
    public void showsWhatWasRead() throws Exception {
        Article article = new Article(null);
        article.setArticleId(1);
        article.setTitle("The late light");
        article.setDomain("www.tideline.example");
        DbConnection.getSession().getArticleDao().insert(article);
        DbConnection.getSession().getArticleContentDao()
                .insert(new ArticleContent(article.getId(), "<p>The keeper knew.</p>"));
        ReadingSession session = new ReadingSession(article, 0, 1);
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2));
        session.finish();
        ReadingLog.getInstance().addEvent(ReadingLog.EventType.LINK, article);
        Thread.sleep(2); // two at the same time would be taken for copies
        ReadingLog.getInstance().addEvent(ReadingLog.EventType.LINK, article);
        ReadingLog.getInstance().addEvent(ReadingLog.EventType.READ, article);

        start();

        assertEquals("2", text(R.id.stats_links));
        assertEquals("2 per article", text(R.id.stats_linksNote));
        assertEquals(View.GONE, view(R.id.stats_savesColumn).getVisibility());
        assertEquals("1", text(R.id.stats_speed)); // 3 words in 2 minutes

        assertEquals("This week in reading", text(R.id.stats_title));
        assertEquals("1 article", text(R.id.stats_amount));
        assertEquals("1", text(R.id.stats_streak));
        assertEquals("The late light", text(R.id.stats_longestTitle));
        assertEquals("You read tideline.example the most", text(R.id.stats_sitesTitle));
        assertEquals(1, this.<LinearLayout>view(R.id.stats_siteList).getChildCount());
        assertEquals(View.GONE, view(R.id.stats_worstSites).getVisibility());

        assertEquals(View.GONE, view(R.id.stats_days).getVisibility());
    }

    @Test
    public void tappingADayShowsIt() throws Exception {
        Article article = new Article(null);
        article.setArticleId(1);
        DbConnection.getSession().getArticleDao().insert(article);
        DbConnection.getSession().getArticleContentDao()
                .insert(new ArticleContent(article.getId(), "<p>The keeper knew.</p>"));
        ReadingLog.getInstance().addEvent(ReadingLog.EventType.DELETED, article);
        start();
        this.<TabLayout>view(R.id.stats_period).getTabAt(2).select();
        waitForStats();
        String before = text(R.id.stats_day);

        View map = view(R.id.stats_heatMap);
        // the first week always has its last day
        float x = 5, y = map.getHeight() - 5;
        long now = SystemClock.uptimeMillis();
        map.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0));
        map.dispatchTouchEvent(MotionEvent.obtain(now, now + 20, MotionEvent.ACTION_UP, x, y, 0));

        assertFalse(text(R.id.stats_day).equals(before));
        assertTrue(text(R.id.stats_day).contains("0 min"));
    }

    @Test
    public void sourcesAreOnlyShownWithASharedFolder() throws Exception {
        start();
        assertEquals(View.GONE, view(R.id.stats_source).getVisibility());
        assertEquals(View.GONE, view(R.id.stats_shareStop).getVisibility());
        assertEquals("Combine with FeedFlow", text(R.id.stats_shareTitle));

        FakeDocumentsProvider.install(temporaryFolder.getRoot());
        ReadingLog.getInstance().setSharedFolder(FakeDocumentsProvider.TREE, () -> {});
        this.<TabLayout>view(R.id.stats_period).getTabAt(1).select();
        waitForStats();
        assertEquals(View.VISIBLE, view(R.id.stats_source).getVisibility());
        assertTrue(text(R.id.stats_shareNote).startsWith("Sync/cross-devices/db\nNo history from FeedFlow"));

        this.<TabLayout>view(R.id.stats_source).getTabAt(1).select();
        waitForStats();
        assertEquals("Nothing from FeedFlow in the shared folder yet.", text(R.id.stats_empty));

        controller.recreate(); // such as when the screen is turned
        waitForStats();
        assertEquals(1, this.<TabLayout>view(R.id.stats_source).getSelectedTabPosition());

        view(R.id.bottom_bar_home).performClick();
        view(R.id.bottom_bar_stats).performClick();
        waitForStats();
        assertEquals(0, this.<TabLayout>view(R.id.stats_source).getSelectedTabPosition());
        assertEquals(0, this.<TabLayout>view(R.id.stats_period).getSelectedTabPosition());
        assertEquals("This week in reading", text(R.id.stats_title));
        assertEquals("Nothing to count yet. Read something for a minute, then come back.", text(R.id.stats_empty));

        view(R.id.stats_shareStop).performClick();
        waitForStats();
        assertEquals(View.GONE, view(R.id.stats_source).getVisibility());
    }

    private void start() throws Exception {
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        view(R.id.bottom_bar_stats).performClick();
        waitForStats();
    }

    private void waitForStats() throws Exception {
        for (int i = 0; i < 2; i++) { // stopping to share loads the stats when it's done
            waitForLog();
            AtomicBoolean done = new AtomicBoolean();
            ReadingLog.getInstance().getStats(ReadingSource.ALL, StatsReport.Period.WEEK, 0, stats -> done.set(true));
            while (!done.get()) {
                Thread.sleep(5);
                Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
        }
    }

    /** Waits for everything that was logged before. */
    private void waitForLog() throws Exception {
        for (int i = 0; i < 2; i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            AtomicBoolean done = new AtomicBoolean();
            ReadingLog.getInstance().getArticleHistory(history -> done.set(true));
            while (!done.get()) {
                Thread.sleep(5);
                Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
        }
    }

    private String text(int id) {
        return this.<TextView>view(id).getText().toString();
    }

    private <T extends View> T view(int id) {
        return controller.get().findViewById(id);
    }

}
