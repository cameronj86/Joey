package fr.gaulupeau.apps.Poche.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.shadows.ShadowEnvironment;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.DbConnection;
import fr.gaulupeau.apps.Poche.data.QueueHelper;
import fr.gaulupeau.apps.Poche.data.Settings;
import fr.gaulupeau.apps.Poche.data.SyncSummary;
import fr.gaulupeau.apps.Poche.data.dao.ArticleDao;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.network.ImageCacheUtils;
import fr.gaulupeau.apps.Poche.network.WallabagConnection;
import fr.gaulupeau.apps.Poche.service.workers.ArticleImagesFetcher;
import fr.gaulupeau.apps.Poche.service.workers.ArticleUpdateWorker;
import fr.gaulupeau.apps.Poche.service.workers.ArticleUpdater;
import fr.gaulupeau.apps.Poche.service.workers.DeletedArticleSweeper;
import fr.gaulupeau.apps.Poche.service.workers.OfflineChangesSynchronizer;
import fr.gaulupeau.apps.Poche.service.workers.OperationsWorker;
import mockwebserver3.Dispatcher;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import okhttp3.HttpUrl;

/** The workers of a sync, in the order of {@link OperationsHelper#syncAndUpdate}, with a server. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class SyncTest {

    private final Settings settings = App.getSettings();
    private final MockWebServer server = new MockWebServer();
    private final FakeWallabag wallabag = new FakeWallabag();
    private ActionResult unsent;
    private final OperationsWorker operations = new OperationsWorker(App.getInstance());

    @Before
    public void setUp() throws Exception {
        server.setDispatcher(wallabag);
        server.start();

        settings.setUrl(server.url("/").toString().replaceAll("/$", ""));
        settings.setUsername("reader");
        settings.setPassword("secret");
        settings.setApiClientID("1_a");
        settings.setApiClientSecret("b");
        settings.setApiAccessToken(null);
        settings.setApiRefreshToken(null);
        settings.setConfigurationOk(true);
        settings.setLatestUpdatedItemTimestamp(0);
        WallabagConnection.resetWallabagService();

        for (int id = 1; id <= 40; id++) wallabag.add(id, "Article " + id);
        assertTrue(sync().isSuccess());
        assertEquals(40, articles().size());
    }

    @After
    public void tearDown() {
        server.close();
        OperationsHelper.wipeDB(settings);
        SyncSummary.take(App.getInstance(), settings);
        settings.setLatestUpdatedItemTimestamp(0);
        settings.setConfigurationOk(false);
        WallabagConnection.resetWallabagService();
        WallabagConnection.changeTimeout = 20_000;
    }

    @Test
    public void bringsNewArticles() {
        wallabag.add(41, "From the browser");

        assertTrue(sync().isSuccess());
        assertEquals("From the browser", article(41).getTitle());
    }

    @Test
    public void sendsWhatTheAppCanChange() {
        operations.archiveArticle(1, true);
        operations.archiveArticle(2, true);
        operations.archiveArticle(2, false);
        operations.favoriteArticle(3, true);
        operations.changeTags(4, Arrays.asList("rivers", "to read"), Collections.emptyList());
        operations.deleteArticle(5);
        operations.addArticle("https://new.example/6", null);
        wallabag.add(41, "From the browser");

        ActionResult result = sync();
        assertTrue(String.valueOf(result.getMessage()), result.isSuccess());
        assertEquals(1, wallabag.entries.get(1).optInt("is_archived"));
        assertEquals(0, wallabag.entries.get(2).optInt("is_archived"));
        assertEquals(1, wallabag.entries.get(3).optInt("is_starred"));
        assertEquals(2, wallabag.entries.get(4).optJSONArray("tags").length());
        assertFalse(wallabag.entries.containsKey(5));
        assertEquals("https://new.example/6", article(42).getUrl());
        assertEquals("From the browser", article(41).getTitle());
        assertEquals(0, queueLength());

        operations.changeTags(4, Collections.emptyList(), Collections.singletonList("rivers"));
        assertTrue(sync().isSuccess());
        assertEquals(1, wallabag.entries.get(4).optJSONArray("tags").length());
    }

    @Test
    public void redownloadsArticles() {
        for (int id = 1; id <= 6; id++) wallabag.fail(id);
        assertTrue(sync().isSuccess());
        long localId = article(1).getId();
        wallabag.unreachableSites.add(2);
        wallabag.errors.put("PATCH /api/entries/3/reload.json", 500);
        wallabag.entries.remove(4);

        operations.reloadArticles(Arrays.asList(1, 2, 3, 4, 5));
        operations.reloadArticles(Arrays.asList(1, 6));
        operations.archiveArticle(5, true);
        operations.deleteArticle(6);
        assertEquals(9, queueLength());

        assertTrue(syncQueue().isSuccess());
        assertEquals(0, queueLength());
        DbConnection.getSession().clear();
        assertEquals("<p>The text of 1, at last</p>", article(1).getContent());
        assertEquals("Article 1", article(1).getTitle());
        assertEquals(localId, (long) article(1).getId());
        assertEquals("Just a moment...", article(2).getTitle());
        assertEquals("Just a moment...", article(3).getTitle());
        assertEquals("Article 5", article(5).getTitle());
        assertTrue(article(5).getArchive());
        assertNull(article(6));
        // once each, without 3 and 4, which got an error, and after everything else
        assertEquals("[1, 2, 5]", wallabag.reloads.toString());
        assertEquals(1, wallabag.archivedBeforeReload);
    }

    @Test
    public void redownloadingDoesntOverwriteUnsentChanges() {
        wallabag.fail(1);
        assertTrue(sync().isSuccess());
        wallabag.errors.put("PATCH /api/entries/1.json", 500);
        operations.reloadArticles(Collections.singletonList(1));
        operations.archiveArticle(1, true);

        syncQueue();
        assertTrue(article(1).getArchive());
        assertEquals(1, queueLength());

        wallabag.errors.clear();
        assertTrue(sync().isSuccess());
        assertTrue(article(1).getArchive());
        assertEquals("Article 1", article(1).getTitle());
    }

    /** Getting a page can take longer than the app waits. */
    @Test
    public void slowRedownloadsAreNotRepeated() {
        WallabagConnection.changeTimeout = 300;
        wallabag.fail(1);
        assertTrue(sync().isSuccess());
        wallabag.slow.add("PATCH");
        operations.reloadArticles(Collections.singletonList(1));

        assertTrue(sync().isSuccess());
        assertNull(unsent);
        assertEquals(0, queueLength());
        assertEquals("Article 1", article(1).getTitle());
        assertEquals("[1]", wallabag.reloads.toString());
    }

    @Test
    public void redownloadingKeepsTheReadDate() throws Exception {
        wallabag.fail(1);
        wallabag.entries.get(1).put("is_archived", 1).put("archived_at", "2026-03-04T05:06:07+0000");
        assertTrue(sync().isSuccess());
        java.util.Date readAt = article(1).getArchivedAt();
        assertNotNull(readAt);

        operations.reloadArticles(Collections.singletonList(1));
        assertTrue(sync().isSuccess());
        assertEquals("Article 1", article(1).getTitle());
        assertEquals(readAt, article(1).getArchivedAt());
    }

    @Test
    public void redownloadsWaitForAConnection() {
        operations.reloadArticles(Collections.singletonList(1));
        server.close();

        assertEquals(ActionResult.ErrorType.TEMPORARY, syncQueue().getErrorType());
        assertEquals(1, queueLength());
    }

    private static ActionResult syncQueue() {
        return new OfflineChangesSynchronizer(App.getInstance())
                .synchronize(new ActionRequest(ActionRequest.Action.SYNC_QUEUE));
    }

    @Test
    public void keepsWhenAnArticleWasRead() throws Exception {
        operations.archiveArticle(1, true);
        Date read = article(1).getArchivedAt();
        // the server gets it later, and another device marked one as read
        wallabag.time = read.getTime() + 60_000;
        wallabag.setArchived(wallabag.entries.get(2), 1);
        wallabag.change(2);
        assertTrue(sync().isSuccess());
        assertEquals(read, article(1).getArchivedAt());
        assertEquals(wallabag.date(2, "archived_at"), article(2).getArchivedAt());

        // a guess from the migration is replaced by the server's earlier date
        Article guessed = article(2);
        guessed.setArchivedAt(new Date(wallabag.time + 1_000_000));
        guessed.update();
        wallabag.change(2);
        assertTrue(sync().isSuccess());
        assertEquals(wallabag.date(2, "archived_at"), article(2).getArchivedAt());

        // an old server or entry without the date
        wallabag.entries.get(3).put("is_archived", 1);
        wallabag.change(3);
        operations.archiveArticle(1, false);
        assertNull(article(1).getArchivedAt());
        assertTrue(sync().isSuccess());
        assertEquals(wallabag.date(3, "updated_at"), article(3).getArchivedAt());
        assertNull(article(1).getArchivedAt());
    }

    @Test
    public void changesToMissingArticlesAreDropped() {
        for (int id = 1; id <= 3; id++) wallabag.entries.remove(id);
        operations.archiveArticle(1, true);
        operations.deleteArticle(2);
        operations.changeTags(3, Collections.singletonList("rivers"), Collections.emptyList());

        assertTrue(sync().isSuccess());
        assertEquals(0, queueLength());
        assertNull(article(1));
    }

    @Test
    public void aRefusedChangeStaysButNothingWaitsForIt() {
        for (int code : new int[]{400, 403, 405, 500, 502}) {
            wallabag.errors.put("PATCH /api/entries/1.json", code);
            operations.archiveArticle(1, true);
            operations.archiveArticle(2, code != 403);
            wallabag.add(1000 + code, "From the browser");

            ActionResult result = sync();
            assertTrue(result.isSuccess());
            assertEquals(1, unsent.getUnsentNumber());
            assertTrue(unsent.getUnsentReason().getMessage(),
                    unsent.getUnsentReason().getMessage().contains("HTTP " + code));
            assertEquals(code != 403 ? 1 : 0, wallabag.entries.get(2).optInt("is_archived"));
            assertEquals("From the browser", article(1000 + code).getTitle());
            assertTrue(settings.isConfigurationOk());
        }

        // the server's version doesn't undo it
        wallabag.change(1);
        assertTrue(sync().isSuccess());
        assertTrue(article(1).getArchive());

        wallabag.errors.clear();
        assertTrue(sync().isSuccess());
        assertNull(unsent);
        assertEquals(1, wallabag.entries.get(1).optInt("is_archived"));
        assertEquals(0, queueLength());
    }

    /** Seen with download_images_enabled, when the server couldn't remove the images. */
    @Test
    public void aRefusedDeletionStaysDeletedHere() {
        wallabag.errors.put("DELETE /api/entries/1.json", 500);
        operations.archiveArticle(1, true);
        operations.deleteArticle(1);
        operations.archiveArticle(2, true);
        wallabag.add(41, "From the browser");
        wallabag.change(1);
        wallabag.entries.remove(3);

        for (int i = 0; i < 2; i++) {
            ActionResult result = sync();
            assertTrue(result.isSuccess());
            assertEquals(1, unsent.getUnsentNumber());
            assertEquals(ActionResult.ErrorType.SERVER_ERROR, unsent.getUnsentReason().getErrorType());
            assertNull(article(1));
            assertNull(article(3));
            assertEquals("From the browser", article(41).getTitle());
            assertEquals(1, wallabag.entries.get(2).optInt("is_archived"));
            if (i == 0) {
                assertEquals("41 new · 1 read synced · 1 deleted",
                        SyncSummary.take(App.getInstance(), settings));
            }
        }

        wallabag.errors.clear();
        assertTrue(sync().isSuccess());
        assertFalse(wallabag.entries.containsKey(1));
        assertEquals(0, queueLength());
    }

    @Test
    public void aRebuildWaitsUntilEverythingIsSent() {
        wallabag.errors.put("PATCH /api/entries/1.json", 500);
        operations.archiveArticle(1, true);

        ActionRequest request = new ActionRequest(ActionRequest.Action.SYNC_QUEUE);
        request.setNextRequest(update(ArticleUpdater.UpdateType.FULL));
        ActionResult result = new OfflineChangesSynchronizer(App.getInstance()).synchronize(request);

        assertFalse(result.isSuccess());
        assertEquals(1, queueLength());
    }

    /** It gets all images of the article again after each change, if it's set to keep them. */
    @Test
    public void slowServersHaveSavedTheChange() {
        WallabagConnection.changeTimeout = 300;
        wallabag.slow.add("PATCH");
        for (int id = 1; id <= 4; id++) operations.archiveArticle(id, true);
        operations.changeTags(4, Collections.singletonList("Rivers"), Collections.emptyList());
        wallabag.add(41, "From the browser");

        ActionResult result = sync();
        assertTrue(result.isSuccess());
        assertNull(unsent);
        assertEquals(0, queueLength());
        assertEquals(1, wallabag.entries.get(4).optInt("is_archived"));
        assertEquals("From the browser", article(41).getTitle());
    }

    @Test
    public void unreachableServer() {
        operations.archiveArticle(1, true);
        server.close();

        ActionResult result = sync();
        assertEquals(ActionResult.ErrorType.TEMPORARY, result.getErrorType());
        assertFalse(result.isSlowServer());
        assertTrue(result.getMessage(), result.getMessage().contains("ConnectException"));
        assertEquals(1, queueLength());
    }

    @Test
    public void wrongLogin() {
        settings.setApiAccessToken(null);
        wallabag.loginWorks = false;
        operations.archiveArticle(1, true);

        assertEquals(ActionResult.ErrorType.INCORRECT_CREDENTIALS, sync().getErrorType());
        assertEquals(1, queueLength());
    }

    private static ActionRequest update(ArticleUpdater.UpdateType type) {
        ActionRequest update = new ActionRequest(ActionRequest.Action.UPDATE_ARTICLES);
        update.setUpdateType(type);
        return update;
    }

    @Test
    public void imagesThatFailAreTriedAgain() throws Exception {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED);
        String image = server.url("/late.jpg").toString();
        wallabag.add(41, "With an image").put("content", "<p><img src=\"" + image + "\"></p>");
        wallabag.add(42, "Site is down").put("content",
                "<p><img src=\"" + server.url("/down.jpg") + "\"></p>");
        wallabag.add(43, "Image is gone").put("content",
                "<p><img src=\"" + server.url("/gone.jpg") + "\"></p>");
        wallabag.errors.put("/late.jpg", 503);
        wallabag.errors.put("/down.jpg", 503);
        wallabag.errors.put("/gone.jpg", 404);
        assertTrue(sync().isSuccess());

        fetchImages();
        assertFalse(article(41).getImagesDownloaded());
        assertFalse(article(42).getImagesDownloaded());
        assertTrue(article(43).getImagesDownloaded());

        wallabag.errors.remove("/late.jpg");
        fetchImages();
        assertTrue(article(41).getImagesDownloaded());
        assertNotNull(ImageCacheUtils.getCachedImageFile(image, 41));
        assertFalse(article(42).getImagesDownloaded());

        fetchImages();
        assertTrue(article(42).getImagesDownloaded()); // enough
    }

    private static void fetchImages() {
        new ArticleImagesFetcher(App.getInstance())
                .fetch(new ActionRequest(ActionRequest.Action.FETCH_IMAGES));
        DbConnection.getSession().clear();
    }

    private ActionResult sync() {
        unsent = null;
        ActionRequest update = update(ArticleUpdater.UpdateType.FAST);
        ActionResult result;
        if (queueLength() > 0) {
            ActionRequest request = new ActionRequest(ActionRequest.Action.SYNC_QUEUE);
            request.setNextRequest(update);
            result = new OfflineChangesSynchronizer(App.getInstance()).synchronize(request);
            if (!result.isSuccess()) return result;
            if (result.getUnsentReason() != null) unsent = result;
        }
        result = new ArticleUpdateWorker(App.getInstance()).update(update);
        if (!result.isSuccess()) return result;

        return new DeletedArticleSweeper(App.getInstance())
                .sweep(new ActionRequest(ActionRequest.Action.SWEEP_DELETED_ARTICLES));
    }

    private static long queueLength() {
        return new QueueHelper(DbConnection.getSession()).getQueueLength();
    }

    private static List<Article> articles() {
        return DbConnection.getSession().getArticleDao().loadAll();
    }

    private static Article article(int articleId) {
        return DbConnection.getSession().getArticleDao().queryBuilder()
                .where(ArticleDao.Properties.ArticleId.eq(articleId)).unique();
    }

    /** As much of wallabag 2.6 as the app uses. */
    private static class FakeWallabag extends Dispatcher {

        final Map<Integer, JSONObject> entries = new TreeMap<>();
        /** Answers to requests that contain the key, as "PATCH /api/entries/1.json". */
        final Map<String, Integer> errors = new TreeMap<>();
        /** Methods that save, but take a second to answer. */
        final List<String> slow = new ArrayList<>();
        boolean loginWorks = true;
        /** IDs of articles that wallabag can't get. */
        final List<Integer> unreachableSites = new ArrayList<>();
        final List<Integer> reloads = new ArrayList<>();
        int archivedBeforeReload;
        private int nextTag = 1;
        private long time = System.currentTimeMillis() - 100_000_000L;

        /** Saves a captcha page as the article. */
        void fail(int id) {
            try {
                entries.get(id).put("title", "Just a moment...").put("reading_time", 0)
                        .put("content", "<p>Checking your browser</p>");
                change(id);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }

        void setArchived(JSONObject entry, int archived) throws Exception {
            entry.put("is_archived", archived);
            entry.put("archived_at", archived == 1 ? now() : JSONObject.NULL);
        }

        Date date(int id, String key) throws Exception {
            return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.ROOT)
                    .parse(entries.get(id).getString(key));
        }

        void change(int id) {
            try {
                entries.get(id).put("updated_at", now());
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }

        JSONObject add(int id, String title) {
            try {
                JSONObject entry = new JSONObject()
                        .put("is_archived", 0).put("is_starred", 0).put("user_name", "reader")
                        .put("user_id", 1).put("tags", new JSONArray()).put("is_public", false)
                        .put("id", id).put("uid", JSONObject.NULL).put("title", title)
                        .put("url", "https://a.example/" + id).put("given_url", "https://a.example/" + id)
                        .put("origin_url", JSONObject.NULL).put("content", "<p>Text of " + id + "</p>")
                        .put("archived_at", JSONObject.NULL).put("starred_at", JSONObject.NULL)
                        .put("published_at", JSONObject.NULL).put("published_by", JSONObject.NULL)
                        .put("annotations", new JSONArray()).put("mimetype", "text/html")
                        .put("language", JSONObject.NULL).put("reading_time", 3)
                        .put("domain_name", "a.example").put("preview_picture", JSONObject.NULL)
                        .put("http_status", "200").put("headers", JSONObject.NULL);
                entry.put("created_at", now());
                entry.put("updated_at", entry.get("created_at"));
                entries.put(id, entry);
                return entry;
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }

        private String now() {
            time += 1000;
            return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.ROOT).format(new Date(time));
        }

        @Override
        public MockResponse dispatch(RecordedRequest request) {
            try {
                MockResponse response = answer(request);
                if (slow.contains(request.getMethod())) Thread.sleep(1000);
                return response;
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }

        private MockResponse answer(RecordedRequest request) throws Exception {
            HttpUrl url = request.getUrl();
            String path = url.encodedPath(), call = request.getMethod() + " " + path;
            for (Map.Entry<String, Integer> error : errors.entrySet()) {
                if (call.contains(error.getKey())) {
                    return json(error.getValue(), "{\"error\":{\"code\":" + error.getValue()
                            + ",\"message\":\"No, thanks\"}}");
                }
            }
            HttpUrl form = HttpUrl.parse("http://a/?" + (request.getBody() == null ? ""
                    : request.getBody().utf8()));

            if (path.endsWith(".jpg")) return json(200, "an image");
            if (path.equals("/oauth/v2/token")) {
                if (!loginWorks) {
                    return json(400, "{\"error\":\"invalid_grant\","
                            + "\"error_description\":\"Invalid username and password combination\"}");
                }
                return json(200, "{\"access_token\":\"t\",\"expires_in\":3600,\"token_type\":\"bearer\","
                        + "\"scope\":null,\"refresh_token\":\"r\"}");
            }
            if (path.equals("/api/version.json")) return json(200, "\"2.6.9\"");
            if (path.equals("/api/info.json")) {
                return json(200, "{\"appname\":\"wallabag\",\"version\":\"2.6.9\",\"allowed_registration\":false}");
            }
            if (path.equals("/api/entries/exists.json")) {
                JSONObject result = new JSONObject();
                for (String key : new String[]{"urls[]", "hashed_urls[]"}) {
                    for (String value : url.queryParameterValues(key)) {
                        boolean exists = false;
                        for (JSONObject entry : entries.values()) {
                            exists |= entry.getString("url").equals(value);
                        }
                        result.put(value, exists);
                    }
                }
                return json(200, result.toString());
            }
            if (call.equals("GET /api/entries.json")) return page(url);
            if (call.equals("POST /api/entries.json")) {
                JSONObject entry = add(Collections.max(entries.keySet()) + 1, "Added");
                entry.put("url", form.queryParameter("url"));
                return json(200, entry.toString());
            }

            String[] parts = path.replace(".json", "").split("/");
            JSONObject entry = entries.get(Integer.parseInt(parts[3]));
            if (entry == null) return json(404, "{\"error\":{\"code\":404,\"message\":\"Not Found\"}}");
            if (call.startsWith("GET") && path.endsWith("/tags.json")) {
                return json(200, entry.getJSONArray("tags").toString());
            }
            if (request.getMethod().equals("GET")) return json(200, entry.toString());
            if (request.getMethod().equals("DELETE") && parts.length == 4) {
                entries.remove(entry.getInt("id"));
                return json(200, url.queryParameter("expect") != null
                        ? "{\"id\":" + entry.getInt("id") + "}" : entry.toString());
            }
            if (request.getMethod().equals("DELETE")) {
                JSONArray tags = new JSONArray();
                for (int i = 0; i < entry.getJSONArray("tags").length(); i++) {
                    JSONObject tag = entry.getJSONArray("tags").getJSONObject(i);
                    if (!parts[5].equals(tag.getString("id"))) tags.put(tag);
                }
                entry.put("tags", tags);
            } else if (path.endsWith("/reload.json")) {
                int id = entry.getInt("id");
                reloads.add(id);
                archivedBeforeReload += entry.getInt("is_archived");
                if (unreachableSites.contains(id)) return new MockResponse.Builder().code(304).build();
                entry.put("title", "Article " + id).put("reading_time", 1)
                        .put("content", "<p>The text of " + id + ", at last</p>");
            } else if (request.getMethod().equals("PATCH")) {
                if (form.queryParameter("archive") != null) {
                    setArchived(entry, Integer.parseInt(form.queryParameter("archive")));
                }
                if (form.queryParameter("starred") != null) {
                    entry.put("is_starred", Integer.parseInt(form.queryParameter("starred")));
                }
                if (form.queryParameter("tags") != null) {
                    JSONArray tags = new JSONArray();
                    for (String label : form.queryParameter("tags").split(",")) {
                        tags.put(new JSONObject().put("id", nextTag++).put("label", label.toLowerCase(Locale.ROOT)).put("slug", label));
                    }
                    entry.put("tags", tags);
                }
            } else {
                throw new AssertionError(call);
            }
            entry.put("updated_at", now());
            return json(200, entry.toString());
        }

        private MockResponse page(HttpUrl url) throws Exception {
            String since = url.queryParameter("since");
            List<JSONObject> matching = new ArrayList<>();
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.ROOT);
            for (JSONObject entry : entries.values()) {
                if (since == null || format.parse(entry.getString("updated_at")).getTime() / 1000
                        > Long.parseLong(since)) matching.add(entry);
            }
            int perPage = Integer.parseInt(url.queryParameter("perPage"));
            int page = url.queryParameter("page") == null ? 1 : Integer.parseInt(url.queryParameter("page"));
            JSONArray items = new JSONArray(matching.subList(Math.min(matching.size(), (page - 1) * perPage),
                    Math.min(matching.size(), page * perPage)));
            return json(200, new JSONObject().put("page", page).put("limit", perPage)
                    .put("pages", Math.max(1, (matching.size() + perPage - 1) / perPage))
                    .put("total", matching.size())
                    .put("_embedded", new JSONObject().put("items", items)).toString());
        }

        private static MockResponse json(int code, String body) {
            return new MockResponse.Builder().code(code).addHeader("Content-Type", "application/json")
                    .body(body).build();
        }
    }

}
