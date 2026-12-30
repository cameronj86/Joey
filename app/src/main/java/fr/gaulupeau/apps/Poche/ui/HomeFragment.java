package fr.gaulupeau.apps.Poche.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.color.MaterialColors;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.DbConnection;
import fr.gaulupeau.apps.Poche.data.HomeArticles;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.stats.ReadingLog;

/** A few articles to start reading right away. */
public class HomeFragment extends Fragment {

    private static final float FEATURED_HEIGHT = 0.36f;

    private ViewPager2 featuredPager;
    private LinearLayout dots;
    private View emptyView;
    private ImageView menuButton;
    private ImageView syncButton;

    private final CardAdapter featuredAdapter = new CardAdapter(R.layout.home_featured, false);
    private final CardAdapter startedAdapter = new CardAdapter(R.layout.home_card, true);
    private final CardAdapter newestAdapter = new CardAdapter(R.layout.home_card, false);
    private final CardAdapter picksAdapter = new CardAdapter(R.layout.home_card, false);

    private boolean syncing;
    private int loadCount;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_home, container, false);

        featuredPager = view.findViewById(R.id.home_featured);
        featuredPager.setAdapter(featuredAdapter);
        featuredPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateDots();
            }
        });
        dots = view.findViewById(R.id.home_dots);
        emptyView = view.findViewById(R.id.home_empty);

        menuButton = view.findViewById(R.id.home_menu);
        menuButton.setOnClickListener(v -> getMainActivity().openDrawer());
        syncButton = view.findViewById(R.id.home_sync);
        syncButton.setOnClickListener(v -> getMainActivity().onRecyclerViewListSwipeUpdate());
        setSyncing(syncing);

        initRow(view, R.id.home_started, startedAdapter, getString(R.string.home_started), null);
        initRow(view, R.id.home_newest, newestAdapter, getString(R.string.home_newest), null);
        initRow(view, R.id.home_picks, picksAdapter, null, getString(R.string.home_picks_note));

        return view;
    }

    private static void initRow(View view, int id, CardAdapter adapter, String title, String note) {
        View row = view.findViewById(id);
        row.<TextView>findViewById(R.id.home_row_title).setText(title);
        row.<TextView>findViewById(R.id.home_row_note).setText(note);
        row.<RecyclerView>findViewById(R.id.home_row_list).setAdapter(adapter);
    }

    @Override
    public void onResume() {
        super.onResume();

        refresh();
    }

    @Override
    public void onDestroyView() {
        featuredPager.setAdapter(null);
        super.onDestroyView();
    }

    private MainActivity getMainActivity() {
        return (MainActivity) requireActivity();
    }

    void refresh() {
        int load = ++loadCount;
        ReadingLog.getInstance().getArticleHistory(history -> {
            if (load != loadCount || !isAdded() || getView() == null) return;

            Calendar now = Calendar.getInstance();
            long day = now.get(Calendar.YEAR) * 1000L + now.get(Calendar.DAY_OF_YEAR);
            show(HomeArticles.load(DbConnection.getSession().getArticleDao(), history, day));
        });
    }

    private void show(HomeArticles home) {
        View view = requireView();

        featuredAdapter.setArticles(home.featured);
        boolean hasFeatured = !home.featured.isEmpty();
        view.findViewById(R.id.home_featured_scrim).setVisibility(hasFeatured ? View.VISIBLE : View.GONE);
        featuredPager.setVisibility(hasFeatured ? View.VISIBLE : View.GONE);
        View top = view.findViewById(R.id.home_top);
        int height = !hasFeatured ? ViewGroup.LayoutParams.WRAP_CONTENT
                : Math.max(getResources().getDimensionPixelSize(R.dimen.home_featured_min_height),
                Math.round(getResources().getDisplayMetrics().heightPixels * FEATURED_HEIGHT));
        if (top.getLayoutParams().height != height) {
            top.getLayoutParams().height = height;
            top.requestLayout();
        }
        int color = hasFeatured ? 0xffffffff : MaterialColors
                .getColor(view, android.R.attr.textColorPrimary, 0xff888888);
        menuButton.setColorFilter(color);
        syncButton.setColorFilter(color);
        updateDots();

        showRow(R.id.home_started, startedAdapter, home.started);
        showRow(R.id.home_newest, newestAdapter, home.newest);
        showRow(R.id.home_picks, picksAdapter, home.picks);
        view.findViewById(R.id.home_picks).<TextView>findViewById(R.id.home_row_title).setText(getString(
                R.string.home_picks, new SimpleDateFormat("EEEE", Locale.getDefault()).format(new Date())));

        emptyView.setVisibility(home.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showRow(int id, CardAdapter adapter, List<Article> articles) {
        requireView().findViewById(id).setVisibility(articles.isEmpty() ? View.GONE : View.VISIBLE);
        adapter.setArticles(articles);
    }

    private void updateDots() {
        int count = featuredAdapter.getItemCount();
        dots.setVisibility(count > 1 ? View.VISIBLE : View.GONE);
        while (dots.getChildCount() > count) dots.removeViewAt(0);
        while (dots.getChildCount() < count) {
            getLayoutInflater().inflate(R.layout.home_dot, dots, true);
        }
        for (int i = 0; i < count; i++) {
            dots.getChildAt(i).setAlpha(i == featuredPager.getCurrentItem() ? 1 : 0.45f);
        }
    }

    void setSyncing(boolean syncing) {
        this.syncing = syncing;
        if (syncButton == null) return;

        syncButton.animate().cancel();
        syncButton.setRotation(0);
        if (syncing) rotateSyncButton();
    }

    private void rotateSyncButton() {
        syncButton.animate().rotationBy(360).setDuration(1200).withEndAction(() -> {
            if (syncing && isResumed()) rotateSyncButton();
        }).start();
    }

    private static class CardHolder extends RecyclerView.ViewHolder {
        CardHolder(View itemView) {
            super(itemView);
        }
    }

    private static class CardAdapter extends RecyclerView.Adapter<CardHolder> {

        private final int layout;
        private final boolean showProgress;
        private List<Article> articles = new ArrayList<>();

        CardAdapter(int layout, boolean showProgress) {
            this.layout = layout;
            this.showProgress = showProgress;
        }

        @SuppressWarnings("NotifyDataSetChanged") // there are only a few
        void setArticles(List<Article> articles) {
            this.articles = articles;
            notifyDataSetChanged();
        }

        @Override
        public int getItemCount() {
            return articles.size();
        }

        @NonNull
        @Override
        public CardHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new CardHolder(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull CardHolder holder, int position) {
            Article article = articles.get(position);
            View view = holder.itemView;
            Context context = view.getContext();

            ReaderPreview.bind(view, article, R.id.home_card_title, R.id.home_card_meta,
                    R.id.home_card_image);

            TextView site = view.findViewById(R.id.home_card_site);
            if (site != null) {
                site.setVisibility(TextUtils.isEmpty(article.getPreviewPictureURL())
                        ? View.VISIBLE : View.GONE);
                Thumbnails.showSite(site, article.getDomain(),
                        context.getResources().getDimension(R.dimen.home_card_site),
                        context.getResources().getDimension(R.dimen.home_card));
            }

            ProgressBar progressBar = view.findViewById(R.id.home_card_progress);
            double progress = 0;
            if (showProgress && article.getArticleProgress() != null) {
                progress = article.getArticleProgress();
                progressBar.setProgress((int) Math.round(progress * 100));
                progressBar.setVisibility(View.VISIBLE);
            }
            view.<TextView>findViewById(R.id.home_card_meta).setText(getMeta(context, article, progress));

            long[] order = new long[articles.size()];
            for (int i = 0; i < order.length; i++) order[i] = articles.get(i).getId();

            view.setOnClickListener(v -> context.startActivity(new Intent(context, ReadArticleActivity.class)
                    .putExtra(ReadArticleActivity.EXTRA_ID, article.getId().longValue())
                    .putExtra(ReadArticleActivity.EXTRA_ORDER, order)
                    .putExtra(ReadArticleActivity.EXTRA_LIST_ARCHIVED, false)));
        }

        private String getMeta(Context context, Article article, double progress) {
            List<String> parts = new ArrayList<>();
            // the time comes first, because the end is cut off on narrow cards
            int minutes = article.getEstimatedReadingTime(App.getSettings().getReadingSpeed());
            if (minutes > 0) {
                parts.add(showProgress ? context.getString(R.string.home_minutesLeft,
                        Math.max(1, Math.round(minutes * (1 - progress))))
                        : context.getString(R.string.reader_minutes, minutes));
            }
            if (!TextUtils.isEmpty(article.getDomain())) {
                parts.add(article.getDomain().replaceFirst("^www\\.", ""));
            }
            if (layout == R.layout.home_featured && article.getCreationDate() != null) {
                long now = System.currentTimeMillis();
                parts.add(context.getString(R.string.home_saved, DateUtils.getRelativeTimeSpanString(
                        Math.min(now, article.getCreationDate().getTime()), now, // clocks can differ
                        DateUtils.DAY_IN_MILLIS).toString().toLowerCase(Locale.getDefault())));
            }
            return TextUtils.join(" · ", parts);
        }
    }

}
