package fr.gaulupeau.apps.Poche.ui;

import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;

/** The article that comes in from the side during a swipe. */
class ReaderPreview {

    private final View view;
    private final TextView label;
    private final TextView hint;

    ReaderPreview(View view) {
        this.view = view;
        label = view.findViewById(R.id.reader_preview_label);
        hint = view.findViewById(R.id.reader_preview_hint);
    }

    /** @param next null if the article is already opening */
    void show(Article article, Boolean next) {
        bind(view, article, R.id.reader_preview_title, R.id.reader_preview_meta,
                R.id.reader_preview_image);
        view.findViewById(R.id.reader_preview_imageFrame).setVisibility(
                TextUtils.isEmpty(article.getPreviewPictureURL()) ? View.GONE : View.VISIBLE);
        if (next != null) label.setText(next ? R.string.reader_next : R.string.reader_previous);
        label.setVisibility(next != null ? View.VISIBLE : View.INVISIBLE);
        hint.setText(null);
        view.setAlpha(1);
        view.setVisibility(View.VISIBLE);
    }

    void setHint(boolean willOpen) {
        hint.setText(willOpen ? R.string.reader_release : R.string.reader_keepSwiping);
    }

    void hide() {
        view.setVisibility(View.GONE);
    }

    void fadeOut() {
        if (view.getVisibility() != View.VISIBLE) return;
        view.animate().alpha(0).setDuration(150).withEndAction(this::hide).start();
    }

    static void bind(View view, Article article, int titleId, int metaId, int imageId) {
        TextView title = view.findViewById(titleId);
        title.setTypeface(Fonts.getTitleTypeface(view.getContext()));
        title.setText(article.getTitle());

        int minutes = article.getEstimatedReadingTime(App.getSettings().getReadingSpeed());
        String meta = article.getDomain() == null ? "" : article.getDomain().replaceFirst("^www\\.", "");
        if (minutes > 0) {
            meta += (meta.isEmpty() ? "" : " · ")
                    + view.getContext().getString(R.string.reader_minutes, minutes);
        }
        view.<TextView>findViewById(metaId).setText(meta);

        ImageView image = view.findViewById(imageId);
        Thumbnails.show(image, new View(view.getContext()), article, false);
    }

}
