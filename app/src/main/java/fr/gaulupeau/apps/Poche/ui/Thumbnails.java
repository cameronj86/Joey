package fr.gaulupeau.apps.Poche.ui;

import android.graphics.Bitmap;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;

import java.io.File;

import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.network.ImageCacheUtils;

public class Thumbnails {

    private Thumbnails() {}

    /**
     * Shows the article's picture, or {@code placeholder} until there is one.
     * Prefers the copy that the app may have downloaded for offline reading.
     */
    public static void show(ImageView imageView, View placeholder, Article article, boolean fit) {
        placeholder.setVisibility(View.VISIBLE);

        String url = article.getPreviewPictureURL();
        if (TextUtils.isEmpty(url)) {
            clear(imageView);
            return;
        }

        File file = article.getArticleId() == null ? null
                : ImageCacheUtils.getCachedImageFile(url, article.getArticleId());
        if (file == null && url.startsWith(ImageCacheUtils.WALLABAG_RELATIVE_URL_PATH)) {
            url = ImageCacheUtils.getWallabagUrl() + url;
        }

        RequestBuilder<Bitmap> request = Glide.with(imageView).asBitmap()
                .load(file != null ? file : url)
                .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
                .listener(new RequestListener<Bitmap>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, @Nullable Object model,
                                                @NonNull Target<Bitmap> target, boolean isFirstResource) {
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(@NonNull Bitmap resource, @NonNull Object model,
                                                   Target<Bitmap> target, @NonNull DataSource dataSource,
                                                   boolean isFirstResource) {
                        placeholder.setVisibility(View.GONE);
                        return false;
                    }
                });
        (fit ? request.fitCenter() : request.centerCrop()).into(imageView);
    }

    public static void clear(ImageView imageView) {
        Glide.with(imageView).clear(imageView);
        imageView.setImageDrawable(null);
    }

}
