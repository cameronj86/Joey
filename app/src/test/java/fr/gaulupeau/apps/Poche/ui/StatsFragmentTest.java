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
import org.junit.Test;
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
import fr.gaulupeau.apps.Poche.stats.ReadingLog;
import fr.gaulupeau.apps.Poche.stats.ReadingSession;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w800dp-h1280dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
public class StatsFragmentTest {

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
        ReadingLog.getInstance().addEvent(ReadingLog.EventType.READ, article);

        start();

        assertEquals("1 article", text(R.id.stats_amount));
        assertEquals("1", text(R.id.stats_streak));
        assertEquals("The late light", text(R.id.stats_longestTitle));
        assertEquals("You read tideline.example the most", text(R.id.stats_sitesTitle));
        assertEquals(1, this.<LinearLayout>view(R.id.stats_siteList).getChildCount());
        assertEquals(View.GONE, view(R.id.stats_worstSites).getVisibility());

        this.<TabLayout>view(R.id.stats_period).getTabAt(0).select();
        waitForLog();
        assertEquals("This week in reading", text(R.id.stats_title));
        assertEquals("1 article", text(R.id.stats_amount));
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

    private void start() throws Exception {
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        view(R.id.bottom_bar_stats).performClick();
        waitForLog();
    }

    /** The report is made in the background, after everything that was logged before. */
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
