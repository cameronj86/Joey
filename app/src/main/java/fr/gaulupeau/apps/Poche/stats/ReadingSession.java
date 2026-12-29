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

    /**
     * An article counts as read when its end was reached and at least half of its words were read.
     * The position alone isn't enough: all of a short article can be on the screen right away.
     */
    private static final double READ_PROGRESS = 0.85;
    private static final double READ_WORDS = 0.5;

    private int articleWords;
    private int wordsReadBefore;

    /** @see #onScroll(double, double) */
    public ReadingSession(Article article, double top, double bottom) {
        this.article = new ArticleSnapshot(article);
        this.tracker = new ReadingTracker(SystemClock.elapsedRealtime(), top, bottom);

        ReadingLog.getInstance().prepare(this);
    }

    void setWords(int articleWords, int wordsReadBefore) {
        this.articleWords = articleWords;
        this.wordsReadBefore = wordsReadBefore;
    }

    public boolean isArticleRead() {
        return articleWords > 0 && tracker.getProgress() >= READ_PROGRESS
                && wordsReadBefore + getWordsRead()
                >= articleWords * READ_WORDS;
    }

    /** @return 0 until the words of the article are counted */
    public int getWordsRead() {
        return tracker.getWordsRead(articleWords, SystemClock.elapsedRealtime());
    }

    public int getActiveMinutes() {
        return (int) (tracker.getActiveMs() / 60_000);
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
