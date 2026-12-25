package com.dsh.launcher4;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.LruCache;

import java.io.File;

public final class IconLoader {
    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(320);

    private IconLoader() {}

    public static void clearCache() {
        CACHE.evictAll();
    }

    public static Bitmap getAppIcon(Context context, AppInfo app, int sizePx, Config config) {
        if (app == null || app.component == null) return fallback(context, sizePx, config);
        return getAppIcon(context, app.component, app.icon, app.label, sizePx, config);
    }

    public static Bitmap getAppIcon(Context context, ComponentName component, Drawable raw,
                                    String label, int sizePx, Config config) {
        String key = component == null ? "" : component.flattenToString();
        String custom = config == null ? "" : config.icons.get(key);
        String cropText = config == null ? "" : config.iconCrops.get(key);
        float[] crop = parseCrop(cropText);
        String shape = config == null ? "squircle" : config.iconShape;
        boolean themed = config != null && config.themedIcons && Build.VERSION.SDK_INT >= 33;
        String pack = config == null ? "" : config.iconPackPackage;
        String themeKey = "";
        if (themed) {
            Ui.Palette p = Ui.palette(context, config);
            themeKey = "|themed|" + Integer.toHexString(p.primaryContainer)
                    + "|" + Integer.toHexString(p.onPrimaryContainer);
        }
        String cacheKey = key + "|" + sizePx + "|" + shape + "|"
                + (custom == null ? "" : custom) + "|crop=" + crop[0] + "," + crop[1]
                + "|pack=" + pack + themeKey;
        Bitmap cached = CACHE.get(cacheKey);
        if (cached != null) return cached;

        Bitmap customBitmap = null;
        if (custom != null && !custom.isEmpty()) {
            File f = new File(DataStore.root(context), custom);
            if (f.isFile()) customBitmap = decodeSampled(f, sizePx);
        }
        Drawable packDrawable = null;
        if (customBitmap == null && pack != null && !pack.isEmpty() && component != null) {
            try {
                packDrawable = IconPackManager.getIcon(context, pack, component);
            } catch (Throwable ignored) {
            }
        }
        if (raw == null) {
            try {
                raw = context.getPackageManager().getActivityIcon(component);
            } catch (Throwable ignored) {
            }
        }
        if (raw == null) {
            try {
                raw = context.getPackageManager().getDefaultActivityIcon();
            } catch (Throwable ignored) {
            }
        }
        boolean useThemed = themed && packDrawable == null;
        Drawable selected = packDrawable != null ? packDrawable : raw;
        Bitmap result = render(context, config, selected, customBitmap, sizePx, shape,
                useThemed, crop[0], crop[1]);
        if (result != null) CACHE.put(cacheKey, result);
        return result;
    }

    private static Bitmap fallback(Context context, int sizePx, Config config) {
        try {
            Drawable d = context.getPackageManager().getDefaultActivityIcon();
            String shape = config == null ? "squircle" : config.iconShape;
            return render(context, config, d, null, sizePx, shape, false, 0.5f, 0.5f);
        } catch (Throwable e) {
            return null;
        }
    }

    private static Bitmap render(Context context, Config config, Drawable drawable,
                                 Bitmap custom, int size, String shape, boolean themed,
                                 float cropX, float cropY) {
        if (size <= 0) return null;
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Path path = shapePath(size, shape);
        canvas.save();
        canvas.clipPath(path);
        if (custom != null) {
            drawCenterCrop(canvas, custom, size, cropX, cropY);
        } else if (themed && drawable instanceof AdaptiveIconDrawable) {
            Drawable mono = null;
            if (Build.VERSION.SDK_INT >= 33) {
                try { mono = ((AdaptiveIconDrawable) drawable).getMonochrome(); } catch (Throwable ignored) {}
            }
            if (mono != null) {
                try {
                    Ui.Palette p = Ui.palette(context, config);
                    canvas.drawColor(p.primaryContainer);
                    mono = mono.mutate();
                    mono.setTint(p.onPrimaryContainer);
                    mono.setBounds(0, 0, size, size);
                    mono.draw(canvas);
                } catch (Throwable e) {
                    drawable.setBounds(0, 0, size, size);
                    drawable.draw(canvas);
                }
            } else {
                drawable.setBounds(0, 0, size, size);
                drawable.draw(canvas);
            }
        } else if (drawable instanceof AdaptiveIconDrawable) {
            drawable.setBounds(0, 0, size, size);
            drawable.draw(canvas);
        } else if (drawable != null) {
            // Legacy icons are scaled to fill the same mask as adaptive icons so
            // they do not look like white-bordered squares on the desktop.
            drawable.setBounds(0, 0, size, size);
            drawable.draw(canvas);
        } else {
            canvas.drawColor(0xFF3A3A40);
        }
        canvas.restore();
        return out;
    }

    private static float[] parseCrop(String value) {
        float x = 0.5f;
        float y = 0.5f;
        if (value != null && !value.isEmpty()) {
            String[] parts = value.split(",");
            try {
                if (parts.length > 0) x = Float.parseFloat(parts[0]);
                if (parts.length > 1) y = Float.parseFloat(parts[1]);
            } catch (Throwable ignored) {
            }
        }
        return new float[]{Math.max(0f, Math.min(1f, x)), Math.max(0f, Math.min(1f, y))};
    }

    private static void drawCenterCrop(Canvas canvas, Bitmap src, int size,
                                       float cropX, float cropY) {
        int bw = src.getWidth();
        int bh = src.getHeight();
        if (bw <= 0 || bh <= 0) return;
        float scale = Math.max(size / (float) bw, size / (float) bh);
        int cw = Math.round(size / scale);
        int ch = Math.round(size / scale);
        int maxSx = Math.max(0, bw - cw);
        int maxSy = Math.max(0, bh - ch);
        float cx = Math.max(0f, Math.min(1f, cropX));
        float cy = Math.max(0f, Math.min(1f, cropY));
        int sx = Math.round(maxSx * cx);
        int sy = Math.round(maxSy * cy);
        RectF dst = new RectF(0, 0, size, size);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(src, new android.graphics.Rect(sx, sy, sx + cw, sy + ch), dst, paint);
    }

    public static Path shapePath(int size, String shape) {
        Path path = new Path();
        if ("circle".equals(shape)) {
            path.addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW);
        } else {
            float radius = size * 0.24f;
            path.addRoundRect(new RectF(0, 0, size, size), radius, radius, Path.Direction.CW);
        }
        return path;
    }

    public static Bitmap decodeSampled(File file, int targetSize) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            int sample = 1;
            int max = Math.max(bounds.outWidth, bounds.outHeight);
            while (max / sample > Math.max(targetSize * 2, 256)) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        } catch (Throwable e) {
            return null;
        }
    }

    public static Drawable loadRawIcon(Context context, ComponentName component) {
        try {
            return context.getPackageManager().getActivityIcon(component);
        } catch (Throwable e) {
            return null;
        }
    }
}
