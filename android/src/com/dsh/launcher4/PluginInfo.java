package com.dsh.launcher4;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PluginInfo {
    public static class WidgetDef {
        public String id;
        public String name;
        public String entry;
        public int widthDp = 220;
        public int heightDp = 120;
        public Set<String> permissions = new HashSet<>();
    }

    public String id;
    public String name;
    public String version;
    public String description;
    public String kind = "plugin";
    public String entry = "index.html";
    public String panelTitle;
    public boolean panel;
    public Set<String> permissions = new HashSet<>();
    public List<WidgetDef> widgets = new ArrayList<>();
    public File dir;
    public JSONObject raw = new JSONObject();

    public static PluginInfo load(File dir) {
        if (dir == null) return null;
        String text = DataStore.readText(new File(dir, "plugin.json"));
        if (text == null) return null;
        try {
            JSONObject o = new JSONObject(text);
            PluginInfo info = new PluginInfo();
            info.dir = dir;
            info.raw = o;
            info.id = o.optString("id", dir.getName());
            info.name = o.optString("name", info.id);
            info.version = o.optString("version", "0");
            info.description = o.optString("description", "");
            info.kind = o.optString("kind", "plugin");
            info.entry = o.optString("entry", "index.html");
            info.permissions = readSet(o.optJSONArray("permissions"));
            if (!safeRelative(info.entry)) info.entry = "index.html";
            File entryFile = new File(dir, info.entry);
            if (!entryFile.isFile()) {
                // be forgiving when the entry file is missing; the plugin may only have widgets
                info.panel = false;
            } else {
                Object panel = o.opt("panel");
                if (panel instanceof Boolean) info.panel = (Boolean) panel;
                else info.panel = kindIsPlugin(info.kind);
                if (panel instanceof JSONObject) {
                    info.panelTitle = ((JSONObject) panel).optString("title", info.name);
                    info.panel = ((JSONObject) panel).optBoolean("enabled", true);
                }
            }
            if (info.panelTitle == null || info.panelTitle.isEmpty()) info.panelTitle = info.name;

            JSONObject contributes = o.optJSONObject("contributes");
            if (contributes != null) {
                JSONArray widgets = contributes.optJSONArray("widgets");
                if (widgets != null) {
                    for (int i = 0; i < widgets.length(); i++) {
                        JSONObject wo = widgets.optJSONObject(i);
                        if (wo == null) continue;
                        WidgetDef w = new WidgetDef();
                        w.id = wo.optString("id", "widget" + i);
                        w.name = wo.optString("name", info.name);
                        w.entry = wo.optString("entry", info.entry);
                        if (!safeRelative(w.entry)) continue;
                        if (!new File(dir, w.entry).isFile()) continue;
                        w.widthDp = Math.max(60, Math.min(1200, wo.optInt("widthDp", 220)));
                        w.heightDp = Math.max(40, Math.min(1200, wo.optInt("heightDp", 120)));
                        Set<String> wp = readSet(wo.optJSONArray("permissions"));
                        w.permissions = wp.isEmpty() ? new HashSet<>(info.permissions) : wp;
                        boolean duplicate = false;
                        for (WidgetDef other : info.widgets) {
                            if (other.id.equals(w.id)) { duplicate = true; break; }
                        }
                        if (!duplicate) info.widgets.add(w);
                    }
                }
            }
            return info;
        } catch (Throwable e) {
            return null;
        }
    }

    private static boolean kindIsPlugin(String kind) {
        return !"widget".equals(kind);
    }

    private static Set<String> readSet(JSONArray array) {
        Set<String> set = new HashSet<>();
        if (array == null) return set;
        for (int i = 0; i < array.length(); i++) {
            String s = array.optString(i, "");
            if (!s.isEmpty()) set.add(s);
        }
        return set;
    }

    private static boolean safeRelative(String path) {
        if (path == null || path.isEmpty()) return false;
        if (path.startsWith("/") || path.contains("..")) return false;
        return true;
    }

    public File entryFile() {
        File f = new File(dir, entry);
        return f.isFile() ? f : null;
    }

    public File widgetEntryFile(WidgetDef w) {
        File f = new File(dir, w.entry);
        return f.isFile() ? f : null;
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    public boolean isWidgetKind() {
        return "widget".equals(kind);
    }

    public WidgetDef findWidget(String widgetId) {
        for (WidgetDef w : widgets) if (w.id.equals(widgetId)) return w;
        return null;
    }
}
