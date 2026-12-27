package com.dsh.launcher4;

import android.app.Activity;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/** Installs the bundled CTS 15 automatic helper once and launches its auto action. */
public final class CtsIntegration {
    private static final String ASSET = "crossprofile-auto-v15.apk";
    private static final String PKG = "com.android.cts.crossprofilepermissioncontrol";
    private static final String PREFS = "launcher4_cts15";
    private static final String KEY_DONE = "auto_run_done";
    private static final AtomicBoolean running = new AtomicBoolean(false);

    private CtsIntegration() {
    }

    /** Called after the home frame; runs once after install/update, retries if Shizuku was unavailable. */
    public static void autoRunOnce(final Activity activity) {
        if (activity == null) return;
        SharedPreferences prefs = activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_DONE, false)) return;
        if (!ShizukuShell.hasPermission()) return;
        start(activity, true, false);
    }

    public static void runNow(final Activity activity) {
        if (activity == null) return;
        if (!ShizukuShell.hasPermission()) {
            AppUtil.toast(activity, "需要 Shizuku 授权才能安装并运行 CTS15");
            return;
        }
        start(activity, false, true);
    }

    private static void start(final Activity activity, final boolean auto, final boolean reportError) {
        if (!running.compareAndSet(false, true)) {
            if (reportError) AppUtil.toast(activity, "CTS15 正在运行…");
            return;
        }
        if (!auto && reportError) AppUtil.toast(activity, "正在安装并运行 CTS15 自动版…");
        new Thread(() -> {
            boolean ok = false;
            try {
                ok = installAndLaunch(activity);
            } catch (Throwable ignored) {
            }
            if (ok) {
                activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
                        .edit().putBoolean(KEY_DONE, true).apply();
            }
            final boolean result = ok;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing()) return;
                if (result) {
                    AppUtil.toast(activity, "已运行 CTS15 自动版");
                } else if (reportError || auto) {
                    AppUtil.toast(activity, "CTS15 自动版运行失败（需要 Shizuku 且不能有更高版本的 CTS）");
                }
            });
            running.set(false);
        }, "launcher4-cts15").start();
    }

    private static boolean installAndLaunch(Activity activity) {
        File target = new File(DataStore.root(activity), "crossprofile-auto-v15.apk");
        try (InputStream in = activity.getAssets().open(ASSET);
             FileOutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            out.flush();
        } catch (Throwable e) {
            return false;
        }
        Installer.Plan plan = null;
        try {
            plan = Installer.prepare(activity, target);
            Installer.Outcome outcome = Installer.install(
                    activity, plan, new ShizukuShell(), false);
            if (outcome == null || !outcome.success) return false;
            ShellResult started = new ShizukuShell().run(
                    "am start -n " + PKG + "/.TestActivity");
            if (!started.success()) return false;
            String out = started.output == null ? "" : started.output.toLowerCase(java.util.Locale.ROOT);
            return !out.contains("error") && !out.contains("exception");
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (plan != null) Installer.cleanup(plan);
        }
    }
}
