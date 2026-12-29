package fr.gaulupeau.apps.Poche.ui;

import android.view.View;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.tabs.TabLayout;

import java.util.List;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.Settings;

/** The reader's layout settings. Each change shows in the article at once. */
class ReaderPanel {

    interface Listener {
        void onStyleChanged();

        void onSizeChanged(int size);

        void onThemeChanged();
    }

    private interface ChoiceListener {
        void onChosen(int index);
    }

    private static final int MIN_SIZE = 60;
    private static final int MAX_SIZE = 200;
    private static final int SIZE_STEP = 5;

    private static final String[] THEMES
            = {Themes.FOLLOW_SYSTEM, Themes.Theme.WHITE.toString(), Themes.Theme.BLACK.toString()};

    private final View view;
    private final Listener listener;
    private final Settings settings = App.getSettings();

    ReaderPanel(View view, Listener listener) {
        this.view = view;
        this.listener = listener;

        initFont();
        initSize();
        initChoice(R.id.reader_panel_spacing, settings.getLineSpacing().ordinal(), index -> {
            settings.setLineSpacing(ReaderStyle.Spacing.values()[index]);
            listener.onStyleChanged();
        }, R.string.reader_spacing_tight, R.string.reader_spacing_normal, R.string.reader_spacing_loose);
        initChoice(R.id.reader_panel_margins, settings.getMargins().ordinal(), index -> {
            settings.setMargins(ReaderStyle.Margins.values()[index]);
            listener.onStyleChanged();
        }, R.string.reader_margins_narrow, R.string.reader_margins_normal, R.string.reader_margins_wide);
        initChoice(R.id.reader_panel_theme, getThemeIndex(), index -> {
            settings.setThemeName(THEMES[index]);
            Themes.init();
            listener.onThemeChanged();
        }, R.string.reader_theme_system, R.string.reader_theme_day, R.string.reader_theme_night);
    }

    private void initFont() {
        TextView fontView = view.findViewById(R.id.reader_panel_font);
        fontView.setText(Fonts.getName(view.getContext(), settings.getBodyFont()));
        fontView.setOnClickListener(v -> {
            List<Fonts.Font> fonts = Fonts.getBodyFonts();
            String[] names = new String[fonts.size()];
            for (int i = 0; i < names.length; i++) {
                names[i] = Fonts.getName(view.getContext(), fonts.get(i));
            }

            new AlertDialog.Builder(view.getContext())
                    .setTitle(R.string.reader_font)
                    .setSingleChoiceItems(names, fonts.indexOf(settings.getBodyFont()), (dialog, which) -> {
                        settings.setBodyFont(fonts.get(which));
                        fontView.setText(names[which]);
                        listener.onStyleChanged();
                        dialog.dismiss();
                    })
                    .show();
        });
    }

    private void initSize() {
        SeekBar seekBar = view.findViewById(R.id.reader_panel_size);
        TextView valueView = view.findViewById(R.id.reader_panel_sizeValue);

        int size = settings.getArticleFontSize();
        seekBar.setMax((MAX_SIZE - MIN_SIZE) / SIZE_STEP);
        seekBar.setProgress((size - MIN_SIZE) / SIZE_STEP);
        valueView.setText(getSizeText(size));

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;

                int size = MIN_SIZE + progress * SIZE_STEP;
                valueView.setText(getSizeText(size));
                listener.onSizeChanged(size);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    private String getSizeText(int size) {
        return view.getContext().getString(R.string.reader_progressDone, size);
    }

    /** @return -1 for the other themes */
    private int getThemeIndex() {
        for (int i = 0; i < THEMES.length; i++) {
            if (THEMES[i].equals(settings.getThemeName())) return i;
        }
        return -1;
    }

    private void initChoice(int viewId, int selected, ChoiceListener listener, int... options) {
        TabLayout tabLayout = view.findViewById(viewId);
        for (int i = 0; i < options.length; i++) {
            tabLayout.addTab(tabLayout.newTab().setText(options[i]), i == selected);
        }
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                listener.onChosen(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

}
