package com.dsh.launcher4;

import android.animation.ValueAnimator;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;
import java.util.List;

/**
 * Folder content: a compact 2x2 preview for one-cell folders, or an inline grid for
 * large folders. Large folders can be continuous-scrolled or paged and may have
 * arbitrary grid shapes.
 */
public class FolderContentView extends View {
    private final Config.Item item;
    private final Config config;
    private final DesktopView workspace;
    private final FrameHost host;
    private final List<AppInfo> apps = new ArrayList<>();
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final int touchSlop;
    private final float gap;

    private int cols = 1;
    private int rows = 1;
    private int capacity = 1;
    private int pages = 1;
    private boolean small;
    private boolean labelsVisible = true;
    private boolean scrollMode = true;
    private int iconSize;
    private float cellW;
    private float cellH;
    private float maxScrollX;
    private float maxScrollY;
    private float scrollX;
    private float scrollY;
    private float downX;
    private float downY;
    private float downScrollX;
    private float downScrollY;
    private boolean moved;
    private int lastW;
    private int lastH;
    private ValueAnimator pageAnimator;

    public FolderContentView(Context context, Config.Item item, DesktopView workspace,
                             FrameHost host, Config config) {
        super(context);
        this.item = item;
        this.workspace = workspace;
        this.host = host;
        this.config = config;
        setWillNotDraw(false);
        setClickable(true);
        setFocusable(false);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        gap = Ui.dp(context, 2);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTextSize(Ui.sp(context, Device.labelSizeSp(context) + 1));
        labelPaint.setTypeface(Ui.typeface(context, config));
        labelPaint.setColor(0xFFFFFFFF);
        labelPaint.setShadowLayer(Ui.dp(context, 2), 0, Ui.dp(context, 1), 0xB0000000);
        fillPaint.setColor(0x2E000000);
        reloadApps();
    }

    private void reloadApps() {
        apps.clear();
        for (String key : item.children) {
            ComponentName cn = ComponentName.unflattenFromString(key);
            AppInfo app = AppRepository.get().find(getContext(), cn);
            if (app != null) apps.add(app);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        if (h <= 0) h = Ui.dp(getContext(), 80);
        setMeasuredDimension(w, h);
        computeLayout(w, h);
    }

    private void computeLayout(int w, int h) {
        lastW = w;
        lastH = h;
        if (w <= 0 || h <= 0) return;
        int wsCellW = Math.max(1, workspace.getCellWidthPx());
        int wsCellH = Math.max(1, workspace.getCellHeightPx());
        int autoCols = Math.max(1, Math.round(w / (float) wsCellW));
        int autoRows = Math.max(1, Math.round(h / (float) wsCellH));
        String folderType = item.folderType == null ? "auto" : item.folderType;
        cols = autoCols;
        rows = autoRows;
        if ("custom".equals(folderType) || "auto".equals(folderType)) {
            cols = item.folderColumns > 0 ? Math.max(1, Math.min(8, item.folderColumns)) : autoCols;
            rows = item.folderRows > 0 ? Math.max(1, Math.min(8, item.folderRows)) : autoRows;
        } else if ("folder".equals(folderType)) {
            cols = 1;
            rows = 1;
        }
        capacity = cols * rows;
        if ("folder".equals(folderType)) small = true;
        else if ("large".equals(folderType)) small = false;
        else small = capacity <= 1;
        scrollMode = !"page".equals(item.folderScrollMode);
        cellW = w / (float) cols;
        cellH = h / (float) rows;
        if (!small) {
            float labelH = labelPaint.descent() - labelPaint.ascent();
            labelsVisible = cellH > labelH + Ui.dp(getContext(), 20);
            int wsIcon = workspace.getIconSizePx();
            if (wsIcon <= 0) wsIcon = Device.iconSizePx(getContext(), wsCellW);
            float maxByHeight = cellH - (labelsVisible ? labelH + gap : Ui.dp(getContext(), 4));
            iconSize = Math.max(Ui.dp(getContext(), 8),
                    Math.round(Math.min(wsIcon, Math.min(cellW * 0.82f, maxByHeight))));
        } else {
            float labelH = labelPaint.descent() - labelPaint.ascent();
            int wsIcon = workspace.getIconSizePx();
            if (wsIcon <= 0) wsIcon = Device.iconSizePx(getContext(), wsCellW);
            float maxByHeight = h - labelH - gap;
            iconSize = Math.max(Ui.dp(getContext(), 12),
                    Math.round(Math.min(wsIcon, Math.min(w * 0.82f, maxByHeight))));
        }
        pages = Math.max(1, (apps.size() + capacity - 1) / capacity);
        int totalRows = (apps.size() + cols - 1) / cols;
        maxScrollY = Math.max(0, totalRows * cellH - h);
        maxScrollX = Math.max(0, (pages - 1) * w);
        scrollX = Math.max(0, Math.min(maxScrollX, scrollX));
        scrollY = Math.max(0, Math.min(maxScrollY, scrollY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (lastW != getWidth() || lastH != getHeight()) {
            computeLayout(getWidth(), getHeight());
        }
        if (small) drawSmall(canvas);
        else drawLarge(canvas);
    }

    private void drawSmall(Canvas canvas) {
        int w = getWidth();
        float tile = Math.min(iconSize, w);
        float left = (w - tile) / 2f;
        float top = 0;
        fillPaint.setColor(0x33FFFFFF);
        float radius = "circle".equals(config.iconShape) ? tile / 2f : tile * 0.24f;
        canvas.drawRoundRect(new RectF(left, top, left + tile, top + tile),
                radius, radius, fillPaint);
        if (apps.isEmpty()) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFFFFFFFF);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(tile * 0.42f);
            p.setTypeface(labelPaint.getTypeface());
            float base = top + tile / 2f - (p.descent() + p.ascent()) / 2f;
            canvas.drawText("+", w / 2f, base, p);
        } else {
            float margin = tile * 0.14f;
            float miniGap = tile * 0.07f;
            float mini = (tile - 2 * margin - miniGap) / 2f;
            int n = Math.min(4, apps.size());
            for (int i = 0; i < n; i++) {
                int col = i % 2;
                int row = i / 2;
                float l = left + margin + col * (mini + miniGap);
                float t = top + margin + row * (mini + miniGap);
                Bitmap bmp = IconLoader.getAppIcon(getContext(), apps.get(i), Math.max(1, Math.round(mini)), config);
                if (bmp != null) {
                    canvas.drawBitmap(bmp, null, new RectF(l, t, l + mini, t + mini), bitmapPaint);
                }
            }
        }
        float labelTop = top + tile + gap;
        float labelH = labelPaint.descent() - labelPaint.ascent();
        if (labelTop + labelH <= getHeight() + Ui.dp(getContext(), 2)) {
            CharSequence label = TextUtils.ellipsize(item.folderName, labelPaint,
                    Math.max(8, w - Ui.dp(getContext(), 6)), TextUtils.TruncateAt.END);
            float baseline = labelTop - labelPaint.ascent();
            canvas.drawText(label, 0, label.length(), w / 2f, baseline, labelPaint);
        }
    }

    private void drawLarge(Canvas canvas) {
        fillPaint.setColor(0x22000000);
        canvas.drawRoundRect(new RectF(0, 0, getWidth(), getHeight()),
                Ui.dp(getContext(), 22), Ui.dp(getContext(), 22), fillPaint);
        if (apps.isEmpty()) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xCCFFFFFF);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(Ui.sp(getContext(), 13));
            p.setTypeface(labelPaint.getTypeface());
            float base = getHeight() / 2f - (p.descent() + p.ascent()) / 2f;
            canvas.drawText("空文件夹 · 长按桌面设置", getWidth() / 2f, base, p);
            return;
        }
        float w = getWidth();
        if (scrollMode) {
            int firstRow = Math.max(0, (int) (scrollY / cellH));
            int lastRow = Math.min((apps.size() - 1) / cols, (int) ((scrollY + getHeight()) / cellH));
            for (int r = firstRow; r <= lastRow; r++) {
                for (int c = 0; c < cols; c++) {
                    int index = r * cols + c;
                    if (index >= apps.size()) break;
                    drawApp(canvas, apps.get(index), c * cellW, r * cellH - scrollY, cellW, cellH);
                }
            }
        } else {
            float pageWidth = w;
            int firstPage = Math.max(0, (int) Math.floor(scrollX / pageWidth));
            int lastPage = Math.min(pages - 1, (int) Math.floor((scrollX + pageWidth) / pageWidth));
            for (int p = firstPage; p <= lastPage; p++) {
                float pageLeft = p * pageWidth - scrollX;
                int start = p * capacity;
                for (int i = 0; i < capacity; i++) {
                    int index = start + i;
                    if (index >= apps.size()) break;
                    int c = i % cols;
                    int r = i / cols;
                    drawApp(canvas, apps.get(index), pageLeft + c * cellW, r * cellH,
                            cellW, cellH);
                }
            }
        }
    }

    private void drawApp(Canvas canvas, AppInfo app, float left, float top,
                         float width, float height) {
        float contentHeight = iconSize + (labelsVisible ? (labelPaint.descent() - labelPaint.ascent()) + gap : 0);
        float iconTop = top + Math.max(0, (height - contentHeight) / 2f);
        float iconLeft = left + (width - iconSize) / 2f;
        Bitmap bmp = IconLoader.getAppIcon(getContext(), app, iconSize, config);
        if (bmp != null) {
            canvas.drawBitmap(bmp, null, new RectF(iconLeft, iconTop,
                    iconLeft + iconSize, iconTop + iconSize), bitmapPaint);
        }
        if (labelsVisible) {
            float labelTop = iconTop + iconSize + gap;
            float baseline = labelTop - labelPaint.ascent();
            CharSequence label = TextUtils.ellipsize(app.label, labelPaint,
                    Math.max(8, width - Ui.dp(getContext(), 4)), TextUtils.TruncateAt.END);
            canvas.drawText(label, 0, label.length(), left + width / 2f, baseline, labelPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                cancelPageAnimation();
                downX = event.getX();
                downY = event.getY();
                downScrollX = scrollX;
                downScrollY = scrollY;
                moved = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (!moved && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) moved = true;
                if (!small && moved) {
                    if (scrollMode) {
                        scrollY = Math.max(0, Math.min(maxScrollY, downScrollY - dy));
                    } else {
                        scrollX = Math.max(0, Math.min(maxScrollX, downScrollX - dx));
                    }
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!moved) {
                    handleTap(downX, downY);
                } else if (!small && !scrollMode) {
                    snapToNearestPage();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (!small && !scrollMode) snapToNearestPage();
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void handleTap(float x, float y) {
        if (small || !item.folderDirectOpen) {
            host.onOpenFolder(item);
            return;
        }
        int index;
        if (scrollMode) {
            int col = (int) (x / Math.max(1f, cellW));
            int row = (int) ((y + scrollY) / Math.max(1f, cellH));
            index = row * cols + col;
        } else {
            int page = (int) Math.round(scrollX / Math.max(1f, getWidth()));
            page = Math.max(0, Math.min(pages - 1, page));
            float localX = x + scrollX - page * getWidth();
            int col = (int) (localX / Math.max(1f, cellW));
            int row = (int) (y / Math.max(1f, cellH));
            index = page * capacity + row * cols + col;
        }
        if (index >= 0 && index < apps.size()) {
            host.onOpenFolderApp(item, apps.get(index).component);
        } else {
            host.onOpenFolder(item);
        }
    }

    private void snapToNearestPage() {
        int width = getWidth();
        if (width <= 0) return;
        int target = Math.round(scrollX / width);
        target = Math.max(0, Math.min(pages - 1, target));
        animateToPage(target);
    }

    private void animateToPage(int target) {
        float end = target * (float) getWidth();
        if (Math.abs(end - scrollX) < 1f) {
            scrollX = end;
            invalidate();
            return;
        }
        cancelPageAnimation();
        pageAnimator = ValueAnimator.ofFloat(scrollX, end);
        pageAnimator.setDuration(180);
        pageAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                scrollX = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        pageAnimator.start();
    }

    private void cancelPageAnimation() {
        if (pageAnimator != null) {
            pageAnimator.cancel();
            pageAnimator = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelPageAnimation();
        super.onDetachedFromWindow();
    }

    public void reload() {
        reloadApps();
        scrollX = 0;
        scrollY = 0;
        requestLayout();
        invalidate();
    }
}
