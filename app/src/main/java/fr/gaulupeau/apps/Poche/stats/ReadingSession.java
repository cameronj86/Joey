package fr.gaulupeau.apps.Poche.stats;

import android.os.SystemClock;

import fr.gaulupeau.apps.Poche.data.dao.entities.Article;

/** One uninterrupted visit to an article. Saved to {@link ReadingLog} when it ends. */
public class ReadingSession {

    /** Anything shorter is a mis-tap or passing through to the next article. */
    static final long MIN_DURATION_MS = 5000;

    final ArticleSnapshot article;
    final ReadingTracker tracker;
    final long startedAt = System.currentTimeMillis();

    /** @see #onScroll(double, double) */
    public ReadingSession(Article article, double top, double bottom) {
        this.article = new ArticleSnapshot(article);
        this.tracker = new ReadingTracker(SystemClock.elapsedRealtime(), top, bottom);
    }

    /**
     * @param top    top edge of the screen as a fraction of the article height
     * @param bottom bottom edge of the screen as a fraction of the article height
     */
    public void onScroll(double top, double bottom) {
        tracker.onViewportChanged(SystemClock.elapsedRealtime(), top, bottom);
    }

    public void finish() {
        tracker.stop(SystemClock.elapsedRealtime());

        if (tracker.getActiveMs() >= MIN_DURATION_MS) ReadingLog.getInstance().add(this);
    }

}
