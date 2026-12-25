package com.dsh.launcher4;

import android.content.Context;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Handles the two home modes: drawer (shortcuts only) and single-layer (all apps on home). */
public final class ModeManager {
    private ModeManager() {}

    public static void applyMode(Context context, Config config) {
        if ("single".equals(config.launcherMode)) {
            ensureSingleLayer(context, config);
        } else {
            removeAutoSingleItems(config);
        }
    }

    public static void ensureSingleLayer(Context context, Config config) {
        List<AppInfo> apps = AppRepository.get().getApps(context);
        Set<String> installed = new HashSet<>();
        for (AppInfo app : apps) installed.add(app.key());
        Set<String> present = new HashSet<>();
        List<Config.Item> remove = new ArrayList<>();
        for (Config.Item item : config.items) {
            if ("app".equals(item.type)) {
                if (item.autoSingle && !installed.contains(item.component)) {
                    remove.add(item);
                } else {
                    present.add(item.component);
                }
            }
        }
        boolean changed = !remove.isEmpty();
        config.items.removeAll(remove);
        for (AppInfo app : apps) {
            if (present.contains(app.key())) continue;
            Config.Item item = new Config.Item();
            item.type = "app";
            item.component = app.key();
            item.autoSingle = true;
            item.page = 0;
            config.items.add(item);
            changed = true;
        }
        if (changed) config.save(context);
    }

    public static void removeAutoSingleItems(Config config) {
        config.items.removeIf(item -> "app".equals(item.type) && item.autoSingle);
    }
}
