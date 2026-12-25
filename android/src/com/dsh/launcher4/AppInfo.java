package com.dsh.launcher4;

import android.content.ComponentName;
import android.graphics.drawable.Drawable;

public class AppInfo {
    public String label;
    public String packageName;
    public ComponentName component;
    public volatile Drawable icon;
    public long firstInstallTime;
    public long lastUpdateTime;
    public boolean timesLoaded;
    public int userId = 0;

    public AppInfo(String label, String packageName, ComponentName component, Drawable icon) {
        this.label = label == null ? "" : label;
        this.packageName = packageName == null ? "" : packageName;
        this.component = component;
        this.icon = icon;
    }

    public String key() {
        return component == null ? "" : component.flattenToString();
    }
}
