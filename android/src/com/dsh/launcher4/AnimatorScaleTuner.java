package com.dsh.launcher4;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * While Launcher4 is the default home, use Shizuku's ADB shell to set the
 * system animator duration scale to 0.01. The previous value is kept so it can
 * be put back before leaving the home role.
 */
public final class AnimatorScaleTuner {
    private static final String PREFS = "launcher4_animator_scale";
    private static final String KEY_APPLIED = "applied";
    private static final String KEY_ORIGINAL = "original";
    private static final String TARGET = "0.01";
    private static final Object LOCK = new Object();

    private AnimatorScaleTuner() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isApplied(Context context) {
        return context != null && prefs(context).getBoolean(KEY_APPLIED, false);
    }

    /** Applies 0.01 when enabled and Launcher4 is the current/default home. */
    public static void sync(Context context, boolean enabled) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (!enabled || !Config.isDefaultHome(app)) {
            restoreIfApplied(app);
            return;
        }
        ensureApplied(app);
    }

    public static void ensureApplied(final Context context) {
        if (context == null) return;
        final Context app = context.getApplicationContext();
        if (!Config.load(app).animatorScale001) return;
        if (!Config.isDefaultHome(app)) return;
        if (!ShizukuShell.hasPermission()) return;
        final SharedPreferences p = prefs(app);
        if (p.getBoolean(KEY_APPLIED, false)) return;
        applyAsync(app, p);
    }

    /** Fallback for the settings page: apply immediately regardless of the home role. */
    public static void applyNow(final Context context) {
        if (context == null) return;
        final Context app = context.getApplicationContext();
        if (!ShizukuShell.hasPermission()) return;
        final SharedPreferences p = prefs(app);
        if (p.getBoolean(KEY_APPLIED, false)) return;
        applyAsync(app, p);
    }

    private static void applyAsync(final Context app, final SharedPreferences p) {
        new Thread(() -> {
            synchronized (LOCK) {
                if (p.getBoolean(KEY_APPLIED, false)) return;
                if (!ShizukuShell.hasPermission()) return;
                ShizukuShell shell = new ShizukuShell();
                ShellResult cur = shell.run("settings get global animator_duration_scale");
                if (cur.code != 0) return;
                String original = firstLine(cur.output);
                if (!validScale(original)) return;
                if ("null".equalsIgnoreCase(original)) original = "";
                p.edit().putString(KEY_ORIGINAL, original)
                        .putBoolean(KEY_APPLIED, true).commit();
                ShellResult put = shell.run("settings put global animator_duration_scale " + TARGET);
                if (put.code != 0) {
                    p.edit().remove(KEY_APPLIED).remove(KEY_ORIGINAL).commit();
                }
            }
        }, "launcher4-animator-apply").start();
    }

    public static void restoreIfApplied(final Context context) {
        if (context == null) return;
        final Context app = context.getApplicationContext();
        if (!ShizukuShell.hasPermission()) return;
        final SharedPreferences p = prefs(app);
        if (!p.getBoolean(KEY_APPLIED, false)) return;
        new Thread(() -> {
            synchronized (LOCK) {
                restoreLocked(p);
            }
        }, "launcher4-animator-restore").start();
    }

    /** Runs the shell restore synchronously; call from a worker thread before changing home. */
    public static void restoreIfAppliedBlocking(Context context) {
        if (context == null) return;
        final Context app = context.getApplicationContext();
        if (!ShizukuShell.hasPermission()) return;
        final SharedPreferences p = prefs(app);
        if (!p.getBoolean(KEY_APPLIED, false)) return;
        synchronized (LOCK) {
            restoreLocked(p);
        }
    }

    private static void restoreLocked(SharedPreferences p) {
        if (!p.getBoolean(KEY_APPLIED, false)) return;
        String original = p.getString(KEY_ORIGINAL, "");
        ShellResult r;
        if (original == null || original.isEmpty()) {
            r = new ShizukuShell().run("settings delete global animator_duration_scale");
        } else {
            r = new ShizukuShell().run("settings put global animator_duration_scale "
                    + ShellUtil.quote(original));
        }
        if (r.code == 0) {
            p.edit().remove(KEY_APPLIED).remove(KEY_ORIGINAL).commit();
        }
    }

    private static String firstLine(String output) {
        if (output == null) return "";
        String s = output.trim();
        int nl = s.indexOf('\n');
        if (nl >= 0) s = s.substring(0, nl).trim();
        return s;
    }

    private static boolean validScale(String value) {
        if (value == null) return false;
        String v = value.trim();
        if (v.isEmpty()) return false;
        if ("null".equalsIgnoreCase(v)) return true;
        try {
            Double.parseDouble(v);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
