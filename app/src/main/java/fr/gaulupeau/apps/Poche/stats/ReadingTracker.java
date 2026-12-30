package fr.gaulupeau.apps.Poche.stats;

/**
 * Works out how much of an article was read during one visit, from what was on screen and for how long.
 * <p>
 * The article is cut into equal slices. Time spent on a screen is shared between the slices
 * visible on it, and a slice is worth no more words than could be read in the time it got.
 * So flinging to the bottom counts for next to nothing, and staying on one screen
 * never counts for more than the words on that screen.
 * <p>
 * Positions are fractions of the article height; times are from any monotonic clock, in ms.
 */
final class ReadingTracker {

    /** Generous on purpose: people skip lines, and the point is only to reject flinging. */
    static final int MAX_WORDS_PER_MINUTE = 600;

    /** The longest time without scrolling that still counts as reading. */
    static final long IDLE_LIMIT_MS = 3 * 60 * 1000;

    private static final int SLICES = 200;

    private final double[] sliceMs = new double[SLICES];

    private final double startProgress;

    private double top;
    private double bottom;
    private long lastTime;
    private long activeMs;

    ReadingTracker(long now, double top, double bottom) {
        setViewport(top, bottom);
        startProgress = this.bottom;
        lastTime = now;
    }

    void onViewportChanged(long now, double top, double bottom) {
        creditTime(now);
        setViewport(top, bottom);
    }

    void stop(long now) {
        creditTime(now);
    }

    long getActiveMs() {
        return activeMs;
    }

    /** How far down the article the bottom of the screen was at the start. */
    double getStartProgress() {
        return startProgress;
    }

    /** How far down the article the bottom of the screen is now. */
    double getProgress() {
        return bottom;
    }

    int getWordsRead(int articleWords) {
        return getWordsRead(articleWords, lastTime);
    }

    /** Includes the time since the last scroll. */
    int getWordsRead(int articleWords, long now) {
        double wordsPerSlice = articleWords / (double) SLICES;
        long elapsed = getElapsed(now);

        double words = 0;
        for (int i = 0; i < SLICES; i++) {
            double ms = sliceMs[i] + elapsed * getShareOfScreen(i);
            words += Math.min(wordsPerSlice, ms * MAX_WORDS_PER_MINUTE / 60_000);
        }
        return (int) Math.round(words);
    }

    private void setViewport(double top, double bottom) {
        this.top = clamp(top);
        this.bottom = Math.max(this.top, clamp(bottom));
    }

    private void creditTime(long now) {
        long elapsed = getElapsed(now);
        lastTime = now;
        activeMs += elapsed;

        for (int i = 0; i < SLICES; i++) {
            sliceMs[i] += elapsed * getShareOfScreen(i);
        }
    }

    private long getElapsed(long now) {
        return Math.min(Math.max(now - lastTime, 0), IDLE_LIMIT_MS);
    }

    private double getShareOfScreen(int slice) {
        double visible = bottom - top;
        if (visible <= 0) return 0;

        double overlap = Math.min(bottom, (slice + 1.) / SLICES)
                - Math.max(top, slice / (double) SLICES);
        return Math.max(0, overlap) / visible;
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }

}
