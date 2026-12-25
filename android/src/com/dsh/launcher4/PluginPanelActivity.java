package com.dsh.launcher4;

import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.LinearLayout;

import java.io.File;

public class PluginPanelActivity extends BaseActivity {
    public static final String EXTRA_PLUGIN_ID = "plugin_id";
    public static final String EXTRA_ENTRY = "entry";
    public static final String EXTRA_TITLE = "title";

    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String pluginId = getIntent().getStringExtra(EXTRA_PLUGIN_ID);
        PluginInfo plugin = PluginManager.find(this, pluginId);
        if (plugin == null) {
            finish();
            return;
        }
        String entryName = getIntent().getStringExtra(EXTRA_ENTRY);
        File entry;
        if (entryName != null && !entryName.isEmpty() && !entryName.startsWith("/")
                && !entryName.contains("..")) {
            entry = new File(plugin.dir, entryName);
        } else {
            entry = plugin.entryFile();
        }
        if (entry == null || !entry.isFile()) {
            AppUtil.toast(this, "找不到插件入口");
            finish();
            return;
        }
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (title == null || title.isEmpty()) title = plugin.panelTitle;

        LinearLayout root = vertical(palette.bg);
        root.addView(toolbar(title, true));
        webView = WebHostView.create(this, plugin, entry, false, this::finish);
        root.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Ui.applyInsets(root, true);
        Ui.applyTypeface(root, typeface);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
