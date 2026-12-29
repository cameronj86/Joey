package fr.gaulupeau.apps.Poche.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.ui.Themes;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class SettingsTest {

    private final Settings settings = App.getSettings();

    @After
    public void tearDown() {
        settings.setString(R.string.pref_key_ui_theme, Themes.FOLLOW_SYSTEM);
        settings.setDayTheme(Themes.Theme.WHITE);
        settings.setNightTheme(Themes.Theme.BLACK);
    }

    @Test
    public void oldDefaultThemeIsReplacedOnce() {
        settings.setTheme(Themes.Theme.LIGHT);
        settings.setArticleTextAlignmentJustify(true);
        settings.remove(App.getInstance().getString(R.string.pref_key_internal_newLook));

        settings.initPreferences();
        assertEquals(Themes.Theme.WHITE, settings.getTheme());
        assertFalse(settings.isArticleTextAlignmentJustify());

        settings.setTheme(Themes.Theme.LIGHT);
        settings.initPreferences();
        assertEquals(Themes.Theme.LIGHT, settings.getTheme());
    }

    @Test
    public void chosenThemeIsKept() {
        settings.setTheme(Themes.Theme.SOLARIZED);
        settings.remove(App.getInstance().getString(R.string.pref_key_internal_newLook));

        settings.initPreferences();
        assertEquals(Themes.Theme.SOLARIZED, settings.getTheme());
    }

    @Test
    public void dayAndNightHaveTheirOwnTheme() {
        settings.setDayTheme(Themes.Theme.PAPER);
        settings.setNightTheme(Themes.Theme.NORD);
        assertEquals(Themes.Theme.PAPER, settings.getTheme()); // the system is in day mode

        settings.setThemeName(Themes.NIGHT);
        assertEquals(Themes.Theme.NORD, settings.getTheme());

        // stored by an earlier build
        settings.setString(R.string.pref_key_ui_theme, "WHITE");
        assertEquals(Themes.DAY, settings.getThemeName());
        assertEquals(Themes.Theme.PAPER, settings.getTheme());
    }

    @Test
    public void imagesAreKeptOfflineUnlessTurnedOffLater() {
        settings.setImageCacheEnabled(false);
        settings.remove(App.getInstance().getString(R.string.pref_key_internal_newReader));

        settings.initPreferences();
        assertTrue(settings.isImageCacheEnabled());

        settings.setImageCacheEnabled(false);
        settings.initPreferences();
        assertFalse(settings.isImageCacheEnabled());
    }

    @Test
    public void oldSyncOptionsAreReplaced() {
        settings.setSweepingAfterFastSyncEnabled(false);
        settings.setAutoSyncQueueEnabled(false);
        settings.setAutoSyncType(1);
        settings.remove(App.getInstance().getString(R.string.pref_key_internal_simpleSync));

        settings.initPreferences();
        assertTrue(settings.isSweepingAfterFastSyncEnabled());
        assertTrue(settings.isAutoSyncQueueEnabled());
        assertEquals(0, settings.getAutoSyncType());
    }

}
