package com.dsh.launcher4;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

public class LauncherApp extends Application {
    private static final String ACTION_PREFERRED_ACTIVITY_CHANGED =
            "android.intent.action.ACTION_PREFERRED_ACTIVITY_CHANGED";

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            DataStore.root(this);
            SystemSettingsAlias.apply(this, Config.load(this));
        } catch (Throwable ignored) {
        }
        registerHomeChangeObservers();
        syncAnimatorScale();
    }

    private void registerHomeChangeObservers() {
        try {
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    // This listener only starts the 0.01 tuning when Launcher4
                    // becomes the home app. It must not trigger restoration.
                    Config cfg = Config.load(LauncherApp.this);
                    if (cfg.animatorScale001 && Config.isDefaultHome(LauncherApp.this)) {
                        AnimatorScaleTuner.ensureApplied(LauncherApp.this);
                    }
                }
            };
            IntentFilter filter = new IntentFilter(ACTION_PREFERRED_ACTIVITY_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(receiver, filter);
            }
        } catch (Throwable ignored) {
        }
    }

    private void syncAnimatorScale() {
        try {
            Config cfg = Config.load(this);
            AnimatorScaleTuner.sync(this, cfg.animatorScale001);
        } catch (Throwable ignored) {
        }
    }
}
