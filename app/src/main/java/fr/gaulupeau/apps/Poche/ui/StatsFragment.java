package fr.gaulupeau.apps.Poche.ui;

import android.content.res.Resources;
import android.net.Uri;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.util.Consumer;
import androidx.fragment.app.Fragment;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.tabs.TabLayout;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.stats.ReadingLog;
import fr.gaulupeau.apps.Poche.stats.ReadingSource;
import fr.gaulupeau.apps.Poche.stats.SharedFolder;
import fr.gaulupeau.apps.Poche.stats.StatsReport;
import fr.gaulupeau.apps.Poche.stats.StatsReport.Count;
import fr.gaulupeau.apps.Poche.stats.StatsReport.Period;

/** What was read in a week, a month or a year. */
public class StatsFragment extends Fragment {

    private static final int WORDS_PER_BOOK = 90_000;
    private static final String STATE_PERIOD = "period";
    private static final String STATE_SOURCE = "source";
    private static final String STATE_OFFSET = "offset";

    private Period period = Period.WEEK;
    private ReadingSource source = ReadingSource.JOEY;
    private int offset;
    private int loadCount;

    private final ActivityResultLauncher<Uri> folderPicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(), uri -> {
                if (uri != null) ReadingLog.getInstance().setSharedFolder(uri, this::refresh);
            });

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null) {
            period = Period.values()[savedInstanceState.getInt(STATE_PERIOD)];
            source = ReadingSource.values()[savedInstanceState.getInt(STATE_SOURCE)];
            offset = savedInstanceState.getInt(STATE_OFFSET);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_PERIOD, period.ordinal());
        outState.putInt(STATE_SOURCE, source.ordinal());
        outState.putInt(STATE_OFFSET, offset);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_stats, container, false);

        TabLayout tabs = view.findViewById(R.id.stats_period);
        int[] titles = {R.string.stats_week, R.string.stats_month, R.string.stats_year};
        for (Period p : Period.values()) {
            tabs.addTab(tabs.newTab().setText(titles[p.ordinal()]), p == period);
        }
        onSelected(tabs, position -> period = Period.values()[position]);

        TabLayout sources = view.findViewById(R.id.stats_source);
        int[] names = {R.string.stats_sourceJoey, R.string.stats_sourceFeedFlow, R.string.stats_sourceAll};
        for (ReadingSource s : ReadingSource.values()) {
            sources.addTab(sources.newTab().setText(names[s.ordinal()]), s == source);
        }
        // the other history can be shorter, so this goes back to the current period too
        onSelected(sources, position -> source = ReadingSource.values()[position]);

        view.findViewById(R.id.stats_shareChoose).setOnClickListener(v -> folderPicker.launch(null));
        view.findViewById(R.id.stats_shareStop).setOnClickListener(
                v -> ReadingLog.getInstance().setSharedFolder(null, this::refresh));
        view.findViewById(R.id.stats_earlier).setOnClickListener(v -> move(-1));
        view.findViewById(R.id.stats_later).setOnClickListener(v -> move(1));

        return view;
    }

    private void onSelected(TabLayout tabs, Consumer<Integer> action) {
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                action.accept(tab.getPosition());
                offset = 0;
                refresh();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void move(int direction) {
        offset += direction;
        refresh();
    }

    /** The page is kept when another one is opened, but it always opens with this week in Joey. */
    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden || getView() == null) return;

        offset = 0;
        this.<TabLayout>find(R.id.stats_period).getTabAt(Period.WEEK.ordinal()).select();
        this.<TabLayout>find(R.id.stats_source).getTabAt(ReadingSource.JOEY.ordinal()).select();
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        int load = ++loadCount;
        ReadingLog.getInstance().getStats(source, period, offset, stats -> {
            if (load == loadCount && isAdded() && getView() != null) show(stats);
        });
    }

    private void show(ReadingLog.Stats stats) {
        StatsReport report = stats.report;
        text(R.id.stats_title).setText(getTitle(report));
        setEnabled(R.id.stats_earlier, report.hasEarlier);
        setEnabled(R.id.stats_later, report.hasLater);

        setVisible(R.id.stats_source, stats.sharedStatus != null);
        showSharing(stats.sharedStatus);

        setVisible(R.id.stats_empty, report.since == 0);
        text(R.id.stats_empty).setText(stats.source == ReadingSource.FEEDFLOW
                ? R.string.stats_emptyFeedFlow : R.string.stats_empty);
        setVisible(R.id.stats_reading, report.since != 0);
        setVisible(R.id.stats_since, report.since != 0);
        if (report.since != 0) {
            showAmount(report);
            showStreak(report);
            showDays(report);
            showRecords(report);
            showHabits(report, stats.source);
            showTags(report.tags);
            text(R.id.stats_since).setText(getString(
                    stats.sharedStatus != null ? R.string.stats_sinceShared : R.string.stats_since,
                    DateFormat.getLongDateFormat(getContext()).format(new Date(report.since))));
        }
        showSites(report);
        showSkipped(report.skipped);
        showFailed(report.failed);
        setVisible(R.id.stats_worstSites, !report.skipped.isEmpty() || !report.failed.isEmpty());
    }

    private void showSharing(SharedFolder.Status status) {
        setVisible(R.id.stats_shareStop, status != null);
        text(R.id.stats_shareTitle).setText(status != null ? R.string.stats_shareFolder : R.string.stats_share);
        text(R.id.stats_shareChoose).setText(
                status != null ? R.string.stats_shareChange : R.string.stats_shareChoose);

        String problem = null;
        if (status == null) {
            text(R.id.stats_shareNote).setText(R.string.stats_shareNote);
        } else {
            String note = status.folder;
            if (!status.files.isEmpty()) {
                note += "\n" + getString(R.string.stats_shareFiles, TextUtils.join(", ", status.files));
            } else if (status.isAvailable && status.unreadableFiles.isEmpty()) {
                note += "\n" + getString(R.string.stats_shareNoFiles);
            }
            text(R.id.stats_shareNote).setText(note);

            if (!status.isAvailable) {
                problem = getString(R.string.stats_shareUnavailable);
            } else if (!status.unreadableFiles.isEmpty()) {
                problem = getString(R.string.stats_shareUnreadable, TextUtils.join(", ", status.unreadableFiles));
            }
        }
        setVisible(R.id.stats_shareProblem, problem != null);
        text(R.id.stats_shareProblem).setText(problem);
    }

    private String getTitle(StatsReport report) {
        switch (report.period) {
            case WEEK:
                return report.hasLater ? getString(R.string.stats_days,
                        format(report.firstDay, "d MMM"), format(report.endDay - 1, "d MMM"))
                        : getString(R.string.stats_thisWeek);
            case MONTH:
                return format(report.firstDay, "LLLL y");
            default:
                return getString(R.string.stats_yearTitle, format(report.firstDay, "y"));
        }
    }

    private void showAmount(StatsReport report) {
        float books = (float) report.words / WORDS_PER_BOOK;

        String articles = quantity(R.plurals.stats_articles, report.articles);
        text(R.id.stats_amount).setText(books < 0.05 ? articles
                : getString(R.string.stats_amount, articles, books >= 0.95 && books < 1.05
                ? getString(R.string.stats_oneBook)
                : getString(R.string.stats_books, oneDigit(books))));
        text(R.id.stats_words).setText(getString(R.string.stats_words, number(report.words),
                getDuration(report.minutes), number(WORDS_PER_BOOK)));
        this.<StatsChart.Shelf>find(R.id.stats_shelf).setBooks(books);
    }

    private void showStreak(StatsReport report) {
        text(R.id.stats_streak).setText(number(report.streak));
        text(R.id.stats_streakLabel).setText(
                getResources().getQuantityString(R.plurals.stats_streak, report.streak));
        text(R.id.stats_bestStreak).setText(getString(R.string.stats_bestStreak, number(report.bestStreak)));

        String[] labels = new String[report.bars.length];
        int current = -1;
        for (int i = 0; i < labels.length; i++) {
            if (report.period == Period.YEAR) {
                Calendar month = StatsReport.toCalendar(report.firstDay);
                month.set(Calendar.MONTH, i);
                labels[i] = format(month, "LLL");
            } else if (report.period == Period.WEEK) {
                labels[i] = format(report.firstDay + i, "EEE");
            } else if (i == 0 || (i + 1) % 5 == 0 && i < 30) {
                labels[i] = String.valueOf(i + 1);
            }
        }
        if (!report.hasLater) {
            current = report.period == Period.YEAR
                    ? StatsReport.toCalendar(report.today).get(Calendar.MONTH)
                    : report.today - report.firstDay;
        }
        StatsChart.Columns chart = find(R.id.stats_columns);
        chart.setValues(report.bars, labels, current);
        String title = getString(report.period == Period.YEAR
                ? R.string.stats_perMonth : R.string.stats_perDay);
        text(R.id.stats_columnsTitle).setText(title);

        StringBuilder description = new StringBuilder(title);
        for (int i = 0; i < report.bars.length; i++) {
            if (report.bars[i] == 0) continue;
            Calendar date = StatsReport.toCalendar(report.firstDay);
            date.add(report.period == Period.YEAR ? Calendar.MONTH : Calendar.DAY_OF_MONTH, i);
            description.append(", ").append(format(date, report.period == Period.YEAR ? "LLLL" : "EEEE d"))
                    .append(": ").append(report.bars[i]);
        }
        chart.setContentDescription(description);
    }

    private void showDays(StatsReport report) {
        setVisible(R.id.stats_days, report.period == Period.YEAR);
        if (report.period != Period.YEAR) return;

        String title = getString(R.string.stats_readingDays, quantity(R.plurals.stats_days, report.readingDays));
        text(R.id.stats_daysTitle).setText(title);
        text(R.id.stats_day).setText(R.string.stats_tapDay);

        String[] months = new String[12];
        Calendar month = StatsReport.toCalendar(report.firstDay);
        for (int i = 0; i < months.length; i++) {
            month.set(Calendar.MONTH, i);
            months[i] = format(month, "LLL");
        }
        StatsChart.HeatMap map = find(R.id.stats_heatMap);
        map.setContentDescription(title);
        map.setReport(report, months, day -> text(R.id.stats_day).setText(getString(R.string.stats_dayDetails,
                format(report.firstDay + day, "EEE d MMM"), getDuration(report.dayMinutes[day]),
                quantity(R.plurals.stats_articles, report.dayArticles[day]))));
    }

    private void showRecords(StatsReport report) {
        setVisible(R.id.stats_records, report.articles > 0);
        if (report.articles == 0) return;

        int speed = Math.max(1, App.getSettings().getReadingSpeed());
        text(R.id.stats_longest).setText(getDuration(Math.max(1, report.longestWords / speed)));
        text(R.id.stats_longestTitle).setText(report.longestTitle);
        text(R.id.stats_longestTitle).setTypeface(Fonts.getTitleTypeface(getContext()));
        text(R.id.stats_longestWords).setText(quantity(R.plurals.stats_wordCount, report.longestWords));

        text(R.id.stats_mostInADay).setText(quantity(R.plurals.stats_articles, report.bestDayArticles));
        text(R.id.stats_mostDay).setText(format(report.bestDay, "EEEE d MMMM"));
        text(R.id.stats_mostMinutes).setText(getDuration(report.dayMinutes[report.bestDay - report.firstDay]));
    }

    private void showHabits(StatsReport report, ReadingSource source) {
        setVisible(R.id.stats_habits, report.links + report.saves + report.wordsPerMinute > 0);

        text(R.id.stats_links).setText(number(report.links));
        showRate(R.id.stats_linksNote, report.links, report.articlesForLinks);
        setVisible(R.id.stats_savesColumn, source != ReadingSource.JOEY);
        text(R.id.stats_saves).setText(number(report.saves));
        showRate(R.id.stats_savesNote, report.saves, report.articlesForSaves);

        setVisible(R.id.stats_speedColumn, report.wordsPerMinute > 0);
        text(R.id.stats_speed).setText(number(report.wordsPerMinute));
        text(R.id.stats_speedNote).setText(R.string.stats_speedNote);
    }

    private void showRate(int id, int count, int articles) {
        setVisible(id, count > 0 && articles > 0);
        if (count == 0 || articles == 0) return;

        String perCount = oneDigit((float) articles / count);
        text(id).setText(count >= articles || perCount.equals(oneDigit(1))
                ? getString(R.string.stats_perArticle, oneDigit((float) count / articles))
                : getString(R.string.stats_oneForEvery, perCount));
    }

    private void showSites(StatsReport report) {
        setVisible(R.id.stats_sites, !report.sites.isEmpty());
        if (report.sites.isEmpty()) return;

        text(R.id.stats_sitesTitle).setText(getString(R.string.stats_topSite, report.sites.get(0).name));
        text(R.id.stats_sitesNote).setText(getString(R.string.stats_sitesNote,
                quantity(R.plurals.stats_sites, report.siteCount)));

        LinearLayout list = find(R.id.stats_siteList);
        list.removeAllViews();
        for (Count site : report.sites) {
            addRow(list, site.name, number(site.count),
                    (float) site.count / report.sites.get(0).count, false, site == report.sites.get(0));
        }
    }

    private void showSkipped(List<Count> skipped) {
        setVisible(R.id.stats_skipped, !skipped.isEmpty());
        LinearLayout list = find(R.id.stats_skippedList);
        list.removeAllViews();
        for (Count site : skipped) {
            addRow(list, site.name, getString(R.string.stats_skippedOf, site.count, site.total),
                    (float) site.count / site.total, true, false);
        }
    }

    private void showFailed(List<Count> failed) {
        setVisible(R.id.stats_failed, !failed.isEmpty());
        LinearLayout list = find(R.id.stats_failedList);
        list.removeAllViews();
        for (Count site : failed) {
            addRow(list, site.name, number(site.count),
                    (float) site.count / failed.get(0).count, false, false);
        }
    }

    private void addRow(LinearLayout list, String name, String value, float part,
                        boolean track, boolean strong) {
        View row = getLayoutInflater().inflate(R.layout.stats_row, list, false);
        row.<TextView>findViewById(R.id.stats_row_name).setText(name);
        row.<TextView>findViewById(R.id.stats_row_value).setText(value);
        row.<StatsChart.Bar>findViewById(R.id.stats_row_bar).setPart(part, track, strong);
        list.addView(row);
    }

    /** The more articles have a tag, the larger it is. */
    private void showTags(List<Count> tags) {
        setVisible(R.id.stats_tags, !tags.isEmpty());
        if (tags.isEmpty()) return;

        int muted = MaterialColors.getColor(requireView(), R.attr.colorMuted);
        SpannableStringBuilder text = new SpannableStringBuilder();
        for (Count tag : tags) {
            int start = text.length();
            // no line break inside of a tag or before its number
            text.append(tag.name.replace(' ', '\u00a0'));
            text.setSpan(new RelativeSizeSpan(1 + 0.6f * tag.count / tags.get(0).count),
                    start, text.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            start = text.length();
            text.append("\u00a0").append(number(tag.count));
            text.setSpan(new RelativeSizeSpan(0.8f), start, text.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new ForegroundColorSpan(muted), start, text.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.append("    ");
        }
        text(R.id.stats_tagList).setTypeface(Fonts.getTitleTypeface(getContext()));
        text(R.id.stats_tagList).setText(text);
    }

    private String getDuration(int minutes) {
        return minutes < 60 ? getString(R.string.reader_minutes, minutes)
                : getString(R.string.stats_hours, number(minutes / 60), minutes % 60);
    }

    private String quantity(int id, int count) {
        Resources resources = getResources();
        return resources.getQuantityString(id, count, number(count));
    }

    private static String oneDigit(float number) {
        NumberFormat format = NumberFormat.getNumberInstance();
        format.setMaximumFractionDigits(1);
        return format.format(number);
    }

    private static String number(int number) {
        return NumberFormat.getIntegerInstance().format(number);
    }

    private static String format(int day, String pattern) {
        return format(StatsReport.toCalendar(day), pattern);
    }

    private static String format(Calendar utc, String pattern) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.getDefault());
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(utc.getTime());
    }

    private void setVisible(int id, boolean visible) {
        find(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void setEnabled(int id, boolean enabled) {
        View view = find(id);
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1 : 0.3f);
    }

    private TextView text(int id) {
        return find(id);
    }

    private <T extends View> T find(int id) {
        return requireView().findViewById(id);
    }

}
