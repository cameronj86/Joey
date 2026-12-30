package fr.gaulupeau.apps.Poche.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.PluralsRes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.events.ArticlesChangedEvent;
import fr.gaulupeau.apps.Poche.events.FeedsChangedEvent.ChangeType;

/**
 * Counts what syncing has changed since that was last shown. Most of it happens
 * in the background, so one sync by itself would usually have nothing to tell.
 */
public class SyncSummary {

    public enum Count {
        ADDED(R.plurals.syncSummary_added),
        READ(R.plurals.syncSummary_read),
        DELETED(R.plurals.syncSummary_deleted);

        private final @PluralsRes int text;

        Count(@PluralsRes int text) {
            this.text = text;
        }

        private String getKey() {
            return "syncSummary." + name();
        }
    }

    private SyncSummary() {}

    public static synchronized void add(Settings settings, Count count, int number) {
        SharedPreferences pref = settings.getSharedPreferences();
        pref.edit().putInt(count.getKey(), Math.max(0, pref.getInt(count.getKey(), 0) + number)).apply();
    }

    /** Adds what an update has brought from the server. */
    public static void add(Settings settings, ArticlesChangedEvent event) {
        int added = 0, read = 0;
        for (Map.Entry<Integer, ArticlesChangedEvent.ArticleEntry> entry
                : event.getChangedArticles().entrySet()) {
            if (entry.getValue().changes.contains(ChangeType.ADDED)) added++;
            else if (entry.getValue().changes.contains(ChangeType.ARCHIVED)) read++;
        }
        add(settings, Count.ADDED, added);
        add(settings, Count.READ, read);
    }

    /** Starts counting from zero again. */
    public static synchronized String take(Context context, Settings settings) {
        SharedPreferences pref = settings.getSharedPreferences();
        SharedPreferences.Editor editor = pref.edit();

        List<String> parts = new ArrayList<>();
        for (Count count : Count.values()) {
            int number = pref.getInt(count.getKey(), 0);
            if (number > 0) {
                parts.add(context.getResources().getQuantityString(count.text, number, number));
            }
            editor.remove(count.getKey());
        }
        editor.apply();

        return parts.isEmpty() ? context.getString(R.string.syncSummary_nothing)
                : android.text.TextUtils.join(" · ", parts);
    }

}
