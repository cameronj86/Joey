package fr.gaulupeau.apps.Poche.data;

import java.util.Arrays;

import fr.gaulupeau.apps.Poche.data.dao.ArticleDao;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.stats.FailedSave;

/**
 * What comes after an article that was opened from a row of the home page:
 * the rest of the row, then the newest articles that weren't in it.
 */
public class ReadingOrder {

    private ReadingOrder() {}

    /** @return the ID of an article, or null */
    public static Long getAdjacent(ArticleDao articleDao, long[] order, long id, boolean previous) {
        int step = previous ? -1 : 1;
        for (int i = indexOf(order, id) + step; i >= 0 && i < order.length; i += step) {
            Article article = articleDao.queryBuilder()
                    .where(ArticleDao.Properties.Id.eq(order[i])).unique();
            // going back to one that was just read is fine
            if (article != null && (previous || !Boolean.TRUE.equals(article.getArchive()))) {
                return article.getId();
            }
        }
        if (previous) return null;

        for (Article article : articleDao.queryBuilder()
                .where(ArticleDao.Properties.ArticleId.isNotNull(), ArticleDao.Properties.Archive.eq(false))
                .orderDesc(ArticleDao.Properties.CreationDate).limit(order.length + 20).list()) {
            if (indexOf(order, article.getId()) < 0 && !FailedSave.isShortAndFailed(article)) {
                return article.getId();
            }
        }
        return null;
    }

    /** Adds the article at the end if it isn't there yet, so that there is a way back from it. */
    public static long[] with(long[] order, long id) {
        if (indexOf(order, id) >= 0) return order;

        long[] result = Arrays.copyOf(order, order.length + 1);
        result[order.length] = id;
        return result;
    }

    private static int indexOf(long[] order, long id) {
        for (int i = 0; i < order.length; i++) {
            if (order[i] == id) return i;
        }
        return -1;
    }

}
