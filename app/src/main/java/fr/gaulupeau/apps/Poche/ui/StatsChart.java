package fr.gaulupeau.apps.Poche.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.util.Consumer;

import com.google.android.material.color.MaterialColors;

import java.util.Calendar;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.stats.StatsReport;

/** The charts of the stats page. All of them use shades of the text color, or of the accent. */
abstract class StatsChart extends View {

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final float dp = getResources().getDisplayMetrics().density;
    final int ink = MaterialColors.getColor(this, android.R.attr.textColorPrimary);
    final int muted = MaterialColors.getColor(this, R.attr.colorMuted);
    final int line = MaterialColors.getColor(this, R.attr.colorLine);
    /** For what stands out. */
    final int strong = Themes.hasAccent() ? MaterialColors.getColor(this, R.attr.colorHighlight) : ink;
    private final int background = MaterialColors.getColor(this, android.R.attr.colorBackground);

    StatsChart(Context context, AttributeSet attrs) {
        super(context, attrs);
        textPaint.setTextSize(getResources().getDimension(R.dimen.library_meta));
        if (!isInEditMode()) {
            textPaint.setTypeface(ResourcesCompat.getFont(context, R.font.libre_franklin_regular));
        }
    }

    int shade(float strength) {
        return ColorUtils.blendARGB(background, ink, strength);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(width, resolveSize((int) Math.ceil(getHeightFor(width)), heightMeasureSpec));
    }

    abstract float getHeightFor(int width);

    /** The words as books on a shelf. The last one is only partly filled. */
    static class Shelf extends StatsChart {

        private static final float[] HEIGHTS = {0.94f, 0.84f, 1, 0.88f, 0.79f, 0.97f, 0.86f, 0.92f};
        private static final float[] SHADES = {0.34f, 0.24f, 0.42f, 0.28f, 0.5f, 0.2f, 0.38f, 0.3f};
        private static final int MAX = 60;

        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private float books;

        public Shelf(Context context, AttributeSet attrs) {
            super(context, attrs);
        }

        void setBooks(float books) {
            this.books = books;
            invalidate();
        }

        @Override
        float getHeightFor(int width) {
            return 124 * dp;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float gap = 4 * dp, bottom = getHeight() - 2 * dp;
            int count = Math.min(MAX, (int) Math.floor(books) + 1);
            float width = Math.min(44 * dp, (getWidth() + gap) / count - gap);
            float radius = Math.min(3 * dp, width / 4);

            for (int i = 0; i < count; i++) {
                float left = i * (width + gap);
                float height = (bottom - 2 * dp) * HEIGHTS[i % HEIGHTS.length];
                rect.set(left, bottom - height, left + width, bottom);
                boolean last = i == count - 1 && count < MAX;

                paint.setStyle(Paint.Style.FILL);
                paint.setColor(last ? shade(0.06f) : shade(SHADES[i % SHADES.length]));
                canvas.drawRoundRect(rect, radius, radius, paint);
                if (!last) {
                    paint.setColor(shade(SHADES[i % SHADES.length] + 0.2f));
                    canvas.drawRect(left, rect.top + 14 * dp, left + width, rect.top + 15.5f * dp, paint);
                    continue;
                }

                clip.reset();
                clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
                canvas.save();
                canvas.clipPath(clip);
                paint.setColor(strong);
                float part = books - (float) Math.floor(books);
                canvas.drawRect(left, bottom - height * part, left + width, bottom, paint);
                canvas.restore();

                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f * dp);
                rect.inset(0.75f * dp, 0.75f * dp);
                canvas.drawRoundRect(rect, radius, radius, paint);
                paint.setStyle(Paint.Style.FILL);
            }

            paint.setColor(line);
            canvas.drawRect(0, bottom, getWidth(), getHeight(), paint);
        }
    }

    /** Columns with the number on top. */
    static class Columns extends StatsChart {

        private final Path column = new Path();
        private int[] values = new int[0];
        private String[] labels = new String[0];
        private int current;

        public Columns(Context context, AttributeSet attrs) {
            super(context, attrs);
        }

        /** @param labels null where there is no room for one */
        void setValues(int[] values, String[] labels, int current) {
            this.values = values;
            this.labels = labels;
            this.current = current;
            invalidate();
        }

        @Override
        float getHeightFor(int width) {
            return 132 * dp;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (values.length == 0) return;

            int max = 1;
            for (int value : values) max = Math.max(max, value);
            float slot = (float) getWidth() / values.length;
            float width = Math.min(24 * dp, slot - 2 * dp);
            float base = getHeight() - textPaint.getTextSize() - 9 * dp;
            float room = base - textPaint.getTextSize() - 8 * dp;
            // a number on each of 31 columns is too much, so only the highest gets one
            boolean labelAll = values.length <= 12;
            boolean labeled = false;

            textPaint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < values.length; i++) {
                float center = (i + 0.5f) * slot;
                if (values[i] > 0) {
                    float top = base - room * values[i] / max;
                    float radius = Math.min(4 * dp, width / 2);
                    column.reset();
                    column.addRoundRect(new RectF(center - width / 2, top, center + width / 2, base),
                            new float[] {radius, radius, radius, radius, 0, 0, 0, 0}, Path.Direction.CW);
                    paint.setColor(i == current ? strong : shade(0.5f));
                    canvas.drawPath(column, paint);

                    if (labelAll || values[i] == max && !labeled) {
                        textPaint.setColor(ink);
                        canvas.drawText(String.valueOf(values[i]), center, top - 6 * dp, textPaint);
                        labeled = true;
                    }
                }
                if (labels[i] != null) {
                    textPaint.setColor(i == current ? ink : muted);
                    // months are down to their first letter on a phone
                    String label = values.length > 12 || textPaint.measureText(labels[i]) < slot - 2 * dp
                            ? labels[i] : labels[i].substring(0, labels[i].offsetByCodePoints(0, 1));
                    canvas.drawText(label, center, getHeight() - 2 * dp, textPaint);
                }
            }
            paint.setColor(line);
            canvas.drawRect(0, base, getWidth(), base + Math.max(1, dp), paint);
        }
    }

    /** One square per day, one column per week. Split into two halves where a year is too wide. */
    static class HeatMap extends StatsChart {

        /** Minutes from which a day gets the next shade. */
        static final int[] LEVELS = {1, 15, 30, 60};
        private static final float[] SHADES = {0.08f, 0.28f, 0.5f, 0.74f, 1};

        private final GestureDetector tapDetector;
        private final RectF rect = new RectF();
        private StatsReport report;
        private String[] months;
        private Consumer<Integer> listener;
        private int selected = -1;

        public HeatMap(Context context, AttributeSet attrs) {
            super(context, attrs);
            tapDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent e) {
                    return true;
                }

                @Override
                public boolean onSingleTapUp(MotionEvent e) {
                    select(e.getX(), e.getY());
                    return true;
                }
            });
        }

        /** @param listener gets the index of a tapped day */
        void setReport(StatsReport report, String[] months, Consumer<Integer> listener) {
            this.report = report;
            this.months = months;
            this.listener = listener;
            selected = -1;
            requestLayout();
            invalidate();
        }

        static int getLevel(int minutes) {
            int level = 0;
            while (level < LEVELS.length && minutes >= LEVELS[level]) level++;
            return level;
        }

        static int getColor(StatsChart chart, int level) {
            return level == 0 ? chart.shade(SHADES[0])
                    : ColorUtils.blendARGB(chart.background, chart.strong, SHADES[level]);
        }

        private int getHalves(int width) {
            return width >= 560 * dp ? 1 : 2;
        }

        private float getCell(int width) {
            return width / (getHalves(width) == 1 ? 54f : 27.5f);
        }

        private float getHalfHeight(int width) {
            return textPaint.getTextSize() + 8 * dp + 7 * getCell(width);
        }

        @Override
        float getHeightFor(int width) {
            int halves = getHalves(width);
            return halves * getHalfHeight(width) + (halves - 1) * 14 * dp;
        }

        /** Puts the square of a day into rect. The first day of a week is on top. */
        private void locate(int index) {
            int width = getWidth();
            float cell = getCell(width);
            int half = 0, start = 0;
            if (getHalves(width) == 2) {
                int july = report.dayMinutes.length - 184;
                if (index >= july) {
                    half = 1;
                    start = july;
                }
            }
            int startWeekday = getWeekday(start);
            int week = (index - start + startWeekday) / 7;
            float left = week * cell;
            float top = half * (getHalfHeight(width) + 14 * dp) + textPaint.getTextSize() + 8 * dp
                    + getWeekday(index) * cell;
            rect.set(left, top, left + cell, top + cell);
        }

        private int getWeekday(int index) {
            Calendar calendar = StatsReport.toCalendar(report.firstDay + index);
            return (calendar.get(Calendar.DAY_OF_WEEK) - Calendar.getInstance().getFirstDayOfWeek() + 7) % 7;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (report == null) return;

            float gap = Math.max(1, getCell(getWidth()) * 0.09f);
            float radius = getCell(getWidth()) * 0.16f;
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(muted);
            int lastMonth = -1;

            for (int i = 0; i < report.dayMinutes.length; i++) {
                locate(i);
                Calendar calendar = StatsReport.toCalendar(report.firstDay + i);
                int month = calendar.get(Calendar.MONTH);
                if (month != lastMonth) {
                    lastMonth = month;
                    float y = rect.top - getWeekday(i) * rect.height() - 8 * dp;
                    // above its first full week
                    float x = rect.left + (getWeekday(i) > 0 && i > 0 && month != Calendar.JULY ? rect.width() : 0);
                    canvas.drawText(months[month], x, y, textPaint);
                }

                boolean future = report.firstDay + i > report.today;
                paint.setColor(future ? shade(0.035f) : getColor(this, getLevel(report.dayMinutes[i])));
                rect.inset(gap, gap);
                canvas.drawRoundRect(rect, radius, radius, paint);
                if (i == selected) {
                    rect.inset(-gap, -gap);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.5f * dp);
                    paint.setColor(ink);
                    canvas.drawRoundRect(rect, radius, radius, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
        }

        private void select(float x, float y) {
            if (report == null) return;
            for (int i = 0; i < report.dayMinutes.length; i++) {
                locate(i);
                if (rect.contains(x, y) && report.firstDay + i <= report.today) {
                    selected = i;
                    listener.accept(i);
                    invalidate();
                    return;
                }
            }
        }

        @Override
        @SuppressWarnings("ClickableViewAccessibility") // the text below has the summary
        public boolean onTouchEvent(MotionEvent event) {
            return tapDetector.onTouchEvent(event);
        }
    }

    /** The shades of the heat map from left to right. */
    static class Legend extends StatsChart {

        public Legend(Context context, AttributeSet attrs) {
            super(context, attrs);
        }

        @Override
        float getHeightFor(int width) {
            return 12 * dp;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float size = getHeight();
            for (int i = 0; i <= HeatMap.LEVELS.length; i++) {
                float left = i * (size + 4 * dp);
                paint.setColor(HeatMap.getColor(this, i));
                canvas.drawRoundRect(new RectF(left, 0, left + size, size), 2 * dp, 2 * dp, paint);
            }
        }
    }

    /** One horizontal bar, on a track if it is a part of something. */
    static class Bar extends StatsChart {

        private final Path bar = new Path();
        private float part;
        private boolean track;
        private boolean important;

        public Bar(Context context, AttributeSet attrs) {
            super(context, attrs);
        }

        void setPart(float part, boolean track, boolean important) {
            this.part = part;
            this.track = track;
            this.important = important;
            invalidate();
        }

        @Override
        float getHeightFor(int width) {
            return 8 * dp;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (track) draw(canvas, 1, shade(0.12f));
            draw(canvas, part, important ? strong : shade(0.55f));
        }

        private void draw(Canvas canvas, float part, int color) {
            float radius = Math.min(getHeight() / 2f, 4 * dp);
            bar.reset();
            bar.addRoundRect(new RectF(0, 0, Math.max(radius, getWidth() * part), getHeight()),
                    new float[] {0, 0, radius, radius, radius, radius, 0, 0}, Path.Direction.CW);
            paint.setColor(color);
            canvas.drawPath(bar, paint);
        }
    }

}
