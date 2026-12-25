package com.dsh.launcher4;

import android.app.Application;
import android.content.SharedPreferences;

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
        restoreLegacyAnimatorScale();
    }

    /** Restore a value left by the removed 0.12.14 animator-scale experiment. */
    private void restoreLegacyAnimatorScale() {
        try {
            final SharedPreferences prefs = getSharedPreferences(
                    "launcher4_animator_scale", MODE_PRIVATE);
            if (!prefs.getBoolean("applied", false)) return;
            if (!ShizukuShell.hasPermission()) return;
            final String original = prefs.getString("original", "");
            new Thread(() -> {
                ShellResult result;
                if (original == null || original.isEmpty()) {
                    result = new ShizukuShell().run(
                            "settings delete global animator_duration_scale");
                } else {
                    result = new ShizukuShell().run(
                            "settings put global animator_duration_scale "
                                    + ShellUtil.quote(original));
                }
                if (result.code == 0) prefs.edit().clear().apply();
            }, "launcher4-animator-cleanup").start();
        } catch (Throwable ignored) {
        }
    }
}
