package fr.gaulupeau.apps.Poche.stats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ReadingTrackerTest {

    private static final int WORDS = 2000;
    private static final long MINUTE = 60_000;

    /** Goes through the article one screen (a tenth of it, 200 words) at a time. */
    private static ReadingTracker readAllScreens(long msPerScreen) {
        ReadingTracker tracker = new ReadingTracker(0, 0, 0.1);
        for (int screen = 1; screen < 10; screen++) {
            tracker.onViewportChanged(screen * msPerScreen, screen / 10., (screen + 1) / 10.);
        }
        tracker.stop(10 * msPerScreen);
        return tracker;
    }

    @Test
    public void readingEverythingCountsEveryWord() {
        ReadingTracker tracker = readAllScreens(MINUTE); // 200 words per minute

        assertEquals(WORDS, tracker.getWordsRead(WORDS));
        assertEquals(10 * MINUTE, tracker.getActiveMs());
        assertEquals(1, tracker.getProgress(), 0);
        assertEquals(0.1, tracker.getStartProgress(), 0);
    }

    @Test
    public void flingingToTheEndCountsAlmostNothing() {
        ReadingTracker tracker = readAllScreens(200);

        assertEquals(1, tracker.getProgress(), 0);
        assertTrue(tracker.getWordsRead(WORDS) <= 20); // 2 seconds' worth
    }

    @Test
    public void stayingOnOneScreenCountsOnlyThatScreen() {
        ReadingTracker tracker = new ReadingTracker(0, 0.4, 0.5);
        tracker.stop(2 * MINUTE);

        assertEquals(200, tracker.getWordsRead(WORDS));
    }

    @Test
    public void goingBackDoesNotCountTwice() {
        ReadingTracker tracker = new ReadingTracker(0, 0, 0.1);
        tracker.onViewportChanged(MINUTE, 0.1, 0.2);
        tracker.onViewportChanged(2 * MINUTE, 0, 0.1);
        tracker.stop(3 * MINUTE);

        assertEquals(400, tracker.getWordsRead(WORDS));
    }

    @Test
    public void idleTimeIsCapped() {
        ReadingTracker tracker = new ReadingTracker(0, 0, 0.1);
        tracker.stop(60 * MINUTE);

        assertEquals(ReadingTracker.IDLE_LIMIT_MS, tracker.getActiveMs());
    }

    @Test
    public void positionsOutsideTheArticleAreHandled() {
        ReadingTracker tracker = new ReadingTracker(0, 0, 0);
        tracker.onViewportChanged(MINUTE, -0.2, 3);
        tracker.onViewportChanged(11 * MINUTE, 1.2, 1.5);
        tracker.stop(12 * MINUTE);

        assertEquals(1, tracker.getProgress(), 0);
        assertTrue(tracker.getWordsRead(WORDS) <= WORDS);
        assertEquals(0, tracker.getWordsRead(0));
    }

}
