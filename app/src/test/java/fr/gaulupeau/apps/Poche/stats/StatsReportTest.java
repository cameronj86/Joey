package fr.gaulupeau.apps.Poche.stats;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.Collections;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.TimeZone;

import fr.gaulupeau.apps.Poche.stats.ReadingLog.EventType;
import fr.gaulupeau.apps.Poche.stats.StatsReport.Count;
import fr.gaulupeau.apps.Poche.stats.StatsReport.Period;

public class StatsReportTest {

    private static final TimeZone ZONE = TimeZone.getTimeZone("America/New_York");

    private final ReadingHistory history = new ReadingHistory(ReadingHistory.APP_JOEY);
    private final List<ReadingHistory.Session> sessions = history.sessions;
    private final List<ReadingHistory.Event> events = history.events;

    @Test
    public void emptyHistory() {
        StatsReport report = getReport(Period.YEAR, 0);

        assertEquals(0, report.since);
        assertEquals(365, report.dayMinutes.length);
        assertFalse(report.hasEarlier);
    }

    @Test
    public void periodsEndWhereTheNextStarts() {
        read(1, "a.example", 12, 27); // Sunday
        read(2, "a.example", 12, 28);
        read(3, "a.example", 12, 29); // now

        StatsReport week = getReport(Period.WEEK, 0);
        assertEquals(2, week.articles);
        assertArrayEquals(new int[] {1, 1, 0, 0, 0, 0, 0}, week.bars);
        assertTrue(week.hasEarlier);
        assertFalse(week.hasLater);

        StatsReport before = getReport(Period.WEEK, -1);
        assertArrayEquals(new int[] {0, 0, 0, 0, 0, 0, 1}, before.bars);
        assertTrue(before.hasLater);
        assertFalse(before.hasEarlier);

        assertEquals(3, getReport(Period.MONTH, 0).articles);
        assertEquals(3, getReport(Period.YEAR, 0).bars[11]);
        assertEquals(0, getReport(Period.YEAR, -1).articles);
    }

    @Test
    public void lateEveningBelongsToTheLocalDay() {
        session(1, at(12, 28, 23), 5, 100);

        assertEquals(5, getReport(Period.WEEK, 0).dayMinutes[0]);
    }

    @Test
    public void streaks() {
        for (int day : new int[] {10, 11, 12, 13, 27, 28}) session(day, at(12, day, 12), 5, 100);
        session(29, at(12, 29, 8), 0, 0); // under a minute, but the day isn't over

        StatsReport report = getReport(Period.YEAR, 0);
        assertEquals(2, report.streak);
        assertEquals(4, report.bestStreak);
        assertEquals(6, report.readingDays);

        sessions.remove(5);
        assertEquals(0, getReport(Period.YEAR, 0).streak);
    }

    @Test
    public void markingAsReadWithoutReadingIsSkipping() {
        read(1, "a.example", 12, 28);
        event(2, EventType.READ, "www.a.example", 12, 28);
        event(3, EventType.DELETED, "a.example", 12, 28);
        event(4, EventType.SAVE_FAILED, "b.example", 12, 1);
        event(4, EventType.DELETED, "b.example", 12, 28);
        event(5, EventType.READ, "c.example", 12, 28);
        event(5, EventType.UNREAD, "c.example", 12, 28);

        StatsReport report = getReport(Period.YEAR, 0);
        assertEquals(1, report.articles);
        assertEquals("a.example 2", list(report.skipped));
        assertEquals(3, report.skipped.get(0).total);
        assertEquals("b.example 1", list(report.failed));
    }

    @Test
    public void deletingAfterReadingKeepsItRead() {
        read(1, "a.example", 12, 27);
        event(1, EventType.DELETED, "a.example", 12, 28);

        StatsReport report = getReport(Period.YEAR, 0);
        assertEquals(1, report.articles);
        assertEquals("", list(report.skipped));
        assertEquals(27, StatsReport.toCalendar(report.bestDay).get(Calendar.DAY_OF_MONTH));
    }

    @Test
    public void tiesGoToTheLatestThenByName() {
        read(1, "old.example", 12, 1);
        read(2, "b.example", 12, 5);
        read(3, "a.example", 12, 5);
        read(4, "most.example", 11, 1);
        read(5, "most.example", 11, 2);

        assertEquals("most.example 2, a.example 1, b.example 1, old.example 1",
                list(getReport(Period.YEAR, 0).sites));
    }

    @Test
    public void exitsAndSpeedAreForThePeriod() {
        event(1, EventType.LINK, "a.example", 11, 1);
        read(1, "a.example", 11, 2);
        read(2, "a.example", 12, 28); // 500 words in 5 minutes
        event(2, EventType.LINK, "a.example", 12, 28);
        event(2, EventType.SHARE, "a.example", 12, 28);
        session(3, at(12, 28, 13), 1, 101);

        StatsReport week = getReport(Period.WEEK, 0);
        assertEquals(1, week.links);
        assertEquals(1, week.shares);
        assertEquals(1, week.articlesSinceExits);
        assertEquals(100, week.wordsPerMinute); // 100.2
        assertEquals(2, getReport(Period.YEAR, 0).links);
        assertEquals(2, getReport(Period.YEAR, 0).articlesSinceExits);
        assertEquals(0, getReport(Period.WEEK, -1).wordsPerMinute);
    }

    @Test
    public void failedSavesDontDependOnThePeriod() {
        event(1, EventType.SAVE_FAILED, "a.example", 1, 5);

        StatsReport report = getReport(Period.WEEK, 0);
        assertEquals("a.example 1", list(report.failed));
        assertEquals(0, report.since);
    }

    private static String list(List<Count> counts) {
        StringBuilder sb = new StringBuilder();
        for (Count count : counts) {
            sb.append(sb.length() > 0 ? ", " : "").append(count.name).append(' ').append(count.count);
        }
        return sb.toString();
    }

    /** Now is Tuesday, December 29. */
    private StatsReport getReport(Period period, int offset) {
        Calendar now = new GregorianCalendar(ZONE);
        now.setFirstDayOfWeek(Calendar.MONDAY);
        now.setTimeInMillis(at(12, 29, 22));
        return new StatsReport(new CombinedHistory(Collections.singletonList(history),
                ReadingSource.JOEY), period, offset, now);
    }

    private void read(int id, String domain, int month, int day) {
        session(id, at(month, day, 12), 5, 500);
        event(id, EventType.READ, domain, month, day);
    }

    private void session(int id, long time, int minutes, int words) {
        ReadingHistory.Session session = new ReadingHistory.Session();
        session.key = String.valueOf(id);
        session.startedAt = time;
        session.activeMs = minutes * 60_000L;
        session.wordsRead = words;
        sessions.add(session);
    }

    private void event(int id, EventType type, String domain, int month, int day) {
        ReadingHistory.Event event = new ReadingHistory.Event();
        event.key = String.valueOf(id);
        event.type = type;
        event.happenedAt = at(month, day, 12);
        event.domain = domain;
        event.words = 1000;
        events.add(event);
    }

    private static long at(int month, int day, int hour) {
        Calendar calendar = new GregorianCalendar(ZONE);
        calendar.clear();
        calendar.set(2026, month - 1, day, hour, 0);
        return calendar.getTimeInMillis();
    }

}
