package fr.gaulupeau.apps.Poche.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import java.text.DateFormat;
import java.util.Date;

import fr.gaulupeau.apps.InThePoche.BuildConfig;
import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.service.ActionRequest;
import fr.gaulupeau.apps.Poche.service.ActionResult;

/** Tells why a sync, or a part of it, didn't work. */
class SyncProblem {

    private SyncProblem() {}

    static @StringRes int getReason(ActionResult result) {
        if (result == null || result.getErrorType() == null) return R.string.syncProblem_unknown;
        switch (result.getErrorType()) {
            case NO_NETWORK:
                return R.string.syncProblem_noNetwork;
            case TEMPORARY:
                return result.isSlowServer() ? R.string.syncProblem_slow : R.string.syncProblem_unreachable;
            case INCORRECT_CREDENTIALS:
                return R.string.syncProblem_login;
            case INCORRECT_CONFIGURATION:
                return R.string.syncProblem_configuration;
            case SERVER_ERROR:
                return R.string.syncProblem_serverError;
            case NEGATIVE_RESPONSE:
                return R.string.syncProblem_refused;
            default:
                return R.string.syncProblem_unknown;
        }
    }

    /** For a bug report, so it's not translated. */
    static String describe(ActionRequest.Action action, ActionResult result) {
        StringBuilder sb = new StringBuilder("wallabag ").append(BuildConfig.VERSION_NAME)
                .append(", Android ").append(Build.VERSION.RELEASE).append(", ")
                .append(DateFormat.getDateTimeInstance().format(new Date()))
                .append("\n").append(action);
        if (result == null) return sb.append(": no result").toString();

        sb.append(": ").append(result.getErrorType()).append("\n").append(result.getMessage());
        for (Throwable t = result.getException(); t != null; t = t.getCause()) {
            sb.append("\n").append(t);
            StackTraceElement[] trace = t.getStackTrace();
            for (int i = 0; i < Math.min(trace.length, 4); i++) sb.append("\n  ").append(trace[i]);
        }
        return sb.toString();
    }

    static void show(Context context, String text, String details) {
        new AlertDialog.Builder(context)
                .setTitle(text)
                .setMessage(details)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(android.R.string.copy, (dialog, which) ->
                        ((ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE))
                                .setPrimaryClip(ClipData.newPlainText(text, details)))
                .show();
    }

}
