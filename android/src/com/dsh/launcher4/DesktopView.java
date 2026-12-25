package com.dsh.launcher4;

import android.content.Context;
import android.animation.ValueAnimator;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Free-form desktop canvas with optional grid snapping. Item coordinates are
 * stored as fractions of the canvas so that any screen shape/aspect ratio works.
 */
public class DesktopView extends ViewGroup {
    public interface Host {
        void onItemMenu(Config.Item item, View anchor);
        void onDesktopMenu();
        void onDesktopTap(float rawX, float rawY);
        void onSwipeUp();
        void onPageChanged(int page, int count);
        void persistConfig();
        boolean onDropIntoFolder(Config.Item source, Config.Item folder);
        boolean onDropMergeApps(Config.Item source, Config.Item target);
        boolean onDropToDock(Config.Item source, float rawX, float rawY);
    }

    private static class DragState {
        View child;
        Config.Item item;
        int baseLeft;
        int baseTop;
        float offsetX;
        float offsetY;
        float downRawX;
        float downRawY;
        boolean moved;
        boolean external;
        float baseElevation;
        float baseTranslationZ;
    }

    private final Config config;
    private final Host host;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int touchSlop;
    private final Map<View, Config.Item> byView = new HashMap<>();
    private final Map<Config.Item, View> byItem = new HashMap<>();

    private boolean editMode;
    private int columns;
    private int rows;
    private int innerW;
    private int innerH;
    private int cellW;
    private int cellH;
    private int iconSize;
    private int padL;
    private int padT;
    private int padR;
    private int padB;
    private int page;
    private int pageCount = 1;
    private int extraPages = 0;
    private int reportedPage = -1;
    private int reportedPageCount = -1;

    private Runnable childLongPress;
    private Runnable edgePageRunnable;
    private boolean edgePageTriggered;
    private int edgePageDirection;
    private float edgeLastRawX;
    private float edgeLastRawY;
    private View pendingChild;
    private float downRawX;
    private float downRawY;
    private DragState drag;

    private Runnable backgroundLongPress;
    private boolean backgroundLongPressFired;
    private float bgDownRawX;
    private float bgDownRawY;
    private float bgLastRawX;
    private float bgLastRawY;

    private boolean swallowGesture;
    private boolean pageGestureActive;
    private boolean pageSettling;
    private boolean showAdjacentPages;
    private float pageOffset;
    private float pageGestureStartRawX;
    private long pageGestureStartTime;
    private ValueAnimator pageAnimator;

    public DesktopView(Context context, Config config, Host host) {
        super(context);
        this.config = config;
        this.host = host;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        int p = Ui.dp(context, 12);
        setPadding(p, Ui.dp(context, 6), p, Ui.dp(context, 6));
        setClipChildren(true);
        setClipToPadding(true);
        setFocusable(false);
    }

    public void addItemView(View view, Config.Item item) {
        if (view == null || item == null) return;
        byView.put(view, item);
        byItem.put(item, view);
        addView(view);
        requestLayout();
    }

    public void removeItemView(Config.Item item) {
        View view = byItem.remove(item);
        if (view != null) {
            byView.remove(view);
            removeView(view);
            requestLayout();
        }
    }

    public void clearItemViews() {
        byView.clear();
        byItem.clear();
        removeAllViews();
        requestLayout();
    }

    public View getViewFor(Config.Item item) {
        return byItem.get(item);
    }

    public Config.Item getItemFor(View view) {
        return byView.get(view);
    }

    public void setEditMode(boolean editMode) {
        this.editMode = editMode;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child instanceof EditModeAware) ((EditModeAware) child).setEditMode(editMode);
        }
    }

    public boolean isEditMode() {
        return editMode;
    }

    private float itemWidth(View child, Config.Item item) {
        if (child instanceof CellIconView) return cellW;
        if (item.w > 0) return Ui.dp(getContext(), item.w);
        if ("folder".equals(item.type)) return cellW;
        return child.getMeasuredWidth();
    }

    private float itemHeight(View child, Config.Item item) {
        if (child instanceof CellIconView) return cellH;
        if (item.h > 0) return Ui.dp(getContext(), item.h);
        if ("folder".equals(item.type)) return cellH;
        return child.getMeasuredHeight();
    }

    public int getCellWidthPx() { return cellW; }
    public int getCellHeightPx() { return cellH; }
    public int getIconSizePx() { return iconSize; }
    public int getColumns() { return columns; }
    public boolean isGridSnap() { return config.gridSnap; }
    public int getCurrentPage() { return page; }

    public boolean containsRaw(float rawX, float rawY) {
        int[] loc = new int[2];
        getLocationOnScreen(loc);
        float x = rawX - loc[0];
        float y = rawY - loc[1];
        return x >= 0 && y >= 0 && x < getWidth() && y < getHeight();
    }

    public Config.Item findItemAtRaw(float rawX, float rawY) {
        int[] loc = new int[2];
        getLocationOnScreen(loc);
        View child = findChildAt(rawX - loc[0], rawY - loc[1]);
        return child == null ? null : byView.get(child);
    }

    /** Places a newly added item at a screen drop position (snapping to a free cell when grid snap is on). */
    public void placeNewItemAtDrop(Config.Item item, float rawX, float rawY) {
        View view = byItem.get(item);
        if (view == null) return;
        int[] loc = new int[2];
        getLocationOnScreen(loc);
        float localX = rawX - loc[0] - padL;
        float localY = rawY - loc[1] - padT;
        if (config.gridSnap && cellW > 0 && cellH > 0) {
            int desiredCol = Math.round((localX - cellW / 2f) / (float) cellW);
            int desiredRow = Math.round((localY - cellH / 2f) / (float) cellH);
            float[] snapped = nearestFreeCell(item, view, cellW, cellH, desiredCol, desiredRow);
            item.x = snapped[0] / (float) Math.max(1, innerW);
            item.y = snapped[1] / (float) Math.max(1, innerH);
        } else {
            item.x = Math.max(0f, Math.min(1f, (localX - cellW / 2f) / (float) Math.max(1, innerW)));
            item.y = Math.max(0f, Math.min(1f, (localY - cellH / 2f) / (float) Math.max(1, innerH)));
        }
        requestLayout();
        host.persistConfig();
    }
    /**
     * Applies the restored page before the first layout pass. This avoids
     * drawing one frame of page 1 before jumping to the saved page.
     */
    public void setInitialPage(int requested) {
        pageCount = Math.max(1, maxPage() + 1);
        int target = Math.max(0, Math.min(pageCount - 1, requested));
        cancelPageAnimator();
        pageGestureActive = false;
        pageSettling = false;
        showAdjacentPages = false;
        pageOffset = 0f;
        clearPageTranslations();
        page = target;
        extraPages = 0;
        applyPageVisibility();
        reportPage();
        requestLayout();
    }

    public int getPageCount() { return Math.max(1, Math.max(pageCount, extraPages)); }

    /** Opens the next page; creates a temporary empty page when there is none. */
    public int openPageBeyondCurrent() {
        int target = page + 1;
        if (target >= getPageCount()) {
            extraPages = target + 1;
            pageCount = Math.max(pageCount, extraPages);
        }
        setCurrentPage(target);
        return page;
    }

    /** Opens the next page and carries a dragged home item onto it. */
    public void openNextPageForDrag(Config.Item item) {
        int target = openPageBeyondCurrent();
        if (item != null) {
            item.page = target;
            applyPageVisibility();
            reportPage();
            requestLayout();
        }
    }

    /** Opens the previous existing page and carries a dragged home item onto it. */
    public void openPreviousPageForDrag(Config.Item item) {
        if (page <= 0) return;
        int target = page - 1;
        setCurrentPage(target);
        if (item != null) {
            item.page = target;
            applyPageVisibility();
            reportPage();
            requestLayout();
        }
    }

    /** Drops pages that were only kept alive for an unfinished drag. */
    public void clearExtraPages() {
        if (extraPages <= 0) return;
        extraPages = 0;
        pageCount = Math.max(1, maxPage() + 1);
        if (page >= pageCount) setCurrentPage(pageCount - 1);
        else {
            applyPageVisibility();
            reportPage();
            requestLayout();
        }
    }

    public void setCurrentPage(int newPage) {
        int target = Math.max(0, Math.min(getPageCount() - 1, newPage));
        cancelPageAnimator();
        pageGestureActive = false;
        pageSettling = false;
        showAdjacentPages = false;
        pageOffset = 0;
        clearPageTranslations();
        if (target == page) {
            applyPageVisibility();
            requestLayout();
            reportPage();
            return;
        }
        page = target;
        applyPageVisibility();
        requestLayout();
        reportPage();
    }

    public void cyclePage() {
        if (getPageCount() <= 1) return;
        int target = (page + 1) % getPageCount();
        animateToPage(target);
    }

    /** Flip one page. direction > 0 goes to the next page, < 0 to the previous. */
    public void flipPage(int direction) {
        if (getPageCount() <= 1 || direction == 0) return;
        int target = page + (direction > 0 ? 1 : -1);
        if (target < 0 || target >= getPageCount()) return;
        animateToPage(target);
    }

    private void animateToPage(int target) {
        if (target == page) return;
        if (Math.abs(target - page) != 1) {
            setCurrentPage(target);
            return;
        }
        cancelPageAnimator();
        pageGestureActive = false;
        pageSettling = true;
        showAdjacentPages = true;
        pageOffset = 0f;
        applyPageVisibility();
        requestLayout();
        animatePageOffsetTo(target > page ? -getWidth() : getWidth(), target);
    }

    private void animatePageOffsetTo(float end, int targetPage) {
        cancelPageAnimator();
        final float start = pageOffset;
        pageSettling = true;
        pageGestureActive = false;
        final int target = targetPage;
        pageAnimator = ValueAnimator.ofFloat(start, end);
        pageAnimator.setDuration(300);
        pageAnimator.setInterpolator(new DecelerateInterpolator(1.8f));
        pageAnimator.addUpdateListener(animation -> {
            pageOffset = (Float) animation.getAnimatedValue();
            applyPageTranslations();
        });
        pageAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                pageAnimator = null;
                pageSettling = false;
                if (target != page) page = target;
                pageOffset = 0f;
                showAdjacentPages = false;
                clearPageTranslations();
                applyPageVisibility();
                requestLayout();
                reportPage();
            }
        });
        pageAnimator.start();
    }

    private void cancelPageAnimator() {
        if (pageAnimator != null) {
            ValueAnimator animator = pageAnimator;
            pageAnimator = null;
            animator.removeAllUpdateListeners();
            animator.removeAllListeners();
            animator.cancel();
        }
    }

    private float pageResistance(float distance) {
        return distance * 0.35f;
    }

    private boolean beginPageGesture(float rawX) {
        if (getPageCount() <= 1) return false;
        cancelPageAnimator();
        cancelChildLongPress();
        cancelBackgroundLongPress();
        pageGestureActive = true;
        pageSettling = false;
        pageGestureStartRawX = rawX;
        pageGestureStartTime = SystemClock.uptimeMillis();
        pageOffset = 0f;
        showAdjacentPages = true;
        applyPageVisibility();
        return true;
    }

    private void updatePageGesture(float rawX) {
        if (!pageGestureActive) return;
        float width = Math.max(1, getWidth());
        float dx = rawX - pageGestureStartRawX;
        if (dx < 0 && page >= getPageCount() - 1) dx = -pageResistance(-dx);
        if (dx > 0 && page <= 0) dx = pageResistance(dx);
        pageOffset = Math.max(-width, Math.min(width, dx));
        applyPageTranslations();
    }

    private void settlePageGesture(float rawX) {
        if (!pageGestureActive) return;
        float width = Math.max(1, getWidth());
        float dx = rawX - pageGestureStartRawX;
        long elapsed = Math.max(1L, SystemClock.uptimeMillis() - pageGestureStartTime);
        float velocity = dx / (float) elapsed;
        int target = page;
        if (dx < 0 && page < getPageCount() - 1
                && (Math.abs(dx) > width * 0.32f || velocity < -0.6f)) {
            target = page + 1;
        } else if (dx > 0 && page > 0
                && (Math.abs(dx) > width * 0.32f || velocity > 0.6f)) {
            target = page - 1;
        }
        pageGestureActive = false;
        pageSettling = true;
        if (target != page) {
            animatePageOffsetTo(target > page ? -width : width, target);
        } else {
            animatePageOffsetTo(0f, page);
        }
    }

    private void applyPageTranslations() {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == VISIBLE) {
                child.setTranslationX(pageOffset);
            }
        }
    }

    private void clearPageTranslations() {
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).setTranslationX(0f);
        }
    }

    private void reportPage() {
        if (reportedPage != page || reportedPageCount != getPageCount()) {
            reportedPage = page;
            reportedPageCount = getPageCount();
            host.onPageChanged(page, getPageCount());
        }
    }

    private void applyPageVisibility() {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            Config.Item item = byView.get(child);
            if (item == null) continue;
            boolean show = item.page == page
                    || (showAdjacentPages && (item.page == page - 1 || item.page == page + 1));
            int desired = show ? VISIBLE : GONE;
            if (child.getVisibility() != desired) child.setVisibility(desired);
        }
    }

    private int maxPage() {
        int max = 0;
        for (Config.Item item : byItem.keySet()) {
            if (item.page > max) max = item.page;
        }
        return max;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED || height <= 0) {
            height = Math.max(Ui.dp(getContext(), 160), getSuggestedMinimumHeight());
        }
        padL = getPaddingLeft();
        padT = getPaddingTop();
        padR = getPaddingRight();
        padB = getPaddingBottom();
        innerW = Math.max(1, width - padL - padR);
        innerH = Math.max(1, height - padT - padB);
        columns = config.homeColumns > 0
                ? Math.max(1, Math.min(12, config.homeColumns))
                : Math.max(1, Device.homeColumns(getContext()));
        cellW = Math.max(1, innerW / columns);
        int autoIcon = Device.iconSizePx(getContext(), cellW);
        int desiredIcon = autoIcon;
        if (!config.gridSnap && config.iconSizeDp > 0) {
            desiredIcon = Ui.dp(getContext(), Math.max(8, config.iconSizeDp));
        }
        float fontScale = getResources().getConfiguration().fontScale;
        int labelHeight = Math.round(Ui.sp(getContext(), Device.labelSizeSp(getContext()) + 1) * fontScale * 1.4f);
        if (config.homeRows > 0) {
            rows = Math.max(1, Math.min(16, config.homeRows));
            cellH = Math.max(1, innerH / rows);
            int maxByHeight = cellH - labelHeight - Ui.dp(getContext(), 4);
            iconSize = Math.max(Ui.dp(getContext(), 8),
                    Math.min(desiredIcon, Math.min(cellW, Math.max(Ui.dp(getContext(), 8), maxByHeight))));
        } else {
            iconSize = Math.max(Ui.dp(getContext(), 8), Math.min(desiredIcon, cellW));
            cellH = Math.max(1, iconSize + labelHeight + Ui.dp(getContext(), 6));
            rows = Math.max(1, innerH / Math.max(1, cellH));
        }
        pageCount = Math.max(Math.max(1, maxPage() + 1), extraPages);
        if (page >= pageCount) page = pageCount - 1;

        boolean sizesChanged = false;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            Config.Item item = byView.get(child);
            if (item == null) continue;
            if ("folder".equals(item.type)) {
                if (item.w <= 0) {
                    item.w = Math.max(1, Math.round(Ui.pxToDp(getContext(), cellW)));
                    sizesChanged = true;
                }
                if (item.h <= 0) {
                    item.h = Math.max(1, Math.round(Ui.pxToDp(getContext(), cellH)));
                    sizesChanged = true;
                }
            }
            if (child instanceof CellIconView) {
                CellIconView civ = (CellIconView) child;
                civ.setIconSize(iconSize);
                civ.setLabelTextSize(Device.labelSizeSp(getContext()) + 1);
                civ.setLabelWidth(cellW);
                child.measure(MeasureSpec.makeMeasureSpec(cellW, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(cellH, MeasureSpec.EXACTLY));
            } else {
                int w = item.w > 0 ? Ui.dp(getContext(), item.w) : child.getLayoutParams().width;
                int h = item.h > 0 ? Ui.dp(getContext(), item.h) : child.getLayoutParams().height;
                if (w <= 0) w = Math.min(innerW, cellW * 2);
                if (h <= 0) h = Math.min(innerH, cellH);
                w = Math.min(w, innerW);
                h = Math.min(h, innerH);
                child.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
            }
        }
        boolean reflowed = reflowGridIfPending();
        boolean placed = placeAutoItems();
        pageCount = Math.max(Math.max(1, maxPage() + 1), extraPages);
        if (page >= pageCount) page = pageCount - 1;
        applyPageVisibility();
        reportPage();
        setMeasuredDimension(width, height);
        if (placed || sizesChanged || reflowed) {
            post(new Runnable() {
                @Override
                public void run() {
                    host.persistConfig();
                }
            });
        }
    }

    /** Re-aligns existing items to the current grid after a density change. */
    private boolean reflowGridIfPending() {
        if (!config.pendingGridReflow) return false;
        config.pendingGridReflow = false;
        if (columns <= 0 || rows <= 0 || cellW <= 0 || cellH <= 0) return true;
        final int cols = columns;
        final int rowCount = rows;
        List<View> items = new ArrayList<>();
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            Config.Item item = byView.get(child);
            if (item == null || item.x < 0 || item.y < 0) continue;
            items.add(child);
        }
        if (items.isEmpty()) return true;
        final int fCols = cols;
        final int fRows = rowCount;
        items.sort((a, b) -> {
            Config.Item ia = byView.get(a);
            Config.Item ib = byView.get(b);
            if (ia == null || ib == null) return 0;
            if (ia.page != ib.page) return Integer.compare(ia.page, ib.page);
            int ra = Math.max(0, Math.min(fRows - 1, Math.round(ia.y * fRows)));
            int rb = Math.max(0, Math.min(fRows - 1, Math.round(ib.y * fRows)));
            if (ra != rb) return Integer.compare(ra, rb);
            int ca = Math.max(0, Math.min(fCols - 1, Math.round(ia.x * fCols)));
            int cb = Math.max(0, Math.min(fCols - 1, Math.round(ib.x * fCols)));
            return Integer.compare(ca, cb);
        });
        int lastPage = Integer.MIN_VALUE;
        boolean[][] occupied = null;
        for (View child : items) {
            Config.Item item = byView.get(child);
            if (item == null) continue;
            if (item.page != lastPage) {
                occupied = new boolean[rowCount][cols];
                lastPage = item.page;
            }
            int spanW = Math.max(1, Math.min(cols, (int) Math.ceil(
                    itemWidth(child, item) / (float) cellW - 0.0001f)));
            int spanH = Math.max(1, Math.min(rowCount, (int) Math.ceil(
                    itemHeight(child, item) / (float) cellH - 0.0001f)));
            int desiredCol = Math.max(0, Math.min(cols - spanW,
                    Math.round(item.x * cols)));
            int desiredRow = Math.max(0, Math.min(rowCount - spanH,
                    Math.round(item.y * rowCount)));
            int bestCol = -1;
            int bestRow = -1;
            int bestDist = Integer.MAX_VALUE;
            for (int r = 0; r <= rowCount - spanH; r++) {
                for (int c = 0; c <= cols - spanW; c++) {
                    if (!cellsFree(occupied, c, r, spanW, spanH)) continue;
                    int dist = (c - desiredCol) * (c - desiredCol)
                            + (r - desiredRow) * (r - desiredRow);
                    if (dist < bestDist) {
                        bestDist = dist;
                        bestCol = c;
                        bestRow = r;
                    }
                }
            }
            if (bestCol < 0) continue;
            for (int r = bestRow; r < bestRow + spanH; r++) {
                for (int c = bestCol; c < bestCol + spanW; c++) {
                    occupied[r][c] = true;
                }
            }
            item.x = bestCol * cellW / (float) Math.max(1, innerW);
            item.y = bestRow * cellH / (float) Math.max(1, innerH);
        }
        return true;
    }

    private static boolean cellsFree(boolean[][] occupied, int col, int row,
                                     int spanW, int spanH) {
        if (occupied == null) return true;
        int rows = occupied.length;
        if (row < 0 || col < 0 || row + spanH > rows) return false;
        int cols = rows == 0 ? 0 : occupied[0].length;
        if (col + spanW > cols) return false;
        for (int r = row; r < row + spanH; r++) {
            for (int c = col; c < col + spanW; c++) {
                if (occupied[r][c]) return false;
            }
        }
        return true;
    }

    /** Gives newly added items a free grid cell and stores normalized positions. */
    private boolean placeAutoItems() {
        boolean changed = false;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            Config.Item item = byView.get(child);
            if (item == null || (item.x >= 0f && item.y >= 0f)) continue;
            float w = itemWidth(child, item);
            float h = itemHeight(child, item);
            int dims = Math.min(child.getMeasuredWidth(), innerW);
            if (dims > 0) w = dims;
            int dimh = Math.min(child.getMeasuredHeight(), innerH);
            if (dimh > 0) h = dimh;
            int maxPaper = maxPage();
            int[] order = new int[maxPaper + 2];
            int idx = 0;
            order[idx++] = Math.min(page, maxPaper);
            for (int p = 0; p <= maxPaper; p++) {
                if (p != Math.min(page, maxPaper)) order[idx++] = p;
            }
            order[idx++] = maxPaper + 1;
            int chosenPage = order[idx - 1];
            float[] pos = null;
            for (int j = 0; j < idx; j++) {
                float[] candidate = findFreeCellOnPage(child, w, h, order[j]);
                if (candidate != null) {
                    pos = candidate;
                    chosenPage = order[j];
                    break;
                }
            }
            if (pos == null) pos = new float[]{0, 0};
            item.page = chosenPage;
            item.x = pos[0] / Math.max(1, innerW);
            item.y = pos[1] / Math.max(1, innerH);
            changed = true;
        }
        return changed;
    }

    private float[] findFreeCellOnPage(View self, float w, float h, int pageIndex) {
        int rowCount = Math.max(1, rows);
        int spanW = Math.max(1, Math.min(columns, (int) Math.ceil(w / (float) cellW - 0.0001f)));
        int spanH = Math.max(1, Math.min(rowCount, (int) Math.ceil(h / (float) cellH - 0.0001f)));
        int maxCol = Math.max(0, columns - spanW);
        int maxRow = Math.max(0, rowCount - spanH);
        List<int[]> cells = new ArrayList<>();
        for (int r = 0; r <= maxRow; r++) {
            for (int c = 0; c <= maxCol; c++) cells.add(new int[]{c, r});
        }
        cells.sort(Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
        for (int[] cell : cells) {
            float left = cell[0] * cellW;
            float top = cell[1] * cellH;
            if (!overlaps(self, left, top, w, h, pageIndex)) return new float[]{left, top};
        }
        return null;
    }

    private boolean overlaps(View self, float left, float top, float w, float h, int pageIndex) {
        RectF mine = new RectF(left, top, left + w, top + h);
        // Positions are stored as normalized floats; tolerate sub-pixel drift so
        // an adjacent icon's rounded edge does not make an otherwise empty cell
        // look occupied forever.
        final float tol = 1f;
        for (int i = 0; i < getChildCount(); i++) {
            View other = getChildAt(i);
            if (other == self) continue;
            // Hidden views (for example while switching pages) must not reserve
            // an invisible cell on the current page.
            if (other.getVisibility() != VISIBLE) continue;
            Config.Item oi = byView.get(other);
            if (oi == null || oi.x < 0 || oi.y < 0 || oi.page != pageIndex) continue;
            float ow = itemWidth(other, oi);
            float oh = itemHeight(other, oi);
            float ol = oi.x * innerW;
            float ot = oi.y * innerH;
            RectF rect = new RectF(ol, ot, ol + ow, ot + oh);
            float overlapX = Math.min(mine.right, rect.right) - Math.max(mine.left, rect.left);
            float overlapY = Math.min(mine.bottom, rect.bottom) - Math.max(mine.top, rect.top);
            if (overlapX > tol && overlapY > tol) return true;
        }
        return false;
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = getWidth();
        int height = getHeight();
        padL = getPaddingLeft();
        padT = getPaddingTop();
        padR = getPaddingRight();
        padB = getPaddingBottom();
        innerW = Math.max(1, width - padL - padR);
        innerH = Math.max(1, height - padT - padB);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            Config.Item item = byView.get(child);
            if (item == null) continue;
            int w = child.getMeasuredWidth();
            int h = child.getMeasuredHeight();
            float nx = Math.max(0f, Math.min(1f, item.x < 0 ? 0f : item.x));
            float ny = Math.max(0f, Math.min(1f, item.y < 0 ? 0f : item.y));
            int pageX = (item.page - page) * getWidth();
            int left = padL + Math.round(nx * innerW);
            int top = padT + Math.round(ny * innerH);
            if (left + w > padL + innerW) left = Math.max(padL, padL + innerW - w);
            if (left < padL) left = padL;
            if (top + h > padT + innerH) top = Math.max(padT, padT + innerH - h);
            if (top < padT) top = padT;
            left += pageX;
            child.layout(left, top, left + w, top + h);
        }
    }

    private View findChildAt(float x, float y) {
        for (int i = getChildCount() - 1; i >= 0; i--) {
            View child = getChildAt(i);
            if (child.getVisibility() != VISIBLE) continue;
            if (x >= child.getLeft() && x < child.getRight()
                    && y >= child.getTop() && y < child.getBottom()) return child;
        }
        return null;
    }

    private View findDropTarget(float rawX, float rawY, View exclude) {
        int[] loc = new int[2];
        getLocationOnScreen(loc);
        float x = rawX - loc[0];
        float y = rawY - loc[1];
        for (int i = getChildCount() - 1; i >= 0; i--) {
            View child = getChildAt(i);
            if (child == exclude || child.getVisibility() != VISIBLE) continue;
            if (x >= child.getLeft() && x < child.getRight()
                    && y >= child.getTop() && y < child.getBottom()) return child;
        }
        return null;
    }

    private void cancelChildLongPress() {
        if (childLongPress != null) handler.removeCallbacks(childLongPress);
        childLongPress = null;
        pendingChild = null;
    }

    private void cancelBackgroundLongPress() {
        if (backgroundLongPress != null) handler.removeCallbacks(backgroundLongPress);
        backgroundLongPress = null;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            swallowGesture = false;
            cancelChildLongPress();
            cancelBackgroundLongPress();
            downRawX = ev.getRawX();
            downRawY = ev.getRawY();
            pendingChild = findChildAt(ev.getX(), ev.getY());
            if (pendingChild instanceof CellIconView || pendingChild instanceof FolderFrame) {
                final View target = pendingChild;
                childLongPress = new Runnable() {
                    @Override
                    public void run() {
                        childLongPress = null;
                        if (target.getParent() == DesktopView.this) {
                            startDrag(target, downRawX, downRawY, false);
                        }
                    }
                };
                handler.postDelayed(childLongPress, ViewConfiguration.getLongPressTimeout() + 60L);
            }
            return false;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (drag != null && !drag.external) return true;
            if (pageGestureActive) return true;
            if (!pageSettling && drag == null && pendingChild instanceof CellIconView
                    && getPageCount() > 1) {
                float dx = ev.getRawX() - downRawX;
                float dy = ev.getRawY() - downRawY;
                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.35f) {
                    if (beginPageGesture(downRawX)) {
                        updatePageGesture(ev.getRawX());
                        return true;
                    }
                }
            }
            if (!pageSettling && drag == null && pendingChild instanceof CellIconView) {
                float dx = ev.getRawX() - downRawX;
                float dy = ev.getRawY() - downRawY;
                if (dy < -touchSlop && Math.abs(dy) > Math.abs(dx) * 1.35f) {
                    cancelChildLongPress();
                    cancelBackgroundLongPress();
                    swallowGesture = true;
                    host.onSwipeUp();
                    return true;
                }
            }
            if (pendingChild != null && childLongPress != null) {
                float dx = ev.getRawX() - downRawX;
                float dy = ev.getRawY() - downRawY;
                if (dx * dx + dy * dy > touchSlop * touchSlop) {
                    cancelChildLongPress();
                }
            }
            return false;
        }
        if (action == MotionEvent.ACTION_UP) {
            cancelChildLongPress();
            if (swallowGesture) {
                swallowGesture = false;
                return true;
            }
            if (pageGestureActive) return true;
            if (drag != null && !drag.external) return true;
            return false;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            cancelChildLongPress();
            swallowGesture = false;
            if (pageGestureActive) return true;
            return false;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (swallowGesture) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                swallowGesture = false;
            }
            return true;
        }
        if (pageGestureActive) {
            switch (action) {
                case MotionEvent.ACTION_MOVE:
                    updatePageGesture(ev.getRawX());
                    return true;
                case MotionEvent.ACTION_UP:
                    settlePageGesture(ev.getRawX());
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    settlePageGesture(pageGestureStartRawX);
                    return true;
                default:
                    return true;
            }
        }
        if (drag != null && !drag.external) {
            switch (action) {
                case MotionEvent.ACTION_MOVE:
                    moveDrag(ev.getRawX(), ev.getRawY());
                    return true;
                case MotionEvent.ACTION_UP:
                    endDrag(ev.getRawX(), ev.getRawY(), true);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    endDrag(ev.getRawX(), ev.getRawY(), false);
                    return true;
                default:
                    return true;
            }
        }
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                bgDownRawX = ev.getRawX();
                bgDownRawY = ev.getRawY();
                bgLastRawX = bgDownRawX;
                bgLastRawY = bgDownRawY;
                backgroundLongPressFired = false;
                backgroundLongPress = new Runnable() {
                    @Override
                    public void run() {
                        backgroundLongPress = null;
                        backgroundLongPressFired = true;
                        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                        host.onDesktopMenu();
                        cancelBackgroundLongPress();
                    }
                };
                handler.postDelayed(backgroundLongPress, ViewConfiguration.getLongPressTimeout() + 80L);
                return true;
            case MotionEvent.ACTION_MOVE:
                bgLastRawX = ev.getRawX();
                bgLastRawY = ev.getRawY();
                if (backgroundLongPress != null) {
                    float dx = bgLastRawX - bgDownRawX;
                    float dy = bgLastRawY - bgDownRawY;
                    if (dx * dx + dy * dy > touchSlop * touchSlop) cancelBackgroundLongPress();
                }
                if (!pageSettling && getPageCount() > 1) {
                    float dx = bgLastRawX - bgDownRawX;
                    float dy = bgLastRawY - bgDownRawY;
                    if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.35f) {
                        if (beginPageGesture(bgDownRawX)) {
                            updatePageGesture(bgLastRawX);
                            return true;
                        }
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
                cancelBackgroundLongPress();
                if (backgroundLongPressFired) {
                    backgroundLongPressFired = false;
                    return true;
                }
                float dx = ev.getRawX() - bgDownRawX;
                float dy = ev.getRawY() - bgDownRawY;
                float swipeThreshold = Math.min(Ui.dp(getContext(), 80), Math.max(Ui.dp(getContext(), 24), getHeight() / 5));
                if (dy < -swipeThreshold && Math.abs(dy) > Math.abs(dx) * 1.2f) {
                    host.onSwipeUp();
                } else if (Math.abs(dx) < touchSlop && Math.abs(dy) < touchSlop) {
                    host.onDesktopTap(ev.getRawX(), ev.getRawY());
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                cancelBackgroundLongPress();
                backgroundLongPressFired = false;
                return true;
        }
        return super.onTouchEvent(ev);
    }

    /** Called by widget/card header handles to start dragging from outside this view's touch path. */
    public boolean startExternalDrag(View child, MotionEvent ev) {
        Config.Item item = byView.get(child);
        if (item == null) return false;
        startDrag(child, ev.getRawX(), ev.getRawY(), true);
        return true;
    }

    public void externalDragMove(MotionEvent ev) {
        if (drag != null && drag.external) moveDrag(ev.getRawX(), ev.getRawY());
    }

    public void externalDragEnd(MotionEvent ev, boolean showMenu) {
        if (drag != null && drag.external) endDrag(ev.getRawX(), ev.getRawY(), showMenu);
    }

    private void startDrag(View child, float rawX, float rawY, boolean external) {
        if (child == null) return;
        Config.Item item = byView.get(child);
        if (item == null) return;
        cancelChildLongPress();
        cancelBackgroundLongPress();
        DragState d = new DragState();
        d.child = child;
        d.item = item;
        d.baseLeft = child.getLeft();
        d.baseTop = child.getTop();
        int[] loc = new int[2];
        getLocationOnScreen(loc);
        d.offsetX = rawX - (loc[0] + child.getLeft());
        d.offsetY = rawY - (loc[1] + child.getTop());
        d.downRawX = rawX;
        d.downRawY = rawY;
        d.baseElevation = child.getElevation();
        d.baseTranslationZ = child.getTranslationZ();
        d.external = external;
        drag = d;
        setDragGestureExclusion(true);
        cancelEdgePageTimer();
        edgePageTriggered = false;
        edgePageDirection = 0;
        child.setElevation(d.baseElevation + Ui.dp(getContext(), 10));
        child.setScaleX(1.03f);
        child.setScaleY(1.03f);
        child.setAlpha(0.96f);
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
    }

    private void moveDrag(float rawX, float rawY) {
        if (drag == null) return;
        int[] loc = new int[2];
        getLocationOnScreen(loc);
        float left = rawX - loc[0] - drag.offsetX;
        float top = rawY - loc[1] - drag.offsetY;
        float maxLeft = Math.max(padL, getWidth() - padR - drag.child.getWidth());
        float maxTop = Math.max(padT, getHeight() - padB - drag.child.getHeight());
        left = Math.max(padL, Math.min(maxLeft, left));
        top = Math.max(padT, Math.min(maxTop, top));
        drag.child.setTranslationX(left - drag.baseLeft);
        drag.child.setTranslationY(top - drag.baseTop);
        float dx = rawX - drag.downRawX;
        float dy = rawY - drag.downRawY;
        if (dx * dx + dy * dy > touchSlop * touchSlop) drag.moved = true;
        updateEdgePageTimer(rawX, rawY);
    }

    private void setDragGestureExclusion(boolean active) {
        if (Build.VERSION.SDK_INT < 29) return;
        try {
            if (active) {
                int w = getWidth();
                int h = getHeight();
                int edge = Ui.dp(getContext(), 64);
                List<Rect> rects = new ArrayList<>();
                rects.add(new Rect(0, 0, Math.min(w, edge), h));
                rects.add(new Rect(Math.max(0, w - edge), 0, w, h));
                setSystemGestureExclusionRects(rects);
            } else {
                setSystemGestureExclusionRects(new ArrayList<Rect>());
            }
        } catch (Throwable ignored) {
        }
    }

    private void cancelEdgePageTimer() {
        if (edgePageRunnable != null) {
            handler.removeCallbacks(edgePageRunnable);
            edgePageRunnable = null;
        }
        edgePageDirection = 0;
    }

    private void syncDragBaseToCurrentPage() {
        if (drag == null || drag.child == null || drag.item == null) return;
        int w = drag.child.getWidth();
        int h = drag.child.getHeight();
        float nx = Math.max(0f, Math.min(1f, drag.item.x < 0 ? 0f : drag.item.x));
        float ny = Math.max(0f, Math.min(1f, drag.item.y < 0 ? 0f : drag.item.y));
        int left = padL + Math.round(nx * innerW);
        int top = padT + Math.round(ny * innerH);
        if (left + w > padL + innerW) left = Math.max(padL, padL + innerW - w);
        if (left < padL) left = padL;
        if (top + h > padT + innerH) top = Math.max(padT, padT + innerH - h);
        if (top < padT) top = padT;
        drag.baseLeft = left;
        drag.baseTop = top;
    }

    private void updateEdgePageTimer(float rawX, float rawY) {
        if (drag == null) return;
        edgeLastRawX = rawX;
        edgeLastRawY = rawY;
        int width = getResources().getDisplayMetrics().widthPixels;
        int edge = Ui.dp(getContext(), 24);
        int direction = 0;
        if (rawX >= width - edge) direction = 1;
        else if (rawX <= edge) direction = -1;
        if (direction < 0 && page <= 0) direction = 0;
        if (!edgePageTriggered && direction != 0) {
            if (edgePageRunnable == null || edgePageDirection != direction) {
                cancelEdgePageTimer();
                edgePageDirection = direction;
                final int turnDirection = direction;
                edgePageRunnable = new Runnable() {
                    @Override
                    public void run() {
                        edgePageRunnable = null;
                        if (drag == null) return;
                        edgePageTriggered = true;
                        if (turnDirection > 0) openNextPageForDrag(drag.item);
                        else openPreviousPageForDrag(drag.item);
                        syncDragBaseToCurrentPage();
                        moveDrag(edgeLastRawX, edgeLastRawY);
                    }
                };
                handler.postDelayed(edgePageRunnable, 500L);
            }
        } else {
            cancelEdgePageTimer();
        }
    }

    private void endDrag(float rawX, float rawY, boolean showMenu) {
        if (drag == null) return;
        DragState d = drag;
        drag = null;
        setDragGestureExclusion(false);
        cancelEdgePageTimer();
        edgePageTriggered = false;
        clearExtraPages();
        d.child.setTranslationZ(d.baseTranslationZ);
        d.child.setElevation(d.baseElevation);
        d.child.setScaleX(1f);
        d.child.setScaleY(1f);
        d.child.setAlpha(1f);
        if (!d.moved) {
            if (showMenu) host.onItemMenu(d.item, d.child);
            requestLayout();
            return;
        }
        if ("app".equals(d.item.type) && host.onDropToDock(d.item, rawX, rawY)) return;
        View dropTarget = findDropTarget(rawX, rawY, d.child);
        if (dropTarget != null) {
            Config.Item target = byView.get(dropTarget);
            if (target != null && "app".equals(d.item.type)) {
                if ("folder".equals(target.type)) {
                    if (host.onDropIntoFolder(d.item, target)) return;
                } else if ("app".equals(target.type) && !d.item.component.equals(target.component)) {
                    if (host.onDropMergeApps(d.item, target)) return;
                }
            }
        }
        int[] loc = new int[2];
        getLocationOnScreen(loc);
        float left = rawX - loc[0] - d.offsetX;
        float top = rawY - loc[1] - d.offsetY;
        int w = d.child.getWidth();
        int h = d.child.getHeight();
        float maxLeft = Math.max(padL, getWidth() - padR - w);
        float maxTop = Math.max(padT, getHeight() - padB - h);
        left = Math.max(padL, Math.min(maxLeft, left));
        top = Math.max(padT, Math.min(maxTop, top));
        if (config.gridSnap) {
            int desiredCol = Math.round((left - padL) / (float) Math.max(1, cellW));
            int desiredRow = Math.round((top - padT) / (float) Math.max(1, cellH));
            float[] snapped = nearestFreeCell(d.item, d.child, w, h, desiredCol, desiredRow);
            left = padL + snapped[0];
            top = padT + snapped[1];
        }
        float nx = (left - padL) / (float) Math.max(1, innerW);
        float ny = (top - padT) / (float) Math.max(1, innerH);
        nx = Math.max(0f, Math.min(1f, nx));
        ny = Math.max(0f, Math.min(1f, ny));
        d.item.x = nx;
        d.item.y = ny;
        d.child.setTranslationX(0f);
        d.child.setTranslationY(0f);
        requestLayout();
        host.persistConfig();
    }

    private float[] nearestFreeCell(Config.Item self, View selfView, int w, int h, int desiredCol, int desiredRow) {
        int rowCount = Math.max(1, rows);
        int spanW = Math.max(1, Math.min(columns, (int) Math.ceil(w / (float) cellW - 0.0001f)));
        int spanH = Math.max(1, Math.min(rowCount, (int) Math.ceil(h / (float) cellH - 0.0001f)));
        int maxCol = Math.max(0, columns - spanW);
        int maxRow = Math.max(0, rowCount - spanH);
        int dc = Math.max(0, Math.min(maxCol, desiredCol));
        int dr = Math.max(0, Math.min(maxRow, desiredRow));
        List<int[]> cells = new ArrayList<>();
        for (int r = 0; r <= maxRow; r++) {
            for (int c = 0; c <= maxCol; c++) cells.add(new int[]{c, r});
        }
        final int fdc = dc;
        final int fdr = dr;
        cells.sort(Comparator.comparingInt(c -> {
            int dx = c[0] - fdc;
            int dy = c[1] - fdr;
            return dx * dx + dy * dy;
        }));
        for (int[] cell : cells) {
            float left = cell[0] * cellW;
            float top = cell[1] * cellH;
            if (!overlaps(selfView, left, top, w, h, self.page)) return new float[]{left, top};
        }
        return new float[]{dc * cellW, dr * cellH};
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelEdgePageTimer();
        cancelPageAnimator();
        cancelChildLongPress();
        cancelBackgroundLongPress();
        super.onDetachedFromWindow();
    }

    /** Updates an item's dimensions (widget resize) and requests layout. */
    public void resizeItem(Config.Item item, int widthDp, int heightDp) {
        item.w = Math.max(56, widthDp);
        item.h = Math.max(56, heightDp);
        int wpx = Ui.dp(getContext(), item.w);
        int hpx = Ui.dp(getContext(), item.h);
        if (innerW > 0) item.x = Math.max(0f, Math.min(1f,
                Math.min(item.x < 0 ? 0f : item.x, Math.max(0f, (innerW - wpx) / (float) innerW))));
        if (innerH > 0) item.y = Math.max(0f, Math.min(1f,
                Math.min(item.y < 0 ? 0f : item.y, Math.max(0f, (innerH - hpx) / (float) innerH))));
        View view = byItem.get(item);
        if (view != null) {
            if (view.getLayoutParams() != null) {
                view.getLayoutParams().width = wpx;
                view.getLayoutParams().height = hpx;
            }
            view.requestLayout();
        }
        requestLayout();
        host.persistConfig();
    }
}
