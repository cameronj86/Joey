package fr.gaulupeau.apps.Poche.service.workers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.DbConnection;
import fr.gaulupeau.apps.Poche.data.Settings;
import fr.gaulupeau.apps.Poche.data.SyncSummary;
import fr.gaulupeau.apps.Poche.data.dao.ArticleDao;
import fr.gaulupeau.apps.Poche.data.dao.entities.Annotation;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.data.dao.entities.ArticleContent;
import fr.gaulupeau.apps.Poche.service.OperationsHelper;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class AutoDeleteTest {

    private static final long DAY = 24 * 60 * 60 * 1000L;

    private final Settings settings = App.getSettings();
    private final long now = System.currentTimeMillis();

    @Before
    public void setUp() {
        add(1, 400, true, false);
        add(2, 400, true, true);
        add(3, 400, false, false);
    }

    @After
    public void tearDown() {
        settings.setAutoDeleteDays(0);
        OperationsHelper.wipeDB(settings);
    }

    @Test
    public void isOffByDefault() {
        settings.remove(App.getInstance().getString(R.string.pref_key_autoDelete_days));
        run(1000);

        assertEquals("[1, 2, 3]", ids());
    }

    @Test
    public void oldArticlesGetTheWholeTimeAfterTurningItOn() {
        settings.setAutoDeleteDays(30);
        run(0);
        run(29);
        assertEquals("[1, 2, 3]", ids());

        run(31);
        assertEquals("[2, 3]", ids()); // the favorite and the unread one stay
        assertEquals("1 deleted", SyncSummary.take(App.getInstance(), settings));
    }

    @Test
    public void changingTheTimeStartsOver() {
        settings.setAutoDeleteDays(180);
        settings.setAutoDeleteDays(7);
        run(6);

        assertEquals("[1, 2, 3]", ids());
    }

    @Test
    public void articlesWithHighlightsStay() {
        Annotation annotation = new Annotation();
        annotation.setArticleId(article(1).getId());
        annotation.setQuote("The keeper knew.");
        DbConnection.getSession().getAnnotationDao().insert(annotation);

        settings.setAutoDeleteDays(7);
        run(100);

        assertEquals("[1, 2, 3]", ids());
        assertNull(AutoDelete.getDeletionTime(article(1), settings));
    }

    @Test
    public void anArticleThatWasJustReadIsNotOld() {
        settings.setAutoDeleteDays(7);
        new OperationsWorker(App.getInstance()).archiveArticle(3, true);

        long time = AutoDelete.getDeletionTime(article(3), settings);
        assertEquals(System.currentTimeMillis() + 7 * DAY, time, 10_000);
        assertEquals(now, article(3).getUpdateDate().getTime(), 10_000);
    }

    private void run(int daysFromNow) {
        AutoDelete.run(App.getInstance(), settings, DbConnection.getSession().getArticleDao(),
                now + daysFromNow * DAY + 60_000);
    }

    private static String ids() {
        List<Integer> ids = new ArrayList<>();
        for (Article article : DbConnection.getSession().getArticleDao().loadAll()) ids.add(article.getArticleId());
        Collections.sort(ids);
        return ids.toString();
    }

    private static Article article(int articleId) {
        return DbConnection.getSession().getArticleDao().queryBuilder()
                .where(ArticleDao.Properties.ArticleId.eq(articleId)).unique();
    }

    private void add(int articleId, int daysAgo, boolean read, boolean favorite) {
        Date date = new Date(now - daysAgo * DAY);
        Article article = new Article(null);
        article.setArticleId(articleId);
        article.setArchive(read);
        article.setFavorite(favorite);
        article.setCreationDate(date);
        article.setUpdateDate(date);
        long id = DbConnection.getSession().getArticleDao().insert(article);
        DbConnection.getSession().getArticleContentDao().insert(new ArticleContent(id, "<p>Text</p>"));
    }

}
