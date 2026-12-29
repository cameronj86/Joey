package fr.gaulupeau.apps.Poche.data;

import android.database.Cursor;
import android.text.TextUtils;

import org.greenrobot.greendao.query.QueryBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import fr.gaulupeau.apps.Poche.data.dao.ArticleDao;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.stats.FailedSave;
import fr.gaulupeau.apps.Poche.stats.ReadingLog;

/** Chooses the unread articles for the home page. No article is there twice. */
public class HomeArticles {

    private static final int FEATURED = 4;
    private static final int ROW = 12;
    /** How many of the newest articles to look at for the rows that need them. */
    private static final int NEWEST = 60;
    private static final int STARTED = 100;

    private static final double MIN_PROGRESS = 0.03;
    private static final double MAX_PROGRESS = 0.97;
    /** Less than this of the words means that the article was only skipped through. */
    private static final double MIN_WORDS_READ = 0.1;

    public final List<Article> featured = new ArrayList<>();
    public final List<Article> started = new ArrayList<>();
    public final List<Article> newest = new ArrayList<>();
    public final List<Article> picks = new ArrayList<>();

    private final Set<Long> used = new HashSet<>();

    private HomeArticles() {}

    /**
     * @param history by article ID
     * @param day     the picks stay the same for the same number
     */
    public static HomeArticles load(ArticleDao articleDao,
                                    Map<Integer, ReadingLog.ArticleHistory> history, long day) {
        HomeArticles home = new HomeArticles();
        home.loadStarted(articleDao, history);
        home.loadNewest(articleDao);
        home.loadPicks(articleDao, day);
        return home;
    }

    public boolean isEmpty() {
        return used.isEmpty();
    }

    private static QueryBuilder<Article> unread(ArticleDao articleDao) {
        return articleDao.queryBuilder().where(ArticleDao.Properties.ArticleId.isNotNull(),
                ArticleDao.Properties.Archive.eq(false));
    }

    private void loadStarted(ArticleDao articleDao, Map<Integer, ReadingLog.ArticleHistory> history) {
        List<Article> articles = unread(articleDao)
                .where(ArticleDao.Properties.ArticleProgress.between(MIN_PROGRESS, MAX_PROGRESS))
                .orderDesc(ArticleDao.Properties.UpdateDate).limit(STARTED).list();

        for (Article article : articles) {
            ReadingLog.ArticleHistory h = history.get(article.getArticleId());
            if (h != null && h.wordsRead < h.words * MIN_WORDS_READ) continue;
            started.add(article);
        }
        // those without a history, from before there was one, stay in the order of the query
        Collections.sort(started, (a, b) -> Long.compare(getLastRead(b, history), getLastRead(a, history)));
        trim(started);
    }

    private static long getLastRead(Article article, Map<Integer, ReadingLog.ArticleHistory> history) {
        ReadingLog.ArticleHistory h = history.get(article.getArticleId());
        return h != null ? h.lastRead : 0;
    }

    private void loadNewest(ArticleDao articleDao) {
        List<Article> articles = unread(articleDao)
                .orderDesc(ArticleDao.Properties.CreationDate).limit(NEWEST).list();

        for (Article article : articles) {
            if (featured.size() == FEATURED) break;
            if (!TextUtils.isEmpty(article.getPreviewPictureURL())) add(featured, article);
        }
        for (Article article : articles) {
            if (newest.size() == ROW) break;
            add(newest, article);
        }
    }

    private void loadPicks(ArticleDao articleDao, long day) {
        List<Long> ids = new ArrayList<>();
        try (Cursor cursor = unread(articleDao).buildCursor().query()) {
            int column = cursor.getColumnIndexOrThrow(ArticleDao.Properties.Id.columnName);
            while (cursor.moveToNext()) ids.add(cursor.getLong(column));
        }
        // unlike shuffling, this isn't affected by articles that come and go
        Collections.sort(ids, (a, b) -> Long.compare(mix(a, day), mix(b, day)));

        for (Long id : ids) {
            if (picks.size() == ROW) break;
            if (!used.contains(id)) add(picks, articleDao.load(id));
        }
    }

    private static long mix(long id, long day) {
        long x = id * 0x9E3779B97F4A7C15L + day * 0xC2B2AE3D27D4EB4FL;
        x = (x ^ (x >>> 30)) * 0xBF58476D1CE4E5B9L;
        x = (x ^ (x >>> 27)) * 0x94D049BB133111EBL;
        return x ^ (x >>> 31);
    }

    private void add(List<Article> list, Article article) {
        if (used.contains(article.getId())) return;
        // looking into the text is slow, and failed saves are short
        if (article.getEstimatedReadingTime() <= 1 && FailedSave.getKind(article) != null) return;

        list.add(article);
        used.add(article.getId());
    }

    private void trim(List<Article> list) {
        List<Article> all = new ArrayList<>(list);
        list.clear();
        for (Article article : all) {
            if (list.size() == ROW) break;
            add(list, article);
        }
    }

}
