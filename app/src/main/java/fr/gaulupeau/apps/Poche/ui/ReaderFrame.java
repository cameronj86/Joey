package fr.gaulupeau.apps.Poche.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Reports taps and sideways swipes on the article. Everything else goes to the article as usual. */
public class ReaderFrame extends FrameLayout {

    interface Listener {
        /** @return whether a swipe may start here */
        boolean onTouchDown(float x, float y);

        void onTap(float x, float y);

        /** @return whether to swipe instead of letting the article have the touch */
        boolean onSwipeStart(boolean left);

        void onSwipe(float distance);

        void onSwipeEnd(boolean cancelled);
    }

    private final GestureDetector tapDetector;
    private final int touchSlop;

    private Listener listener;

    private float downX;
    private float downY;
    private float swipeStartX;
    private boolean maySwipe;
    private boolean swiping;
    private boolean ignoring;

    public ReaderFrame(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);

        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        tapDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapUp(@NonNull MotionEvent e) {
                listener.onTap(e.getX(), e.getY());
                return true;
            }
        });
        // quick taps are separate taps
        tapDetector.setOnDoubleTapListener(null);
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Not onInterceptTouchEvent(), because children can turn that off. */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (listener == null) return super.dispatchTouchEvent(event);

        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            swiping = false;
            ignoring = false;
            maySwipe = listener.onTouchDown(downX, downY);
        }

        tapDetector.onTouchEvent(event);

        if (ignoring) return true;

        if (swiping) {
            if (action == MotionEvent.ACTION_MOVE) {
                listener.onSwipe(event.getX() - swipeStartX);
            } else {
                // a second finger cancels too
                swiping = false;
                ignoring = true;
                listener.onSwipeEnd(action != MotionEvent.ACTION_UP);
            }
            return true;
        }

        if (action == MotionEvent.ACTION_POINTER_DOWN) maySwipe = false;

        if (maySwipe && action == MotionEvent.ACTION_MOVE) {
            float dx = Math.abs(event.getX() - downX);
            float dy = Math.abs(event.getY() - downY);
            if (dy > touchSlop && dy > dx / 2) {
                maySwipe = false;
            } else if (dx > touchSlop && dx > 2 * dy) {
                maySwipe = false;
                if (listener.onSwipeStart(event.getX() < downX)) {
                    swiping = true;
                    swipeStartX = event.getX();

                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                    return true;
                }
            }
        }

        return super.dispatchTouchEvent(event);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return true; // to get the rest of the gesture
    }

}
