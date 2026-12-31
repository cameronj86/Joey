package fr.gaulupeau.apps.Poche.stats;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import fr.gaulupeau.apps.Poche.stats.ReadingHistory.Event;
import fr.gaulupeau.apps.Poche.stats.ReadingHistory.Session;

/**
 * The histories of all apps and devices, limited to what one source shows.
 * Every app keeps its own time and words. An article counts once, for the app in which it was
 * finished first, so Joey and FeedFlow always add up to all.
 * FeedFlow has the same rules in CombinedReadingLog.kt: change both or the apps disagree.
 */
class CombinedHistory {

    /** Less than this part of the words means that an article was skipped. */
    private static final double MIN_WORDS_READ = 0.1;

    final List<Session> sessions = new ArrayList<>();
    final List<Event> finished = new ArrayList<>();
    /** Marked as read or deleted without reading. Only Joey logs that. */
    final List<Event> skipped = new ArrayList<>();
    /** Only Joey logs that too. */
    final Collection<Event> failed;
    /** Pages opened from an article, and articles or links shared from one. */
    final List<Event> links = new ArrayList<>();
    final List<Event> shares = new ArrayList<>();
    /**
     * The finished articles that links and shares are compared with: those since the app started to
     * log them. Older ones would make the rate look too low.
     */
    final List<Event> finishedSinceExits = new ArrayList<>();
    /** 0 if there is nothing. */
    long since;

    CombinedHistory(List<ReadingHistory> histories, ReadingSource source) {
        boolean withJoey = source != ReadingSource.FEEDFLOW;
        boolean withFeedFlow = source != ReadingSource.JOEY;

        Map<String, Long> wordsRead = new HashMap<>();
        Set<String> seen = new HashSet<>();
        Map<String, List<Event>> joeyEvents = new LinkedHashMap<>();
        Map<String, List<Event>> feedFlowEvents = new LinkedHashMap<>();
        Map<String, Event> failedSaves = new LinkedHashMap<>();

        long joeyExitsSince = Long.MAX_VALUE;
        long feedFlowExitsSince = Long.MAX_VALUE;

        for (ReadingHistory history : histories) {
            boolean isIncluded = history.isJoey ? withJoey : withFeedFlow;

            for (Session session : history.sessions) {
                // a history can be in more than one file, such as after an export by hand
                if (!seen.add(history.isJoey + " " + session.startedAt + " " + session.key)) continue;

                Long before = wordsRead.get(session.key);
                wordsRead.put(session.key, (before == null ? 0 : before) + session.wordsRead);
                if (isIncluded) {
                    sessions.add(session);
                    addToSince(session.startedAt);
                }
            }
            for (Event event : history.events) {
                if (event.type == null) continue;
                if (event.type == ReadingLog.EventType.SAVE_FAILED) {
                    failedSaves.put(event.key, event);
                    continue;
                }
                if (event.type == ReadingLog.EventType.LINK || event.type == ReadingLog.EventType.SHARE) {
                    if (history.isJoey) {
                        joeyExitsSince = Math.min(joeyExitsSince, event.happenedAt);
                    } else {
                        feedFlowExitsSince = Math.min(feedFlowExitsSince, event.happenedAt);
                    }
                    if (isIncluded && seen.add(event.type + " " + history.isJoey + " "
                            + event.happenedAt + " " + event.key)) {
                        (event.type == ReadingLog.EventType.LINK ? links : shares).add(event);
                    }
                    continue;
                }
                Map<String, List<Event>> events = history.isJoey ? joeyEvents : feedFlowEvents;
                List<Event> ofArticle = events.get(event.key);
                if (ofArticle == null) events.put(event.key, ofArticle = new ArrayList<>());
                ofArticle.add(event);
                if (isIncluded) addToSince(event.happenedAt);
            }
        }
        failed = withJoey ? failedSaves.values() : Collections.emptyList();

        Set<String> articles = new HashSet<>(joeyEvents.keySet());
        articles.addAll(feedFlowEvents.keySet());
        for (String key : articles) {
            Long words = wordsRead.get(key);
            List<Event> inJoey = getSinceUnread(joeyEvents.get(key));
            Event joey = getFinished(inJoey, words);
            Event feedFlow = getFinished(getSinceUnread(feedFlowEvents.get(key)), words);

            if (joey != null && (feedFlow == null || joey.happenedAt <= feedFlow.happenedAt)) {
                if (!withJoey) continue;
                finished.add(joey);
                if (joey.happenedAt >= joeyExitsSince) finishedSinceExits.add(joey);
            } else if (feedFlow != null) {
                if (!withFeedFlow) continue;
                finished.add(feedFlow);
                if (feedFlow.happenedAt >= feedFlowExitsSince) finishedSinceExits.add(feedFlow);
            } else if (withJoey && !inJoey.isEmpty()) {
                // deleted halfway through is neither; getting rid of a failed save isn't skipping
                Event last = inJoey.get(inJoey.size() - 1);
                if (!isRead(last, words) && !failedSaves.containsKey(key)) skipped.add(last);
            }
        }
    }

    /** Marking an article as unread takes back what happened before. */
    private static List<Event> getSinceUnread(List<Event> events) {
        if (events == null) return Collections.emptyList();

        // stable, so events at the same time stay in the order they were logged
        Collections.sort(events, (a, b) -> Long.compare(a.happenedAt, b.happenedAt));
        for (int i = events.size() - 1; i >= 0; i--) {
            if (events.get(i).type == ReadingLog.EventType.UNREAD) {
                return events.subList(i + 1, events.size());
            }
        }
        return events;
    }

    private static Event getFinished(List<Event> events, Long wordsRead) {
        for (Event event : events) {
            if (event.type == ReadingLog.EventType.READ) return isRead(event, wordsRead) ? event : null;
        }
        return null;
    }

    private static boolean isRead(Event event, Long wordsRead) {
        return wordsRead != null && wordsRead >= event.words * MIN_WORDS_READ;
    }

    private void addToSince(long time) {
        if (since == 0 || time < since) since = time;
    }

}
