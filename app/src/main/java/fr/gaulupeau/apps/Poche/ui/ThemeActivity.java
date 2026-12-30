package fr.gaulupeau.apps.Poche.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.Settings;

/** The settings page for the day theme, the night theme and the accent color. */
public class ThemeActivity extends BaseActionBarActivity {

    private static final String[] MODES = {Themes.FOLLOW_SYSTEM, Themes.DAY, Themes.NIGHT};
    private static final int[] MODE_NAMES
            = {R.string.themeName_system, R.string.theme_alwaysDay, R.string.theme_alwaysNight};
    private static final int COLUMNS = 4;

    private final Settings settings = App.getSettings();
    private final Map<Themes.Theme, View> swatches = new EnumMap<>(Themes.Theme.class);
    private final Map<Themes.Accent, View> dots = new EnumMap<>(Themes.Accent.class);
    private boolean updating;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_theme);

        TabLayout modes = findViewById(R.id.theme_mode);
        for (int name : MODE_NAMES) modes.addTab(modes.newTab().setText(name), false);
        modes.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (updating) return;
                settings.setThemeName(MODES[tab.getPosition()]);
                onChanged();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });

        addSwatches(R.id.theme_day, false);
        addSwatches(R.id.theme_night, true);
        addAccents();
        findViewById(R.id.theme_older).setOnClickListener(v -> showOlderThemes());
        update();
    }

    private void addSwatches(int containerId, boolean night) {
        LinearLayout container = findViewById(containerId), row = null;
        for (Themes.Theme theme : Themes.Theme.values()) {
            if (!theme.isNew() || theme.isNight() != night) continue;

            if (row == null || row.getChildCount() == COLUMNS) {
                row = new LinearLayout(this);
                row.setBaselineAligned(false);
                container.addView(row);
            }
            View view = LayoutInflater.from(this).inflate(R.layout.theme_swatch, row, false);
            Context context = Themes.wrap(this, theme, null);
            float dp = getResources().getDisplayMetrics().density;

            GradientDrawable page = new GradientDrawable();
            page.setCornerRadius(10 * dp);
            page.setColor(getColor(context, android.R.attr.colorBackground));
            page.setStroke(Math.round(dp), getColor(context, R.attr.colorLine));
            view.findViewById(R.id.theme_swatch_page).setBackground(page);

            TextView text = view.findViewById(R.id.theme_swatch_text);
            text.setTextColor(getColor(context, android.R.attr.textColorPrimary));
            text.setTypeface(Fonts.getTitleTypeface(this));
            view.findViewById(R.id.theme_swatch_bar).setBackgroundColor(
                    getColor(context, R.attr.colorHighlight));
            view.<TextView>findViewById(R.id.theme_swatch_name).setText(theme.getNameId());

            view.setOnClickListener(v -> {
                if (night) settings.setNightTheme(theme);
                else settings.setDayTheme(theme);

                // tapping one that wouldn't show means that it's wanted now, except with the system
                if (!Themes.FOLLOW_SYSTEM.equals(settings.getThemeName())) {
                    settings.setThemeName(night ? Themes.NIGHT : Themes.DAY);
                }
                onChanged();
            });
            swatches.put(theme, view);
            row.addView(view);
        }
    }

    private void addAccents() {
        SwitchCompat enabled = findViewById(R.id.theme_accent_enabled);
        enabled.setOnCheckedChangeListener((button, checked) -> {
            if (updating) return;
            settings.setAccentEnabled(checked);
            onChanged();
        });

        ViewGroup container = findViewById(R.id.theme_accents);
        int size = Math.round(48 * getResources().getDisplayMetrics().density);
        for (Themes.Accent accent : Themes.Accent.values()) {
            ImageView view = new ImageView(this);
            view.setLayoutParams(new LinearLayout.LayoutParams(size, size));
            view.setScaleType(ImageView.ScaleType.CENTER);
            view.setImageResource(R.drawable.ic_dot);
            view.setImageTintList(ColorStateList.valueOf(getColor(
                    Themes.wrap(this, Themes.getCurrentTheme(), accent), R.attr.colorHighlight)));
            view.setBackgroundResource(R.drawable.bg_choice);
            view.setContentDescription(getString(accent.nameId));
            view.setOnClickListener(v -> {
                settings.setAccent(accent);
                settings.setAccentEnabled(true);
                onChanged();
            });
            dots.put(accent, view);
            container.addView(view);
        }
    }

    private void showOlderThemes() {
        List<Themes.Theme> themes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Themes.Theme theme : Themes.Theme.values()) {
            if (theme.isNew()) continue;
            themes.add(theme);
            names.add(getString(theme.getNameId()));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.theme_older)
                .setSingleChoiceItems(names.toArray(new String[0]), themes.indexOf(settings.getTheme()),
                        (dialog, which) -> {
                            dialog.dismiss();
                            settings.setTheme(themes.get(which));
                            onChanged();
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void onChanged() {
        update();
        Themes.init();
        Themes.checkTheme(this);
    }

    private void update() {
        updating = true;
        TabLayout modes = findViewById(R.id.theme_mode);
        int mode = -1;
        for (int i = 0; i < MODES.length; i++) {
            if (MODES[i].equals(settings.getThemeName())) mode = i;
        }
        modes.selectTab(mode == -1 ? null : modes.getTabAt(mode));

        for (Map.Entry<Themes.Theme, View> entry : swatches.entrySet()) {
            Themes.Theme theme = entry.getKey();
            entry.getValue().setSelected(
                    theme == (theme.isNight() ? settings.getNightTheme() : settings.getDayTheme()));
        }

        boolean accentEnabled = settings.isAccentEnabled();
        this.<SwitchCompat>findViewById(R.id.theme_accent_enabled).setChecked(accentEnabled);
        for (Map.Entry<Themes.Accent, View> entry : dots.entrySet()) {
            entry.getValue().setSelected(accentEnabled && entry.getKey() == settings.getAccent());
            entry.getValue().setAlpha(accentEnabled ? 1 : 0.45f);
        }

        this.<TextView>findViewById(R.id.theme_older_name).setText(
                mode == -1 ? settings.getTheme().getNameId() : R.string.theme_older_desc);
        updating = false;
    }

    private static int getColor(Context context, int attribute) {
        return MaterialColors.getColor(context, attribute, Color.GRAY);
    }

    /** For the entry in the settings. */
    public static String getSummary(Context context) {
        Settings settings = App.getSettings();
        if (!Themes.FOLLOW_SYSTEM.equals(settings.getThemeName())) {
            return context.getString(settings.getTheme().getNameId());
        }
        return context.getString(R.string.theme_summary_system,
                context.getString(settings.getDayTheme().getNameId()),
                context.getString(settings.getNightTheme().getNameId()));
    }

}
