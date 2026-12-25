package com.dsh.launcher4;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

public final class Ui {
    private static final Map<String, Typeface> FONT_CACHE = new HashMap<>();

    private Ui() {}

    public static class Palette {
        public boolean dark;
        public int bg;
        public int surface;
        public int surfaceVariant;
        public int onSurface;
        public int onSurfaceVariant;
        public int outline;
        public int primary;
        public int onPrimary;
        public int primaryContainer;
        public int onPrimaryContainer;
        public int error;
        public int onError;
        public int homeChipBg;
        public int homeChipText;
        public int homeLabel;
        public int homeScrim;
    }

    public static boolean isDark(Context context, Config config) {
        if ("dark".equals(config.themeMode)) return true;
        if ("light".equals(config.themeMode)) return false;
        int mode = context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return mode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    public static Palette palette(Context context, Config config) {
        boolean dark = isDark(context, config);
        Palette p = new Palette();
        p.dark = dark;
        if (Build.VERSION.SDK_INT >= 31) {
            if (dark) {
                p.bg = color(context, android.R.color.system_neutral1_10, 0xFF131316);
                p.surface = color(context, android.R.color.system_neutral1_50, 0xFF1C1B20);
                p.surfaceVariant = color(context, android.R.color.system_neutral2_800, 0xFF2B2930);
                p.onSurface = color(context, android.R.color.system_neutral1_100, 0xFFE6E1E5);
                p.onSurfaceVariant = color(context, android.R.color.system_neutral2_200, 0xFFCAC4D0);
                p.outline = color(context, android.R.color.system_neutral2_500, 0xFF938F99);
                p.primary = color(context, android.R.color.system_accent1_200, 0xFF8AB4F8);
                p.onPrimary = color(context, android.R.color.system_accent1_900, 0xFF003258);
                p.primaryContainer = color(context, android.R.color.system_accent1_800, 0xFF00497D);
                p.onPrimaryContainer = color(context, android.R.color.system_accent1_100, 0xFFD3E4FF);
                p.error = 0xFFF2B8B5;
                p.onError = 0xFF601410;
            } else {
                p.bg = color(context, android.R.color.system_neutral1_50, 0xFFFEF7FF);
                p.surface = color(context, android.R.color.system_neutral1_100, 0xFFF7F2FA);
                p.surfaceVariant = color(context, android.R.color.system_neutral2_100, 0xFFE7E0EC);
                p.onSurface = color(context, android.R.color.system_neutral1_900, 0xFF1D1B20);
                p.onSurfaceVariant = color(context, android.R.color.system_neutral2_700, 0xFF49454F);
                p.outline = color(context, android.R.color.system_neutral2_500, 0xFF79747E);
                p.primary = color(context, android.R.color.system_accent1_600, 0xFF0B57D0);
                p.onPrimary = color(context, android.R.color.system_accent1_1000, 0xFFFFFFFF);
                p.primaryContainer = color(context, android.R.color.system_accent1_100, 0xFFD3E4FF);
                p.onPrimaryContainer = color(context, android.R.color.system_accent1_900, 0xFF001D36);
                p.error = 0xFFB3261E;
                p.onError = 0xFFFFFFFF;
            }
        } else if (dark) {
            p.bg = 0xFF121317;
            p.surface = 0xFF1C1D22;
            p.surfaceVariant = 0xFF2C2D34;
            p.onSurface = 0xFFE4E2E6;
            p.onSurfaceVariant = 0xFFC6C4CA;
            p.outline = 0xFF918F96;
            p.primary = 0xFF8AB4F8;
            p.onPrimary = 0xFF06325C;
            p.primaryContainer = 0xFF08487F;
            p.onPrimaryContainer = 0xFFD3E4FF;
            p.error = 0xFFF2B8B5;
            p.onError = 0xFF601410;
        } else {
            p.bg = 0xFFFDF8FF;
            p.surface = 0xFFF6F1FA;
            p.surfaceVariant = 0xFFE9E2EC;
            p.onSurface = 0xFF1D1B20;
            p.onSurfaceVariant = 0xFF4A454F;
            p.outline = 0xFF7A757E;
            p.primary = 0xFF0B57D0;
            p.onPrimary = 0xFFFFFFFF;
            p.primaryContainer = 0xFFD3E4FF;
            p.onPrimaryContainer = 0xFF001D36;
            p.error = 0xFFB3261E;
            p.onError = 0xFFFFFFFF;
        }
        p.homeChipBg = dark ? 0x99000000 : 0xD9FFFFFF;
        p.homeChipText = dark ? 0xFFFFFFFF : 0xFF1D1B20;
        p.homeLabel = 0xFFFFFFFF;
        p.homeScrim = dark ? 0x55000000 : 0x22000000;
        return p;
    }


    /** Palette used by Launcher4's own management/settings screens (supports style overrides). */
    public static Palette settingsPalette(Context context, Config config) {
        // AOSP 17 Settings follows Material You dynamic color; use the same dynamic
        // palette as the rest of the launcher for this style.
        return palette(context, config);
    }

    public static int color(Context context, int resId, int fallback) {
        try {
            return context.getColor(resId);
        } catch (Throwable e) {
            return fallback;
        }
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static float pxToDp(Context context, int px) {
        return px / context.getResources().getDisplayMetrics().density;
    }

    public static GradientDrawable shape(int color, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static GradientDrawable shapeStroke(int color, float radiusPx, float strokePx, int strokeColor) {
        GradientDrawable d = shape(color, radiusPx);
        if (strokePx > 0) d.setStroke(Math.round(strokePx), strokeColor);
        return d;
    }

    public static RippleDrawable clickable(Context context, int color, float radiusPx, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), shape(color, radiusPx), null);
    }

    public static RippleDrawable clickableTransparent(Context context, float radiusPx, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), shape(0x00000000, radiusPx), null);
    }

    public static Typeface typeface(Context context, Config config) {
        String path = config == null ? "" : config.fontPath;
        if (path == null || path.isEmpty()) {
            return Typeface.create("sans-serif", Typeface.NORMAL);
        }
        File file = new File(DataStore.root(context), path);
        if (!file.isFile()) return Typeface.create("sans-serif", Typeface.NORMAL);
        String key = file.getAbsolutePath() + ":" + file.length() + ":" + file.lastModified();
        Typeface cached = FONT_CACHE.get(key);
        if (cached != null) return cached;
        try {
            Typeface tf = Typeface.createFromFile(file);
            FONT_CACHE.put(key, tf);
            return tf;
        } catch (Throwable e) {
            return Typeface.create("sans-serif", Typeface.NORMAL);
        }
    }

    public static void applyTypeface(View view, Typeface base) {
        if (view == null || base == null) return;
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            Typeface current = tv.getTypeface();
            int style = current == null ? Typeface.NORMAL : current.getStyle();
            tv.setTypeface(Typeface.create(base, style));
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyTypeface(group.getChildAt(i), base);
            }
        }
    }

    public static void edgeToEdge(Activity activity) {
        Window window = activity.getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
        } else {
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
    }

    /**
     * Adds the system bar (and optionally IME) insets to the original padding of the view.
     * The view is expected to be the root content container, not the wallpaper/background layer.
     */
    public static void applyInsets(final View root, final boolean includeIme) {
        final int baseLeft = root.getPaddingLeft();
        final int baseTop = root.getPaddingTop();
        final int baseRight = root.getPaddingRight();
        final int baseBottom = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int left;
                int top;
                int right;
                int bottom;
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    left = bars.left;
                    top = bars.top;
                    right = bars.right;
                    bottom = bars.bottom;
                    if (includeIme) {
                        android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                        if (ime.bottom > bottom) bottom = ime.bottom;
                    }
                } else {
                    left = insets.getSystemWindowInsetLeft();
                    top = insets.getSystemWindowInsetTop();
                    right = insets.getSystemWindowInsetRight();
                    bottom = insets.getSystemWindowInsetBottom();
                }
                v.setPadding(baseLeft + left, baseTop + top, baseRight + right, baseBottom + bottom);
                return BuildingCompat.CONSUME_INSETS ? WindowInsets.CONSUMED : insets;
            }
        });
        root.requestApplyInsets();
    }

    public static void setBarIcons(Window window, boolean lightBackground) {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(lightBackground ? mask : 0, mask);
            }
        } else {
            int flags = window.getDecorView().getSystemUiVisibility();
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            if (lightBackground) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            window.getDecorView().setSystemUiVisibility(flags);
        }
    }

    public static void applyWindowBackground(Activity activity, Palette p) {
        activity.getWindow().getDecorView().setBackgroundColor(p.bg);
        setBarIcons(activity.getWindow(), !p.dark);
    }

    public static boolean wallpaperLooksLight(Context context) {
        try {
            WallpaperManager wm = WallpaperManager.getInstance(context);
            if (Build.VERSION.SDK_INT >= 27) {
                android.app.WallpaperColors colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                if (colors != null && colors.getPrimaryColor() != null) {
                    return isLightColor(colors.getPrimaryColor().toArgb());
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean isLightColor(int color) {
        double r = Color.red(color) / 255.0;
        double g = Color.green(color) / 255.0;
        double b = Color.blue(color) / 255.0;
        double lum = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        return lum > 0.58;
    }

    public static float sp(Context context, float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value,
                context.getResources().getDisplayMetrics());
    }

    public static void spacing(View view, int l, int t, int r, int b) {
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        if (lp == null) return;
        lp.leftMargin = l;
        lp.topMargin = t;
        lp.rightMargin = r;
        lp.bottomMargin = b;
        view.setLayoutParams(lp);
    }

    public static void setTextSizeSp(TextView tv, float sp) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    }

    public static void setEditHintColor(EditText et, int color) {
        et.setHintTextColor(color);
    }

    public static final class BuildingCompat {
        public static final boolean CONSUME_INSETS = Build.VERSION.SDK_INT >= 30;
    }
}
