package com.dsh.launcher4;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.util.DisplayMetrics;

/** Screen profile helpers: phones, foldables, tablets, long phones and round watches. */
public final class Device {
    private Device() {}

    public static boolean isRound(Context context) {
        try {
            return context.getResources().getConfiguration().isScreenRound();
        } catch (Throwable e) {
            return false;
        }
    }

    public static boolean isWatch(Context context) {
        try {
            return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WATCH);
        } catch (Throwable e) {
            return false;
        }
    }

    public static int widthDp(Context context) {
        Configuration c = context.getResources().getConfiguration();
        return Math.max(1, c.screenWidthDp);
    }

    public static int heightDp(Context context) {
        Configuration c = context.getResources().getConfiguration();
        return Math.max(1, c.screenHeightDp);
    }

    /** Extra safe padding for round screens so corners do not clip content. */
    public static int roundPaddingPx(Context context) {
        if (!isRound(context)) return 0;
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int min = Math.min(dm.widthPixels, dm.heightPixels);
        return Math.round(min * 0.075f);
    }

    public static int safePaddingPx(Context context) {
        if (!isRound(context)) return Ui.dp(context, 16);
        int round = roundPaddingPx(context);
        return Math.max(round, Ui.dp(context, 8));
    }

    /** Home grid columns. Adapts to width, tablets and round watches. */
    public static int homeColumns(Context context) {
        if (isRound(context)) return widthDp(context) >= 220 ? 2 : 2;
        int w = widthDp(context);
        if (w < 300) return 3;
        if (w < 420) return 4;
        if (w < 600) return 5;
        if (w < 840) return 6;
        return 7;
    }

    /** Drawer columns. */
    public static int drawerColumns(Context context) {
        int w = widthDp(context);
        if (isRound(context)) return w >= 240 ? 3 : 2;
        int columns = Math.max(4, w / 92);
        return Math.max(4, Math.min(9, columns));
    }

    public static int iconSizePx(Context context, int cellWidthPx) {
        int max = Ui.dp(context, isRound(context) ? 40 : 64);
        int min = Ui.dp(context, isRound(context) ? 28 : 40);
        int size = Math.round(cellWidthPx * (isRound(context) ? 0.62f : 0.62f));
        return Math.max(min, Math.min(max, size));
    }

    public static int labelSizeSp(Context context) {
        if (isRound(context)) return 9;
        return widthDp(context) < 320 ? 10 : 12;
    }

    public static int dockSlots(Context context) {
        if (isRound(context)) return 3; // 2 apps + app drawer, or 3 apps without button
        return 5; // 4 apps + app drawer, or 5 apps without button
    }

    public static int dockAppSlots(Context context) {
        return Math.max(1, dockSlots(context) - 1);
    }
}
