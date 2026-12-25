package com.dsh.launcher4;

import android.content.Context;
import android.net.Uri;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class PluginManager {
    public static final String BUNDLED_EXAMPLE = "example-plugin";
    private static final long MAX_IMPORT_BYTES = 256L * 1024 * 1024;

    private PluginManager() {}

    public static List<PluginInfo> list(Context context) {
        List<PluginInfo> result = new ArrayList<>();
        File dir = DataStore.pluginsDir(context);
        File[] children = dir.listFiles();
        if (children == null) return result;
        for (File child : children) {
            if (!child.isDirectory()) continue;
            PluginInfo info = PluginInfo.load(child);
            if (info != null) result.add(info);
        }
        result.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return result;
    }

    public static PluginInfo find(Context context, String id) {
        if (id == null) return null;
        for (PluginInfo info : list(context)) {
            if (id.equals(info.id)) return info;
        }
        return null;
    }

    /** Copies the bundled demo plugin once on first run. */
    public static void ensureBundled(Context context) {
        try {
            Config config = Config.load(context);
            if (config.bundledInstalled) return;
            File target = new File(DataStore.pluginsDir(context), BUNDLED_EXAMPLE);
            if (!target.exists()) {
                copyAssetDir(context, "plugins/" + BUNDLED_EXAMPLE, target);
            }
            config.bundledInstalled = true;
            config.save(context);
        } catch (Throwable ignored) {
        }
    }

    public static boolean installBundledExample(Context context) {
        File target = new File(DataStore.pluginsDir(context), BUNDLED_EXAMPLE);
        if (target.exists()) DataStore.deleteRecursive(target);
        copyAssetDir(context, "plugins/" + BUNDLED_EXAMPLE, target);
        return new File(target, "plugin.json").isFile();
    }

    public static boolean copyAssetDir(Context context, String assetPath, File target) {
        try {
            String[] children = context.getAssets().list(assetPath);
            if (children == null || children.length == 0) {
                InputStream in = context.getAssets().open(assetPath);
                return DataStore.copy(in, target);
            }
            if (!target.isDirectory() && !target.mkdirs()) return false;
            boolean ok = true;
            for (String child : children) {
                ok &= copyAssetDir(context, assetPath + "/" + child, new File(target, child));
            }
            return ok;
        } catch (Throwable e) {
            return false;
        }
    }

    /**
     * Installs a plugin zip (plugin.json at the root or inside one top-level directory).
     * Returns null on success, otherwise a user-readable error.
     */
    public static String installZip(Context context, Uri uri) {
        File tempDir = new File(DataStore.root(context), ".import-" + System.currentTimeMillis());
        File tempZip = new File(DataStore.root(context), ".import-" + System.currentTimeMillis() + ".zip");
        DataStore.ensure(tempDir);
        try {
            if (!DataStore.copyUri(context, uri, tempZip)) return "无法读取所选文件";
            ZipFile zip = new ZipFile(tempZip);
            try {
                String manifestPath = null;
                int bestDepth = Integer.MAX_VALUE;
                java.util.Enumeration<? extends ZipEntry> en = zip.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    String name = normalizeName(e.getName());
                    if (name == null || e.isDirectory()) continue;
                    if (name.equals("plugin.json") || name.endsWith("/plugin.json")) {
                        int depth = name.split("/").length;
                        if (depth < bestDepth) {
                            bestDepth = depth;
                            manifestPath = name;
                        }
                    }
                }
                if (manifestPath == null) return "压缩包里没有 plugin.json";
                String base = manifestPath.equals("plugin.json") ? "" : manifestPath.substring(0, manifestPath.length() - "plugin.json".length());
                String manifestText;
                try (InputStream in = zip.getInputStream(zip.getEntry(manifestPath))) {
                    byte[] bytes = DataStore.readBytes(in);
                    manifestText = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
                }
                JSONObject manifest = new JSONObject(manifestText);
                String rawId = manifest.optString("id", "");
                String id = DataStore.safeId(rawId);
                if (id.isEmpty() || !id.equals(rawId)) return "plugin.json 里的 id 无效（只能使用字母、数字、-、_）";
                String entry = manifest.optString("entry", "index.html");
                if (entry != null && (entry.startsWith("/") || entry.contains(".."))) return "entry 路径无效";
                boolean hasEntry = zip.getEntry(base + entry) != null;
                if (!hasEntry) {
                    // It can still be a widget-only plugin; just make sure at least one file exists.
                    if (manifest.optJSONObject("contributes") == null) return "找不到入口文件 " + entry;
                }
                long total = 0;
                int count = 0;
                java.util.Enumeration<? extends ZipEntry> all = zip.entries();
                while (all.hasMoreElements()) {
                    ZipEntry e = all.nextElement();
                    String name = normalizeName(e.getName());
                    if (name == null || !name.startsWith(base) || e.isDirectory()) continue;
                    String rel = name.substring(base.length());
                    if (rel.isEmpty() || rel.endsWith("/")) continue;
                    if (rel.startsWith("/") || rel.contains("..")) continue;
                    total += e.getSize();
                    count++;
                    if (total > MAX_IMPORT_BYTES || count > 3000) return "插件包太大或文件过多";
                }
                DataStore.deleteRecursive(tempDir);
                DataStore.ensure(tempDir);
                java.util.Enumeration<? extends ZipEntry> again = zip.entries();
                while (again.hasMoreElements()) {
                    ZipEntry e = again.nextElement();
                    String name = normalizeName(e.getName());
                    if (name == null || e.isDirectory() || !name.startsWith(base)) continue;
                    String rel = name.substring(base.length());
                    if (rel.isEmpty() || rel.startsWith("/") || rel.contains("..")) continue;
                    File dest = new File(tempDir, rel);
                    String canonical = dest.getCanonicalPath();
                    if (!canonical.startsWith(tempDir.getCanonicalPath())) continue;
                    try (InputStream in = zip.getInputStream(e)) {
                        DataStore.copy(in, dest);
                    }
                }
            } finally {
                zip.close();
            }
            PluginInfo parsed = PluginInfo.load(tempDir);
            if (parsed == null || parsed.id == null || parsed.id.isEmpty()) return "plugin.json 解析失败";
            File target = new File(DataStore.pluginsDir(context), parsed.id);
            File backup = new File(DataStore.pluginsDir(context), "." + parsed.id + ".bak-" + System.currentTimeMillis());
            if (target.exists() && !target.renameTo(backup)) return "无法替换旧插件";
            if (!tempDir.renameTo(target)) {
                if (backup.exists()) backup.renameTo(target);
                return "无法写入插件目录";
            }
            if (backup.exists()) DataStore.deleteRecursive(backup);
            Config config = Config.load(context);
            config.setPluginEnabled(parsed.id, true);
            config.save(context);
            return null;
        } catch (Throwable e) {
            return "安装插件失败：" + e.getMessage();
        } finally {
            DataStore.deleteRecursive(tempDir);
            //noinspection ResultOfMethodCallIgnored
            tempZip.delete();
        }
    }

    private static String normalizeName(String name) {
        if (name == null) return null;
        String n = name.replace('\\', '/');
        while (n.startsWith("./")) n = n.substring(2);
        if (n.startsWith("/")) n = n.substring(1);
        return n;
    }

    public static boolean remove(Context context, String id) {
        PluginInfo info = find(context, id);
        if (info == null) return false;
        DataStore.deleteRecursive(info.dir);
        File data = new File(DataStore.pluginDataDir(context), id + ".json");
        //noinspection ResultOfMethodCallIgnored
        data.delete();
        Config config = Config.load(context);
        config.plugins.remove(id);
        config.items.removeIf(item -> "webwidget".equals(item.type) && id.equals(item.pluginId));
        config.save(context);
        return true;
    }

    public static String pluginStorePath(Context context, String pluginId) {
        return new File(DataStore.pluginDataDir(context), pluginId + ".json").getAbsolutePath();
    }

    public static boolean copyFile(File from, File to) {
        try (InputStream in = new FileInputStream(from)) {
            return DataStore.copy(in, to);
        } catch (Throwable e) {
            return false;
        }
    }
}
