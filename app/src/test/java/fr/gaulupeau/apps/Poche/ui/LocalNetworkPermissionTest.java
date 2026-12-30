package fr.gaulupeau.apps.Poche.ui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocalNetworkPermissionTest {

    @Test
    public void serversOnTheLocalNetworkNeedPermission() {
        for (String url : new String[]{
                "http://192.168.1.223:8232", "192.168.1.223:8232", "https://10.0.0.5/wallabag",
                "http://172.16.0.1", "http://169.254.1.1", "http://100.64.0.1",
                "http://[fd00::1]:8080", "http://[fe80::1]", "http://wallabag.local"}) {
            assertTrue(url, LocalNetworkPermission.isLocal(url));
        }
    }

    @Test
    public void otherServersDoNot() {
        for (String url : new String[]{
                "https://1.1.1.1", "http://172.32.0.1", "http://100.128.0.1",
                "http://[2606:4700::1111]", "http://127.0.0.1", "", "http://", null}) {
            assertFalse(url, LocalNetworkPermission.isLocal(url));
        }
    }

}
