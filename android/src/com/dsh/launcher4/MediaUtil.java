package com.dsh.launcher4;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.io.File;

/** Resolves a file shortcut to something the platform MediaPlayer can open. */
public final class MediaUtil {
    private MediaUtil() {}

    public interface Callback {
        /** Exactly one of uri and path is non-null. cachePath is non-null when a temporary copy was made. */
        void onReady(Uri uri, String path, String cachePath);
        void onError(String message);
    }

    public static void prepare(final Context context, String uriString, String path,
                               final Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        if (uriString != null && !uriString.trim().isEmpty()) {
            try {
                Uri uri = Uri.parse(uriString.trim());
                String scheme = uri.getScheme();
                if ("content".equalsIgnoreCase(scheme) || scheme == null) {
                    main.post(() -> callback.onReady(uri, null, null));
                    return;
                }
                if ("file".equalsIgnoreCase(scheme)) {
                    path = uri.getPath();
                } else {
                    main.post(() -> callback.onError("不支持的地址：" + uriString));
                    return;
                }
            } catch (Throwable e) {
                main.post(() -> callback.onError("无法解析文件地址"));
                return;
            }
        }
        final String sourcePath = path;
        if (sourcePath == null || sourcePath.isEmpty()) {
            main.post(() -> callback.onError("缺少文件路径"));
            return;
        }
        File source = new File(sourcePath);
        if (source.isFile() && source.canRead()) {
            main.post(() -> callback.onReady(null, sourcePath, null));
            return;
        }
        new Thread(() -> {
            try {
                ShellBackend backend = null;
                if (ShizukuShell.hasPermission()) backend = new ShizukuShell();
                else if (RootShell.isAvailable()) backend = new RootShell();
                if (backend == null) {
                    main.post(() -> callback.onError("无法读取该文件；需要 Shizuku/Root，或改用外部播放器"));
                    return;
                }
                File cacheDir = DataStore.ensure(new File(DataStore.root(context), "play-cache"));
                String name = source.getName();
                int dot = name.lastIndexOf('.');
                String ext = dot >= 0 ? name.substring(dot) : "";
                File dest = new File(cacheDir, "media-" + System.currentTimeMillis() + ext);
                String cmd = "mkdir -p " + ShellUtil.quote(cacheDir.getAbsolutePath())
                        + " && cp -f -- " + ShellUtil.quote(sourcePath) + " "
                        + ShellUtil.quote(dest.getAbsolutePath());
                ShellResult result = backend.run(cmd);
                if (!result.success() || !dest.isFile() || dest.length() <= 0) {
                    String msg = result.output == null ? "" : result.output.trim();
                    main.post(() -> callback.onError("读取文件失败" + (msg.isEmpty() ? "" : "：" + msg)));
                    return;
                }
                main.post(() -> callback.onReady(null, dest.getAbsolutePath(), dest.getAbsolutePath()));
            } catch (Throwable e) {
                main.post(() -> callback.onError("读取文件失败：" + e.getMessage()));
            }
        }, "launcher4-media-source").start();
    }
}
