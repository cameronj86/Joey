package fr.gaulupeau.apps.Poche.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.ui.Fonts;
import fr.gaulupeau.apps.Poche.ui.Thumbnails;

import static fr.gaulupeau.apps.Poche.data.ListTypes.LIST_TYPE_ARCHIVED;
import static fr.gaulupeau.apps.Poche.data.ListTypes.LIST_TYPE_FAVORITES;

public class ListAdapter extends RecyclerView.Adapter<ListAdapter.ViewHolder> {

    public interface Callback {
        void onArticleClick(Article article);

        void onArticleDoubleClick(Article article);

        void onArticleLongClick(Article article);

        boolean isSelecting();

        boolean isSelected(Article article);

        String getExcerpt(Article article);
    }

    private final Settings settings;
    private final List<Article> articles;
    private final Callback callback;
    private final int listType;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Article clickedArticle;
    private final Runnable clickRunnable = this::runPendingClick;

    public ListAdapter(Settings settings, List<Article> articles, Callback callback, int listType) {
        this.settings = settings;
        this.articles = articles;
        this.callback = callback;
        this.listType = listType;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.list_item, parent, false));
    }

    @Override
    public void onBindViewHolder(ViewHolder holder, int position) {
        holder.bind(articles.get(position));
    }

    @Override
    public void onViewRecycled(@NonNull ViewHolder holder) {
        Thumbnails.clear(holder.thumbnailImage);
    }

    @Override
    public int getItemCount() {
        return articles.size();
    }

    /** Forgets a tap that is still waiting for a possible second one. */
    public void cancelPendingClick() {
        handler.removeCallbacks(clickRunnable);
        clickedArticle = null;
    }

    private void runPendingClick() {
        Article article = clickedArticle;
        clickedArticle = null;
        if (article != null) callback.onArticleClick(article);
    }

    private void onClick(Article article) {
        if (callback.isSelecting() || !settings.isDoubleTapFavoriteEnabled()) {
            callback.onArticleClick(article);
            return;
        }

        boolean doubleClick = clickedArticle != null
                && clickedArticle.getArticleId().equals(article.getArticleId());
        cancelPendingClick();

        if (doubleClick) {
            callback.onArticleDoubleClick(article);
        } else {
            clickedArticle = article;
            handler.postDelayed(clickRunnable, ViewConfiguration.getDoubleTapTimeout());
        }
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private Article article;

        private final ImageView selectMark;
        private final TextView title;
        private final TextView excerpt;
        private final ImageView favourite;
        private final ImageView read;
        private final TextView meta;
        private final ProgressBar progress;
        private final View thumbnail;
        private final ImageView thumbnailImage;
        private final TextView thumbnailText;

        ViewHolder(View itemView) {
            super(itemView);

            selectMark = itemView.findViewById(R.id.selectMark);
            title = itemView.findViewById(R.id.title);
            excerpt = itemView.findViewById(R.id.excerpt);
            favourite = itemView.findViewById(R.id.favourite);
            read = itemView.findViewById(R.id.read);
            meta = itemView.findViewById(R.id.meta);
            progress = itemView.findViewById(R.id.articleProgress);
            thumbnail = itemView.findViewById(R.id.thumbnail);
            thumbnailImage = itemView.findViewById(R.id.thumbnailImage);
            thumbnailText = itemView.findViewById(R.id.thumbnailText);

            itemView.setOnClickListener(v -> onClick(article));
            itemView.setOnLongClickListener(v -> {
                cancelPendingClick();
                callback.onArticleLongClick(article);
                return true;
            });
        }

        public Article getArticle() {
            return article;
        }

        void bind(Article article) {
            this.article = article;

            Context context = itemView.getContext();
            Settings.ListDisplay display = settings.getListDisplay();
            boolean archived = Boolean.TRUE.equals(article.getArchive());

            title.setText(article.getTitle());
            title.setTypeface(Fonts.getTitleTypeface(context));

            String excerptText = display == Settings.ListDisplay.TITLE
                    ? null : callback.getExcerpt(article);
            excerpt.setText(excerptText);
            excerpt.setVisibility(TextUtils.isEmpty(excerptText) ? View.GONE : View.VISIBLE);

            String site = getSite(article);
            int minutes = article.getEstimatedReadingTime(settings.getReadingSpeed());
            String time = minutes > 0
                    ? context.getString(R.string.listItem_estimatedReadingTime, minutes)
                    : context.getString(R.string.listItem_shortReadingTime);
            meta.setText(TextUtils.isEmpty(site) ? time
                    : context.getString(R.string.listItem_siteAndTime, site, time));

            boolean showFavorite = listType != LIST_TYPE_FAVORITES
                    && Boolean.TRUE.equals(article.getFavorite());
            favourite.setVisibility(showFavorite ? View.VISIBLE : View.GONE);
            read.setVisibility(listType != LIST_TYPE_ARCHIVED && archived ? View.VISIBLE : View.GONE);

            Double articleProgress = article.getArticleProgress();
            int percent = articleProgress == null ? 0 : (int) Math.round(articleProgress * 100);
            progress.setVisibility(!archived && percent > 0 ? View.VISIBLE : View.GONE);
            progress.setProgress(percent);

            if (display == Settings.ListDisplay.IMAGE) {
                thumbnail.setVisibility(View.VISIBLE);
                showSiteTile(context, site);
                Thumbnails.show(thumbnailImage, thumbnailText, article, settings.isListImageFit());
            } else {
                thumbnail.setVisibility(View.GONE);
                Thumbnails.clear(thumbnailImage);
            }

            boolean selected = callback.isSelected(article);
            itemView.setActivated(selected);
            selectMark.setVisibility(callback.isSelecting() ? View.VISIBLE : View.GONE);
            selectMark.setImageAlpha(selected ? 255 : 0);
        }

        /** Breaks the name only before dots, and makes it smaller if a part of it is too wide. */
        private void showSiteTile(Context context, String site) {
            thumbnailText.setTypeface(Fonts.getTitleTypeface(context));
            thumbnailText.setText(site == null ? null : site.replace(".", "\u200b."));
            if (site == null) return;

            float size = context.getResources().getDimension(R.dimen.library_text);
            thumbnailText.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
            float width = 1;
            for (String part : site.split("(?=\\.)")) {
                width = Math.max(width, thumbnailText.getPaint().measureText(part));
            }
            float available = context.getResources().getDimension(R.dimen.library_thumbnail)
                    - thumbnailText.getPaddingLeft() - thumbnailText.getPaddingRight() - 1;
            if (width > available) {
                thumbnailText.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                        size * Math.max(0.6f, available / width));
            }
        }

        private String getSite(Article article) {
            String domain = article.getDomain();
            return domain != null && domain.startsWith("www.") ? domain.substring(4) : domain;
        }

    }

}
