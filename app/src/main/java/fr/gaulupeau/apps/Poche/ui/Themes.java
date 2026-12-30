package fr.gaulupeau.apps.Poche.ui;

import android.app.Activity;
import android.content.Context;
import android.view.ContextThemeWrapper;

import androidx.annotation.StringRes;
import androidx.annotation.StyleRes;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.Settings;

public class Themes {

    // stored instead of a theme name; there is a separate setting for the day and the night theme
    public static final String FOLLOW_SYSTEM = "SYSTEM";
    public static final String DAY = "DAY";
    public static final String NIGHT = "NIGHT";

    private static Theme theme;
    /** null if there is none */
    private static Accent accent;

    /** The theme and the accent of each activity. */
    private static Map<Activity, List<Object>> appliedThemes = new WeakHashMap<>();

    static {
        init();
    }

    public static void init() {
        Settings settings = App.getSettings();
        Themes.theme = settings.getTheme();
        Themes.accent = settings.isAccentEnabled() ? settings.getAccent() : null;
    }

    public static Theme getCurrentTheme() {
        return theme;
    }

    public static void applyTheme(Activity activity) {
        applyTheme(activity, true);
    }

    public static void applyTheme(Activity activity, boolean actionBar) {
        init(); // the system may have switched between day and night
        activity.setTheme(actionBar ? theme.getResId() : theme.getNoActionBarResId());
        applyColors(activity, theme, accent);
        appliedThemes.put(activity, Arrays.asList(theme, accent));
    }

    public static void applyDialogTheme(Activity activity) {
        init();
        activity.setTheme(theme.getDialogResId());
        appliedThemes.put(activity, Arrays.asList(theme, accent));
    }

    public static void checkTheme(Activity activity) {
        if (!Arrays.asList(theme, accent).equals(appliedThemes.get(activity))) activity.recreate();
    }

    /** For showing the colors of a theme that isn't in use. */
    static Context wrap(Context context, Theme theme, Accent accent) {
        Context result = new ContextThemeWrapper(context, theme.getResId());
        applyColors(result, theme, accent);
        return result;
    }

    private static void applyColors(Context context, Theme theme, Accent accent) {
        if (theme.palette != 0) context.getTheme().applyStyle(theme.palette, true);
        if (accent != null) context.getTheme().applyStyle(theme.isNight() ? accent.night : accent.day, true);
    }

    public static boolean hasAccent() {
        return accent != null;
    }

    public enum Accent {
        GOLD(R.string.accent_gold, R.style.Accent_GoldDay, R.style.Accent_GoldNight),
        CLAY(R.string.accent_clay, R.style.Accent_ClayDay, R.style.Accent_ClayNight),
        ROSE(R.string.accent_rose, R.style.Accent_RoseDay, R.style.Accent_RoseNight),
        VIOLET(R.string.accent_violet, R.style.Accent_VioletDay, R.style.Accent_VioletNight),
        BLUE(R.string.accent_blue, R.style.Accent_BlueDay, R.style.Accent_BlueNight),
        GREEN(R.string.accent_green, R.style.Accent_GreenDay, R.style.Accent_GreenNight);

        final int nameId;
        private final int day;
        private final int night;

        Accent(@StringRes int nameId, @StyleRes int day, @StyleRes int night) {
            this.nameId = nameId;
            this.day = day;
            this.night = night;
        }
    }

    public enum Theme {
        WHITE(
                R.string.themeName_white,
                R.style.WhiteTheme,
                R.style.WhiteTheme_NoActionBar,
                R.style.DialogTheme
        ),

        BLACK(
                R.string.themeName_black,
                R.style.BlackTheme,
                R.style.BlackTheme_NoActionBar,
                R.style.DialogThemeDark
        ),

        LIGHT(
                R.string.themeName_light,
                R.style.LightTheme,
                R.style.LightTheme_NoActionBar,
                R.style.DialogTheme
        ),

        LIGHT_CONTRAST(
                R.string.themeName_light_contrast,
                R.style.LightThemeContrast,
                R.style.LightThemeContrast_NoActionBar,
                R.style.DialogTheme
        ),

        E_INK(
                R.string.themeName_eink,
                R.style.LightThemeContrast,
                R.style.LightThemeContrast_NoActionBar,
                R.style.DialogTheme
        ),

        DARK(
                R.string.themeName_dark,
                R.style.DarkTheme,
                R.style.DarkTheme_NoActionBar,
                R.style.DialogThemeDark
        ),

        DARK_CONTRAST(
                R.string.themeName_dark_contrast,
                R.style.DarkThemeContrast,
                R.style.DarkThemeContrast_NoActionBar,
                R.style.DialogThemeDark
        ),

        SOLARIZED(
                R.string.themeName_solarized,
                R.style.SolarizedTheme,
                R.style.SolarizedTheme_NoActionBar,
                R.style.DialogTheme
        ),

        PAPER(R.string.themeName_paper, WHITE, R.style.Palette_Paper),
        LIGHT_GRAY(R.string.themeName_light_gray, WHITE, R.style.Palette_LightGray),
        SEPIA(R.string.themeName_sepia, WHITE, R.style.Palette_Sepia),
        SOLARIZED_LIGHT(R.string.themeName_solarized_light, WHITE, R.style.Palette_SolarizedLight),
        GRUVBOX_LIGHT(R.string.themeName_gruvbox_light, WHITE, R.style.Palette_GruvboxLight),
        MIST(R.string.themeName_mist, WHITE, R.style.Palette_Mist),
        TERMINAL_LIGHT(R.string.themeName_terminal_light, WHITE, R.style.Palette_TerminalLight),
        NAVY(R.string.themeName_navy, BLACK, R.style.Palette_Navy),
        GRAPHITE(R.string.themeName_graphite, BLACK, R.style.Palette_Graphite),
        EMBER(R.string.themeName_ember, BLACK, R.style.Palette_Ember),
        SOLARIZED_DARK(R.string.themeName_solarized_dark, BLACK, R.style.Palette_SolarizedDark),
        GRUVBOX_DARK(R.string.themeName_gruvbox_dark, BLACK, R.style.Palette_GruvboxDark),
        NORD(R.string.themeName_nord, BLACK, R.style.Palette_Nord),
        TERMINAL(R.string.themeName_terminal, BLACK, R.style.Palette_Terminal);

        private int nameId;
        private int resId;
        private int noActionBarResId;
        private int dialogResId;
        private int palette;

        Theme(@StringRes int nameId, @StyleRes int resId,
              @StyleRes int noActionBarResId, @StyleRes int dialogResId) {
            this.nameId = nameId;
            this.resId = resId;
            this.noActionBarResId = noActionBarResId;
            this.dialogResId = dialogResId;
        }

        /** The same as another theme except for the colors. */
        Theme(@StringRes int nameId, Theme base, @StyleRes int palette) {
            this(nameId, base.resId, base.noActionBarResId, base.dialogResId);
            this.palette = palette;
        }

        public boolean isNight() {
            return dialogResId == R.style.DialogThemeDark;
        }

        /** @return whether this isn't one of the older themes, which have their own style for articles */
        public boolean isNew() {
            return this == WHITE || this == BLACK || hasPalette();
        }

        boolean hasPalette() {
            return palette != 0;
        }

        public @StringRes int getNameId() {
            return nameId;
        }

        public @StyleRes int getResId() {
            return resId;
        }

        public @StyleRes int getNoActionBarResId() {
            return noActionBarResId;
        }

        public @StyleRes int getDialogResId() {
            return dialogResId;
        }

    }

}
