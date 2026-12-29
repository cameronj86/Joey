package fr.gaulupeau.apps.Poche.ui;

import android.content.Context;

import androidx.appcompat.app.AlertDialog;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.Settings;

/** Asks when to delete read articles, and once more before turning it on. */
public class AutoDeleteDialog {

    private static final int[] DAYS = {0, 7, 14, 30, 90, 180};

    private AutoDeleteDialog() {}

    public static void show(Context context, Runnable onChanged) {
        Settings settings = App.getSettings();
        CharSequence[] items = new CharSequence[DAYS.length];
        int checked = 0;
        for (int i = 0; i < DAYS.length; i++) {
            items[i] = DAYS[i] == 0 ? context.getString(R.string.autoDelete_never)
                    : context.getResources().getQuantityString(R.plurals.autoDelete_after, DAYS[i], DAYS[i]);
            if (DAYS[i] == settings.getAutoDeleteDays()) checked = i;
        }

        new AlertDialog.Builder(context)
                .setTitle(R.string.autoDelete_title)
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    dialog.dismiss();
                    int days = DAYS[which];
                    if (days == settings.getAutoDeleteDays()) return;

                    if (days == 0) {
                        settings.setAutoDeleteDays(0);
                        onChanged.run();
                    } else {
                        confirm(context, days, onChanged);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void confirm(Context context, int days, Runnable onChanged) {
        new AlertDialog.Builder(context)
                .setTitle(R.string.autoDelete_title)
                .setMessage(context.getResources().getQuantityString(
                        R.plurals.autoDelete_confirm, days, days))
                .setPositiveButton(R.string.autoDelete_turnOn, (dialog, which) -> {
                    App.getSettings().setAutoDeleteDays(days);
                    onChanged.run();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static String getSummary(Context context) {
        int days = App.getSettings().getAutoDeleteDays();
        return days == 0 ? context.getString(R.string.autoDelete_never)
                : context.getResources().getQuantityString(R.plurals.autoDelete_summary, days, days);
    }

}
