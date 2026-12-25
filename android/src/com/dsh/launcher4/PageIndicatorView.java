package com.dsh.launcher4;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Small Pixel-style page dot indicator. Clicking it advances to the next page. */
public class PageIndicatorView extends View {
    private int page;
    private int count = 1;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public PageIndicatorView(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
        setContentDescription("翻页");
        paint.setColor(0xFFFFFFFF);
        paint.setShadowLayer(uiDp(2), 0, uiDp(1), 0xB0000000);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    private int uiDp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    public void setPage(int page, int count) {
        this.page = Math.max(0, page);
        this.count = Math.max(1, count);
        setContentDescription("第 " + (this.page + 1) + " 页，共 " + this.count + " 页");
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int spacing = uiDp(10);
        int height = uiDp(16);
        int width = Math.max(uiDp(20), count * spacing + uiDp(8));
        setMeasuredDimension(resolveSize(width, widthMeasureSpec),
                resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (count <= 1) return;
        int spacing = uiDp(10);
        int cy = getHeight() / 2;
        int total = count * spacing;
        int startX = (getWidth() - total) / 2 + spacing / 2;
        for (int i = 0; i < count; i++) {
            float cx = startX + i * spacing;
            if (i == page) {
                paint.setColor(0xFFFFFFFF);
                canvas.drawCircle(cx, cy, uiDp(3f), paint);
            } else {
                paint.setColor(0x99FFFFFF);
                canvas.drawCircle(cx, cy, uiDp(2f), paint);
            }
        }
    }
}
