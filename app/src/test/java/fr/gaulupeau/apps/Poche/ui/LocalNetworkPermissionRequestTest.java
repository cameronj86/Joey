package fr.gaulupeau.apps.Poche.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.shadows.ShadowActivity.PermissionsRequest;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;

import fr.gaulupeau.apps.InThePoche.R;

/** Robolectric can't simulate Android 17 yet, so this only pretends to be on it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class LocalNetworkPermissionRequestTest {

    private AppCompatActivity activity;
    private String outcome = "";

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(TestActivity.class).setup().get();
        ReflectionHelpers.setStaticField(Build.VERSION.class, "SDK_INT", 37);
    }

    @After
    public void tearDown() {
        ReflectionHelpers.setStaticField(Build.VERSION.class, "SDK_INT", 34);
    }

    @Test
    public void connectsOnceAllowed() throws Exception {
        PermissionsRequest request = ensure("http://192.168.1.223:8232");
        assertEquals("", outcome);

        answer(request, PackageManager.PERMISSION_GRANTED);

        assertEquals("ready", outcome);
        assertNull(ShadowDialog.getLatestDialog());
    }

    @Test
    public void explainsWhenDenied() throws Exception {
        answer(ensure("http://192.168.1.223:8232"), PackageManager.PERMISSION_DENIED);

        assertEquals("denied", outcome);
        assertNotNull(ShadowDialog.getLatestDialog());
    }

    @Test
    public void doesNotAskForServersElsewhere() throws Exception {
        assertNull(ensure("https://1.1.1.1"));
        assertEquals("ready", outcome);
    }

    private PermissionsRequest ensure(String url) throws Exception {
        LocalNetworkPermission.ensure(activity, url,
                () -> outcome += "ready", () -> outcome += "denied");

        // the address lookup runs on its own thread
        for (int i = 0; i < 100 && outcome.isEmpty()
                && Shadows.shadowOf(activity).getLastRequestedPermission() == null; i++) {
            Thread.sleep(20);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        return Shadows.shadowOf(activity).getLastRequestedPermission();
    }

    private void answer(PermissionsRequest request, int result) {
        assertEquals(Manifest.permission.ACCESS_LOCAL_NETWORK, request.requestedPermissions[0]);
        activity.onRequestPermissionsResult(
                request.requestCode, request.requestedPermissions, new int[]{result});
    }

    public static class TestActivity extends AppCompatActivity {
        @Override
        protected void onCreate(android.os.Bundle savedInstanceState) {
            setTheme(R.style.LightTheme);
            super.onCreate(savedInstanceState);
        }
    }

}
