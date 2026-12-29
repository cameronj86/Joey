package fr.gaulupeau.apps.Poche.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.UUID;

import fr.gaulupeau.apps.InThePoche.R;
import okhttp3.HttpUrl;

/**
 * From Android 17 an app can't reach servers on the local network without a permission;
 * connections just time out. The permission is only asked for when the server needs it.
 */
public class LocalNetworkPermission {

    private static final int FIRST_ENFORCED_SDK = 37;

    private LocalNetworkPermission() {}

    /**
     * Asks for the permission if the server at the URL needs it.
     * If the user says no, explains the problem and calls {@code onDenied}.
     * Both callbacks are called on the main thread, and neither if the activity is gone by then.
     */
    public static void ensure(@NonNull ComponentActivity activity, String url,
                              @NonNull Runnable onReady, @NonNull Runnable onDenied) {
        if (isGranted(activity)) {
            onReady.run();
            return;
        }

        new Thread(() -> {
            boolean needed = isLocal(url);
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;

                if (needed) {
                    request(activity, onReady, onDenied);
                } else {
                    onReady.run();
                }
            });
        }).start();
    }

    private static boolean isGranted(ComponentActivity activity) {
        return Build.VERSION.SDK_INT < FIRST_ENFORCED_SDK
                || ContextCompat.checkSelfPermission(activity,
                Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED;
    }

    private static void request(ComponentActivity activity, Runnable onReady, Runnable onDenied) {
        // registered without a lifecycle, because that has to happen before the activity starts
        ActivityResultLauncher<?>[] launcher = new ActivityResultLauncher<?>[1];
        ActivityResultLauncher<String> permissionLauncher = activity.getActivityResultRegistry()
                .register("localNetwork" + UUID.randomUUID(),
                        new ActivityResultContracts.RequestPermission(), granted -> {
                            launcher[0].unregister();

                            if (granted) {
                                onReady.run();
                            } else {
                                showDeniedDialog(activity);
                                onDenied.run();
                            }
                        });
        launcher[0] = permissionLauncher;
        permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK);
    }

    private static void showDeniedDialog(ComponentActivity activity) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.d_localNetwork_title)
                .setMessage(R.string.d_localNetwork_message)
                .setPositiveButton(R.string.d_localNetwork_openSettings, (dialog, which) ->
                        activity.startActivity(new Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", activity.getPackageName(), null))))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Looks up the host, so not for the main thread. */
    static boolean isLocal(String url) {
        if (url == null) return false;

        HttpUrl httpUrl = HttpUrl.parse(url.contains("://") ? url : "http://" + url);
        if (httpUrl == null) return false;

        // looking these up needs the permission too
        if (httpUrl.host().toLowerCase(Locale.ROOT).endsWith(".local")) return true;

        try {
            for (InetAddress address : InetAddress.getAllByName(httpUrl.host())) {
                if (isLocal(address)) return true;
            }
        } catch (UnknownHostException ignored) {
            // the connection test will report it
        }
        return false;
    }

    private static boolean isLocal(InetAddress address) {
        if (address.isSiteLocalAddress() || address.isLinkLocalAddress()) return true;

        byte[] bytes = address.getAddress();
        return address instanceof Inet6Address
                ? (bytes[0] & 0xfe) == 0xfc // fc00::/7, unique local
                : bytes[0] == 100 && (bytes[1] & 0xc0) == 64; // 100.64.0.0/10, shared
    }

}
