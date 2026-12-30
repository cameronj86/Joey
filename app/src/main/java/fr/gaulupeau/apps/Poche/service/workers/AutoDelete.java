package fr.gaulupeau.apps.Poche.service.workers;

import android.content.Context;
import android.util.Log;

import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

import fr.gaulupeau.apps.Poche.data.Settings;
import fr.gaulupeau.apps.Poche.data.SyncSummary;
import fr.gaulupeau.apps.Poche.data.dao.ArticleDao;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;

/**
 * Deletes read articles some time after they were read, here and on the server.
 * There is no way back, so in doubt an article stays.
 */
public class AutoDelete {

    private static final String TAG = AutoDelete.class.getSimpleName();

    private AutoDelete() {}

    /** Run this right after an update, so that it knows about favorites from elsewhere. */
    static void run(Context context, Settings settings, ArticleDao articleDao, long now) {
        int days = settings.getAutoDeleteDays();
        // nothing can be due yet
        if (days <= 0 || now < settings.getAutoDeleteStart() + TimeUnit.DAYS.toMillis(days)) return;

        List<Article> articles = articleDao.queryBuilder()
                .where(ArticleDao.Properties.ArticleId.isNotNull(),
                        ArticleDao.Properties.Archive.eq(true),
                        ArticleDao.Properties.Favorite.eq(false),
                        ArticleDao.Properties.UpdateDate.lt(new Date(now - TimeUnit.DAYS.toMillis(days))))
                .list();

        OperationsWorker worker = new OperationsWorker(context);
        for (Article article : articles) {
            Long time = getDeletionTime(article, settings);
            if (time == null || time > now) continue;

            Log.i(TAG, "run() deleting article " + article.getArticleId());
            // it says nothing about reading, so it isn't logged
            worker.deleteArticle(article.getArticleId(), false);
            SyncSummary.add(settings, SyncSummary.Count.DELETED, 1);
        }
    }

    /**
     * Counts from the last change on the server, which is when it was marked as read or later,
     * but not from before this was turned on.
     *
     * @return null if the article stays
     */
    public static Long getDeletionTime(Article article, Settings settings) {
        int days = settings.getAutoDeleteDays();
        if (days <= 0 || article.getUpdateDate() == null
                || !Boolean.TRUE.equals(article.getArchive())
                || !Boolean.FALSE.equals(article.getFavorite())
                || !article.getAnnotations().isEmpty()) {
            return null;
        }
        return Math.max(article.getUpdateDate().getTime(), settings.getAutoDeleteStart())
                + TimeUnit.DAYS.toMillis(days);
    }

}
