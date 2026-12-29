package fr.gaulupeau.apps.Poche.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.DecelerateInterpolator;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.snackbar.Snackbar;

import java.text.NumberFormat;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.Settings;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.stats.ReadingLog;
import fr.gaulupeau.apps.Poche.stats.ReadingSession;
import fr.gaulupeau.apps.Poche.stats.ReadingStat;

/** Tap zones, the footer, the layout panel and swiping between articles. */
class ReaderControls implements ReaderFrame.Listener, ReaderPanel.Listener {

    enum Zone { SETTINGS, PAGE_UP, PAGE_DOWN, LAYOUT, FOOTER }

    private static final String STATE_PANEL = "ReaderControls.panel";

    private static final int FOOTER_HIDDEN = 2;
    private static final int UPDATE_INTERVAL_MS = 3000;
    private static final int SETTLE_MS = 180;
    /** How long changed fonts can take to change the height of the article. */
    private static final int KEEP_POSITION_MS = 1500;
    /** The page reports what was touched a bit later than the touch itself. */
    private static final int TOUCH_REPORT_STEP_MS = 40;
    private static final int TOUCH_REPORT_MAX_STEPS = 6;

    private static final String TOUCH_SCRIPT = "document.addEventListener('touchstart', function(e) {"
            + "var link = !!e.target.closest('a, button, input, textarea, select, summary, label,"
            + " video, audio, iframe, [class*=annotator-]:not(.annotator-wrapper)');"
            + "var scrolls = false;"
            + "for (var n = e.target; n && n !== document.body; n = n.parentElement) {"
            + "if (n.scrollWidth > n.clientWidth + 1"
            + " && /auto|scroll/.test(getComputedStyle(n).overflowX)) scrolls = true;}"
            + "hostReader.onTouch(link, scrolls);}, {capture: true, passive: true});";

    private final ReadArticleActivity activity;
    private final Settings settings = App.getSettings();
    private final boolean zones;

    private final ReaderFrame frame;
    private final NestedScrollView scrollView;
    private final WebView webView;
    private final AppBarLayout appBar;
    private final View footer;
    private final View panelView;
    private final View nextView;
    private final View previewView;
    private final ReaderPreview preview;
    private final OnBackPressedCallback closePanelCallback;
    private final Runnable updater = this::updateRegularly;

    private int footerState;
    private int stat;
    private boolean statLoaded;

    private boolean selecting;
    private boolean selectingOnTouchDown;
    private boolean scrollingOnTouchDown;
    private long lastScrollAt;
    private long keepPositionUntil;

    private boolean touchReported;
    private boolean touchedLink;
    private boolean touchedScrollable;
    private int touchCount;

    private boolean opening;
    private Boolean swipeToNext;
    private boolean swipeWillOpen;

    @SuppressLint("AddJavascriptInterface")
    ReaderControls(ReadArticleActivity activity, Bundle savedInstanceState, boolean cameFromSwipe) {
        this.activity = activity;

        frame = activity.findViewById(R.id.reader_frame);
        scrollView = activity.findViewById(R.id.scroll);
        webView = activity.findViewById(R.id.webViewContent);
        appBar = activity.findViewById(R.id.app_bar);
        footer = activity.findViewById(R.id.reader_footer);
        panelView = activity.findViewById(R.id.reader_panel);
        nextView = activity.findViewById(R.id.reader_next);
        previewView = activity.findViewById(R.id.reader_preview);
        preview = new ReaderPreview(previewView);

        // hidden controls can't be found with a screen reader
        zones = settings.isTapToScrollEnabled()
                && !ContextCompat.getSystemService(activity, AccessibilityManager.class).isTouchExplorationEnabled();

        closePanelCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                setPanelVisible(false);
            }
        };
        activity.getOnBackPressedDispatcher().addCallback(activity, closePanelCallback);

        webView.addJavascriptInterface(new TouchReporter(), "hostReader");
        webView.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (b - t != oldB - oldT) webView.post(this::onArticleHeightChanged);
        });
        frame.setListener(this);

        if (cameFromSwipe) preview.show(activity.getArticle(), null);

        if (zones) {
            initZones(savedInstanceState);
        } else {
            footerState = FOOTER_HIDDEN;
            footer.setVisibility(View.GONE);
        }
    }

    private void initZones(Bundle savedInstanceState) {
        // the toolbar comes over the article instead of pushing it down
        CoordinatorLayout.LayoutParams frameParams
                = (CoordinatorLayout.LayoutParams) frame.getLayoutParams();
        frameParams.setBehavior(null);
        View toolbar = activity.findViewById(R.id.toolbar);
        toolbar.setVisibility(View.VISIBLE);
        ((AppBarLayout.LayoutParams) toolbar.getLayoutParams())
                .setScrollFlags(AppBarLayout.LayoutParams.SCROLL_FLAG_NO_SCROLL);
        activity.findViewById(R.id.app_bar_line).setVisibility(View.VISIBLE);
        appBar.setVisibility(View.GONE);
        appBar.bringToFront();
        previewView.bringToFront();

        footerState = settings.getFooterState();
        footer.setOnClickListener(v -> cycleFooter());
        applyFooterState();

        nextView.setOnClickListener(v -> open(true));

        new ReaderPanel(panelView, this);
        if (savedInstanceState != null) {
            setPanelVisible(savedInstanceState.getBoolean(STATE_PANEL));
        }
    }

    boolean hasZones() {
        return zones;
    }

    void saveState(Bundle outState) {
        outState.putBoolean(STATE_PANEL, panelView.getVisibility() == View.VISIBLE);
    }

    void onResume() {
        updateRegularly();
        loadStat();
    }

    void onPause() {
        webView.removeCallbacks(updater);
    }

    void onLoaded() {
        webView.evaluateJavascript(TOUCH_SCRIPT, null);
        keepPosition(false);
        onAdjacentArticlesChanged();
        preview.fadeOut();
        updateFooter();
    }

    void onAdjacentArticlesChanged() {
        if (!zones) return;

        Article next = activity.getAdjacent(true);
        nextView.setVisibility(next != null && activity.isLoaded() ? View.VISIBLE : View.GONE);
        if (next != null) {
            ReaderPreview.bind(nextView, next, R.id.reader_next_title, R.id.reader_next_meta,
                    R.id.reader_next_image);
            nextView.findViewById(R.id.reader_next_imageFrame).setVisibility(
                    TextUtils.isEmpty(next.getPreviewPictureURL()) ? View.GONE : View.VISIBLE);
        }
    }

    void onSelecting(boolean selecting) {
        this.selecting = selecting;
    }

    // the footer

    void onScroll() {
        lastScrollAt = SystemClock.uptimeMillis();
        updateFooter();
        if (zones && keepPositionUntil < lastScrollAt) setToolbarVisible(false);
        checkRead();
    }

    private void updateRegularly() {
        webView.removeCallbacks(updater);
        webView.postDelayed(updater, UPDATE_INTERVAL_MS);
        updateFooter();
        checkRead();
    }

    private void cycleFooter() {
        footerState = getNextFooterState(footerState, settings.getFooterStat(false) != null);
        settings.setFooterState(footerState);
        applyFooterState();
        loadStat();
    }

    static int getNextFooterState(int state, boolean hasSecondStat) {
        if (state == 0 && !hasSecondStat) return FOOTER_HIDDEN;
        return (state + 1) % (FOOTER_HIDDEN + 1);
    }

    private void applyFooterState() {
        boolean visible = footerState != FOOTER_HIDDEN;
        footer.setVisibility(visible ? View.VISIBLE : View.GONE);

        int height = visible ? getFooterHeight() : 0;
        for (View view : new View[] {frame, activity.findViewById(R.id.tts_container)}) {
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
            params.bottomMargin = height;
            view.setLayoutParams(params);
        }
    }

    private int getFooterHeight() {
        return activity.getResources().getDimensionPixelSize(R.dimen.reader_footer_height);
    }

    void loadStat() {
        statLoaded = false;
        updateFooter();

        ReadingStat type = getStatType();
        if (type == null) return;

        ReadingLog.getInstance().getStat(type, value -> {
            if (type != getStatType()) return;
            stat = value;
            statLoaded = true;
            updateFooter();
        });
    }

    private ReadingStat getStatType() {
        return footerState == FOOTER_HIDDEN ? null : settings.getFooterStat(footerState == 0);
    }

    private void updateFooter() {
        if (footerState == FOOTER_HIDDEN) return;

        String position = "";
        double progress = 0;
        if (activity.isLoaded()) {
            int end = webView.getBottom() - scrollView.getHeight();
            int minutes = activity.getArticle().getEstimatedReadingTime(settings.getReadingSpeed());
            if (end <= 0) {
                progress = 1;
                if (minutes > 0) position = activity.getString(R.string.reader_minutes, minutes);
            } else {
                progress = Math.min(1, scrollView.getScrollY() / (double) end);
                int percent = (int) (progress * 100);
                double left = minutes * (1 - scrollView.getScrollY() / (double) webView.getBottom());
                position = percent == 100 || minutes <= 0
                        ? activity.getString(R.string.reader_progressDone, percent)
                        : activity.getString(R.string.reader_progress, percent,
                                Math.max(1, Math.round(left)));
            }
        }
        footer.<ProgressBar>findViewById(R.id.reader_footer_progress)
                .setProgress((int) (progress * 1000));
        setText(R.id.reader_footer_position, position);
        setText(R.id.reader_footer_stat, statLoaded ? getStatText() : "");
    }

    private void setText(int id, String text) {
        TextView view = footer.findViewById(id);
        if (!text.contentEquals(view.getText())) view.setText(text);
    }

    private String getStatText() {
        ReadingStat type = getStatType();
        if (type == null) return "";

        ReadingSession session = activity.getReadingSession();
        int value = stat;
        int text;
        switch (type) {
            case ARTICLES_THIS_WEEK:
                text = R.string.stat_articlesThisWeek;
                break;
            case ARTICLES_THIS_YEAR:
                text = R.string.stat_articlesThisYear;
                break;
            case MINUTES_TODAY:
                text = R.string.stat_minutesToday;
                if (session != null) value += session.getActiveMinutes();
                break;
            case WORDS_TODAY:
                text = R.string.stat_wordsToday;
                if (session != null) value += session.getWordsRead();
                break;
            default:
                text = R.string.stat_articlesToday;
        }
        return activity.getString(text, NumberFormat.getIntegerInstance().format(value));
    }

    private void checkRead() {
        if (!settings.isAutoReadEnabled()) return;

        ReadingSession session = activity.getReadingSession();
        if (session != null && session.isArticleRead() && activity.markAsReadAutomatically()) {
            int color = MaterialColors.getColor(frame, R.attr.colorOnHighlight);
            Snackbar snackbar = Snackbar.make(frame, R.string.snackbar_markedRead, Snackbar.LENGTH_LONG)
                    .setBackgroundTint(MaterialColors.getColor(frame, R.attr.colorHighlight))
                    .setTextColor(color)
                    .setActionTextColor(color)
                    .setAction(R.string.action_undo, v -> activity.setRead(false));
            if (footerState != FOOTER_HIDDEN) snackbar.setAnchorView(footer);
            snackbar.show();
        }
    }

    // taps

    static Zone getZone(float x, float y, int width, int height, int footerHeight) {
        if (y < height * 0.3f) return Zone.SETTINGS;
        if (y > height - footerHeight) return Zone.FOOTER;
        if (y > height * 0.7f) return Zone.LAYOUT;
        return x < width / 2f ? Zone.PAGE_UP : Zone.PAGE_DOWN;
    }

    @Override
    public boolean onTouchDown(float x, float y) {
        touchCount++;
        touchReported = touchedLink = touchedScrollable = false;
        selectingOnTouchDown = selecting;
        // such a touch stops the scrolling. Paging is different: the next tap turns another page
        scrollingOnTouchDown = SystemClock.uptimeMillis() - lastScrollAt < 60 && !activity.isPaging();
        keepPositionUntil = 0;

        if (!settings.getSwipeArticles() || opening || selecting) return false;

        // the system's back gesture starts at the edges
        float edge = 24 * activity.getResources().getDisplayMetrics().density;
        WindowInsetsCompat windowInsets = ViewCompat.getRootWindowInsets(frame);
        Insets insets = windowInsets == null ? Insets.NONE
                : windowInsets.getInsets(WindowInsetsCompat.Type.systemGestures());
        return x > Math.max(edge, insets.left)
                && x < frame.getWidth() - Math.max(edge, insets.right);
    }

    @Override
    public void onTap(float x, float y) {
        if (!zones || opening || selectingOnTouchDown || scrollingOnTouchDown) return;

        float articleY = y + scrollView.getScrollY();
        if (articleY < webView.getBottom()) {
            waitForTouchReport(x, y, touchCount, 0);
        } else if (nextView.getVisibility() != View.VISIBLE
                || articleY < nextView.getTop() || articleY > nextView.getBottom()) {
            handleTap(x, y);
        }
    }

    private void waitForTouchReport(float x, float y, int touch, int step) {
        webView.postDelayed(() -> {
            // no report at all: it was something like an embedded video
            if (touchReported || touch != touchCount) {
                if (!touchedLink || touch != touchCount) handleTap(x, y);
            } else if (step < TOUCH_REPORT_MAX_STEPS) {
                waitForTouchReport(x, y, touch, step + 1);
            }
        }, TOUCH_REPORT_STEP_MS);
    }

    private void handleTap(float x, float y) {
        if (selecting || opening) return; // a tap can also open the annotation menu

        if (appBar.getVisibility() == View.VISIBLE || panelView.getVisibility() == View.VISIBLE) {
            setToolbarVisible(false);
            setPanelVisible(false);
            return;
        }

        int footerHeight = getFooterHeight();
        int height = frame.getHeight() + (footerState == FOOTER_HIDDEN ? 0 : footerHeight);
        switch (getZone(x, y, frame.getWidth(), height, footerHeight)) {
            case SETTINGS:
                setToolbarVisible(true);
                break;
            case PAGE_UP:
                activity.turnPage(true);
                break;
            case PAGE_DOWN:
                activity.turnPage(false);
                break;
            case LAYOUT:
                setPanelVisible(true);
                break;
            case FOOTER:
                cycleFooter();
                break;
        }
    }

    private void setToolbarVisible(boolean visible) {
        appBar.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void setPanelVisible(boolean visible) {
        panelView.setVisibility(visible ? View.VISIBLE : View.GONE);
        closePanelCallback.setEnabled(visible);
    }

    private class TouchReporter {
        @JavascriptInterface
        public void onTouch(boolean link, boolean scrollable) {
            webView.post(() -> {
                touchReported = true;
                touchedLink = link;
                touchedScrollable = scrollable;
            });
        }
    }

    // the layout panel

    @Override
    public void onStyleChanged() {
        keepPosition(true);
        ReaderStyle.apply(webView);
    }

    @Override
    public void onSizeChanged(int size) {
        keepPosition(true);
        activity.applyFontSize(size);
    }

    @Override
    public void onThemeChanged() {
        activity.recreate();
    }

    /** Text that is laid out again keeps the same part of the article on the screen. */
    private void keepPosition(boolean fromCurrent) {
        long now = SystemClock.uptimeMillis();
        if (fromCurrent && keepPositionUntil < now) activity.rememberPosition();
        keepPositionUntil = now + KEEP_POSITION_MS;
    }

    private void onArticleHeightChanged() {
        if (SystemClock.uptimeMillis() < keepPositionUntil) activity.restoreReadingPosition();
        updateFooter();
    }

    // swiping between articles

    @Override
    public boolean onSwipeStart(boolean left) {
        if (touchedScrollable || selecting || webView.canScrollHorizontally(left ? 1 : -1)) return false;

        swipeToNext = null;
        setToolbarVisible(!zones);
        setPanelVisible(false);
        return true;
    }

    @Override
    public void onSwipe(float distance) {
        boolean next = distance < 0;
        Article article = activity.getAdjacent(next);
        if (swipeToNext == null || swipeToNext != next) {
            swipeToNext = next;
            if (article != null) preview.show(article, next);
            else preview.hide();
        }

        if (article == null) distance *= 0.15f; // nothing there
        moveTo(distance);

        swipeWillOpen = article != null
                && Math.abs(distance) > frame.getWidth() * settings.getSwipeDistance();
        preview.setHint(swipeWillOpen);
    }

    @Override
    public void onSwipeEnd(boolean cancelled) {
        if (swipeToNext == null) return;

        settle(!cancelled && swipeWillOpen);
    }

    /** Does what a swipe does. */
    private void open(boolean next) {
        Article article = activity.getAdjacent(next);
        if (article == null || opening) return;

        swipeToNext = next;
        preview.show(article, next);
        moveTo(0);
        settle(true);
    }

    private void moveTo(float distance) {
        frame.setTranslationX(distance);
        footer.setTranslationX(distance);
        previewView.setTranslationX(distance + (swipeToNext ? 1 : -1) * frame.getWidth());
    }

    private void settle(boolean open) {
        opening = true; // no other gestures until this ends
        boolean next = swipeToNext;

        ValueAnimator animator = ValueAnimator.ofFloat(frame.getTranslationX(),
                !open ? 0 : next ? -frame.getWidth() : frame.getWidth());
        animator.setDuration(SETTLE_MS);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> moveTo((float) a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (open) {
                    activity.openAfterSwipe(next);
                } else {
                    preview.hide();
                    opening = false;
                }
            }
        });
        animator.start();
    }

}
