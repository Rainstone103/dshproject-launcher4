package com.dsh.launcher4;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.widget.Toast;

public final class AppUtil {
    private AppUtil() {}

    public static boolean openComponent(Context context, ComponentName component) {
        if (component == null) return false;
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.setComponent(component);
            // Start the app in its own task so the system keeps it in Recents
            // and does not finish it together with the launcher task.
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            context.startActivity(intent);
            return true;
        } catch (Throwable e) {
            toast(context, "无法打开应用");
            return false;
        }
    }

    public static boolean openPackage(Context context, String pkg) {
        try {
            Intent intent = context.getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent == null) {
                toast(context, "无法打开应用");
                return false;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            context.startActivity(intent);
            return true;
        } catch (Throwable e) {
            toast(context, "无法打开应用");
            return false;
        }
    }

    public static boolean openUrl(Context context, String url) {
        try {
            Uri uri = Uri.parse(url);
            String scheme = uri.getScheme();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
                toast(context, "只支持 http/https 链接");
                return false;
            }
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            context.startActivity(intent);
            return true;
        } catch (Throwable e) {
            toast(context, "无法打开链接");
            return false;
        }
    }

    public static ComponentName resolveLauncherComponent(Context context, Intent intent) {
        try {
            android.content.pm.ResolveInfo ri = context.getPackageManager()
                    .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) {
                return new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static void toast(Context context, String message) {
        try {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    public static boolean isPackageInstalled(Context context, String pkg) {
        try {
            context.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    public static String appLabel(Context context, ComponentName cn) {
        try {
            return context.getPackageManager().getActivityInfo(cn, 0).loadLabel(context.getPackageManager()).toString();
        } catch (Throwable e) {
            return cn == null ? "" : cn.getPackageName();
        }
    }
}
