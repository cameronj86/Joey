package fr.gaulupeau.apps.Poche.data;

import android.app.AlarmManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.preference.PreferenceManager;
import android.text.TextUtils;
import android.util.Log;
import android.view.KeyEvent;

import androidx.core.util.Supplier;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.service.WallabagJobService;
import fr.gaulupeau.apps.Poche.ui.HttpSchemeHandlerActivity;
import fr.gaulupeau.apps.Poche.ui.Sortable;
import fr.gaulupeau.apps.Poche.stats.ReadingStat;
import fr.gaulupeau.apps.Poche.ui.Fonts;
import fr.gaulupeau.apps.Poche.ui.ReaderStyle;
import fr.gaulupeau.apps.Poche.ui.Themes;
import fr.gaulupeau.apps.Poche.ui.preferences.ConnectionWizardActivity;
import fr.gaulupeau.apps.Poche.stats.ReadingSource;

public class Settings {

    /** What an article row in a list shows. */
    public enum ListDisplay { TITLE, TEXT, IMAGE }

    private static final String TAG = Settings.class.getSimpleName();

    private static final String DB_FILENAME = "wallabag";

    private static final int PREFERENCES_VERSION = 100;

    private Context context;
    private SharedPreferences pref;

    public static boolean checkFirstRunInit(Context context) {
        Settings settings = App.getSettings();

        if(settings.isFirstRun()) {
            settings.setFirstRun(false);

            ConnectionWizardActivity.runWizard(context, false, false, true);

            return true;
        }

        return false;
    }

    public static void enableConnectivityChangeReceiver(Context context, boolean enable) {
        WallabagJobService.enable(context, enable);
    }

    // TODO: reuse in setHandleHttpScheme
    // be careful: this method only enables disabled by default components,
    // it won't disable enabled by default ones
    public static void enableComponent(Context context, Class<?> cls, boolean enable) {
        ComponentName componentName = new ComponentName(context, cls);
        context.getPackageManager().setComponentEnabledSetting(componentName, enable
                        ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                PackageManager.DONT_KILL_APP);
    }

    public Settings(Context context) {
        this.context = context.getApplicationContext();
        pref = PreferenceManager.getDefaultSharedPreferences(this.context);
    }

    public void initPreferences() {
        int prefVersion = getInt(R.string.pref_key_internal_preferencesVersion, -1);

        initNewLook(prefVersion);
        initNewReader();
        initSimpleSync();

        if(prefVersion == PREFERENCES_VERSION) { // preferences are up to date
            return;
        }

        SharedPreferences.Editor prefEditor = pref.edit();

        if(prefVersion == -1) { // preferences are not set
            PreferenceManager.setDefaultValues(context, R.xml.preferences, true);

            if(LegacySettingsHelper.migrateLegacySettings(context, prefEditor)) {
                setFirstRun(false);
                setConfigurationOk(false);
            } else { // preferences are not migrated -- set some default values
                boolean isOnyxDevice = Build.MANUFACTURER.equals("Onyx");
                boolean isEreader = isOnyxDevice || Build.MODEL.equals("NOOK");
                Themes.Theme theme = isEreader ? Themes.Theme.E_INK : null;
                prefEditor.putString(context.getString(R.string.pref_key_ui_theme),
                        theme != null ? theme.toString() : Themes.FOLLOW_SYSTEM);
                prefEditor.putBoolean(context.getString(R.string.pref_key_ui_onyxworkaround_enabled), isOnyxDevice);
            }

            if(!contains(R.string.pref_key_tts_speed)) {
                prefEditor.putFloat(context.getString(R.string.pref_key_tts_speed), 1);
            }
            if(!contains(R.string.pref_key_tts_pitch)) {
                prefEditor.putFloat(context.getString(R.string.pref_key_tts_pitch), 1);
            }
        } else if(prefVersion < 100) { // v1.*
            prefEditor.putBoolean(context.getString(R.string.pref_key_internal_firstRun), true);
            prefEditor.putBoolean(context.getString(R.string.pref_key_internal_configurationIsOk), false);
        }

        prefEditor.putInt(context.getString(R.string.pref_key_internal_preferencesVersion),
                PREFERENCES_VERSION);

        prefEditor.apply();
    }

    /** Moves installs that still have the old defaults to the new ones, once. */
    private void initNewLook(int prefVersion) {
        if (contains(R.string.pref_key_internal_newLook)) return;

        SharedPreferences.Editor prefEditor = pref.edit()
                .putBoolean(context.getString(R.string.pref_key_internal_newLook), true);
        if (prefVersion != -1) {
            if (Themes.Theme.LIGHT.toString().equals(getString(R.string.pref_key_ui_theme))) {
                prefEditor.putString(context.getString(R.string.pref_key_ui_theme), Themes.FOLLOW_SYSTEM);
            }
            prefEditor.putBoolean(
                    context.getString(R.string.pref_key_ui_article_textAlignment_justify), false);
        }
        prefEditor.apply();
    }

    /** Tap zones, swiping and keeping images for offline reading used to be off by default. */
    private void initNewReader() {
        if (contains(R.string.pref_key_internal_newReader)) return;

        pref.edit().putBoolean(context.getString(R.string.pref_key_internal_newReader), true)
                .putBoolean(context.getString(R.string.pref_key_ui_tapToScroll_enabled), true)
                .putBoolean(context.getString(R.string.pref_key_ui_swipeArticles), true)
                .putBoolean(context.getString(R.string.pref_key_imageCache_enabled), true)
                .apply();
    }

    /** @return after how many days read articles are deleted, 0 for never */
    public int getAutoDeleteDays() {
        return getInt(R.string.pref_key_autoDelete_days, 0);
    }

    /** Starts counting now, so that no article is deleted right away. */
    public void setAutoDeleteDays(int days) {
        pref.edit().putInt(context.getString(R.string.pref_key_autoDelete_days), days)
                .putLong(context.getString(R.string.pref_key_autoDelete_start), System.currentTimeMillis())
                .apply();
    }

    public long getAutoDeleteStart() {
        return getLong(R.string.pref_key_autoDelete_start, Long.MAX_VALUE / 2);
    }

    /** There is only one kind of sync now, so the options that made others aren't in the settings. */
    private void initSimpleSync() {
        if (contains(R.string.pref_key_internal_simpleSync)) return;

        pref.edit().putBoolean(context.getString(R.string.pref_key_internal_simpleSync), true)
                .putBoolean(context.getString(R.string.pref_key_sync_sweepingAfterFastSync_enabled), true)
                .putBoolean(context.getString(R.string.pref_key_autoSyncQueue_enabled), true)
                .putInt(context.getString(R.string.pref_key_autoSync_type), 0)
                .apply();
    }

    public SharedPreferences getSharedPreferences() {
        return pref;
    }

    public boolean contains(String key) {
        return pref.contains(key);
    }

    public boolean contains(int keyResourceID) {
        return contains(context.getString(keyResourceID));
    }

    public void remove(String key) {
        pref.edit().remove(key).apply();
    }

    public void remove(int keyResourceID) {
        remove(context.getString(keyResourceID));
    }

    public boolean getBoolean(String key, boolean defValue) {
        return pref.getBoolean(key, defValue);
    }

    public boolean getBoolean(int keyResourceID, boolean defValue) {
        return getBoolean(context.getString(keyResourceID), defValue);
    }

    public void setBoolean(String key, boolean value) {
        pref.edit().putBoolean(key, value).apply();
    }

    public void setBoolean(int keyResourceID, boolean value) {
        setBoolean(context.getString(keyResourceID), value);
    }

    public String getString(String key) {
        return getString(key, null);
    }

    public String getString(String key, String defValue) {
        return pref.getString(key, defValue);
    }

    public String getString(int keyResourceID) {
        return getString(keyResourceID, null);
    }

    public String getString(int keyResourceID, String defValue) {
        return getString(context.getString(keyResourceID), defValue);
    }

    public void setString(String key, String defValue) {
        pref.edit().putString(key, defValue).apply();
    }

    public void setString(int keyResourceID, String value) {
        setString(context.getString(keyResourceID), value);
    }

    public int getInt(String key, int defValue) {
        return pref.getInt(key, defValue);
    }

    public int getInt(int keyResourceID, int defValue) {
        return getInt(context.getString(keyResourceID), defValue);
    }

    public void setInt(String key, int value) {
        pref.edit().putInt(key, value).apply();
    }

    public void setInt(int keyResourceID, int value) {
        setInt(context.getString(keyResourceID), value);
    }

    public long getLong(String key, long defValue) {
        return pref.getLong(key, defValue);
    }

    public long getLong(int keyResourceID, long defValue) {
        return getLong(context.getString(keyResourceID), defValue);
    }

    public void setLong(String key, long value) {
        pref.edit().putLong(key, value).apply();
    }

    public void setLong(int keyResourceID, long value) {
        setLong(context.getString(keyResourceID), value);
    }

    public float getFloat(String key, float defValue) {
        return pref.getFloat(key, defValue);
    }

    public float getFloat(int keyResourceID, float defValue) {
        return getFloat(context.getString(keyResourceID), defValue);
    }

    public void setFloat(String key, float value) {
        pref.edit().putFloat(key, value).apply();
    }

    public void setFloat(int keyResourceID, float value) {
        setFloat(context.getString(keyResourceID), value);
    }

    public Set<String> getStringSet(String key, Set<String> defValues) {
        return pref.getStringSet(key, defValues);
    }

    public Set<String> getStringSet(int keyResourceID, Set<String> defValues) {
        return pref.getStringSet(context.getString(keyResourceID), defValues);
    }

    public Set<String> getStringSet(int keyResourceID, Supplier<Set<String>> defValueSupplier) {
        Set<String> set = getStringSet(keyResourceID, (Set<String>) null);
        return set != null ? set : defValueSupplier.get();
    }

    public void setStringSet(String key, Set<String> values) {
        pref.edit().putStringSet(key, values).apply();
    }

    public void setStringSet(int keyResourceID, Set<String> values) {
        setStringSet(context.getString(keyResourceID), values);
    }

    public String getUrl() {
        return getString(R.string.pref_key_connection_url);
    }

    public void setUrl(String url) {
        setString(R.string.pref_key_connection_url, url);
    }

    public String getUsername() {
        return getString(R.string.pref_key_connection_username);
    }

    public void setUsername(String username) {
        setString(R.string.pref_key_connection_username, username);
    }

    public String getPassword() {
        return getString(R.string.pref_key_connection_password);
    }

    public void setPassword(String password) {
        setString(R.string.pref_key_connection_password, password);
    }

    public String getApiClientID() {
        return getString(R.string.pref_key_connection_api_clientID);
    }

    public void setApiClientID(String apiClientID) {
        setString(R.string.pref_key_connection_api_clientID, apiClientID);
    }

    public String getApiClientSecret() {
        return getString(R.string.pref_key_connection_api_clientSecret);
    }

    public void setApiClientSecret(String apiClientSecret) {
        setString(R.string.pref_key_connection_api_clientSecret, apiClientSecret);
    }

    public String getApiRefreshToken() {
        return getString(R.string.pref_key_connection_api_refreshToken);
    }

    public void setApiRefreshToken(String apiRefreshToken) {
        setString(R.string.pref_key_connection_api_refreshToken, apiRefreshToken);
    }

    public String getApiAccessToken() {
        return getString(R.string.pref_key_connection_api_accessToken);
    }

    public void setApiAccessToken(String apiAccessToken) {
        setString(R.string.pref_key_connection_api_accessToken, apiAccessToken);
    }

    public Long getApiAccessTokenExpirationDate() {
        return contains(R.string.pref_key_connection_api_accessTokenExpirationDate)
                ? getLong(R.string.pref_key_connection_api_accessTokenExpirationDate, 0)
                : null;
    }

    public void setApiAccessTokenExpirationDate(Long timestamp) {
        if (timestamp == null) {
            remove(R.string.pref_key_connection_api_accessTokenExpirationDate);
        } else {
            setLong(R.string.pref_key_connection_api_accessTokenExpirationDate, timestamp);
        }
    }

    public String getHttpAuthUsername() {
        return getString(R.string.pref_key_connection_advanced_httpAuthUsername);
    }

    public void setHttpAuthUsername(String httpAuthUsername) {
        setString(R.string.pref_key_connection_advanced_httpAuthUsername, httpAuthUsername);
    }

    public String getHttpAuthPassword() {
        return getString(R.string.pref_key_connection_advanced_httpAuthPassword);
    }

    public void setHttpAuthPassword(String httpAuthPassword) {
        setString(R.string.pref_key_connection_advanced_httpAuthPassword, httpAuthPassword);
    }

    public int getArticleFontSize() {
        return getInt(R.string.pref_key_ui_article_fontSize, 100);
    }

    public void setArticleFontSize(int fontSize) {
        setInt(R.string.pref_key_ui_article_fontSize, fontSize);
    }

    public boolean isArticleTextAlignmentJustify() {
        return getBoolean(R.string.pref_key_ui_article_textAlignment_justify, false);
    }

    public void setArticleTextAlignmentJustify(boolean value) {
        setBoolean(R.string.pref_key_ui_article_textAlignment_justify, value);
    }

    public String getHandlePreformattedTextOption() {
        return getString(R.string.pref_key_ui_article_handlePreformattedText, "pre-overflow");
    }

    public void setHandlePreformattedTextOption(String value) {
        setString(R.string.pref_key_ui_article_handlePreformattedText, value);
    }

    public boolean isShowArticleAddedDialog() {
        return getBoolean(R.string.pref_key_ui_showArticleAddedDialog_enabled, true);
    }

    public void setShowArticleAddedDialog(boolean value) {
        setBoolean(R.string.pref_key_ui_showArticleAddedDialog_enabled, value);
    }

    public boolean isFullscreenArticleView() {
        return getBoolean(R.string.pref_key_ui_article_fullscreen, false);
    }

    public void setFullScreenArticleView(boolean value) {
        setBoolean(R.string.pref_key_ui_article_fullscreen, value);
    }

    public int getReadingSpeed() {
        return getInt(R.string.pref_key_ui_readingSpeed, 200);
    }

    public void setReadingSpeed(int readingSpeed) {
        setInt(R.string.pref_key_ui_readingSpeed, readingSpeed);
    }

    /** @return URI of the folder that reading histories are shared through, null if there is none */
    public String getReadingHistoryFolder() {
        return getString(R.string.pref_key_misc_readingHistory_folder);
    }

    public void setReadingHistoryFolder(String uri) {
        setString(R.string.pref_key_misc_readingHistory_folder, uri);
    }

    public ReadingSource getStatsSource() {
        String name = getString(R.string.pref_key_misc_readingHistory_source);
        for (ReadingSource source : ReadingSource.values()) {
            if (source.name().equals(name)) return source;
        }
        return ReadingSource.ALL;
    }

    public void setStatsSource(ReadingSource source) {
        setString(R.string.pref_key_misc_readingHistory_source, source.name());
    }

    public boolean isKeepScreenOn() {
        return getBoolean(R.string.pref_key_ui_keepScreenOn, false);
    }

    public void setKeepScreenOn(boolean keepScreenOn) {
        setBoolean(R.string.pref_key_ui_keepScreenOn, keepScreenOn);
    }

    public boolean getSwipeArticles() {
        return getBoolean(R.string.pref_key_ui_swipeArticles, true);
    }

    public void setSwipeArticles(boolean swipeArticles) {
        setBoolean(R.string.pref_key_ui_swipeArticles, swipeArticles);
    }

    public Sortable.SortOrder getListSortOrder() {
        String sortOrderParam = getString(R.string.pref_key_ui_lists_sortOrder);

        Sortable.SortOrder sortOrder = null;
        if(sortOrderParam != null) {
            try {
                sortOrder = Sortable.SortOrder.valueOf(sortOrderParam);
            } catch(IllegalArgumentException ignored) {}
        }

        return sortOrder != null ? sortOrder : Sortable.SortOrder.DESC;
    }

    public void setListSortOrder(Sortable.SortOrder sortOrder) {
        setString(R.string.pref_key_ui_lists_sortOrder, sortOrder.toString());
    }

    public ListDisplay getListDisplay() {
        try {
            return ListDisplay.valueOf(getString(R.string.pref_key_ui_lists_show, ""));
        } catch(IllegalArgumentException e) {
            return ListDisplay.IMAGE;
        }
    }

    public void setListDisplay(ListDisplay value) {
        setString(R.string.pref_key_ui_lists_show, value.toString());
    }

    public boolean isListImageFit() {
        return getBoolean(R.string.pref_key_ui_lists_imageFit, false);
    }

    public void setListImageFit(boolean value) {
        setBoolean(R.string.pref_key_ui_lists_imageFit, value);
    }

    public boolean isDoubleTapFavoriteEnabled() {
        return getBoolean(R.string.pref_key_ui_doubleTapFavorite, true);
    }

    public Fonts.Font getTitleFont() {
        return getEnum(R.string.pref_key_ui_titleFont, Fonts.Font.class, Fonts.Font.CASLON);
    }

    public Fonts.Font getBodyFont() {
        return getEnum(R.string.pref_key_ui_bodyFont, Fonts.Font.class, Fonts.Font.SOURCE_SERIF);
    }

    public void setBodyFont(Fonts.Font font) {
        setString(R.string.pref_key_ui_bodyFont, font.toString());
    }

    public ReaderStyle.Spacing getLineSpacing() {
        return getEnum(R.string.pref_key_ui_reader_spacing, ReaderStyle.Spacing.class, ReaderStyle.Spacing.NORMAL);
    }

    public void setLineSpacing(ReaderStyle.Spacing value) {
        setString(R.string.pref_key_ui_reader_spacing, value.toString());
    }

    public ReaderStyle.Margins getMargins() {
        return getEnum(R.string.pref_key_ui_reader_margins, ReaderStyle.Margins.class, ReaderStyle.Margins.NORMAL);
    }

    public void setMargins(ReaderStyle.Margins value) {
        setString(R.string.pref_key_ui_reader_margins, value.toString());
    }

    private <T extends Enum<T>> T getEnum(int keyResourceID, Class<T> type, T defaultValue) {
        try {
            return Enum.valueOf(type, getString(keyResourceID, ""));
        } catch(IllegalArgumentException e) {
            return defaultValue;
        }
    }

    /** @return the stat to show in the footer, or null for none */
    public ReadingStat getFooterStat(boolean first) {
        String key = context.getString(first
                ? R.string.pref_key_ui_reader_footerFirst : R.string.pref_key_ui_reader_footerSecond);
        String name = getString(key, (first
                ? ReadingStat.ARTICLES_TODAY : ReadingStat.ARTICLES_THIS_YEAR).toString());
        try {
            return ReadingStat.valueOf(name);
        } catch(IllegalArgumentException e) {
            return null;
        }
    }

    /** What the footer shows: 0 the first stat, 1 the second one, 2 the footer is hidden. */
    public int getFooterState() {
        return getInt(R.string.pref_key_ui_reader_footerState, 0);
    }

    public void setFooterState(int state) {
        setInt(R.string.pref_key_ui_reader_footerState, state);
    }

    public boolean isAutoReadEnabled() {
        return getBoolean(R.string.pref_key_ui_reader_autoRead, true);
    }

    /** @return the part of the screen a swipe has to cover to open another article */
    public float getSwipeDistance() {
        try {
            return Integer.parseInt(getString(R.string.pref_key_ui_reader_swipeDistance, "50")) / 100f;
        } catch(NumberFormatException e) {
            return 0.5f;
        }
    }

    /** @return one of the constants in Themes, or the name of an older theme */
    public String getThemeName() {
        String name = getString(R.string.pref_key_ui_theme);
        // from when these were the only two
        if (Themes.Theme.WHITE.toString().equals(name)) return Themes.DAY;
        if (Themes.Theme.BLACK.toString().equals(name)) return Themes.NIGHT;
        return name != null ? name : Themes.FOLLOW_SYSTEM;
    }

    public void setThemeName(String name) {
        setString(R.string.pref_key_ui_theme, name);
    }

    public String getCustomFontName() {
        return getString(R.string.pref_key_ui_customFont);
    }

    public void setCustomFontName(String name) {
        setString(R.string.pref_key_ui_customFont, name);
    }

    public Sortable.SortOrder getTagListSortOrder() {
        String sortOrderParam = getString(R.string.pref_key_ui_tagList_sortOrder);

        Sortable.SortOrder sortOrder = null;
        if(sortOrderParam != null) {
            try {
                sortOrder = Sortable.SortOrder.valueOf(sortOrderParam);
            } catch(IllegalArgumentException ignored) {}
        }

        return sortOrder != null ? sortOrder : Sortable.SortOrder.ASC;
    }

    public void setTagListSortOrder(Sortable.SortOrder sortOrder) {
        setString(R.string.pref_key_ui_tagList_sortOrder, sortOrder.toString());
    }

    public Themes.Theme getTheme() {
        String themeName = getThemeName();
        if (Themes.DAY.equals(themeName)) return getDayTheme();
        if (Themes.NIGHT.equals(themeName)) return getNightTheme();

        Themes.Theme theme = getEnum(R.string.pref_key_ui_theme, Themes.Theme.class, null);
        if(theme != null) return theme;

        int nightMode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return nightMode == Configuration.UI_MODE_NIGHT_YES
                ? getNightTheme() : getDayTheme();
    }

    public Themes.Theme getDayTheme() {
        return getEnum(R.string.pref_key_ui_dayTheme, Themes.Theme.class, Themes.Theme.WHITE);
    }

    public void setDayTheme(Themes.Theme theme) {
        setString(R.string.pref_key_ui_dayTheme, theme.toString());
    }

    public Themes.Theme getNightTheme() {
        return getEnum(R.string.pref_key_ui_nightTheme, Themes.Theme.class, Themes.Theme.BLACK);
    }

    public void setNightTheme(Themes.Theme theme) {
        setString(R.string.pref_key_ui_nightTheme, theme.toString());
    }

    public boolean isAccentEnabled() {
        return getBoolean(R.string.pref_key_ui_accent_enabled, false);
    }

    public void setAccentEnabled(boolean value) {
        setBoolean(R.string.pref_key_ui_accent_enabled, value);
    }

    public Themes.Accent getAccent() {
        return getEnum(R.string.pref_key_ui_accent, Themes.Accent.class, Themes.Accent.GOLD);
    }

    public void setAccent(Themes.Accent accent) {
        setString(R.string.pref_key_ui_accent, accent.toString());
    }

    public void setTheme(Themes.Theme theme) {
        setString(R.string.pref_key_ui_theme, theme.toString());
    }

    public boolean isVolumeButtonsScrollingEnabled() {
        return getBoolean(R.string.pref_key_ui_volumeButtonsScrolling_enabled, false);
    }

    public void setVolumeButtonsScrollingEnabled(boolean value) {
        setBoolean(R.string.pref_key_ui_volumeButtonsScrolling_enabled, value);
    }

    public boolean isPreviewImageEnabled() {
        return getBoolean(R.string.pref_key_ui_previewImage_enabled, true);
    }

    public void setPreviewImageEnabled(boolean value) {
        setBoolean(R.string.pref_key_ui_previewImage_enabled, value);
    }

    public boolean isAnnotationsEnabled() {
        return getBoolean(R.string.pref_key_ui_annotations_enabled, false);
    }

    public void setAnnotationsEnabled(boolean value) {
        setBoolean(R.string.pref_key_ui_annotations_enabled, value);
    }

    public boolean isOnyxWorkaroundEnabled() {
        return getBoolean(R.string.pref_key_ui_onyxworkaround_enabled, false);
    }

    public void setOnyxWorkaroundEnabled(boolean value) {
        setBoolean(R.string.pref_key_ui_onyxworkaround_enabled, value);
    }

    public boolean isMathRenderingEnabled() {
        return getBoolean(R.string.pref_key_ui_mathRendering_enabled, false);
    }

    public void setMathRenderingEnabled(boolean value) {
        setBoolean(R.string.pref_key_ui_mathRendering_enabled, value);
    }

    public Set<String> getMathRenderingDelimiters() {
        return getStringSet(R.string.pref_key_ui_mathRendering_delimiters, () ->
                new HashSet<>(Arrays.asList(context.getResources().getStringArray(
                        R.array.pref_option_mathRendering_delimiters_defaultValues))));
    }

    public void setMathRenderingDelimiters(Set<String> values) {
        setStringSet(R.string.pref_key_ui_mathRendering_delimiters, values);
    }

    public boolean isTapToScrollEnabled() {
        return getBoolean(R.string.pref_key_ui_tapToScroll_enabled, true);
    }

    public void setTapToScrollEnabled(boolean value) {
        setBoolean(R.string.pref_key_ui_tapToScroll_enabled, value);
    }

    public float getScreenScrollingPercent() {
        return getFloat(R.string.pref_key_ui_screenScrolling_percent, 95);
    }

    public void setScreenScrollingPercent(float percent) {
        setFloat(R.string.pref_key_ui_screenScrolling_percent, percent);
    }

    public boolean isScreenScrollingSmooth() {
        return getBoolean(R.string.pref_key_ui_screenScrolling_smooth, true);
    }

    public void setScreenScrollingSmooth(boolean value) {
        setBoolean(R.string.pref_key_ui_screenScrolling_smooth, value);
    }

    public boolean isDisableTouchEnabled() {
        return getBoolean(R.string.pref_key_ui_disableTouch_enabled, false);
    }

    public void setDisableTouchEnabled(boolean value) {
        setBoolean(R.string.pref_key_ui_disableTouch_enabled, value);
    }

    public boolean isDisableTouchLastState() {
        return getBoolean(R.string.pref_key_ui_disableTouch_lastState, false);
    }

    public void setDisableTouchLastState(boolean value) {
        setBoolean(R.string.pref_key_ui_disableTouch_lastState, value);
    }

    public int getDisableTouchKeyCode() {
        return getInt(R.string.pref_key_ui_disableTouch_keyCode, KeyEvent.KEYCODE_CAMERA);
    }

    public void setDisableTouchKeyCode(int keyCode) {
        setInt(R.string.pref_key_ui_disableTouch_keyCode, keyCode);
    }

    public int getScrolledOverBottom() {
        return getInt(R.string.pref_key_ui_scrollOverBottom, 3);
    }

    public void setScrolledOverBottom(int scrolls) {
        setInt(R.string.pref_key_ui_scrollOverBottom, scrolls);
    }

    public int getTtsFastForwardTime() {
        return getInt(R.string.pref_key_tts_fastForwardTime, 30);
    }

    public void setTtsFastForwardTime(int value) {
        setInt(R.string.pref_key_tts_fastForwardTime, value);
    }

    public int getTtsRewindTime() {
        return getInt(R.string.pref_key_tts_rewindTime, 10);
    }

    public void setTtsRewindTime(int value) {
        setInt(R.string.pref_key_tts_rewindTime, value);
    }

    public boolean isTtsNextButtonIsFastForward() {
        return getBoolean(R.string.pref_key_tts_nextButtonIsFastForward, true);
    }

    public void setTtsNextButtonIsFastForward(boolean value) {
        setBoolean(R.string.pref_key_tts_nextButtonIsFastForward, value);
    }

    public boolean isTtsPreviousButtonIsRewind() {
        return getBoolean(R.string.pref_key_tts_previousButtonIsRewind, true);
    }

    public void setTtsPreviousButtonIsRewind(boolean value) {
        setBoolean(R.string.pref_key_tts_previousButtonIsRewind, value);
    }

    public boolean isTtsUsePreviewAsAlbumArt() {
        return getBoolean(R.string.pref_key_tts_usePreviewAsAlbumArt, true);
    }

    public void setTtsUsePreviewAsAlbumArt(boolean value) {
        setBoolean(R.string.pref_key_tts_usePreviewAsAlbumArt, value);
    }

    public boolean isTtsVisible() {
        return getBoolean(R.string.pref_key_tts_visible, false);
    }

    public void setTtsVisible(boolean value) {
        setBoolean(R.string.pref_key_tts_visible, value);
    }

    public boolean isTtsOptionsVisible() {
        return getBoolean(R.string.pref_key_tts_optionsVisible, false);
    }

    public void setTtsOptionsVisible(boolean value) {
        setBoolean(R.string.pref_key_tts_optionsVisible, value);
    }

    public float getTtsSpeed() {
        return getFloat(R.string.pref_key_tts_speed, 1);
    }

    public void setTtsSpeed(float speed) {
        setFloat(R.string.pref_key_tts_speed, speed);
    }

    public float getTtsPitch() {
        return getFloat(R.string.pref_key_tts_pitch, 1);
    }

    public void setTtsPitch(float pitch) {
        setFloat(R.string.pref_key_tts_pitch, pitch);
    }

    public String getTtsEngine() {
        return getString(R.string.pref_key_tts_engine, "");
    }

    public void setTtsEngine(String engine) {
        setString(R.string.pref_key_tts_engine, engine);
    }

    public String getTtsVoice() {
        return getString(R.string.pref_key_tts_voice, "");
    }

    public void setTtsVoice(String voice) {
        setString(R.string.pref_key_tts_voice, voice);
    }

    public String getTtsLanguageVoice(String language) {
        return getString(context.getString(R.string.pref_key_tts_languageVoice_prefix) + language, "");
    }

    public void setTtsLanguageVoice(String language, String voice) {
        setString(context.getString(R.string.pref_key_tts_languageVoice_prefix) + language, voice);
    }

    public boolean isTtsAutoplayNext() {
        return getBoolean(R.string.pref_key_tts_autoplayNext, false);
    }

    public void setTtsAutoplayNext(boolean value) {
        setBoolean(R.string.pref_key_tts_autoplayNext, value);
    }

    public boolean isSweepingAfterFastSyncEnabled() {
        return getBoolean(R.string.pref_key_sync_sweepingAfterFastSync_enabled, false);
    }

    public void setSweepingAfterFastSyncEnabled(boolean value) {
        setBoolean(R.string.pref_key_sync_sweepingAfterFastSync_enabled, value);
    }

    public boolean isAutoSyncOnStartupEnabled() {
        return getBoolean(R.string.pref_key_autoSync_onStartup_enabled, true);
    }

    public void setAutoSyncOnStartupEnabled(boolean value) {
        setBoolean(R.string.pref_key_autoSync_onStartup_enabled, value);
    }

    public boolean isAutoSyncEnabled() {
        return getBoolean(R.string.pref_key_autoSync_enabled, false);
    }

    public void setAutoSyncEnabled(boolean value) {
        setBoolean(R.string.pref_key_autoSync_enabled, value);
    }

    public long getAutoSyncInterval() {
        return getLong(R.string.pref_key_autoSync_interval, AlarmManager.INTERVAL_DAY);
    }

    public void setAutoSyncInterval(long interval) {
        setLong(R.string.pref_key_autoSync_interval, interval);
    }

    public int getAutoSyncType() {
        return getInt(R.string.pref_key_autoSync_type, 0);
    }

    public void setAutoSyncType(int type) {
        setInt(R.string.pref_key_autoSync_type, type);
    }

    public boolean isAutoSyncQueueEnabled() {
        return getBoolean(R.string.pref_key_autoSyncQueue_enabled, false);
    }

    public void setAutoSyncQueueEnabled(boolean value) {
        setBoolean(R.string.pref_key_autoSyncQueue_enabled, value);
    }

    public boolean isImageCacheEnabled() {
        return getBoolean(R.string.pref_key_imageCache_enabled, true);
    }

    public void setImageCacheEnabled(boolean value) {
        setBoolean(R.string.pref_key_imageCache_enabled, value);
    }

    public String getDbPath() {
        return getString(R.string.pref_key_storage_dbPath);
    }

    public void setDbPath(String dbPath) {
        setString(R.string.pref_key_storage_dbPath, dbPath);
    }

    public boolean isAddTitleToSharedTextEnabled() {
        return getBoolean(R.string.pref_key_misc_addTitleToSharedText_enabled, true);
    }

    public void setAddTitleToSharedTextEnabled(boolean value) {
        setBoolean(R.string.pref_key_misc_addTitleToSharedText_enabled, value);
    }

    public boolean isAppendWallabagMentionEnabled() {
        return getBoolean(R.string.pref_key_misc_appendWallabagMention_enabled, true);
    }

    public void setAppendWallabagMentionEnabled(boolean value) {
        setBoolean(R.string.pref_key_misc_appendWallabagMention_enabled, value);
    }

    public boolean isFtsIcuTokenizerEnabled() {
        return getBoolean(R.string.pref_key_misc_ftsIcuTokenizer_enabled, false);
    }

    public void setFtsIcuTokenizerEnabled(boolean value) {
        setBoolean(R.string.pref_key_misc_ftsIcuTokenizer_enabled, value);
    }

    public boolean isFirstRun() {
        return getBoolean(R.string.pref_key_internal_firstRun, true);
    }

    public void setFirstRun(boolean value) {
        setBoolean(R.string.pref_key_internal_firstRun, value);
    }

    public boolean isConfigurationOk() {
        return getBoolean(R.string.pref_key_internal_configurationIsOk, false);
    }

    public void setConfigurationOk(boolean ok) {
        setBoolean(R.string.pref_key_internal_configurationIsOk, ok);
    }

    public boolean isConfigurationErrorShown() {
        return getBoolean(R.string.pref_key_internal_configurationErrorShown, false);
    }

    public void setConfigurationErrorShown(boolean value) {
        setBoolean(R.string.pref_key_internal_configurationErrorShown, value);
    }

    public boolean isFirstSyncDone() {
        return getBoolean(R.string.pref_key_internal_firstSyncDone, false);
    }

    public void setFirstSyncDone(boolean value) {
        setBoolean(R.string.pref_key_internal_firstSyncDone, value);
    }

    public boolean isOfflineQueuePending() {
        return getBoolean(R.string.pref_key_internal_offlineQueue_pending, false);
    }

    public void setOfflineQueuePending(boolean value) {
        setBoolean(R.string.pref_key_internal_offlineQueue_pending, value);
    }

    public long getLatestUpdatedItemTimestamp() {
        return getLong(R.string.pref_key_internal_update_latestUpdatedItemTimestamp, 0);
    }

    public void setLatestUpdatedItemTimestamp(long timestamp) {
        setLong(R.string.pref_key_internal_update_latestUpdatedItemTimestamp, timestamp);
    }

    public long getLatestUpdateRunTimestamp() {
        return getLong(R.string.pref_key_internal_update_latestUpdateRunTimestamp, 0);
    }

    public void setLatestUpdateRunTimestamp(long timestamp) {
        setLong(R.string.pref_key_internal_update_latestUpdateRunTimestamp, timestamp);
    }

    public String getDbPathForDbHelper() {
        String dbPath = getDbPath();
        return (TextUtils.isEmpty(dbPath) ? "" : (dbPath + "/")) + DB_FILENAME;
    }

    private String getFullDbPath(String dbPath) {
        // empty path == internal storage
        if(TextUtils.isEmpty(dbPath)) {
            return context.getDatabasePath(DB_FILENAME).getAbsolutePath();
        }

        return dbPath + "/" + DB_FILENAME;
    }

    public boolean moveDb(String dstPath) {
        String srcPath = getFullDbPath(getDbPath());
        dstPath = getFullDbPath(dstPath);
        Log.d(TAG, "moveDb() srcPath: " + srcPath);
        Log.d(TAG, "moveDb() dstPath: " + dstPath);

        String[] filesEndings = new String[] {"", "-shm", "-wal"};

        for(String ending: filesEndings) {
            Log.d(TAG, "moveDb() moving file with ending: " + ending);
            StorageHelper.CopyFileResult result
                    = StorageHelper.copyFile(srcPath + ending, dstPath + ending);
            Log.d(TAG, "moveDb() result: " + result);

            if(result != StorageHelper.CopyFileResult.OK
                    && result != StorageHelper.CopyFileResult.SRC_DOES_NOT_EXIST) {
                return false;
            }
        }

        for(String ending: filesEndings) {
            Log.d(TAG, "moveDb() deleting file with ending: " + ending);
            boolean result = StorageHelper.deleteFile(srcPath + ending);
            Log.d(TAG, "moveDb() deleted: " + result);
        }

        return true;
    }

    public boolean isHandlingHttpScheme() {
        return context.getPackageManager()
                .getComponentEnabledSetting(getHttpSchemeHandlingComponent())
                == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
    }

    public void setHandleHttpScheme(boolean handleHttpScheme) {
        if(handleHttpScheme == isHandlingHttpScheme()) return;

        int flag = (handleHttpScheme ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                : PackageManager.COMPONENT_ENABLED_STATE_DISABLED);

        context.getPackageManager().setComponentEnabledSetting(
                getHttpSchemeHandlingComponent(), flag, PackageManager.DONT_KILL_APP);
    }

    private ComponentName getHttpSchemeHandlingComponent() {
        return new ComponentName(context, HttpSchemeHandlerActivity.class);
    }

}
