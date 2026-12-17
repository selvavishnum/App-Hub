package com.tulsigroups.apphub;

import android.content.Context;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/** Two columns of cards. A half card fills the first gap that is open, so no hole stays in the middle. */
public class ShelfLayout extends ViewGroup {
    /** One card on the shelf. Its views live as long as it stands there, also while it moves. */
    static class Holder extends FrameLayout {
        final Shelf.Card card;

        /** Told when the person holds a finger on the card. */
        Runnable held;
        private float downX, downY;
        private boolean taken;
        private final Runnable hold = new Runnable() {
            @Override
            public void run() {
                if (held == null) return;
                taken = true;
                // What lies under the finger must not take this as a tap.
                MotionEvent cancel = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, downX, downY, 0);
                Holder.super.dispatchTouchEvent(cancel);
                cancel.recycle();
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                held.run();
            }
        };

        Holder(Context context, Shelf.Card card) {
            super(context);
            this.card = card;
        }

        /** A widget of another app takes its own touches. So the hold is seen here, before it gets them. */
        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                taken = false;
                downX = event.getX();
                downY = event.getY();
                removeCallbacks(hold);
                postDelayed(hold, ViewConfiguration.getLongPressTimeout());
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN
                    || Math.hypot(event.getX() - downX, event.getY() - downY) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                removeCallbacks(hold);
            }
            if (taken) return true;
            super.dispatchTouchEvent(event);
            return true;
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(hold);
            super.onDetachedFromWindow();
        }

        /** A list inside a card scrolls by itself, the shelf waits. */
        @Override
        public boolean onInterceptTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && overList(this, event.getX(), event.getY()))
                getParent().requestDisallowInterceptTouchEvent(true);
            return super.onInterceptTouchEvent(event);
        }

        private static boolean overList(ViewGroup group, float x, float y) {
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View child = group.getChildAt(i);
                if (child.getVisibility() != VISIBLE) continue;
                float left = x + group.getScrollX() - child.getLeft(), top = y + group.getScrollY() - child.getTop();
                if (left < 0 || top < 0 || left >= child.getWidth() || top >= child.getHeight()) continue;
                if (child instanceof AbsListView && (child.canScrollVertically(1) || child.canScrollVertically(-1))) return true;
                if (child instanceof ViewGroup && overList((ViewGroup) child, left, top)) return true;
            }
            return false;
        }
    }

    final List<Holder> order = new ArrayList<>();
    private final int gap;

    public ShelfLayout(Context context) {
        super(context);
        gap = Math.round(12 * getResources().getDisplayMetrics().density);
    }

    void add(Holder holder) {
        order.add(holder);
        addView(holder);
        holder.setVisibility(holder.card.hidden ? GONE : VISIBLE);
    }

    void setHidden(Holder holder, boolean hidden) {
        holder.card.hidden = hidden;
        holder.setVisibility(hidden ? GONE : VISIBLE);
        requestLayout();
    }

    /** One step toward the front (-1) or the back (1), past the cards that are hidden. */
    void step(Holder holder, int way) {
        for (int to = order.indexOf(holder) + way; to >= 0 && to < order.size(); to += way) {
            if (order.get(to).card.hidden) continue;
            move(holder, to);
            return;
        }
    }

    /** The cards that stand on the shelf, in order. */
    private List<Holder> shown() {
        List<Holder> shown = new ArrayList<>();
        for (Holder holder : order) if (!holder.card.hidden) shown.add(holder);
        return shown;
    }

    void remove(Holder holder) {
        order.remove(holder);
        removeView(holder);
    }

    void move(Holder holder, int to) {
        if (to < 0 || to >= order.size()) return;
        order.remove(holder);
        order.add(to, holder);
        requestLayout();
    }

    /** The place of each card, in rows of half a width: {row, column}. */
    static int[][] places(int[] sizes) {
        int[][] places = new int[sizes.length][];
        List<boolean[]> taken = new ArrayList<>();
        for (int i = 0; i < sizes.length; i++) {
            int high = sizes[i] == Shelf.LARGE ? 2 : 1;
            for (int row = 0; places[i] == null; row++) {
                while (taken.size() < row + high) taken.add(new boolean[2]);
                boolean[] here = taken.get(row);
                if (sizes[i] == Shelf.HALF) {
                    if (!here[0]) places[i] = new int[]{row, 0};
                    else if (!here[1]) places[i] = new int[]{row, 1};
                    if (places[i] != null) here[places[i][1]] = true;
                } else {
                    boolean free = true;
                    for (int r = row; r < row + high; r++) free &= !taken.get(r)[0] && !taken.get(r)[1];
                    if (!free) continue;
                    for (int r = row; r < row + high; r++) taken.get(r)[0] = taken.get(r)[1] = true;
                    places[i] = new int[]{row, 0};
                }
            }
        }
        return places;
    }

    private int[] sizes(List<Holder> shown) {
        int[] sizes = new int[shown.size()];
        for (int i = 0; i < sizes.length; i++) sizes[i] = shown.get(i).card.size;
        return sizes;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec), half = (width - gap) / 2, rows = 0;
        List<Holder> shown = shown();
        int[][] places = places(sizes(shown));
        for (int i = 0; i < places.length; i++) {
            int size = shown.get(i).card.size, high = size == Shelf.LARGE ? 2 : 1;
            shown.get(i).measure(MeasureSpec.makeMeasureSpec(size == Shelf.HALF ? half : width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(half * high + gap * (high - 1), MeasureSpec.EXACTLY));
            rows = Math.max(rows, places[i][0] + high);
        }
        setMeasuredDimension(width, Math.max(0, rows * (half + gap) - gap));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int half = (r - l - gap) / 2;
        List<Holder> shown = shown();
        int[][] places = places(sizes(shown));
        for (int i = 0; i < places.length; i++) {
            Holder holder = shown.get(i);
            int x = places[i][1] * (half + gap), y = places[i][0] * (half + gap);
            holder.layout(x, y, x + holder.getMeasuredWidth(), y + holder.getMeasuredHeight());
        }
    }

    Holder at(float x, float y) {
        for (Holder holder : shown())
            if (x >= holder.getLeft() && x < holder.getRight() && y >= holder.getTop() && y < holder.getBottom()) return holder;
        return null;
    }
}
