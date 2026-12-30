package fr.gaulupeau.apps.Poche.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;

import androidx.appcompat.widget.SwitchCompat;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.Settings;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class ThemeActivityTest {

    private final Settings settings = App.getSettings();

    @After
    public void tearDown() {
        settings.setThemeName(Themes.FOLLOW_SYSTEM);
        settings.setDayTheme(Themes.Theme.WHITE);
        settings.setNightTheme(Themes.Theme.BLACK);
        settings.setAccentEnabled(false);
        settings.setAccent(Themes.Accent.GOLD);
    }

    @Test
    public void choosesThemesAndAccent() {
        ThemeActivity activity = start();
        assertFalse(settings.isAccentEnabled());

        child(activity, R.id.theme_day, 0, 3).performClick();
        child(activity, R.id.theme_night, 1, 2).performClick();
        assertEquals(Themes.Theme.SEPIA, settings.getDayTheme());
        assertEquals(Themes.Theme.NORD, settings.getNightTheme());
        assertEquals(Themes.FOLLOW_SYSTEM, settings.getThemeName());

        activity = start();
        assertEquals(0xffecdfc6, MaterialColors.getColor(activity, android.R.attr.colorBackground, 0));
        activity.<SwitchCompat>findViewById(R.id.theme_accent_enabled).setChecked(true);
        assertTrue(settings.isAccentEnabled());

        activity = start();
        assertEquals(0xff806426, MaterialColors.getColor(activity, R.attr.colorHighlight, 0));
        assertTrue(ReaderStyle.getHtml(activity).contains("--background: #ecdfc6"));
        assertTrue(ReaderStyle.getHtml(activity).contains("--mark: #806426"));
    }

    @Test
    public void everyThemeIsReadable() {
        for (Themes.Theme theme : Themes.Theme.values()) {
            if (!theme.isNew()) continue;
            for (Themes.Accent accent : Themes.Accent.values()) {
                Context context = Themes.wrap(App.getInstance(), theme, accent);
                int background = MaterialColors.getColor(context, android.R.attr.colorBackground, 0);
                assertEquals(theme.toString(), theme.isNight(), ColorUtils.calculateLuminance(background) < 0.2);
                assertContrast(theme, 5, background, context, android.R.attr.textColorPrimary);
                assertContrast(theme, 4.5, background, context, R.attr.colorMuted);
                assertContrast(theme, 3, background, context, R.attr.colorHighlight);
            }
        }
    }

    @Test
    public void mainScreenOpensWithAPalette() {
        settings.setFirstRun(false);
        for (Themes.Theme theme : new Themes.Theme[] {Themes.Theme.MIST, Themes.Theme.NORD, Themes.Theme.SOLARIZED}) {
            settings.setTheme(theme);
            MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
            assertEquals(theme, Themes.getCurrentTheme());
            activity.finish();
        }
    }

    private static void assertContrast(Themes.Theme theme, double minimum, int background,
                                       Context context, int attribute) {
        double contrast = ColorUtils.calculateContrast(
                MaterialColors.getColor(context, attribute, Color.TRANSPARENT), background);
        assertTrue(theme + " " + context.getResources().getResourceEntryName(attribute) + " " + contrast,
                contrast >= minimum);
    }

    private static View child(ThemeActivity activity, int containerId, int row, int column) {
        return ((ViewGroup) activity.<ViewGroup>findViewById(containerId).getChildAt(row)).getChildAt(column);
    }

    private static ThemeActivity start() {
        return Robolectric.buildActivity(ThemeActivity.class).setup().get();
    }

}
