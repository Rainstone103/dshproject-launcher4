package com.dsh.launcher4;

import android.app.Application;

import java.io.File;

public class LauncherApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        try {
            File root = DataStore.root(this);
            SystemSettingsAlias.apply(this, Config.load(this));
            // The old last-frame cache is no longer used; remove any leftover files.
            new File(root, "home-last-frame.png").delete();
            new File(root, "home-last-frame.png.page").delete();
            new File(root, "home-last-frame.png.tmp").delete();
        } catch (Throwable ignored) {
        }
    }
}
