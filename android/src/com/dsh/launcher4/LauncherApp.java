package com.dsh.launcher4;

import android.app.Application;

public class LauncherApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        try {
            DataStore.root(this);
            SystemSettingsAlias.apply(this, Config.load(this));
        } catch (Throwable ignored) {
        }
    }
}
