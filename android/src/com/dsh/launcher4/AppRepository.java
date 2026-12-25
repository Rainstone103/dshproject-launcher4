package com.dsh.launcher4;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class AppRepository {
    private static final AppRepository INSTANCE = new AppRepository();
    private final List<AppInfo> apps = new ArrayList<>();
    private volatile boolean loaded = false;

    private AppRepository() {}

    public static AppRepository get() {
        return INSTANCE;
    }

    public synchronized void refresh(Context context) {
        Context app = context.getApplicationContext();
        PackageManager pm = app.getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list;
        try {
            list = pm.queryIntentActivities(intent, 0);
        } catch (Throwable e) {
            list = new ArrayList<>();
        }
        List<AppInfo> result = new ArrayList<>();
        final Collator collator = Collator.getInstance();
        for (ResolveInfo ri : list) {
            if (ri == null || ri.activityInfo == null) continue;
            ComponentName cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
            CharSequence label = ri.nonLocalizedLabel;
            if (label == null && ri.activityInfo != null) {
                label = ri.activityInfo.nonLocalizedLabel;
            }
            if (label == null) {
                try {
                    label = ri.loadLabel(pm);
                } catch (Throwable ignored) {
                    label = cn.getPackageName();
                }
            }
            // Icons and install/update times are loaded lazily: loading every
            // icon here made the home first frame and drawer opening noticeably
            // slower on cold start or after a package scan.
            AppInfo appInfo = new AppInfo(label == null ? cn.getPackageName() : label.toString(),
                    ri.activityInfo.packageName, cn, null);
            result.add(appInfo);
        }
        Collections.sort(result, new Comparator<AppInfo>() {
            @Override
            public int compare(AppInfo a, AppInfo b) {
                int c = collator.compare(a.label, b.label);
                if (c != 0) return c;
                return a.key().compareTo(b.key());
            }
        });
        apps.clear();
        apps.addAll(result);
        loaded = true;
    }

    public synchronized List<AppInfo> getApps(Context context) {
        if (!loaded || apps.isEmpty()) refresh(context);
        return new ArrayList<>(apps);
    }

    public synchronized AppInfo find(Context context, ComponentName cn) {
        if (cn == null) return null;
        if (!loaded) refresh(context);
        String key = cn.flattenToString();
        for (AppInfo app : apps) {
            if (app.key().equals(key)) return app;
        }
        return null;
    }

    public synchronized AppInfo findByPackage(Context context, String pkg) {
        if (pkg == null) return null;
        if (!loaded) refresh(context);
        for (AppInfo app : apps) {
            if (pkg.equals(app.packageName)) return app;
        }
        return null;
    }

    public void hydrateTimes(Context context, List<AppInfo> list) {
        if (context == null || list == null) return;
        PackageManager pm = context.getPackageManager();
        for (AppInfo a : list) {
            if (a == null || a.timesLoaded || a.packageName == null) continue;
            try {
                android.content.pm.PackageInfo pi = pm.getPackageInfo(a.packageName, 0);
                a.firstInstallTime = pi.firstInstallTime;
                a.lastUpdateTime = pi.lastUpdateTime;
            } catch (Throwable ignored) {
                // Keep zero times; the app may have been removed.
            }
            a.timesLoaded = true;
        }
    }

    public synchronized void invalidate() {
        loaded = false;
    }
}
