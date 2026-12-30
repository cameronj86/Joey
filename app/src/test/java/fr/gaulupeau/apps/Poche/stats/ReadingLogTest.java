package fr.gaulupeau.apps.Poche.stats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.os.Looper;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;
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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.DbConnection;
import fr.gaulupeau.apps.Poche.data.dao.DaoSession;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.data.dao.entities.ArticleContent;
import fr.gaulupeau.apps.Poche.data.dao.entities.ArticleTagsJoin;
import fr.gaulupeau.apps.Poche.data.dao.entities.Tag;
import fr.gaulupeau.apps.Poche.service.OperationsHelper;
import fr.gaulupeau.apps.Poche.service.workers.OperationsWorker;
import fr.gaulupeau.apps.Poche.ui.ReadArticleActivity;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF) // the app bundles the Android build of it, which a desktop JVM can't load
public class ReadingLogTest {

    private static final int ARTICLE_ID = 42;

    private Article article;

    @Before
    public void setUp() {
        article = addArticle();
    }

    @After
    public void tearDown() throws Exception {
        ReadingLog.getInstance().clear();
        waitForLog();
        OperationsHelper.wipeDB(App.getSettings());
    }

    @Test
    public void sessionIsSavedWithArticleDetails() throws Exception {
        read(Duration.ofMinutes(1));

        JSONObject session = export().getJSONArray("reading_session").getJSONObject(0);
        assertEquals("The late light", session.getString("title"));
        assertEquals("tideline.example", session.getString("domain"));
        assertEquals("sea\nlong reads, slow", session.getString("tags"));
        assertEquals(ARTICLE_ID, session.getInt("article_id"));
        assertEquals(1000, session.getLong("saved_at"));
        assertEquals(6, session.getInt("words"));
        assertEquals(6, session.getInt("words_read"));
        assertEquals(60_000, session.getLong("active_ms"));
        assertEquals(1, session.getDouble("end_progress"), 0);
    }

    @Test
    public void articleHistoryAddsUpVisits() throws Exception {
        read(Duration.ofMinutes(1));
        read(Duration.ofMinutes(1));

        AtomicReference<ReadingLog.ArticleHistory> history = new AtomicReference<>();
        ReadingLog.getInstance().getArticleHistory(all -> history.set(all.get(ARTICLE_ID)));
        waitForLog();

        assertEquals(12, history.get().wordsRead);
        assertEquals(6, history.get().words);
        assertTrue(history.get().lastRead > 0);
    }

    @Test
    public void shortVisitsAreNotSaved() throws Exception {
        read(Duration.ofSeconds(2));

        assertEquals(0, export().getJSONArray("reading_session").length());
    }

    @Test
    public void markingReadIsLoggedOncePerChange() throws Exception {
        OperationsWorker worker = new OperationsWorker(App.getInstance());
        worker.archiveArticle(ARTICLE_ID, true);
        worker.archiveArticle(ARTICLE_ID, true);
        worker.archiveArticle(ARTICLE_ID, false);

        JSONArray events = export().getJSONArray("article_event");
        assertEquals(2, events.length());
        assertEquals("READ", events.getJSONObject(0).getString("type"));
        assertEquals(0.05, events.getJSONObject(0).getDouble("progress"), 0);
        assertEquals("UNREAD", events.getJSONObject(1).getString("type"));
    }

    @Test
    public void historySurvivesDeletingTheArticleAndClearingTheDatabase() throws Exception {
        read(Duration.ofMinutes(1));
        new OperationsWorker(App.getInstance()).deleteArticle(ARTICLE_ID);
        OperationsHelper.wipeDB(App.getSettings());

        assertEquals(0, DbConnection.getSession().getArticleDao().count());

        JSONObject history = export();
        assertEquals(1, history.getJSONArray("reading_session").length());

        JSONObject event = history.getJSONArray("article_event").getJSONObject(0);
        assertEquals("DELETED", event.getString("type"));
        assertEquals("The late light", event.getString("title"));
        assertEquals("sea\nlong reads, slow", event.getString("tags"));
        assertEquals(6, event.getInt("words"));
    }

    @Test
    public void failedExportIsReported() throws Exception {
        AtomicReference<Boolean> result = new AtomicReference<>();
        ReadingLog.getInstance().export(() -> {
            throw new IOException("no such place");
        }, result::set);
        waitForLog();

        assertFalse(result.get());
    }

    @Test
    public void readerLogsTimeOnlyWhileItIsOpen() throws Exception {
        Intent intent = new Intent(App.getInstance(), ReadArticleActivity.class)
                .putExtra(ReadArticleActivity.EXTRA_ID, article.getId());
        ActivityController<ReadArticleActivity> reader
                = Robolectric.buildActivity(ReadArticleActivity.class, intent).setup();

        WebView webView = reader.get().findViewById(R.id.webViewContent);
        Shadows.shadowOf(webView).getWebViewClient().onPageFinished(webView, "");
        // the reader waits for the page to get a height, which never happens here, then gives up
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(20));

        ShadowSystemClock.advanceBy(Duration.ofSeconds(60));
        reader.pause();
        ShadowSystemClock.advanceBy(Duration.ofSeconds(60));
        reader.resume();
        ShadowSystemClock.advanceBy(Duration.ofSeconds(30));
        reader.pause().stop().destroy();

        JSONArray sessions = export().getJSONArray("reading_session");
        assertEquals(2, sessions.length());
        assertEquals(60_000, sessions.getJSONObject(0).getLong("active_ms"), 10_100);
        assertEquals(30_000, sessions.getJSONObject(1).getLong("active_ms"), 100);
    }

    @Test
    public void articleIsReadAfterEnoughTimeForHalfOfItsWords() throws Exception {
        ReadingSession session = new ReadingSession(article, 0, 1);
        waitForLog();
        assertFalse(session.isArticleRead()); // all of it is on the screen, but only just

        ShadowSystemClock.advanceBy(Duration.ofSeconds(10));
        assertTrue(session.isArticleRead());
    }

    @Test
    public void timeBeforeTheEndIsReachedDoesNotMakeAnArticleRead() throws Exception {
        ReadingSession session = new ReadingSession(article, 0, 0.7);
        waitForLog();
        ShadowSystemClock.advanceBy(Duration.ofMinutes(1));
        assertFalse(session.isArticleRead());

        session.onScroll(0.3, 1);
        assertTrue(session.isArticleRead());
    }

    @Test
    public void earlierVisitsCountUntilTheArticleIsMarkedUnread() throws Exception {
        read(Duration.ofMinutes(1));
        ReadingSession session = new ReadingSession(article, 0, 1);
        waitForLog();
        assertTrue(session.isArticleRead());

        ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        ReadingLog.getInstance().addEvent(ReadingLog.EventType.UNREAD, article);
        session = new ReadingSession(article, 0, 1);
        waitForLog();
        assertFalse(session.isArticleRead());
    }

    @Test
    public void failedSavesAreLoggedOnce() throws Exception {
        FailedSave.log(DbConnection.getSession().getArticleDao());
        assertEquals(0, export().getJSONArray("article_event").length());

        article.setTitle("Client Challenge");
        article.update();
        FailedSave.log(DbConnection.getSession().getArticleDao());
        FailedSave.log(DbConnection.getSession().getArticleDao());

        JSONArray events = export().getJSONArray("article_event");
        assertEquals(1, events.length());
        assertEquals("SAVE_FAILED", events.getJSONObject(0).getString("type"));
        assertEquals("tideline.example", events.getJSONObject(0).getString("domain"));
        assertEquals(1000, events.getJSONObject(0).getLong("happened_at"));
    }

    @Test
    public void stats() throws Exception {
        assertEquals(0, getStat(ReadingStat.ARTICLES_TODAY));

        read(Duration.ofMinutes(2));
        ReadingLog.getInstance().addEvent(ReadingLog.EventType.READ, article);
        ReadingLog.getInstance().addEvent(ReadingLog.EventType.READ, article);
        assertEquals(1, getStat(ReadingStat.ARTICLES_TODAY));
        assertEquals(1, getStat(ReadingStat.ARTICLES_THIS_WEEK));
        assertEquals(1, getStat(ReadingStat.ARTICLES_THIS_YEAR));
        assertEquals(2, getStat(ReadingStat.MINUTES_TODAY));
        assertEquals(6, getStat(ReadingStat.WORDS_TODAY));

        ReadingLog.getInstance().addEvent(ReadingLog.EventType.UNREAD, article);
        assertEquals(0, getStat(ReadingStat.ARTICLES_TODAY));
    }

    private static int getStat(ReadingStat stat) throws Exception {
        AtomicReference<Integer> result = new AtomicReference<>();
        ReadingLog.getInstance().getStat(stat, result::set);
        waitForLog();
        return result.get();
    }

    private void read(Duration duration) {
        ReadingSession session = new ReadingSession(article, 0, 1);
        ShadowSystemClock.advanceBy(duration);
        session.finish();
    }

    private static JSONObject export() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        AtomicReference<Boolean> result = new AtomicReference<>();
        ReadingLog.getInstance().export(() -> out, result::set);
        waitForLog();

        assertTrue(result.get());
        return new JSONObject(out.toString("UTF-8"));
    }

    private static void waitForLog() throws Exception {
        ReadingLog.getInstance().executor.submit(() -> {}).get();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private static Article addArticle() {
        DaoSession daoSession = DbConnection.getSession();

        Article article = new Article(null);
        article.setArticleId(ARTICLE_ID);
        article.setTitle("The late light");
        article.setDomain("tideline.example");
        article.setUrl("https://tideline.example/late-light");
        article.setArchive(false);
        article.setFavorite(false);
        article.setArticleProgress(0.05);
        article.setCreationDate(new Date(1000));
        daoSession.getArticleDao().insert(article);
        daoSession.getArticleContentDao().insert(new ArticleContent(
                article.getId(), "<p>The keeper knew.</p><p>Nobody else noticed.</p>"));

        for (String label : new String[]{"sea", "long reads, slow"}) {
            Tag tag = new Tag(null, null, label);
            daoSession.getTagDao().insert(tag);
            daoSession.getArticleTagsJoinDao().insert(
                    new ArticleTagsJoin(null, article.getId(), tag.getId()));
        }

        return article;
    }

}
