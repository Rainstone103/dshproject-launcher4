package com.dsh.launcher4;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.drawable.Drawable;
import android.util.Xml;

import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads standard launcher icon packs (res/xml/appfilter.xml or assets/appfilter.xml).
 * Icon pack resources stay in the icon-pack app; Launcher4 only reads them.
 */
public final class IconPackManager {
    private IconPackManager() {}

    public static class Pack {
        public String packageName;
        public String label;
        public Drawable appIcon;
        public int mappedCount;
        public Resources resources;
        public boolean local;
        public File localDir;
        public final Map<String, String> componentDrawable = new HashMap<>();
        public final Map<String, String> packageDrawable = new HashMap<>();
    }

    private static final Map<String, Pack> CACHE = new HashMap<>();
    private static final Map<String, String> LABEL_CACHE = new HashMap<>();

    public static synchronized Pack get(Context context, String pkg) {
        if (context == null || pkg == null || pkg.isEmpty()) return null;
        if (CACHE.containsKey(pkg)) return CACHE.get(pkg);
        Pack loaded = pkg.startsWith("local:")
                ? loadLocalPack(context.getApplicationContext(), pkg)
                : loadPack(context.getApplicationContext(), pkg);
        CACHE.put(pkg, loaded);
        return loaded;
    }

    public static synchronized void clearCache() {
        CACHE.clear();
        LABEL_CACHE.clear();
    }

    /** Find installed third-party apps that actually contain an appfilter. */
    public static List<Pack> findPacks(Context context) {
        if (context == null) return new ArrayList<>();
        Context app = context.getApplicationContext();
        PackageManager pm = app.getPackageManager();
        List<Pack> result = new ArrayList<>();
        List<ApplicationInfo> apps;
        try {
            apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        } catch (Throwable e) {
            return result;
        }
        for (ApplicationInfo ai : apps) {
            try {
                if (ai == null || app.getPackageName().equals(ai.packageName)) continue;
                boolean systemOnly = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                        && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
                if (systemOnly) continue;
                Pack pack = get(app, ai.packageName);
                if (pack != null && pack.mappedCount > 0) result.add(pack);
            } catch (Throwable ignored) {
            }
        }
        result.addAll(findLocalPacks(app));
        Collections.sort(result, (a, b) -> String.valueOf(a.label)
                .compareToIgnoreCase(String.valueOf(b.label)));
        return result;
    }

    private static List<Pack> findLocalPacks(Context context) {
        List<Pack> result = new ArrayList<>();
        try {
            File root = new File(DataStore.root(context), "ai-iconpacks");
            File[] dirs = root.listFiles();
            if (dirs == null) return result;
            for (File dir : dirs) {
                if (dir == null || !dir.isDirectory()) continue;
                Pack pack = get(context, "local:" + dir.getName());
                if (pack != null && pack.mappedCount > 0) result.add(pack);
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private static Pack loadLocalPack(Context context, String pkg) {
        try {
            String id = pkg.startsWith("local:") ? pkg.substring(6) : pkg;
            File dir = new File(new File(DataStore.root(context), "ai-iconpacks"), id);
            String text = DataStore.readText(new File(dir, "pack.json"));
            if (text == null || text.trim().isEmpty()) return null;
            JSONObject o = new JSONObject(text);
            Pack pack = new Pack();
            pack.packageName = pkg;
            pack.local = true;
            pack.localDir = dir;
            pack.label = o.optString("label", "AI 图标包");
            JSONObject components = o.optJSONObject("components");
            if (components != null) {
                java.util.Iterator<String> keys = components.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    String file = components.optString(key, "");
                    if (!key.isEmpty() && !file.isEmpty()) {
                        pack.componentDrawable.put(key, file);
                    }
                }
            }
            pack.mappedCount = pack.componentDrawable.size();
            for (String file : pack.componentDrawable.values()) {
                Drawable d = Drawable.createFromPath(new File(dir, file).getAbsolutePath());
                if (d != null) { pack.appIcon = d; break; }
            }
            return pack;
        } catch (Throwable e) {
            return null;
        }
    }

    public static Drawable getIcon(Context context, String pkg, ComponentName component) {
        Pack pack = get(context, pkg);
        if (pack == null || component == null) return null;
        String name = pack.componentDrawable.get(component.flattenToString());
        if (name == null) name = pack.packageDrawable.get(component.getPackageName());
        if (name == null) return null;
        if (pack.local) {
            try {
                File file = new File(pack.localDir, name);
                return file.isFile() ? Drawable.createFromPath(file.getAbsolutePath()) : null;
            } catch (Throwable e) {
                return null;
            }
        }
        Resources res = pack.resources;
        if (res == null) return null;
        try {
            int id = res.getIdentifier(name, "drawable", pack.packageName);
            if (id == 0) id = res.getIdentifier(name, "mipmap", pack.packageName);
            if (id == 0) return null;
            return res.getDrawable(id, null);
        } catch (Throwable e) {
            return null;
        }
    }

    private static Pack loadPack(Context context, String pkg) {
        try {
            PackageManager pm = context.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            Pack pack = new Pack();
            pack.packageName = pkg;
            pack.label = String.valueOf(pm.getApplicationLabel(ai));
            try { pack.appIcon = pm.getApplicationIcon(ai); } catch (Throwable ignored) {}
            Resources res = pm.getResourcesForApplication(ai);
            pack.resources = res;
            boolean parsed = false;
            int xmlId = 0;
            try {
                xmlId = res.getIdentifier("appfilter", "xml", pkg);
            } catch (Throwable ignored) {
            }
            if (xmlId != 0) {
                try {
                    XmlResourceParser parser = res.getXml(xmlId);
                    parse(parser, pack);
                    parsed = true;
                } catch (Throwable ignored) {
                }
            }
            if (!parsed || pack.mappedCount == 0) {
                // Some packs ship the filter as an asset rather than res/xml.
                InputStream in = null;
                try {
                    Context packContext = context.createPackageContext(pkg,
                            Context.CONTEXT_IGNORE_SECURITY);
                    in = packContext.getAssets().open("appfilter.xml");
                    XmlPullParser parser = Xml.newPullParser();
                    parser.setInput(in, "UTF-8");
                    parse(parser, pack);
                } catch (Throwable ignored) {
                } finally {
                    if (in != null) try { in.close(); } catch (Throwable ignored) {}
                }
            }
            LABEL_CACHE.put(pkg, pack.label);
            return pack;
        } catch (Throwable e) {
            return null;
        }
    }

    private static void parse(XmlPullParser parser, Pack pack) {
        try {
            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && "item".equals(parser.getName())) {
                    String component = attr(parser, "component");
                    String drawable = attr(parser, "drawable");
                    if (component != null && drawable != null) {
                        String raw = component.trim();
                        if (raw.startsWith("ComponentInfo{")) raw = raw.substring(14);
                        if (raw.endsWith("}")) raw = raw.substring(0, raw.length() - 1);
                        raw = raw.trim();
                        if (!raw.isEmpty()) {
                            String normalized = normalize(raw);
                            if (normalized.contains("/")) {
                                pack.componentDrawable.put(normalized, drawable.trim());
                            } else {
                                pack.packageDrawable.put(normalized, drawable.trim());
                            }
                            pack.mappedCount++;
                        }
                    }
                }
                event = parser.next();
            }
        } catch (Throwable ignored) {
        }
    }

    private static String attr(XmlPullParser parser, String name) {
        String v = null;
        try { v = parser.getAttributeValue(null, name); } catch (Throwable ignored) {}
        if (v == null) {
            try {
                v = parser.getAttributeValue("http://schemas.android.com/apk/res/android", name);
            } catch (Throwable ignored) {
            }
        }
        return v;
    }

    private static String normalize(String raw) {
        try {
            if (raw.startsWith("ComponentInfo{")) raw = raw.substring(14);
            if (raw.endsWith("}")) raw = raw.substring(0, raw.length() - 1);
            ComponentName cn = ComponentName.unflattenFromString(raw.trim());
            if (cn != null) return cn.flattenToString();
        } catch (Throwable ignored) {
        }
        return raw.trim();
    }

    public static String label(Context context, String pkg) {
        synchronized (IconPackManager.class) {
            String cached = LABEL_CACHE.get(pkg);
            if (cached != null) return cached;
        }
        try {
            PackageManager pm = context.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            String label = String.valueOf(pm.getApplicationLabel(ai));
            synchronized (IconPackManager.class) { LABEL_CACHE.put(pkg, label); }
            return label;
        } catch (Throwable e) {
            return pkg;
        }
    }
}
