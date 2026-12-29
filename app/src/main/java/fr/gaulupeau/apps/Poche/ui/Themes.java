package fr.gaulupeau.apps.Poche.ui;

import android.app.Activity;
import androidx.annotation.StringRes;
import androidx.annotation.StyleRes;

import java.util.Map;
import java.util.WeakHashMap;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;

public class Themes {

    /** Stored instead of a theme name to switch between WHITE and BLACK with the system. */
    public static final String FOLLOW_SYSTEM = "SYSTEM";

    private static Theme theme;

    private static Map<Activity, Theme> appliedThemes = new WeakHashMap<>();

    static {
        init();
    }

    public static void init() {
        Themes.theme = App.getSettings().getTheme();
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
        appliedThemes.put(activity, theme);
    }

    public static void applyDialogTheme(Activity activity) {
        init();
        activity.setTheme(theme.getDialogResId());
        appliedThemes.put(activity, theme);
    }

    public static void checkTheme(Activity activity) {
        Theme appliedTheme = appliedThemes.get(activity);
        if(appliedTheme != theme) activity.recreate();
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
        );

        private int nameId;
        private int resId;
        private int noActionBarResId;
        private int dialogResId;

        Theme(@StringRes int nameId, @StyleRes int resId,
              @StyleRes int noActionBarResId, @StyleRes int dialogResId) {
            this.nameId = nameId;
            this.resId = resId;
            this.noActionBarResId = noActionBarResId;
            this.dialogResId = dialogResId;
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
