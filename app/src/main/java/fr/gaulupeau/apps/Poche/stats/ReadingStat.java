package fr.gaulupeau.apps.Poche.stats;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.Calendar;

/** A number about reading that is quick to show, such as in the reader's footer. */
public enum ReadingStat {

    ARTICLES_TODAY, ARTICLES_THIS_WEEK, ARTICLES_THIS_YEAR, MINUTES_TODAY, WORDS_TODAY;

    int query(SQLiteDatabase db, Calendar now) {
        String start = String.valueOf(getStart(now));
        switch (this) {
            case MINUTES_TODAY:
                return queryInt(db, "SELECT SUM(active_ms) / 60000 FROM "
                        + ReadingLogDbHelper.TABLE_SESSION + " WHERE started_at >= ?", start);
            case WORDS_TODAY:
                return queryInt(db, "SELECT SUM(words_read) FROM "
                        + ReadingLogDbHelper.TABLE_SESSION + " WHERE started_at >= ?", start);
            default:
                // marking an article as unread takes it back
                String table = ReadingLogDbHelper.TABLE_EVENT;
                return queryInt(db, "SELECT COUNT(DISTINCT article_id) FROM " + table + " AS e"
                        + " WHERE type = 'READ' AND happened_at >= ? AND NOT EXISTS (SELECT 1 FROM "
                        + table + " AS u WHERE u.article_id = e.article_id"
                        + " AND u.type = 'UNREAD' AND u._id > e._id)"
                        // marking it as read without reading it doesn't count
                        + " AND (SELECT SUM(words_read) * 10 FROM "
                        + ReadingLogDbHelper.TABLE_SESSION + " AS s"
                        + " WHERE s.article_id = e.article_id) >= e.words", start);
        }
    }

    private long getStart(Calendar now) {
        Calendar start = (Calendar) now.clone();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        if (this == ARTICLES_THIS_WEEK) {
            while (start.get(Calendar.DAY_OF_WEEK) != start.getFirstDayOfWeek()) {
                start.add(Calendar.DAY_OF_MONTH, -1);
            }
        } else if (this == ARTICLES_THIS_YEAR) {
            start.set(Calendar.DAY_OF_YEAR, 1);
        }
        return start.getTimeInMillis();
    }

    static int queryInt(SQLiteDatabase db, String sql, String... args) {
        try (Cursor cursor = db.rawQuery(sql, args)) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

}
