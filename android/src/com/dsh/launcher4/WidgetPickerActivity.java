package com.dsh.launcher4;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** AppWidget picker: grouped by app with preview cards. */
public class WidgetPickerActivity extends BaseActivity {
    public static final String EXTRA_PROVIDER = "provider";

    private final ExecutorService previewExecutor = Executors.newFixedThreadPool(2);
    private final Map<String, Drawable> previewCache = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar("添加小组件", true));

        TextView hint = text("按应用分类；点击小组件预览即可添加到桌面。", 13, palette.onSurfaceVariant);
        hint.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 8));
        content.addView(hint);

        if (!Config.isDefaultHome(this)) {
            LinearLayout note = card();
            TextView tv = text("Launcher4 还不是默认桌面。设为默认桌面后才能正常添加和接收小组件。", 13,
                    palette.onSurface);
            tv.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            note.addView(tv);
            TextView set = button("设为默认桌面", true, 18, 8);
            set.setOnClickListener(v -> HomeRole.request(this));
            LinearLayout.LayoutParams setLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            setLp.topMargin = Ui.dp(this, 8);
            note.addView(set, setLp);
            content.addView(note);
        }

        List<AppWidgetProviderInfo> providers = new ArrayList<>();
        try {
            List<AppWidgetProviderInfo> list = AppWidgetManager.getInstance(this).getInstalledProviders();
            if (list != null) {
                for (AppWidgetProviderInfo info : list) {
                    if (info == null || info.provider == null) continue;
                    if ((info.widgetCategory & AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) == 0) continue;
                    if ((info.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER) != 0) continue;
                    providers.add(info);
                }
            }
        } catch (Throwable ignored) {
        }

        Map<String, List<AppWidgetProviderInfo>> groups = new LinkedHashMap<>();
        for (AppWidgetProviderInfo info : providers) {
            String pkg = info.provider.getPackageName();
            List<AppWidgetProviderInfo> group = groups.get(pkg);
            if (group == null) {
                group = new ArrayList<>();
                groups.put(pkg, group);
            }
            group.add(info);
        }
        List<String> packages = new ArrayList<>(groups.keySet());
        Collections.sort(packages, (a, b) -> appLabel(a).compareToIgnoreCase(appLabel(b)));
        for (String pkg : packages) {
            List<AppWidgetProviderInfo> group = groups.get(pkg);
            if (group == null || group.isEmpty()) continue;
            Collections.sort(group, (a, b) -> {
                String la = String.valueOf(a.loadLabel(getPackageManager()));
                String lb = String.valueOf(b.loadLabel(getPackageManager()));
                return la.compareToIgnoreCase(lb);
            });
            content.addView(groupCard(pkg, group));
        }

        if (providers.isEmpty()) {
            LinearLayout empty = card();
            empty.addView(text("没有找到可添加的小组件。请在系统设置中确认默认桌面为 Launcher4。", 14,
                    palette.onSurfaceVariant));
            content.addView(empty);
        }

        ScrollView scroll = scrollWithMaxWidth(content, 720);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        Ui.applyWindowBackground(this, palette);
    }

    private String appLabel(String pkg) {
        try {
            ApplicationInfo ai = getPackageManager().getApplicationInfo(pkg, 0);
            return String.valueOf(getPackageManager().getApplicationLabel(ai));
        } catch (Throwable e) {
            return pkg;
        }
    }

    private Drawable appIcon(String pkg) {
        try {
            return getPackageManager().getApplicationIcon(pkg);
        } catch (Throwable e) {
            return null;
        }
    }

    private LinearLayout groupCard(String pkg, List<AppWidgetProviderInfo> widgets) {
        LinearLayout card = vertical(0);
        card.setBackground(Ui.shape(palette.surface, Ui.dp(this, 24)));
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 12));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = Ui.dp(this, 10);
        card.setLayoutParams(clp);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView appIcon = new ImageView(this);
        int appSize = Ui.dp(this, 32);
        appIcon.setLayoutParams(new LinearLayout.LayoutParams(appSize, appSize));
        Drawable ad = appIcon(pkg);
        if (ad != null) appIcon.setImageDrawable(ad);
        header.addView(appIcon);
        TextView name = text(appLabel(pkg), 16, palette.onSurface);
        name.setTypeface(typeface, Typeface.BOLD);
        name.setPadding(Ui.dp(this, 10), 0, 0, 0);
        name.setSingleLine(true);
        header.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = text(widgets.size() + " 个", 12, palette.onSurfaceVariant);
        header.addView(count);
        card.addView(header);

        TextView pkgView = text(pkg, 11, palette.onSurfaceVariant);
        pkgView.setPadding(Ui.dp(this, 42), 0, 0, Ui.dp(this, 8));
        card.addView(pkgView);

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < widgets.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = Ui.dp(this, 4);
            rowLp.bottomMargin = Ui.dp(this, 4);
            for (int col = 0; col < 2; col++) {
                int index = i + col;
                View cell;
                if (index < widgets.size()) {
                    cell = widgetCard(widgets.get(index));
                } else {
                    cell = new View(this);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (col == 0) lp.rightMargin = Ui.dp(this, 5);
                else lp.leftMargin = Ui.dp(this, 5);
                row.addView(cell, lp);
            }
            grid.addView(row, rowLp);
        }
        card.addView(grid);
        return card;
    }

    private View widgetCard(final AppWidgetProviderInfo info) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        card.setBackground(Ui.clickable(this, palette.surfaceVariant, Ui.dp(this, 18), 0x33FFFFFF));
        card.setClickable(true);
        card.setFocusable(true);

        FrameLayout preview = new FrameLayout(this);
        preview.setBackground(Ui.shape(palette.surface, Ui.dp(this, 14)));
        int previewHeight = Ui.dp(this, 116);
        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        try {
            Drawable d = info.loadIcon(this, Ui.dp(this, 34));
            if (d != null) icon.setImageDrawable(d);
        } catch (Throwable ignored) {}
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(
                Ui.dp(this, 44), Ui.dp(this, 44));
        iconLp.gravity = Gravity.CENTER;
        preview.addView(icon, iconLp);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        preview.addView(image, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        card.addView(preview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, previewHeight));

        TextView label = text(String.valueOf(info.loadLabel(getPackageManager())), 13,
                palette.onSurface);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setPadding(0, Ui.dp(this, 6), 0, 0);
        card.addView(label);
        String size = widgetSize(info);
        if (!size.isEmpty()) {
            TextView sz = text(size, 11, palette.onSurfaceVariant);
            card.addView(sz);
        }

        loadPreview(info, image);
        card.setOnClickListener(v -> {
            Intent result = new Intent();
            result.putExtra(EXTRA_PROVIDER, info.provider.flattenToString());
            setResult(RESULT_OK, result);
            finish();
        });
        return card;
    }

    private String widgetSize(AppWidgetProviderInfo info) {
        try {
            int w = Math.max(1, info.minWidth);
            int h = Math.max(1, info.minHeight);
            return w + " × " + h + " dp";
        } catch (Throwable e) {
            return "";
        }
    }

    private void loadPreview(final AppWidgetProviderInfo info, final ImageView target) {
        final String key = info.provider.flattenToString();
        if (previewCache.containsKey(key)) {
            Drawable cached = previewCache.get(key);
            if (cached != null) target.setImageDrawable(cached);
            return;
        }
        previewExecutor.execute(() -> {
            Drawable drawable = null;
            try {
                if (Build.VERSION.SDK_INT >= 31) {
                    drawable = info.loadPreviewImage(this,
                            getResources().getDisplayMetrics().densityDpi);
                }
            } catch (Throwable ignored) {
            }
            if (drawable == null) {
                try {
                    if (info.previewImage != 0) {
                        Resources res = getPackageManager()
                                .getResourcesForApplication(info.provider.getPackageName());
                        drawable = res.getDrawable(info.previewImage, null);
                    }
                } catch (Throwable ignored) {
                }
            }
            if (drawable == null && Build.VERSION.SDK_INT >= 31 && info.previewLayout != 0) {
                try {
                    android.content.Context packageContext = createPackageContext(
                            info.provider.getPackageName(),
                            android.content.Context.CONTEXT_IGNORE_SECURITY);
                    LayoutInflater inflater = LayoutInflater.from(packageContext)
                            .cloneInContext(packageContext);
                    View view = inflater.inflate(info.previewLayout, null);
                    int width = Ui.dp(this, 260);
                    view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    int height = view.getMeasuredHeight();
                    if (height > 0) {
                        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                        Canvas canvas = new Canvas(bitmap);
                        view.layout(0, 0, width, height);
                        view.draw(canvas);
                        drawable = new BitmapDrawable(getResources(), bitmap);
                    }
                } catch (Throwable ignored) {
                }
            }
            previewCache.put(key, drawable);
            final Drawable result = drawable;
            if (result != null) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) target.setImageDrawable(result);
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        previewExecutor.shutdownNow();
        super.onDestroy();
    }
}
