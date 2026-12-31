package fr.gaulupeau.apps.Poche.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.tabs.TabLayout;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.Settings;

/** What article rows show, and which articles come first. Each choice applies at once. */
class DisplayOptionsDialog {

    interface SortListener {
        void onSortOrderChanged(Sortable.SortOrder sortOrder);
    }

    interface ReadingTimeListener {
        void onReadingTimeChanged(ArticleListFragment.ReadingTime readingTime);
    }

    interface ErrorsListener {
        void onWithErrorsChanged(boolean withErrors);
    }

    private interface ChoiceListener {
        void onChosen(int index);
    }

    private DisplayOptionsDialog() {}

    static void show(Context context, Sortable.SortOrder sortOrder,
                     ArticleListFragment.ReadingTime readingTime, SortListener sortListener,
                     ReadingTimeListener readingTimeListener,
                     boolean withErrors, ErrorsListener errorsListener, Runnable rowsChanged) {
        ScrollView scrollView = new ScrollView(context);
        scrollView.addView(createContent(context, sortOrder, readingTime,
                sortListener, readingTimeListener, withErrors, errorsListener, rowsChanged));

        new AlertDialog.Builder(context)
                .setView(scrollView)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    static View createContent(Context context, Sortable.SortOrder sortOrder,
                              ArticleListFragment.ReadingTime readingTime, SortListener sortListener,
                              ReadingTimeListener readingTimeListener,
                              boolean withErrors, ErrorsListener errorsListener, Runnable rowsChanged) {
        Settings settings = App.getSettings();

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(20 * context.getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding / 2, padding, 0);

        View[] imageViews = new View[2];
        addChoice(content, R.string.display_show, settings.getListDisplay().ordinal(), index -> {
            Settings.ListDisplay display = Settings.ListDisplay.values()[index];
            settings.setListDisplay(display);
            setVisible(imageViews, display == Settings.ListDisplay.IMAGE);
            rowsChanged.run();
        }, R.string.display_show_title, R.string.display_show_text, R.string.display_show_image);

        int imageIndex = content.getChildCount();
        addChoice(content, R.string.display_image, settings.isListImageFit() ? 1 : 0, index -> {
            settings.setListImageFit(index == 1);
            rowsChanged.run();
        }, R.string.display_image_crop, R.string.display_image_fit);
        imageViews[0] = content.getChildAt(imageIndex);
        imageViews[1] = content.getChildAt(imageIndex + 1);
        setVisible(imageViews, settings.getListDisplay() == Settings.ListDisplay.IMAGE);

        addChoice(content, R.string.display_time, readingTime.ordinal(), index -> readingTimeListener
                        .onReadingTimeChanged(ArticleListFragment.ReadingTime.values()[index]),
                R.string.display_time_any, R.string.display_time_short,
                R.string.display_time_medium, R.string.display_time_long);

        addChoice(content, R.string.display_articles, withErrors ? 1 : 0,
                index -> errorsListener.onWithErrorsChanged(index == 1),
                R.string.display_articles_all, R.string.display_articles_errors);

        addChoice(content, R.string.display_sort, sortOrder.ordinal(), index -> sortListener
                        .onSortOrderChanged(Sortable.SortOrder.values()[index]),
                R.string.display_sort_newest, R.string.display_sort_oldest,
                R.string.display_sort_shortest);

        return content;
    }

    private static void setVisible(View[] views, boolean visible) {
        for (View view : views) view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private static void addChoice(ViewGroup parent, @StringRes int label, int selected,
                                  ChoiceListener listener, @StringRes int... options) {
        Context context = parent.getContext();
        int margin = Math.round(8 * context.getResources().getDisplayMetrics().density);

        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextSize(14);
        labelView.setTextColor(MaterialColors.getColor(parent.getContext(), R.attr.colorMuted, 0xff888888));
        labelView.setPadding(0, margin * 2, 0, margin);
        parent.addView(labelView);

        TabLayout tabLayout = (TabLayout) LayoutInflater.from(context)
                .inflate(R.layout.view_segments, parent, false);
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
        parent.addView(tabLayout);
    }

}
