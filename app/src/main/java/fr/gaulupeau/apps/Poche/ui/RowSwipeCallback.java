package fr.gaulupeau.apps.Poche.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.res.ResourcesCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.data.ListAdapter;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;

/** Swiping a row either way marks the article as read, or as unread if it was read. */
class RowSwipeCallback extends ItemTouchHelper.SimpleCallback {

    interface Listener {
        boolean canSwipe();

        void onSwiped(Article article);
    }

    private final Listener listener;
    private final Paint background = new Paint();
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable readIcon;
    private final Drawable unreadIcon;
    private final String readLabel;
    private final String unreadLabel;
    private final float density;

    RowSwipeCallback(Context context, Listener listener) {
        super(0, ItemTouchHelper.START | ItemTouchHelper.END);
        this.listener = listener;

        density = context.getResources().getDisplayMetrics().density;
        background.setColor(MaterialColors.getColor(context, R.attr.colorTile, 0));
        text.setColor(MaterialColors.getColor(context, android.R.attr.textColorPrimary, 0xff888888));
        text.setTextSize(13 * context.getResources().getDisplayMetrics().scaledDensity);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(ResourcesCompat.getFont(context, R.font.libre_franklin_medium));
        readIcon = AppCompatResources.getDrawable(context, R.drawable.ic_line_check);
        unreadIcon = AppCompatResources.getDrawable(context, R.drawable.ic_line_undo);
        readLabel = context.getString(R.string.action_read);
        unreadLabel = context.getString(R.string.action_unread);
    }

    @Override
    public boolean isItemViewSwipeEnabled() {
        return listener.canSwipe();
    }

    @Override
    public float getSwipeThreshold(@NonNull RecyclerView.ViewHolder viewHolder) {
        return 0.3f;
    }

    @Override
    public float getSwipeEscapeVelocity(float defaultValue) {
        return defaultValue * 4; // so that a sloppy scroll doesn't mark articles
    }

    @Override
    public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder,
                          @NonNull RecyclerView.ViewHolder target) {
        return false;
    }

    @Override
    public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
        listener.onSwiped(((ListAdapter.ViewHolder) viewHolder).getArticle());
    }

    @Override
    public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView recyclerView,
                            @NonNull RecyclerView.ViewHolder viewHolder, float dX, float dY,
                            int actionState, boolean isCurrentlyActive) {
        View row = viewHolder.itemView;
        Article article = ((ListAdapter.ViewHolder) viewHolder).getArticle();
        if (dX != 0 && article != null) {
            float left = dX > 0 ? row.getLeft() : row.getRight() + dX;
            float right = dX > 0 ? row.getLeft() + dX : row.getRight();

            c.save();
            c.clipRect(left, row.getTop(), right, row.getBottom());
            c.drawPaint(background);

            boolean archived = Boolean.TRUE.equals(article.getArchive());
            float x = dX > 0 ? row.getLeft() + 48 * density : row.getRight() - 48 * density;
            float y = (row.getTop() + row.getBottom()) / 2f;
            Drawable icon = archived ? unreadIcon : readIcon;
            int half = Math.round(12 * density);
            int iconY = Math.round(y - 10 * density);
            icon.setBounds((int) x - half, iconY - half, (int) x + half, iconY + half);
            icon.draw(c);
            c.drawText(archived ? unreadLabel : readLabel, x, y + 20 * density, text);
            c.restore();
        }

        super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive);
    }

}
