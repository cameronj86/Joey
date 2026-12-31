package fr.gaulupeau.apps.Poche.stats;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import fr.gaulupeau.apps.Poche.stats.ReadingLog.EventType;

/** The first ones are the same cases as in FeedFlow's CombinedReadingLogTest.kt. */
public class CombinedHistoryTest {

    private final ReadingHistory joey = new ReadingHistory("joey");
    private final ReadingHistory feedFlow = new ReadingHistory("feedflow");

    @Test
    public void startedInFeedFlowAndFinishedInJoeyIsJoeysAndEachKeepsItsTime() {
        session(feedFlow, "a", 1, 40, 100);
        session(joey, "a", 2, 60, 200);
        event(joey, "a", EventType.READ, 3);

        assertEquals("3", finished(ReadingSource.ALL));
        assertEquals("3", finished(ReadingSource.JOEY));
        assertEquals("", finished(ReadingSource.FEEDFLOW));
        assertEquals(300, getMs(ReadingSource.ALL));
        assertEquals(200, getMs(ReadingSource.JOEY));
        assertEquals(100, getMs(ReadingSource.FEEDFLOW));
        assertEquals(1, combine(ReadingSource.ALL).since);
        assertEquals(2, combine(ReadingSource.JOEY).since);
    }

    @Test
    public void finishedInBothCountsWhereItWasFinishedFirst() {
        session(joey, "a", 5, 100, 1);
        event(joey, "a", EventType.READ, 6);
        session(feedFlow, "a", 1, 100, 1);
        event(feedFlow, "a", EventType.READ, 2);

        assertEquals("2", finished(ReadingSource.ALL));
        assertEquals("2", finished(ReadingSource.FEEDFLOW));
        assertEquals("", finished(ReadingSource.JOEY));
    }

    @Test
    public void theSameHistoryInTwoFilesCountsOnce() {
        session(joey, "a", 1, 100, 100);
        event(joey, "a", EventType.READ, 2);

        CombinedHistory history = new CombinedHistory(Arrays.asList(joey, joey), ReadingSource.ALL);
        assertEquals(1, history.sessions.size());
        assertEquals("2", list(history.finished));
    }

    @Test
    public void unreadTakesAnArticleBackUntilItIsReadAgain() {
        session(joey, "a", 1, 100, 1);
        event(joey, "a", EventType.READ, 2);
        event(joey, "a", EventType.UNREAD, 3);
        assertEquals("", finished(ReadingSource.ALL));

        event(joey, "a", EventType.READ, 4);
        assertEquals("4", finished(ReadingSource.ALL));
    }

    @Test
    public void unreadInJoeySaysNothingAboutFeedFlow() {
        session(feedFlow, "a", 1, 100, 1);
        event(feedFlow, "a", EventType.READ, 2);
        event(joey, "a", EventType.UNREAD, 3);

        assertEquals("2", finished(ReadingSource.ALL));
    }

    @Test
    public void goneWithoutReadingIsNotFinished() {
        event(joey, "never opened", EventType.READ, 1);
        event(joey, "skimmed", EventType.READ, 2);
        event(joey, "read halfway", EventType.DELETED, 3);
        event(joey, "failed", EventType.SAVE_FAILED, 4);
        event(joey, "failed", EventType.DELETED, 5);
        session(joey, "skimmed", 1, 9, 1);
        session(joey, "read halfway", 1, 50, 1);

        assertEquals("", finished(ReadingSource.ALL));
        assertEquals("1 2", list(combine(ReadingSource.JOEY).skipped));
        assertEquals("4", list(combine(ReadingSource.JOEY).failed));
        assertEquals("", list(combine(ReadingSource.FEEDFLOW).skipped));
        assertEquals("", list(combine(ReadingSource.FEEDFLOW).failed));
    }

    @Test
    public void readInFeedFlowThenArchivedInJoeyIsNotSkipped() {
        session(feedFlow, "a", 1, 100, 1);
        event(feedFlow, "a", EventType.READ, 2);
        event(joey, "a", EventType.READ, 3);

        assertEquals("", list(combine(ReadingSource.ALL).skipped));
        assertEquals("2", finished(ReadingSource.ALL));
    }

    @Test
    public void linksAndSavesStayWithTheirAppAndAreNotArticles() {
        event(joey, "a", EventType.LINK, 1);
        event(joey, "a", EventType.LINK, 2);
        event(feedFlow, "a", EventType.LINK, 2);
        event(feedFlow, "a", EventType.SAVE, 4);
        event(feedFlow, "a", EventType.SAVE, 3); // only the first one counts
        event(feedFlow, "b", EventType.SAVE, 5);

        CombinedHistory history = new CombinedHistory(
                Arrays.asList(joey, feedFlow, joey, feedFlow), ReadingSource.ALL);
        assertEquals("1 2 2", list(history.links));
        assertEquals("3 5", list(history.saves));
        assertEquals("", list(history.finished));
        assertEquals("", list(history.skipped));
        assertEquals("1 2", list(combine(ReadingSource.JOEY).links));
        assertEquals("", list(combine(ReadingSource.JOEY).saves));
        assertEquals("2", list(combine(ReadingSource.FEEDFLOW).links));
    }

    @Test
    public void ratesOnlyUseArticlesSinceTheAppLogsLinksOrSaves() {
        for (ReadingHistory history : Arrays.asList(joey, feedFlow)) {
            String app = history == joey ? "j" : "f";
            for (int at : new int[] {2, 5, 8}) {
                session(history, app + at, 1, 100, 1);
                event(history, app + at, EventType.READ, at);
            }
        }
        assertEquals("", list(combine(ReadingSource.ALL).finishedForLinks));

        event(joey, "x", EventType.LINK, 7);
        event(feedFlow, "x", EventType.SAVE, 5);
        assertEquals("8", list(combine(ReadingSource.ALL).finishedForLinks));
        assertEquals("5 8", list(combine(ReadingSource.ALL).finishedForSaves));
        assertEquals("", list(combine(ReadingSource.JOEY).finishedForSaves));

        event(feedFlow, "x", EventType.LINK, 9); // the save started both
        assertEquals("5 8 8", list(combine(ReadingSource.ALL).finishedForLinks));
    }

    @Test
    public void withoutUrlTheIdOnlyMatchesInTheSameApp() {
        assertEquals("joey:1", joey.getKey(null, "1"));
        assertEquals("feedflow:1", feedFlow.getKey("", "1"));
    }

    private String finished(ReadingSource source) {
        return list(combine(source).finished);
    }

    private long getMs(ReadingSource source) {
        long ms = 0;
        for (ReadingHistory.Session session : combine(source).sessions) ms += session.activeMs;
        return ms;
    }

    private CombinedHistory combine(ReadingSource source) {
        return new CombinedHistory(Arrays.asList(joey, feedFlow), source);
    }

    /** The times, in order. */
    private static String list(Collection<ReadingHistory.Event> events) {
        List<String> times = new ArrayList<>();
        for (ReadingHistory.Event event : events) times.add(String.valueOf(event.happenedAt));
        java.util.Collections.sort(times);
        return String.join(" ", times);
    }

    private static void session(ReadingHistory history, String article, long at, int words, long ms) {
        ReadingHistory.Session session = new ReadingHistory.Session();
        session.key = article;
        session.startedAt = at;
        session.wordsRead = words;
        session.activeMs = ms;
        history.sessions.add(session);
    }

    private static void event(ReadingHistory history, String article, EventType type, long at) {
        ReadingHistory.Event event = new ReadingHistory.Event();
        event.key = article;
        event.type = type;
        event.happenedAt = at;
        event.words = 100;
        history.events.add(event);
    }

}
