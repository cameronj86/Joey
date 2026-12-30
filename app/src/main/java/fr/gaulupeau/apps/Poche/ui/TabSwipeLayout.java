package fr.gaulupeau.apps.Poche.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Reports horizontal swipes that start on this view, such as on the tabs it contains. */
public class TabSwipeLayout extends FrameLayout {

    public interface OnSwipeListener {
        /** @param next whether the finger moved towards the start, which reveals the next tab */
        void onSwipe(boolean next);
    }

    private final int touchSlop;

    private OnSwipeListener listener;
    private float downX;
    private float downY;

    public TabSwipeLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    public void setOnSwipeListener(OnSwipeListener listener) {
        this.listener = listener;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(event.getX() - downX);
                return dx > touchSlop && dx > Math.abs(event.getY() - downY);
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_UP && listener != null) {
            float dx = event.getX() - downX;
            if (Math.abs(dx) > touchSlop * 3) {
                boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
                listener.onSwipe(dx < 0 != rtl);
            }
        }
        return true;
    }

}
