package com.dsh.launcher4;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class HomeRole {
    private HomeRole() {}

    public static boolean isDefaultHome(Context context) {
        return Config.isDefaultHome(context);
    }

    /**
     * Try Shizuku first (no root needed) to make Launcher4 the Home app. If that
     * is not possible, open the system's "Default home app" settings page.
     */
    public static void request(final Activity activity) {
        if (activity == null) return;
        if (ShizukuShell.hasPermission()) {
            AppUtil.toast(activity, "正在通过 Shizuku 设为默认桌面…");
            new Thread(() -> {
                ShellBackend backend = new ShizukuShell();
                String pkg = activity.getPackageName();
                forceSetHomePackage(backend, pkg, pkg + "/com.dsh.launcher4.LauncherActivity");
                try { Thread.sleep(500); } catch (InterruptedException ignored) {}
                final boolean nowHome = Config.isDefaultHome(activity);
                activity.runOnUiThread(() -> {
                    if (nowHome) {
                        AppUtil.toast(activity, "已设为默认桌面");
                    } else {
                        openSystemHomeSettings(activity);
                    }
                });
            }, "launcher4-set-home").start();
            return;
        }
        openSystemHomeSettings(activity);
    }

    /**
     * Show the installed home apps and switch to the chosen launcher. Shizuku is
     * used when available; otherwise the system default-home page is opened.
     * The user asked for this to also work when the OEM settings UI is missing.
     */
    public static void switchHome(final Activity activity) {
        if (activity == null) return;
        final PackageManager pm = activity.getPackageManager();
        Intent homeIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> homes;
        try {
            homes = pm.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY);
        } catch (Throwable e) {
            homes = new ArrayList<>();
        }
        Map<String, ResolveInfo> byPackage = new LinkedHashMap<>();
        for (ResolveInfo ri : homes) {
            if (ri == null || ri.activityInfo == null) continue;
            // Do not offer system fallback/setup/resolver activities. In
            // particular com.android.settings has a HOME-category FallbackHome
            // activity; setting that as the default home makes the Home button
            // open Settings and can leave the phone looking bricked.
            if (isUnsafeHomeCandidate(ri.activityInfo.packageName, ri.activityInfo.name)) {
                continue;
            }
            String pkg = ri.activityInfo.packageName;
            if (!byPackage.containsKey(pkg)) byPackage.put(pkg, ri);
        }
        final List<ResolveInfo> apps = new ArrayList<>(byPackage.values());
        Collections.sort(apps, (a, b) -> {
            CharSequence la = a.loadLabel(pm);
            CharSequence lb = b.loadLabel(pm);
            return String.valueOf(la).compareToIgnoreCase(String.valueOf(lb));
        });
        ResolveInfo current;
        try {
            current = pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY);
        } catch (Throwable e) {
            current = null;
        }
        String currentPkg = current == null || current.activityInfo == null
                ? "" : current.activityInfo.packageName;
        String[] labels = new String[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            ResolveInfo ri = apps.get(i);
            String label = String.valueOf(ri.loadLabel(pm));
            labels[i] = (ri.activityInfo.packageName.equals(currentPkg) ? "✓ " : "   ") + label
                    + "  ·  " + ri.activityInfo.packageName;
        }
        if (apps.isEmpty()) {
            AppUtil.toast(activity, "没有找到可切换的桌面应用");
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle("切换默认桌面")
                .setItems(labels, (dialog, which) -> {
                    ResolveInfo chosen = apps.get(which);
                    String pkg = chosen.activityInfo.packageName;
                    String component = new ComponentName(pkg, chosen.activityInfo.name)
                            .flattenToString();
                    if (ShizukuShell.hasPermission()) {
                        AppUtil.toast(activity, "正在通过 Shizuku 切换桌面…");
                        new Thread(() -> {
                            // If the scale was tuned while Launcher4 was home, put the
                            // user's original value back before removing the role.
                            if (!activity.getPackageName().equals(pkg)) {
                                AnimatorScaleTuner.restoreIfAppliedBlocking(activity);
                            }
                            ShellBackend backend = new ShizukuShell();
                            forceSetHomePackage(backend, pkg, component);
                            try { Thread.sleep(500); } catch (InterruptedException ignored) {}
                            final String now = currentHomePackage(activity);
                            if (pkg.equals(now)) {
                                backend.run("am start -a android.intent.action.MAIN"
                                        + " -c android.intent.category.HOME");
                            }
                            activity.runOnUiThread(() -> {
                                if (pkg.equals(now)) {
                                    AppUtil.toast(activity, "已切换到 " + pkg);
                                } else {
                                    AppUtil.toast(activity, "系统未接受切换，已打开默认桌面设置");
                                    openSystemHomeSettings(activity);
                                }
                            });
                        }, "launcher4-switch-home").start();
                    } else {
                        openSystemHomeSettings(activity);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /**
     * Safety net: if an earlier bug (or another app) somehow left the default
     * home as a Settings fallback/resolver, restore Launcher4 as soon as it is
     * opened. This is intentionally limited to known unsafe home packages.
     */
    private static volatile boolean repairingHome;

    public static void repairIfBrokenHome(final Activity activity) {
        if (activity == null || repairingHome) return;
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = activity.getPackageManager().resolveActivity(
                    home, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri == null || ri.activityInfo == null) return;
            if (!isUnsafeHomeCandidate(ri.activityInfo.packageName, ri.activityInfo.name)) return;
            if (!ShizukuShell.hasPermission()) return;
            repairingHome = true;
            new Thread(() -> {
                try {
                    ShellBackend backend = new ShizukuShell();
                    String pkg = activity.getPackageName();
                    forceSetHomePackage(backend, pkg, pkg + "/com.dsh.launcher4.LauncherActivity");
                    try { Thread.sleep(500); } catch (InterruptedException ignored) {}
                    final boolean fixed = Config.isDefaultHome(activity);
                    if (fixed) {
                        activity.runOnUiThread(() ->
                                AppUtil.toast(activity, "默认桌面异常，已恢复为 Launcher4"));
                    }
                } finally {
                    repairingHome = false;
                }
            }, "launcher4-repair-home").start();
        } catch (Throwable ignored) {
        }
    }

    private static boolean isUnsafeHomeCandidate(String pkg, String cls) {
        if (pkg == null) return true;
        String p = pkg.toLowerCase(Locale.ROOT);
        String c = cls == null ? "" : cls.toLowerCase(Locale.ROOT);
        if (p.equals("android") || p.equals("com.android.settings")
                || p.startsWith("com.android.settings.") || p.equals("com.android.internal.app")
                || p.equals("com.android.systemui") || p.equals("com.android.provision")
                || p.equals("com.android.shell") || p.contains("setupwizard")
                || p.contains("fallbackhome")) {
            return true;
        }
        return c.contains("fallbackhome") || c.contains("resolver")
                || c.contains("setupwizard");
    }

    private static void forceSetHomePackage(ShellBackend backend, String pkg, String component) {
        if (isUnsafeHomeCandidate(pkg, component)) {
            return;
        }
        ShellResult r = backend.run(
                "cmd role add-role-holder --user 0 android.app.role.HOME " + pkg);
        boolean roleOk = r.success()
                && r.output != null
                && r.output.toLowerCase(Locale.ROOT).contains("success");
        String current = component == null || component.isEmpty()
                ? pkg + "/.LauncherActivity" : component;
        // Several OEM ROMs ignore the role command; this fallback is the one used
        // by AOSP shell tooling and ColorOS accepts it too.
        if (!roleOk) {
            backend.run("cmd package set-home-activity --user 0 " + current);
        }
    }

    private static String currentHomePackage(Activity activity) {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            try {
                android.app.role.RoleManager rm = activity.getSystemService(
                        android.app.role.RoleManager.class);
                if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                    try {
                        java.lang.reflect.Method m = rm.getClass().getMethod(
                                "getRoleHolders", String.class);
                        Object value = m.invoke(rm, android.app.role.RoleManager.ROLE_HOME);
                        if (value instanceof java.util.List) {
                            java.util.List<?> holders = (java.util.List<?>) value;
                            if (!holders.isEmpty() && holders.get(0) != null) {
                                return String.valueOf(holders.get(0));
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = activity.getPackageManager().resolveActivity(
                    home, PackageManager.MATCH_DEFAULT_ONLY);
            return ri == null || ri.activityInfo == null ? "" : ri.activityInfo.packageName;
        } catch (Throwable e) {
            return "";
        }
    }

    private static void openSystemHomeSettings(Activity activity) {
        // Restore before the user can switch away in the system picker.
        AnimatorScaleTuner.restoreIfApplied(activity);
        try {
            activity.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
            return;
        } catch (Throwable ignored) {
        }
        try {
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
            return;
        } catch (Throwable ignored) {
        }
        try {
            activity.startActivity(new Intent(Settings.ACTION_SETTINGS));
            return;
        } catch (Throwable ignored) {
        }
        AppUtil.toast(activity, "无法打开默认桌面设置，请到系统设置 → 默认应用 → 桌面应用");
    }
}
