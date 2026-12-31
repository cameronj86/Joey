package fr.gaulupeau.apps.Poche.stats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.net.Uri;
import android.os.Looper;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.Settings;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.data.dao.entities.Tag;
import fr.gaulupeau.apps.Poche.stats.StatsReport.Period;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class SharedFolderTest {

    /** As FeedFlow writes it: text IDs, a "feed" and no nulls. */
    private static final String FEEDFLOW = "{\"version\":1,\"exported_at\":5,\"app\":\"feedflow\","
            + "\"device\":\"Pixel Tablet\",\"reading_session\":[{\"started_at\":%1$d,"
            + "\"active_ms\":120000,\"words_read\":400,\"start_progress\":0.0,\"end_progress\":1.0,"
            + "\"article_id\":\"f1\",\"url\":\"https://www.example.com/story/?utm_source=rss\","
            + "\"feed\":\"Example\",\"words\":400}],\"article_event\":[{\"type\":\"READ\","
            + "\"happened_at\":%1$d,\"article_id\":\"f1\",\"url\":\"https://example.com/story\","
            + "\"title\":\"Story\",\"domain\":\"example.com\",\"words\":400},"
            + "{\"type\":\"SOMETHING_NEW\",\"happened_at\":%1$d,\"words\":1}]}";

    @Rule
    public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    private ReadingLog log;
    private File directory;

    @Before
    public void setUp() throws Exception {
        directory = temporaryFolder.newFolder();
        FakeDocumentsProvider.install(directory);
        // not the shared instance, which keeps the app of the first test
        log = new ReadingLog(App.getInstance(), new Settings(App.getInstance()));
    }

    @After
    public void tearDown() throws Exception {
        share(null);
        log.clear();
        waitForLog();
    }

    @Test
    public void everyChangeIsWrittenToOneFile() throws Exception {
        share(FakeDocumentsProvider.TREE);
        assertEquals(0, readOwnFile().getJSONArray("article_event").length());

        log.addEvent(ReadingLog.EventType.READ, article("https://example.com/story"));
        log.addEvent(ReadingLog.EventType.UNREAD, article("https://example.com/story"));
        waitForLog();
        JSONObject json = readOwnFile();
        assertEquals("joey", json.getString("app"));
        assertEquals(1, json.getInt("version"));
        assertEquals(2, json.getJSONArray("article_event").length());

        log.clear(); // shorter than before
        waitForLog();
        assertEquals(0, readOwnFile().getJSONArray("article_event").length());
    }

    @Test
    public void withoutAFolderNothingIsWritten() throws Exception {
        log.addEvent(ReadingLog.EventType.READ, article("https://example.com/story"));
        waitForLog();

        assertEquals(0, directory.list().length);
        ReadingLog.Stats stats = getStats(ReadingSource.FEEDFLOW);
        assertNull(stats.sharedStatus);
        assertEquals(ReadingSource.JOEY, stats.source);
    }

    @Test
    public void feedFlowsFileIsCounted() throws Exception {
        write("feedflow-pixel-tablet-1a2b3c.json", String.format(FEEDFLOW, System.currentTimeMillis() - 1000));
        log.addEvent(ReadingLog.EventType.READ, article("http://example.com/story#top"));
        share(FakeDocumentsProvider.TREE);

        ReadingLog.Stats all = getStats(ReadingSource.ALL);
        assertEquals("Sync/cross-devices/db", all.sharedStatus.folder);
        assertEquals(Collections.singletonList("feedflow-pixel-tablet-1a2b3c.json"), all.sharedStatus.files);
        assertEquals(1, all.report.articles);
        assertEquals(400, all.report.words);
        assertEquals("Story", all.report.longestTitle);
        assertTrue(all.report.skipped.isEmpty()); // it was read, only not here

        assertEquals(1, getStats(ReadingSource.FEEDFLOW).report.articles);
        assertEquals(0, getStats(ReadingSource.JOEY).report.articles);
    }

    @Test
    public void anExportFromAnEarlierInstallationIsCounted() throws Exception {
        write("joey-reading-history.json", String.format(FEEDFLOW, System.currentTimeMillis())
                .replace("\"app\":\"feedflow\",", "").replace("\"f1\"", "1"));
        share(FakeDocumentsProvider.TREE);

        assertEquals(1, getStats(ReadingSource.JOEY).report.articles);
    }

    @Test
    public void unfinishedFilesAreReportedAndTriedAgain() throws Exception {
        String json = String.format(FEEDFLOW, System.currentTimeMillis());
        write("feedflow-a.json", json.substring(0, 200));
        write("notes.json", "[]");
        write(".syncthing.feedflow-a.json.tmp", "");
        share(FakeDocumentsProvider.TREE);

        SharedFolder.Status status = getStats(ReadingSource.ALL).sharedStatus;
        assertEquals(Collections.singletonList("feedflow-a.json"), status.unreadableFiles);
        assertTrue(status.files.isEmpty());

        write("feedflow-a.json", json);
        ReadingLog.Stats stats = getStats(ReadingSource.ALL);
        assertTrue(stats.sharedStatus.unreadableFiles.isEmpty());
        assertEquals(1, stats.report.articles);
    }

    @Test
    public void aMissingFolderDoesNotHideTheOwnHistory() throws Exception {
        log.addEvent(ReadingLog.EventType.DELETED, article("https://example.com/story"));
        share(FakeDocumentsProvider.TREE);
        FakeDocumentsProvider.isBroken = true;

        ReadingLog.Stats stats = getStats(ReadingSource.ALL);
        assertFalse(stats.sharedStatus.isAvailable);
        assertTrue(stats.report.since > 0);
    }

    @Test
    public void accessIsGivenBackWhenSharingStops() throws Exception {
        share(FakeDocumentsProvider.TREE);
        assertEquals(1, App.getInstance().getContentResolver().getPersistedUriPermissions().size());

        share(null);
        assertFalse(log.isShared());
        assertEquals(0, App.getInstance().getContentResolver().getPersistedUriPermissions().size());
        assertEquals(1, directory.list().length);
    }

    private static Article article(String url) {
        // no tags to look up, that needs the database
        return new Article(null) {
            @Override
            public List<Tag> getTags() {
                return Collections.emptyList();
            }

            @Override
            public String getContent() {
                return "<p>The keeper knew.</p>";
            }

            @Override
            public String getUrl() {
                return url;
            }

            @Override
            public Integer getArticleId() {
                return 42;
            }
        };
    }

    private void write(String name, String text) throws Exception {
        Files.write(new File(directory, name).toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private JSONObject readOwnFile() throws Exception {
        String[] names = directory.list();
        assertEquals(1, names.length);
        assertTrue(names[0], names[0].matches("joey-[a-z0-9-]+-[0-9a-f]{6}\\.json"));
        return new JSONObject(new String(
                Files.readAllBytes(new File(directory, names[0]).toPath()), StandardCharsets.UTF_8));
    }

    private void share(Uri tree) throws Exception {
        log.setSharedFolder(tree, () -> {});
        waitForLog();
    }

    private ReadingLog.Stats getStats(ReadingSource source) throws Exception {
        AtomicReference<ReadingLog.Stats> result = new AtomicReference<>();
        log.getStats(source, Period.YEAR, 0, result::set);
        waitForLog();
        return result.get();
    }

    private void waitForLog() throws Exception {
        log.executor.submit(() -> {}).get();
        log.folderExecutor.submit(() -> {}).get();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

}
