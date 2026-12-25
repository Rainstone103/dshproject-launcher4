package com.dsh.launcher4;

import android.content.ComponentName;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

/** Lets the user pick the crop centre of a manually chosen app icon. */
public class IconCropActivity extends BaseActivity {
    public static final String EXTRA_COMPONENT = "component";
    private String component;
    private String imagePath;
    private Bitmap bitmap;
    private float cropX = 0.5f;
    private float cropY = 0.5f;
    private CropPreviewView preview;
    private SeekBar seekX;
    private SeekBar seekY;
    private boolean syncingSeek;

    private static final class CropPreviewView extends View {
        private Bitmap bitmap;
        private String shape = "squircle";
        private float cropX = 0.5f;
        private float cropY = 0.5f;
        private float downX;
        private float downY;
        private float downCropX;
        private float downCropY;
        private OnCropChanged listener;

        CropPreviewView(android.content.Context context) {
            super(context);
            setClickable(true);
        }

        void setBitmap(Bitmap bitmap) {
            this.bitmap = bitmap;
            invalidate();
        }

        void setShape(String shape) {
            this.shape = shape == null ? "squircle" : shape;
            invalidate();
        }

        void setCrop(float x, float y) {
            cropX = clamp(x);
            cropY = clamp(y);
            invalidate();
        }

        float cropX() { return cropX; }
        float cropY() { return cropY; }

        void setOnCropChanged(OnCropChanged listener) {
            this.listener = listener;
        }

        private static float clamp(float v) {
            return Math.max(0f, Math.min(1f, v));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (bitmap == null) return;
            int size = Math.min(getWidth(), getHeight());
            if (size <= 0) return;
            int bw = bitmap.getWidth();
            int bh = bitmap.getHeight();
            if (bw <= 0 || bh <= 0) return;
            float scale = Math.max(size / (float) bw, size / (float) bh);
            int cw = Math.round(size / scale);
            int ch = Math.round(size / scale);
            int maxSx = Math.max(0, bw - cw);
            int maxSy = Math.max(0, bh - ch);
            int sx = Math.round(maxSx * cropX);
            int sy = Math.round(maxSy * cropY);
            Path clip = IconLoader.shapePath(size, shape);
            canvas.save();
            canvas.clipPath(clip);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            canvas.drawBitmap(bitmap, new android.graphics.Rect(sx, sy, sx + cw, sy + ch),
                    new RectF(0, 0, size, size), paint);
            canvas.restore();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (bitmap == null) return super.onTouchEvent(event);
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                downCropX = cropX;
                downCropY = cropY;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                int size = Math.min(getWidth(), getHeight());
                int bw = bitmap.getWidth();
                int bh = bitmap.getHeight();
                if (size > 0 && bw > 0 && bh > 0) {
                    float scale = Math.max(size / (float) bw, size / (float) bh);
                    int cw = Math.round(size / scale);
                    int ch = Math.round(size / scale);
                    int maxSx = Math.max(0, bw - cw);
                    int maxSy = Math.max(0, bh - ch);
                    if (maxSx > 0) {
                        float nx = downCropX - ((event.getX() - downX) / scale) / maxSx;
                        cropX = clamp(nx);
                    }
                    if (maxSy > 0) {
                        float ny = downCropY - ((event.getY() - downY) / scale) / maxSy;
                        cropY = clamp(ny);
                    }
                    invalidate();
                    if (listener != null) listener.onChanged(cropX, cropY);
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                if (action == MotionEvent.ACTION_UP) performClick();
                return true;
            }
            return true;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }
    }

    private interface OnCropChanged {
        void onChanged(float x, float y);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        component = getIntent().getStringExtra(EXTRA_COMPONENT);
        if (component == null || component.isEmpty()) {
            finish();
            return;
        }
        imagePath = config.icons.get(component);
        if (imagePath == null || imagePath.isEmpty()) {
            finish();
            return;
        }
        File imageFile = new File(DataStore.root(this), imagePath);
        bitmap = BitmapFactory.decodeFile(imageFile.getAbsolutePath());
        if (bitmap == null) {
            finish();
            return;
        }
        String cropText = config.iconCrops.get(component);
        if (cropText != null && !cropText.isEmpty()) {
            try {
                String[] parts = cropText.split(",");
                if (parts.length > 1) {
                    cropX = clamp(Float.parseFloat(parts[0]));
                    cropY = clamp(Float.parseFloat(parts[1]));
                }
            } catch (Throwable ignored) {}
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(palette.bg);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 16));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(palette.onSurface);
        back.setClickable(true);
        back.setContentDescription("返回");
        int bs = Ui.dp(this, 40);
        back.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(bs, bs));
        TextView title = text("编辑图标裁剪", 20, palette.onSurface);
        title.setTypeface(typeface, android.graphics.Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView hint = text("拖动图片，或使用下方滑块调整图标裁剪位置。仅影响 Launcher4 显示的图标。",
                13, palette.onSurfaceVariant);
        hint.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 10));
        root.addView(hint);

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int previewSize = Math.max(Ui.dp(this, 140),
                Math.min(Ui.dp(this, 300), screenW - Ui.dp(this, 100)));
        preview = new CropPreviewView(this);
        preview.setBitmap(bitmap);
        preview.setShape(config.iconShape);
        preview.setCrop(cropX, cropY);
        LinearLayout previewWrap = new LinearLayout(this);
        previewWrap.setGravity(Gravity.CENTER);
        previewWrap.addView(preview, new LinearLayout.LayoutParams(previewSize, previewSize));
        root.addView(previewWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(label("水平位置"));
        seekX = makeSeek();
        seekY = makeSeek();
        root.addView(seekX, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(label("垂直位置"));
        root.addView(seekY, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final boolean[] syncing = {false};
        syncingSeek = syncing[0];
        seekX.setProgress(Math.round(cropX * 1000f));
        seekY.setProgress(Math.round(cropY * 1000f));
        preview.setOnCropChanged((x, y) -> {
            cropX = x;
            cropY = y;
            syncing[0] = true;
            seekX.setProgress(Math.round(x * 1000f));
            seekY.setProgress(Math.round(y * 1000f));
            syncing[0] = false;
        });
        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || syncing[0]) return;
                cropX = seekX.getProgress() / 1000f;
                cropY = seekY.getProgress() / 1000f;
                preview.setCrop(cropX, cropY);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        };
        seekX.setOnSeekBarChangeListener(listener);
        seekY.setOnSeekBarChangeListener(listener);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        buttons.setPadding(0, Ui.dp(this, 16), 0, 0);
        TextView center = button("居中", false, 12, 8);
        center.setOnClickListener(v -> {
            cropX = 0.5f;
            cropY = 0.5f;
            preview.setCrop(cropX, cropY);
            syncing[0] = true;
            seekX.setProgress(500);
            seekY.setProgress(500);
            syncing[0] = false;
        });
        TextView cancel = button("取消", false, 12, 8);
        cancel.setOnClickListener(v -> finish());
        TextView save = button("保存", true, 14, 8);
        save.setOnClickListener(v -> {
            config.iconCrops.put(component,
                    String.format(Locale.US, "%.4f,%.4f", cropX, cropY));
            config.save(this);
            IconLoader.clearCache();
            setResult(RESULT_OK);
            finish();
        });
        buttons.addView(center, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        buttons.addView(cancel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        buttons.addView(save, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(buttons);

        Ui.applyInsets(root, false);
        setContentView(root);
        Ui.setBarIcons(getWindow(), !palette.dark);
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private TextView label(String value) {
        TextView tv = text(value, 13, palette.onSurfaceVariant);
        tv.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 2));
        return tv;
    }

    private SeekBar makeSeek() {
        SeekBar bar = new SeekBar(this);
        bar.setMax(1000);
        try {
            if (bar.getProgressDrawable() != null) {
                bar.getProgressDrawable().mutate().setTint(palette.primary);
            }
            if (bar.getThumb() != null) bar.getThumb().mutate().setTint(palette.primary);
        } catch (Throwable ignored) {}
        return bar;
    }
}
