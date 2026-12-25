package com.dsh.launcher4;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.List;

public class PluginBridge {
    private static final Object STORE_LOCK = new Object();

    private final Activity activity;
    private final PluginInfo plugin;
    private final Runnable closeAction;
    private final File storeFile;
    private final WebView webView;

    public PluginBridge(Activity activity, PluginInfo plugin, Runnable closeAction) {
        this(activity, plugin, closeAction, null);
    }

    public PluginBridge(Activity activity, PluginInfo plugin, Runnable closeAction, WebView webView) {
        this.activity = activity;
        this.plugin = plugin;
        this.closeAction = closeAction;
        this.webView = webView;
        this.storeFile = new File(DataStore.pluginDataDir(activity), plugin.id + ".json");
    }

    @JavascriptInterface
    public String getPluginInfo() {
        try {
            JSONObject o = new JSONObject();
            o.put("id", plugin.id);
            o.put("name", plugin.name);
            o.put("version", plugin.version);
            o.put("description", plugin.description);
            o.put("dataDir", DataStore.root(activity).getAbsolutePath());
            JSONArray perms = new JSONArray();
            for (String p : plugin.permissions) perms.put(p);
            o.put("permissions", perms);
            return o.toString();
        } catch (Throwable e) {
            return "{}";
        }
    }

    @JavascriptInterface
    public String getApps() {
        if (!plugin.hasPermission("apps")) return "[]";
        try {
            List<AppInfo> apps = AppRepository.get().getApps(activity);
            JSONArray array = new JSONArray();
            for (AppInfo app : apps) {
                JSONObject o = new JSONObject();
                o.put("label", app.label);
                o.put("packageName", app.packageName);
                o.put("component", app.key());
                array.put(o);
            }
            return array.toString();
        } catch (Throwable e) {
            return "[]";
        }
    }

    @JavascriptInterface
    public boolean openApp(String component) {
        if (!plugin.hasPermission("open")) return false;
        ComponentName cn = ComponentName.unflattenFromString(component);
        if (cn == null) return false;
        activity.runOnUiThread(() -> AppUtil.openComponent(activity, cn));
        return true;
    }

    @JavascriptInterface
    public boolean openPackage(String pkg) {
        if (!plugin.hasPermission("open") || pkg == null) return false;
        activity.runOnUiThread(() -> AppUtil.openPackage(activity, pkg));
        return true;
    }

    @JavascriptInterface
    public boolean openUrl(String url) {
        if (!plugin.hasPermission("open") || url == null) return false;
        activity.runOnUiThread(() -> AppUtil.openUrl(activity, url));
        return true;
    }

    @JavascriptInterface
    public void toast(String message) {
        if (!plugin.hasPermission("ui") || message == null) return;
        activity.runOnUiThread(() -> AppUtil.toast(activity, message));
    }

    @JavascriptInterface
    public void close() {
        if (closeAction != null) activity.runOnUiThread(closeAction);
    }

    @JavascriptInterface
    public String storageGet(String key) {
        if (!plugin.hasPermission("storage") || key == null) return "";
        synchronized (STORE_LOCK) {
            JSONObject o = readStore();
            return o == null ? "" : o.optString(key, "");
        }
    }

    @JavascriptInterface
    public void storageSet(String key, String value) {
        if (!plugin.hasPermission("storage") || key == null) return;
        synchronized (STORE_LOCK) {
            JSONObject o = readStore();
            if (o == null) o = new JSONObject();
            try {
                o.put(key, value == null ? "" : value);
                DataStore.writeText(storeFile, o.toString());
            } catch (Throwable ignored) {
            }
        }
    }

    @JavascriptInterface
    public boolean hasPermission(String permission) {
        return plugin.hasPermission(permission);
    }

    @JavascriptInterface
    public void refresh() {
        // no-op; a plugin can simply reload its own view after changing data
    }

    private void deliver(String id, JSONObject result) {
        if (webView == null || id == null || result == null) return;
        final String callbackId = id;
        final String payload = result.toString();
        String js = "(function(){try{if(window.onLauncherResult){window.onLauncherResult("
                + JSONObject.quote(callbackId) + "," + JSONObject.quote(payload)
                + ");}}catch(e){}})()";
        activity.runOnUiThread(() -> {
            if (webView != null && !activity.isFinishing()) {
                try { webView.evaluateJavascript(js, null); } catch (Throwable ignored) {}
            }
        });
    }

    @JavascriptInterface
    public boolean runShell(String id, String command) {
        if (!plugin.hasPermission("system") || command == null) {
            deliverError(id, "插件没有 system 权限或命令为空");
            return false;
        }
        new Thread(() -> {
            try {
                ShellBackend backend = null;
                if (ShizukuShell.hasPermission()) backend = new ShizukuShell();
                else if (RootShell.isAvailable()) backend = new RootShell();
                if (backend == null) {
                    deliverError(id, "没有可用的 Shizuku 或 Root");
                    return;
                }
                ShellResult result = backend.run(command);
                JSONObject o = new JSONObject();
                o.put("ok", result.success());
                o.put("code", result.code);
                o.put("output", result.output);
                deliver(id, o);
            } catch (Throwable e) {
                deliverError(id, e.getMessage() == null ? e.toString() : e.getMessage());
            }
        }, "plugin-shell").start();
        return true;
    }

    @JavascriptInterface
    public String getSystemInfo() {
        if (!plugin.hasPermission("system")) return "{}";
        try {
            JSONObject o = new JSONObject();
            o.put("sdkInt", Build.VERSION.SDK_INT);
            o.put("release", Build.VERSION.RELEASE);
            o.put("manufacturer", Build.MANUFACTURER);
            o.put("model", Build.MODEL);
            o.put("product", Build.PRODUCT);
            o.put("locale", java.util.Locale.getDefault().toString());
            android.content.res.Configuration cfg = activity.getResources().getConfiguration();
            o.put("densityDpi", cfg.densityDpi);
            o.put("screenWidthDp", cfg.screenWidthDp);
            o.put("screenHeightDp", cfg.screenHeightDp);
            android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            o.put("widthPx", dm.widthPixels);
            o.put("heightPx", dm.heightPixels);
            try {
                Intent battery = activity.registerReceiver(null,
                        new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (battery != null) {
                    int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                    if (level >= 0 && scale > 0) o.put("batteryPercent", level * 100 / scale);
                    int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                    o.put("charging", status == BatteryManager.BATTERY_STATUS_CHARGING
                            || status == BatteryManager.BATTERY_STATUS_FULL);
                }
            } catch (Throwable ignored) {}
            return o.toString();
        } catch (Throwable e) {
            return "{}";
        }
    }

    @JavascriptInterface
    public String aiStatus() {
        if (!plugin.hasPermission("ai")) return "{}";
        try {
            AiConfig cfg = AiConfig.load(activity);
            JSONObject o = new JSONObject();
            appendAiStatus(o, "llm", cfg.llm);
            appendAiStatus(o, "image", cfg.image);
            appendAiStatus(o, "tts", cfg.tts);
            return o.toString();
        } catch (Throwable e) {
            return "{}";
        }
    }

    private void appendAiStatus(JSONObject o, String key, AiConfig.Endpoint ep) throws Exception {
        JSONObject item = new JSONObject();
        item.put("provider", ep.provider);
        item.put("model", ep.model);
        item.put("configured", ep.apiKey != null && !ep.apiKey.trim().isEmpty()
                && ep.model != null && !ep.model.trim().isEmpty());
        o.put(key, item);
    }

    @JavascriptInterface
    public boolean aiChat(String id, String prompt) {
        if (!plugin.hasPermission("ai")) {
            deliverError(id, "插件没有 ai 权限");
            return false;
        }
        runAi(id, "llm", prompt, null);
        return true;
    }

    @JavascriptInterface
    public boolean aiImage(String id, String prompt) {
        if (!plugin.hasPermission("ai")) {
            deliverError(id, "插件没有 ai 权限");
            return false;
        }
        runAi(id, "image", prompt, null);
        return true;
    }

    @JavascriptInterface
    public boolean aiTts(String id, String text, String voice) {
        if (!plugin.hasPermission("ai")) {
            deliverError(id, "插件没有 ai 权限");
            return false;
        }
        runAi(id, "tts", text, voice);
        return true;
    }

    private void runAi(String id, String kind, String input, String voice) {
        new Thread(() -> {
            try {
                AiConfig cfg = AiConfig.load(activity);
                AiConfig.Endpoint ep = cfg.endpoint(kind);
                JSONObject o = new JSONObject();
                if (AiConfig.KIND_TTS.equals(kind)) {
                    byte[] audio = AiClient.speech(ep, input, voice);
                    File file = saveAiFile("tts-" + System.currentTimeMillis() + ".mp3", audio);
                    o.put("ok", true);
                    o.put("path", file.getAbsolutePath());
                    o.put("mime", "audio/mpeg");
                } else if (AiConfig.KIND_IMAGE.equals(kind)) {
                    byte[] image = AiClient.generateImage(ep, input);
                    File file = saveAiFile("image-" + System.currentTimeMillis() + ".png", image);
                    o.put("ok", true);
                    o.put("path", file.getAbsolutePath());
                    o.put("mime", "image/png");
                } else {
                    String text = AiClient.chat(ep, "", input);
                    o.put("ok", true);
                    o.put("text", text);
                }
                deliver(id, o);
            } catch (Throwable e) {
                deliverError(id, e.getMessage() == null ? e.toString() : e.getMessage());
            }
        }, "plugin-ai-" + kind).start();
    }

    private File saveAiFile(String name, byte[] data) throws Exception {
        File dir = DataStore.ensure(new File(DataStore.pluginDataDir(activity), plugin.id));
        File out = new File(dir, name);
        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
            fos.write(data);
            fos.flush();
        }
        return out;
    }

    private void deliverError(String id, String message) {
        try {
            JSONObject o = new JSONObject();
            o.put("ok", false);
            o.put("error", message == null ? "未知错误" : message);
            deliver(id, o);
        } catch (Throwable ignored) {}
    }

    private JSONObject readStore() {
        try {
            String text = DataStore.readText(storeFile);
            return text == null || text.trim().isEmpty() ? new JSONObject() : new JSONObject(text);
        } catch (Throwable e) {
            return new JSONObject();
        }
    }
}
