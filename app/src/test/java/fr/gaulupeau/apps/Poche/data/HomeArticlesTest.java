package fr.gaulupeau.apps.Poche.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.dao.DaoSession;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.data.dao.entities.ArticleContent;
import fr.gaulupeau.apps.Poche.service.OperationsHelper;
import fr.gaulupeau.apps.Poche.stats.ReadingLog.ArticleHistory;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class HomeArticlesTest {

    private static final String TEXT = "<p>Two lines, and that is all of it.</p>";

    private final Map<Integer, ArticleHistory> history = new HashMap<>();

    @After
    public void tearDown() {
        OperationsHelper.wipeDB(App.getSettings());
    }

    @Test
    public void isEmptyWithoutUnreadArticles() {
        add(1, TEXT, "a.jpg", 0, true);

        assertTrue(load(1).isEmpty());
    }

    @Test
    public void featuresTheNewestWithPictures() {
        for (int i = 1; i <= 6; i++) add(i, TEXT, i == 2 ? null : "a.jpg", 0, false);

        HomeArticles home = load(1);

        assertEquals("[1, 3, 4, 5]", ids(home.featured));
        assertEquals("[2, 6]", ids(home.newest));
        assertEquals("[]", ids(home.picks));
    }

    @Test
    public void leavesOutFailedSaves() {
        add(1, "<p>wallabag can't retrieve contents for this article.</p>", "a.jpg", 0, false);
        add(2, TEXT, "a.jpg", 0, false);

        HomeArticles home = load(1);

        assertEquals("[2]", ids(home.featured));
        assertEquals("[]", ids(home.newest));
        assertEquals("[]", ids(home.picks));
    }

    @Test
    public void continuesWithTheLastReadAndNotWithSkippedOnes() {
        add(1, TEXT, null, 0.5, false);
        add(2, TEXT, null, 0.5, false);
        add(3, TEXT, null, 0.8, false);
        add(4, TEXT, null, 0.4, false); // read before there was a history
        add(5, TEXT, null, 0.01, false);
        history.put(1, new ArticleHistory(1000, 500, 1000));
        history.put(2, new ArticleHistory(2000, 500, 1000));
        history.put(3, new ArticleHistory(3000, 50, 1000));

        HomeArticles home = load(1);

        assertEquals("[2, 1, 4]", ids(home.started));
        assertEquals("[3, 5]", ids(home.newest));
    }

    @Test
    public void picksStayForADayAndAreNowhereElse() {
        for (int i = 1; i <= 60; i++) add(i, TEXT, "a.jpg", 0, false);

        HomeArticles home = load(1);

        assertEquals(12, home.picks.size());
        assertEquals(ids(home.picks), ids(load(1).picks));
        assertNotEquals(ids(home.picks), ids(load(2).picks));

        Set<Long> all = new HashSet<>();
        for (List<Article> list : List.of(home.featured, home.newest, home.picks)) {
            for (Article article : list) assertTrue(all.add(article.getId()));
        }
    }

    private HomeArticles load(long day) {
        return HomeArticles.load(DbConnection.getSession().getArticleDao(), history, day);
    }

    private static String ids(List<Article> articles) {
        List<Integer> ids = new ArrayList<>();
        for (Article article : articles) ids.add(article.getArticleId());
        return ids.toString();
    }

    /** The higher the ID, the older. */
    private static void add(int id, String text, String picture, double progress, boolean read) {
        DaoSession session = DbConnection.getSession();
        Article article = new Article(null);
        article.setArticleId(id);
        article.setTitle("Article " + id);
        article.setDomain("a.example");
        article.setPreviewPictureURL(picture);
        article.setArticleProgress(progress);
        article.setArchive(read);
        article.setFavorite(false);
        Date date = new Date(1_700_000_000_000L - id * 1000L);
        article.setCreationDate(date);
        article.setUpdateDate(date);
        session.getArticleDao().insert(article);
        session.getArticleContentDao().insert(new ArticleContent(article.getId(), text));
    }

}
