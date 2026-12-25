package com.dsh.launcher4;

import android.content.Context;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** All user data lives under Android/data/com.dsh.launcher4/files/. */
public final class DataStore {
    private static File cachedRoot;
    private static String cachedPath;

    private DataStore() {}

    public static synchronized File root(Context context) {
        try {
            File ext = context.getExternalFilesDir(null);
            if (ext != null) {
                String path = ext.getAbsolutePath();
                if (cachedRoot == null || !path.equals(cachedPath)) {
                    cachedRoot = ext;
                    cachedPath = path;
                }
                ensure(cachedRoot);
                return cachedRoot;
            }
        } catch (Throwable ignored) {
        }
        File fallback = new File(context.getFilesDir(), "external-files");
        ensure(fallback);
        return fallback;
    }

    public static File pluginsDir(Context c) { return ensure(new File(root(c), "plugins")); }
    public static File iconsDir(Context c) { return ensure(new File(root(c), "icons")); }
    public static File fontsDir(Context c) { return ensure(new File(root(c), "fonts")); }
    public static File wallpapersDir(Context c) { return ensure(new File(root(c), "wallpapers")); }
    public static File pluginDataDir(Context c) { return ensure(new File(root(c), "plugin-data")); }
    public static File configFile(Context c) { return new File(root(c), "config.json"); }

    public static File ensure(File dir) {
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static String readText(File file) {
        if (file == null || !file.isFile()) return null;
        try (InputStream in = new java.io.FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (Throwable e) {
            return null;
        }
    }

    public static boolean writeText(File file, String text) {
        if (file == null) return false;
        File parent = file.getParentFile();
        if (parent != null) ensure(parent);
        File tmp = new File(file.getAbsolutePath() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            out.write((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (Throwable e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return false;
        }
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
        return tmp.renameTo(file) || copyFile(tmp, file);
    }

    private static boolean copyFile(File from, File to) {
        try (InputStream in = new java.io.FileInputStream(from);
             OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            //noinspection ResultOfMethodCallIgnored
            from.delete();
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    public static boolean copy(InputStream in, File target) {
        if (target == null) return false;
        File parent = target.getParentFile();
        if (parent != null) ensure(parent);
        try (InputStream src = in; OutputStream out = new FileOutputStream(target)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = src.read(buf)) > 0) out.write(buf, 0, n);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    public static boolean copyUri(Context context, Uri uri, File target)  {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) return false;
            return copy(in, target);
        } catch (Throwable e) {
            return false;
        }
    }

    public static byte[] readBytes(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[32768];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    public static void deleteRecursive(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursive(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    public static String safeId(String id) {
        if (id == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < id.length(); i++) {
            char ch = id.charAt(i);
            boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')
                    || (ch >= '0' && ch <= '9') || ch == '-' || ch == '_' || ch == '.';
            if (ok && ch != '.') sb.append(ch);
        }
        String result = sb.toString();
        if (result.length() > 80) result = result.substring(0, 80);
        return result;
    }

    public static String fileText(Context c, String relative) {
        return readText(new File(root(c), relative));
    }
}
