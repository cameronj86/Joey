package fr.gaulupeau.apps.Poche.stats;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;

import fr.gaulupeau.apps.Poche.stats.ReadingHistory.Event;
import fr.gaulupeau.apps.Poche.stats.ReadingHistory.Session;

/**
 * Everything on the stats page, for one week, month or year.
 * Days are counted from 1970-01-01 in local time, which leaves time zones out of the arithmetic.
 */
public class StatsReport {

    public enum Period { WEEK, MONTH, YEAR }

    /** What a site or a tag is listed with. */
    public static class Count {
        public final String name;
        public int count;
        /** For skipped articles: how many there were, skipped or read. */
        public int total;
        private long latest;

        Count(String name) {
            this.name = name;
        }
    }

    private static final int MIN_DAY_MS = 60_000;
    private static final long DAY_MS = 24 * 60 * 60 * 1000L;
    private static final int MAX_SITES = 5;
    private static final int MAX_WORST_SITES = 3;
    private static final int MAX_TAGS = 10;

    public final Period period;
    /** The first day and the one after the last. */
    public final int firstDay;
    public final int endDay;
    public final int today;
    public boolean hasEarlier;
    public final boolean hasLater;
    /** When the history starts, 0 if there is none. */
    public long since;

    public int articles;
    public int words;
    public int minutes;

    /** Pages opened from an article. */
    public int links;
    /** Articles saved to wallabag from FeedFlow. */
    public int saves;
    /** What to compare links and saves with. */
    public int articlesForLinks;
    public int articlesForSaves;
    /** 0 if there wasn't enough reading to tell. */
    public int wordsPerMinute;

    /** Articles per day, or per month of a year. */
    public final int[] bars;
    /** Minutes per day. */
    public final int[] dayMinutes;
    public final int[] dayArticles;
    public int readingDays;

    /** In days, over the whole history. */
    public int streak;
    public int bestStreak;

    public String longestTitle;
    public int longestWords;
    /** The day with the most articles. */
    public int bestDay;
    public int bestDayArticles;

    public final List<Count> sites = new ArrayList<>();
    public int siteCount;
    public final List<Count> skipped = new ArrayList<>();
    /** Over the whole history, since most of them are older than it. */
    public final List<Count> failed = new ArrayList<>();
    public final List<Count> tags = new ArrayList<>();

    private final TimeZone timeZone;

    /** @param offset 0 for the current period, -1 for the one before */
    StatsReport(CombinedHistory history, Period period, int offset, Calendar now) {
        this.period = period;
        timeZone = now.getTimeZone();
        today = getDay(now.getTimeInMillis());
        hasLater = offset < 0;

        Calendar start = toCalendar(today);
        switch (period) {
            case WEEK:
                while (start.get(Calendar.DAY_OF_WEEK) != now.getFirstDayOfWeek()) {
                    start.add(Calendar.DAY_OF_MONTH, -1);
                }
                start.add(Calendar.DAY_OF_MONTH, 7 * offset);
                break;
            case MONTH:
                start.set(Calendar.DAY_OF_MONTH, 1);
                start.add(Calendar.MONTH, offset);
                break;
            default:
                start.set(Calendar.DAY_OF_YEAR, 1);
                start.add(Calendar.YEAR, offset);
        }
        firstDay = toDay(start);
        start.add(period == Period.WEEK ? Calendar.WEEK_OF_YEAR
                : period == Period.MONTH ? Calendar.MONTH : Calendar.YEAR, 1);
        endDay = toDay(start);

        bars = new int[period == Period.YEAR ? 12 : endDay - firstDay];
        dayMinutes = new int[endDay - firstDay];
        dayArticles = new int[endDay - firstDay];

        since = history.since;
        addSessions(history.sessions);
        addArticles(history);
        links = countInPeriod(history.links);
        saves = countInPeriod(history.saves);
        articlesForLinks = countInPeriod(history.finishedForLinks);
        articlesForSaves = countInPeriod(history.finishedForSaves);
        hasEarlier = since != 0 && getDay(since) < firstDay;
    }

    private void addSessions(List<Session> sessions) {
        TreeMap<Integer, Long> activeMs = new TreeMap<>(); // by day
        long periodWords = 0;

        for (Session session : sessions) {
            int day = getDay(session.startedAt);
            Long before = activeMs.get(day);
            activeMs.put(day, (before == null ? 0 : before) + session.activeMs);
            if (isInPeriod(day)) periodWords += session.wordsRead;
        }
        words = (int) Math.min(Integer.MAX_VALUE, periodWords);

        long periodMs = 0;
        int run = 0, previous = Integer.MIN_VALUE;
        for (Map.Entry<Integer, Long> entry : activeMs.entrySet()) {
            int day = entry.getKey();
            if (isInPeriod(day)) periodMs += entry.getValue();
            if (entry.getValue() < MIN_DAY_MS) continue;

            if (isInPeriod(day)) {
                dayMinutes[day - firstDay] = (int) (entry.getValue() / 60_000);
                readingDays++;
            }
            run = day == previous + 1 ? run + 1 : 1;
            previous = day;
            bestStreak = Math.max(bestStreak, run);
        }
        minutes = (int) (periodMs / 60_000);
        if (minutes > 0) wordsPerMinute = (int) (periodWords * 60_000 / periodMs);
        // today isn't over yet
        streak = previous >= today - 1 ? run : 0;
    }

    private void addArticles(CombinedHistory history) {
        Map<String, Count> readBySite = new HashMap<>();
        Map<String, Count> skippedBySite = new HashMap<>();
        Map<String, Count> readByTag = new HashMap<>();
        for (Event event : history.skipped) {
            if (!isInPeriod(getDay(event.happenedAt))) continue;
            count(skippedBySite, getSite(event.domain), event.happenedAt);
        }
        for (Event event : history.finished) {
            int day = getDay(event.happenedAt);
            if (!isInPeriod(day)) continue;

            articles++;
            dayArticles[day - firstDay]++;
            bars[period == Period.YEAR ? toCalendar(day).get(Calendar.MONTH) : day - firstDay]++;
            count(readBySite, getSite(event.domain), event.happenedAt);
            if (event.tags != null) {
                for (String tag : event.tags.split("\n")) count(readByTag, tag, event.happenedAt);
            }
            if (event.words > longestWords) {
                longestWords = event.words;
                longestTitle = event.title;
            }
        }
        for (int i = 0; i < dayArticles.length; i++) {
            if (dayArticles[i] > 0 && dayArticles[i] >= bestDayArticles) { // the latest of equals
                bestDayArticles = dayArticles[i];
                bestDay = firstDay + i;
            }
        }

        for (Count count : skippedBySite.values()) {
            Count other = readBySite.get(count.name);
            count.total = count.count + (other == null ? 0 : other.count);
        }
        Map<String, Count> failedBySite = new HashMap<>();
        for (Event event : history.failed) {
            count(failedBySite, getSite(event.domain), event.happenedAt);
        }

        siteCount = readBySite.size();
        addTop(sites, readBySite, MAX_SITES);
        addTop(skipped, skippedBySite, MAX_WORST_SITES);
        addTop(failed, failedBySite, MAX_WORST_SITES);
        addTop(tags, readByTag, MAX_TAGS);
    }

    /** Equal counts are sorted by the latest one, then by name. */
    private static void addTop(List<Count> list, Map<String, Count> counts, int max) {
        List<Count> all = new ArrayList<>(counts.values());
        Collections.sort(all, (a, b) -> {
            if (a.count != b.count) return Integer.compare(b.count, a.count);
            if (a.latest != b.latest) return Long.compare(b.latest, a.latest);
            return a.name.compareToIgnoreCase(b.name);
        });
        list.addAll(all.subList(0, Math.min(max, all.size())));
    }

    private static void count(Map<String, Count> counts, String name, long time) {
        if (name == null || name.isEmpty()) return;

        Count count = counts.get(name);
        if (count == null) counts.put(name, count = new Count(name));
        count.count++;
        count.latest = Math.max(count.latest, time);
    }

    private static String getSite(String domain) {
        return domain == null ? null : domain.startsWith("www.") ? domain.substring(4) : domain;
    }

    private int countInPeriod(List<Event> events) {
        int count = 0;
        for (Event event : events) {
            if (isInPeriod(getDay(event.happenedAt))) count++;
        }
        return count;
    }

    private boolean isInPeriod(int day) {
        return day >= firstDay && day < endDay;
    }

    private int getDay(long time) {
        return (int) Math.floor((double) (time + timeZone.getOffset(time)) / DAY_MS);
    }

    private static int toDay(Calendar utc) {
        return (int) Math.floor((double) utc.getTimeInMillis() / DAY_MS);
    }

    /** @return midnight in UTC, so format it in UTC too */
    public static Calendar toCalendar(int day) {
        Calendar calendar = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        calendar.setTimeInMillis(day * DAY_MS);
        return calendar;
    }

}
