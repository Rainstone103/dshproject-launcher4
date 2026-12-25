package com.dsh.launcher4;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Config {
    private static final java.util.concurrent.atomic.AtomicLong SAVE_TOKEN =
            new java.util.concurrent.atomic.AtomicLong();

    public static long saveToken() {
        return SAVE_TOKEN.get();
    }

    public String themeMode = "system";          // system / light / dark
    public String fontPath = "";                 // relative to files/
    public String fontName = "";
    public String wallpaperMode = "system";      // system / custom
    public String wallpaperPath = "";            // relative to files/
    public String iconShape = "squircle";        // squircle / circle
    public boolean themedIcons = false;          // monochrome Material You-style icons (API 33+)
    public String iconPackPackage = "";          // installed icon-pack package, empty = system default
    public String iconPackName = "";
    public String settingsStyle = "default";     // default / aosp17 (aosp4 migrated to aosp17)
    public String launcherMode = "drawer";       // drawer / single
    public boolean swipeUpDrawer = true;         // swipe up to open app drawer
    public boolean drawerButtonDrawer = true;    // show/use dock drawer button
    public boolean allowSingleAppFolder = false; // keep normal folders with one app
    public boolean webWidgetUnload = true; // unload off-page/background WebViews to save memory
    public boolean powerSave = false; // skip background prefetch and last-frame disk writes
    public boolean animatorScale001 = true; // set system animator scale to 0.01 while default home
    public boolean pendingGridReflow = false;    // re-snap desktop after grid change
    public boolean autoReflowOnGridChange = true;
    public boolean modeChosen = false;
    public boolean gridSnap = true;
    public boolean wallpaperTap = true;
    public int gridColumns = 4;
    public int homeColumns = 0;              // 0 = auto
    public int homeRows = 0;                 // 0 = auto
    public int iconSizeDp = 0;               // 0 = auto (custom size only in free mode)
    public String appSortMode = "name";           // name / install
    public boolean appSortDescending = false;
    public boolean promptShown = false;
    public boolean bundledInstalled = false;
    public boolean dockInitialized = false;
    public long revision = 0;
    public List<Item> items = new ArrayList<>();
    public List<String> dock = new ArrayList<>();
    public Map<String, String> icons = new LinkedHashMap<>();
    public Map<String, String> iconCrops = new LinkedHashMap<>();
    public Map<String, Boolean> plugins = new LinkedHashMap<>();
    public Map<String, Boolean> appMenus = new LinkedHashMap<>();
    public Map<String, String> fileOpeners = new LinkedHashMap<>();

    public static class Item {
        public String type = "app";              // app / widget / webwidget
        public String component = "";            // app component
        public int userId = 0;                   // 0 = main user; 999 = ColorOS app clone
        public int appWidgetId = -1;             // provider widget
        public String provider = "";
        public String pluginId = "";
        public String widgetId = "";
        public String folderName = "文件夹";
        public String folderType = "folder";      // folder / large / custom / auto
        public List<String> children = new ArrayList<>();
        public String fileUri = "";
        public String treeUri = "";
        public String fileName = "";
        public String fileMime = "";
        public String filePath = "";
        public boolean fileIsDirectory = false;
        public boolean autoSingle = false;
        public int page = 0;
        public int folderColumns = 0;            // 0 = auto
        public int folderRows = 0;               // 0 = auto
        public String folderScrollMode = "scroll"; // scroll / page
        public boolean folderDirectOpen = true;
        public float x = -1f;                    // 0..1 of workspace width, -1 = auto
        public float y = -1f;                    // 0..1 of workspace height
        public int w = 0;                        // dp (widgets)
        public int h = 0;

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("type", type);
                o.put("component", component);
                o.put("userId", userId);
                o.put("appWidgetId", appWidgetId);
                o.put("provider", provider);
                o.put("pluginId", pluginId);
                o.put("widgetId", widgetId);
                o.put("folderName", folderName);
                o.put("folderType", folderType);
                JSONArray ca = new JSONArray();
                for (String child : children) ca.put(child);
                o.put("children", ca);
                o.put("folderColumns", folderColumns);
                o.put("folderRows", folderRows);
                o.put("folderScrollMode", folderScrollMode);
                o.put("folderDirectOpen", folderDirectOpen);
                o.put("fileUri", fileUri);
                o.put("treeUri", treeUri);
                o.put("fileName", fileName);
                o.put("fileMime", fileMime);
                o.put("filePath", filePath);
                o.put("fileIsDirectory", fileIsDirectory);
                o.put("page", page);
                o.put("autoSingle", autoSingle);
                o.put("x", x);
                o.put("y", y);
                o.put("w", w);
                o.put("h", h);
            } catch (Throwable ignored) {
            }
            return o;
        }

        public static Item fromJson(JSONObject o) {
            Item item = new Item();
            item.type = o.optString("type", "app");
            item.component = o.optString("component", "");
            item.userId = o.optInt("userId", 0);
            item.appWidgetId = o.optInt("appWidgetId", -1);
            item.provider = o.optString("provider", "");
            item.pluginId = o.optString("pluginId", "");
            item.widgetId = o.optString("widgetId", "");
            item.folderName = o.optString("folderName", "文件夹");
            item.folderType = o.has("folderType") ? o.optString("folderType", "folder") : "auto";
            item.folderColumns = o.optInt("folderColumns", 0);
            item.folderRows = o.optInt("folderRows", 0);
            item.folderScrollMode = o.optString("folderScrollMode", "scroll");
            item.folderDirectOpen = o.optBoolean("folderDirectOpen", true);
            item.fileUri = o.optString("fileUri", "");
            item.treeUri = o.optString("treeUri", "");
            item.fileName = o.optString("fileName", "");
            item.fileMime = o.optString("fileMime", "");
            item.filePath = o.optString("filePath", "");
            item.fileIsDirectory = o.optBoolean("fileIsDirectory", false);
            item.page = Math.max(0, o.optInt("page", 0));
            item.autoSingle = o.optBoolean("autoSingle", false);
            JSONArray ca = o.optJSONArray("children");
            if (ca != null) {
                for (int i = 0; i < ca.length(); i++) {
                    String c = ca.optString(i, "");
                    if (!c.isEmpty()) item.children.add(c);
                }
            }
            item.x = (float) o.optDouble("x", -1);
            item.y = (float) o.optDouble("y", -1);
            item.w = o.optInt("w", 0);
            item.h = o.optInt("h", 0);
            return item;
        }
    }

    public static Config load(Context context) {
        Config config = new Config();
        File file = DataStore.configFile(context);
        String text = DataStore.readText(file);
        if (text == null || text.trim().isEmpty()) return config;
        try {
            JSONObject o = new JSONObject(text);
            config.themeMode = o.optString("themeMode", "system");
            config.fontPath = o.optString("fontPath", "");
            config.fontName = o.optString("fontName", "");
            config.wallpaperMode = o.optString("wallpaperMode", "system");
            config.wallpaperPath = o.optString("wallpaperPath", "");
            config.iconShape = o.optString("iconShape", "squircle");
            config.themedIcons = o.optBoolean("themedIcons", false);
            config.iconPackPackage = o.optString("iconPackPackage", "");
            config.iconPackName = o.optString("iconPackName", "");
            String settingsStyle = o.optString("settingsStyle", "default");
            if ("aosp4".equals(settingsStyle)) settingsStyle = "aosp17";
            config.settingsStyle = settingsStyle;
            config.launcherMode = o.optString("launcherMode", "drawer");
            if (o.has("swipeUpDrawer")) {
                config.swipeUpDrawer = o.optBoolean("swipeUpDrawer", true);
            } else {
                config.swipeUpDrawer = "drawer".equals(config.launcherMode);
            }
            if (o.has("drawerButtonDrawer")) {
                config.drawerButtonDrawer = o.optBoolean("drawerButtonDrawer", true);
            } else {
                config.drawerButtonDrawer = "drawer".equals(config.launcherMode);
            }
            config.allowSingleAppFolder = o.optBoolean("allowSingleAppFolder", false);
            config.webWidgetUnload = o.optBoolean("webWidgetUnload", true);
            config.powerSave = o.optBoolean("powerSave", false);
            config.animatorScale001 = o.optBoolean("animatorScale001", true);
            boolean hadAutoReflow = o.has("autoReflowOnGridChange");
            config.autoReflowOnGridChange = o.optBoolean("autoReflowOnGridChange", true);
            config.pendingGridReflow = o.optBoolean("pendingGridReflow", false);
            config.modeChosen = o.optBoolean("modeChosen", false);
            config.gridSnap = o.optBoolean("gridSnap", true);
            if (!hadAutoReflow && config.autoReflowOnGridChange && config.gridSnap) {
                // One-time migration: repair positions left off-grid by older
                // grid-density changes.
                config.pendingGridReflow = true;
            }
            config.wallpaperTap = o.optBoolean("wallpaperTap", true);
            config.gridColumns = Math.max(3, Math.min(8, o.optInt("gridColumns", 4)));
            config.homeColumns = Math.max(0, Math.min(12, o.optInt("homeColumns", 0)));
            config.homeRows = Math.max(0, Math.min(16, o.optInt("homeRows", 0)));
            config.iconSizeDp = Math.max(0, Math.min(120, o.optInt("iconSizeDp", 0)));
            config.appSortMode = o.optString("appSortMode", "name");
            config.appSortDescending = o.optBoolean("appSortDescending", false);
            config.promptShown = o.optBoolean("promptShown", false);
            config.bundledInstalled = o.optBoolean("bundledInstalled", false);
            config.revision = o.optLong("revision", 0);
            config.dockInitialized = o.optBoolean("dockInitialized", false);

            JSONArray items = o.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject it = items.optJSONObject(i);
                    if (it != null) config.items.add(Item.fromJson(it));
                }
            }
            JSONArray dock = o.optJSONArray("dock");
            if (dock != null) {
                for (int i = 0; i < dock.length(); i++) {
                    String c = dock.optString(i, "");
                    if (!c.isEmpty()) config.dock.add(c);
                }
            }
            JSONObject icons = o.optJSONObject("icons");
            if (icons != null) {
                JSONArray names = icons.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String k = names.optString(i);
                        config.icons.put(k, icons.optString(k, ""));
                    }
                }
            }
            JSONObject iconCrops = o.optJSONObject("iconCrops");
            if (iconCrops != null) {
                JSONArray names = iconCrops.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String k = names.optString(i);
                        config.iconCrops.put(k, iconCrops.optString(k, ""));
                    }
                }
            }
            JSONObject plugins = o.optJSONObject("plugins");
            if (plugins != null) {
                JSONArray names = plugins.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String k = names.optString(i);
                        config.plugins.put(k, plugins.optBoolean(k, true));
                    }
                }
            }
            JSONObject appMenus = o.optJSONObject("appMenus");
            if (appMenus != null) {
                JSONArray names = appMenus.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String k = names.optString(i);
                        config.appMenus.put(k, appMenus.optBoolean(k, false));
                    }
                }
            }
            JSONObject fileOpeners = o.optJSONObject("fileOpeners");
            if (fileOpeners != null) {
                JSONArray names = fileOpeners.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String k = names.optString(i);
                        config.fileOpeners.put(k, fileOpeners.optString(k, ""));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return config;
    }

    public void save(Context context) {
        revision++;
        JSONObject o = new JSONObject();
        try {
            o.put("version", 1);
            o.put("revision", revision);
            o.put("dockInitialized", dockInitialized);
            o.put("themeMode", themeMode);
            o.put("fontPath", fontPath);
            o.put("fontName", fontName);
            o.put("wallpaperMode", wallpaperMode);
            o.put("wallpaperPath", wallpaperPath);
            o.put("iconShape", iconShape);
            o.put("themedIcons", themedIcons);
            o.put("iconPackPackage", iconPackPackage);
            o.put("iconPackName", iconPackName);
            o.put("settingsStyle", settingsStyle);
            o.put("launcherMode", launcherMode);
            o.put("swipeUpDrawer", swipeUpDrawer);
            o.put("drawerButtonDrawer", drawerButtonDrawer);
            o.put("allowSingleAppFolder", allowSingleAppFolder);
        o.put("webWidgetUnload", webWidgetUnload);
        o.put("powerSave", powerSave);
        o.put("animatorScale001", animatorScale001);
            o.put("pendingGridReflow", pendingGridReflow);
            o.put("autoReflowOnGridChange", autoReflowOnGridChange);
            o.put("modeChosen", modeChosen);
            o.put("gridSnap", gridSnap);
            o.put("wallpaperTap", wallpaperTap);
            o.put("gridColumns", gridColumns);
            o.put("homeColumns", homeColumns);
            o.put("homeRows", homeRows);
            o.put("iconSizeDp", iconSizeDp);
            o.put("appSortMode", appSortMode);
            o.put("appSortDescending", appSortDescending);
            o.put("promptShown", promptShown);
            o.put("bundledInstalled", bundledInstalled);

            JSONArray items = new JSONArray();
            for (Item item : this.items) items.put(item.toJson());
            o.put("items", items);

            JSONArray dock = new JSONArray();
            for (String c : this.dock) dock.put(c);
            o.put("dock", dock);

            JSONObject icons = new JSONObject();
            for (Map.Entry<String, String> e : this.icons.entrySet()) icons.put(e.getKey(), e.getValue());
            o.put("icons", icons);

            JSONObject iconCrops = new JSONObject();
            for (Map.Entry<String, String> e : this.iconCrops.entrySet()) iconCrops.put(e.getKey(), e.getValue());
            o.put("iconCrops", iconCrops);

            JSONObject plugins = new JSONObject();
            for (Map.Entry<String, Boolean> e : this.plugins.entrySet()) plugins.put(e.getKey(), e.getValue());
            o.put("plugins", plugins);

            JSONObject appMenus = new JSONObject();
            for (Map.Entry<String, Boolean> e : this.appMenus.entrySet()) appMenus.put(e.getKey(), e.getValue());
            o.put("appMenus", appMenus);

            JSONObject fileOpeners = new JSONObject();
            for (Map.Entry<String, String> e : this.fileOpeners.entrySet()) fileOpeners.put(e.getKey(), e.getValue());
            o.put("fileOpeners", fileOpeners);
        } catch (Throwable ignored) {
        }
        DataStore.writeText(DataStore.configFile(context), o.toString());
        SAVE_TOKEN.incrementAndGet();
    }

    public boolean keepThirdPartyMenu(String packageName, String label) {
        if (packageName == null) return false;
        Boolean explicit = appMenus.get(packageName);
        if (explicit != null) return explicit;
        String pkg = packageName.toLowerCase(java.util.Locale.ROOT);
        String name = label == null ? "" : label.toLowerCase(java.util.Locale.ROOT);
        if (pkg.contains("dsh") || name.contains("dsh go") || name.contains("dshgo")) return true;
        if (pkg.contains("shizuku") || pkg.contains("dhizuku")) return true;
        String[] defaults = {
                "bin.mt.plus", "com.tencent.mm", "com.autonavi.minimap",
                "com.rosan.dhizuku", "moe.shizuku.privileged.api",
                "com.topjohnwu.magisk", "me.weishu.kernelsu", "org.lsposed.manager",
                "com.termux", "org.fdroid.fdroid", "com.aurora.store",
                "org.schabi.newpipe", "org.videolan.vlc", "org.thoughtcrime.securesms",
                "org.telegram.messenger", "org.mozilla.firefox"
        };
        for (String d : defaults) {
            if (pkg.equals(d)) return true;
        }
        return false;
    }

    public boolean isPluginEnabled(String pluginId) {
        Boolean enabled = plugins.get(pluginId);
        return enabled == null || enabled;
    }

    public void setPluginEnabled(String pluginId, boolean enabled) {
        plugins.put(pluginId, enabled);
    }

    public Item findAppItem(String component) {
        for (Item item : items) {
            if ("app".equals(item.type) && item.userId == 0
                    && component.equals(item.component)) return item;
        }
        return null;
    }

    public Item findWebWidgetItem(String pluginId, String widgetId) {
        for (Item item : items) {
            if ("webwidget".equals(item.type) && pluginId.equals(item.pluginId)
                    && widgetId.equals(item.widgetId)) return item;
        }
        return null;
    }

    public Item findWidgetItem(int appWidgetId) {
        for (Item item : items) {
            if ("widget".equals(item.type) && item.appWidgetId == appWidgetId) return item;
        }
        return null;
    }

    public void removeItem(Item item) {
        items.remove(item);
    }

    /** Returns true when this app is the currently selected Home app. */
    public static boolean isDefaultHome(Context context) {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            try {
                android.app.role.RoleManager rm = context.getSystemService(
                        android.app.role.RoleManager.class);
                if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                    return rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME);
                }
            } catch (Throwable ignored) {
            }
        }
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_HOME);
        android.content.pm.ResolveInfo ri = context.getPackageManager()
                .resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        return ri != null && ri.activityInfo != null
                && context.getPackageName().equals(ri.activityInfo.packageName);
    }

    public static String componentKey(ComponentName cn) {
        return cn == null ? "" : cn.flattenToString();
    }
}
