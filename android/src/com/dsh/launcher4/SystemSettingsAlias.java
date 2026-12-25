package com.dsh.launcher4;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

/** Enables the Launcher4 Settings activity-alias only when the user chose to modify Settings. */
public final class SystemSettingsAlias {
    public static final String ENTRY_COMPONENT = "com.dsh.launcher4.SystemSettingsEntry";

    private SystemSettingsAlias() {}

    public static void apply(Context context, Config config) {
        boolean enable = config != null && !"default".equals(config.settingsStyle);
        try {
            PackageManager pm = context.getPackageManager();
            ComponentName cn = new ComponentName(context.getPackageName(), ENTRY_COMPONENT);
            pm.setComponentEnabledSetting(cn,
                    enable ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                            : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP);
        } catch (Throwable ignored) {
        }
    }
}
