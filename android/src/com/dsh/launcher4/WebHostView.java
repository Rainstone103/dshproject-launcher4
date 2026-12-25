package com.dsh.launcher4;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.File;

public final class WebHostView {
    private WebHostView() {}

    public static WebView create(Activity activity, PluginInfo plugin, File entry,
                                 boolean transparent, Runnable closeAction) {
        WebView webView = new WebView(activity.getApplicationContext());
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        try {
            settings.setAllowFileAccessFromFileURLs(true);
            settings.setAllowUniversalAccessFromFileURLs(true);
        } catch (Throwable ignored) {
        }
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        webView.setBackgroundColor(transparent ? Color.TRANSPARENT : 0xFF101014);
        webView.setVerticalScrollBarEnabled(!transparent);
        webView.setHorizontalScrollBarEnabled(false);
        webView.addJavascriptInterface(new PluginBridge(activity, plugin, closeAction, webView), "LauncherHost");
        webView.setWebChromeClient(new WebChromeClient());
        String tmpPath;
        try {
            tmpPath = plugin.dir.getCanonicalPath();
        } catch (Throwable e) {
            tmpPath = plugin.dir.getAbsolutePath();
        }
        final String pluginPath = tmpPath;
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return true;
                String scheme = uri.getScheme();
                if ("file".equals(scheme)) {
                    String path = uri.getPath();
                    try {
                        if (path != null && new File(path).getCanonicalPath().startsWith(pluginPath)) {
                            return false;
                        }
                    } catch (Throwable ignored) {
                    }
                    return true;
                }
                if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                    AppUtil.openUrl(activity, uri.toString());
                    return true;
                }
                return true;
            }
        });
        if (entry != null && entry.isFile()) {
            webView.loadUrl(Uri.fromFile(entry).toString());
        }
        return webView;
    }
}
