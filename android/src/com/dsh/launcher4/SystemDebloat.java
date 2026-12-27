package com.dsh.launcher4;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Shizuku-backed quick actions for known SystemHelper and QuickApp components. */
public final class SystemDebloat {
    private static final String[] SYSTEM_HELPER = {
            "com.mobiletools.systemhelper",
            "com.mobileinfo.systemhelper"
    };
    private static final String[] QUICK_APP = {
            "com.nearme.instant.platform",
            "com.oppo.instant.local.service",
            "com.nearme.instant.card",
            "com.miui.hybrid",
            "com.vivo.hybrid",
            "com.hihonor.quickengine",
            "com.hihonor.quickgame",
            "com.honor.quickgamecenter",
            "com.huawei.fastapp"
    };

    private SystemDebloat() {
    }

    private static boolean installed(PackageManager pm, String pkg) {
        try {
            pm.getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static List<String> findPackages(Context context, boolean quickApp) {
        PackageManager pm = context.getPackageManager();
        LinkedHashSet<String> result = new LinkedHashSet<>();
        String[] known = quickApp ? QUICK_APP : SYSTEM_HELPER;
        for (String pkg : known) {
            if (installed(pm, pkg)) result.add(pkg);
        }
        try {
            for (ApplicationInfo info : pm.getInstalledApplications(0)) {
                if (info == null) continue;
                String pkg = info.packageName;
                String label = String.valueOf(pm.getApplicationLabel(info)).toLowerCase(Locale.ROOT);
                String lower = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
                if (quickApp) {
                    if (label.contains("快应用") || label.contains("快游戏")
                            || label.contains("quickapp") || label.contains("quick app")) {
                        result.add(pkg);
                    }
                } else if (label.contains("systemhelper") || lower.contains("systemhelper")) {
                    result.add(pkg);
                }
            }
        } catch (Throwable ignored) {
        }
        return new ArrayList<>(result);
    }

    private static boolean success(ShellResult r) {
        if (r == null || r.code != 0) return false;
        String out = r.output == null ? "" : r.output.toLowerCase(Locale.ROOT);
        return !out.contains("failure") && !out.contains("exception")
                && !out.contains("error") && !out.contains("not installed")
                && !out.contains("unknown package");
    }

    private static boolean uninstallSuccess(ShellResult r) {
        return r != null && r.code == 0 && r.output != null
                && r.output.toLowerCase(Locale.ROOT).contains("success");
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        String out = s.trim();
        int nl = out.indexOf('\n');
        return nl >= 0 ? out.substring(0, nl) : out;
    }

    /** Tries uninstall, then disable, then suspend for each package in the group. */
    public static String cleanup(Context context, boolean quickApp) {
        if (context == null) return "缺少上下文";
        if (!ShizukuShell.hasPermission()) return "需要 Shizuku 授权";
        List<String> packages = findPackages(context, quickApp);
        if (packages.isEmpty()) {
            return quickApp ? "没有找到已安装的快应用组件" : "没有找到已安装的 SystemHelper";
        }
        ShizukuShell shell = new ShizukuShell();
        StringBuilder report = new StringBuilder();
        for (String pkg : packages) {
            ShellResult uninstall = shell.run("pm uninstall --user 0 " + pkg);
            if (uninstallSuccess(uninstall)) {
                report.append(pkg).append("：已卸载\n");
                continue;
            }
            ShellResult disable = shell.run("pm disable-user --user 0 " + pkg);
            if (success(disable)) {
                report.append(pkg).append("：已禁用\n");
                continue;
            }
            ShellResult suspend = shell.run("pm suspend --user 0 " + pkg);
            if (success(suspend)) {
                report.append(pkg).append("：已挂起\n");
            } else {
                String reason = firstLine(disable == null ? "" : disable.output);
                if (reason.isEmpty()) reason = firstLine(suspend == null ? "" : suspend.output);
                report.append(pkg).append("：失败");
                if (!reason.isEmpty()) report.append("（").append(reason).append("）");
                report.append('\n');
            }
        }
        return report.toString().trim();
    }
}
