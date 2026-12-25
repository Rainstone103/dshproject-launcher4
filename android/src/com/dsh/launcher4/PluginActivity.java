package com.dsh.launcher4;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.util.List;

public class PluginActivity extends BaseActivity {
    private static final int REQ_ZIP = 2301;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        build();
    }

    private void build() {
        Config cfg = Config.load(this);
        config = cfg;
        palette = Ui.settingsPalette(this, cfg);
        typeface = Ui.typeface(this, cfg);
        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar("插件管理", true));

        TextView desc = text("插件是放在 Android/data/com.dsh.launcher4/files/plugins/ 的本地 HTML/CSS/JS 包。"
                + "插件可以提供全屏面板，也可以提供可添加到桌面的自制小组件。"
                + "每个插件只有一个 plugin.json 清单。无任何插件时 Launcher4 不会启动 WebView。",
                12, palette.onSurfaceVariant);
        desc.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 16), Ui.dp(this, 8));
        content.addView(desc);

        LinearLayout actions = card();
        TextView zip = button("安装插件 ZIP…", true, 16, 8);
        zip.setOnClickListener(v -> pickZip());
        actions.addView(zip);
        addButton(actions, "AI 生成插件提示词", v -> startActivity(new Intent(this, PromptActivity.class)));
        addButton(actions, "安装内置示例插件", v -> installBuiltin());
        addButton(actions, "刷新", v -> recreate());
        content.addView(actions);

        List<PluginInfo> plugins = PluginManager.list(this);
        if (plugins.isEmpty()) {
            LinearLayout empty = card();
            empty.addView(text("还没有插件。点击“安装插件 ZIP…”导入，或先安装内置示例看看格式。",
                    13, palette.onSurfaceVariant));
            content.addView(empty);
        }
        for (PluginInfo plugin : plugins) {
            content.addView(pluginCard(plugin));
        }

        LinearLayout data = card();
        data.addView(text("插件目录：\n" + DataStore.pluginsDir(this).getAbsolutePath(), 11,
                palette.onSurfaceVariant));
        content.addView(data);

        ScrollView scroll = scrollWithMaxWidth(content, 760);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        Ui.applyWindowBackground(this, palette);
    }

    private View pluginCard(final PluginInfo plugin) {
        LinearLayout card = card();
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(plugin.name, 16, palette.onSurface);
        name.setTypeface(typeface, android.graphics.Typeface.BOLD);
        texts.addView(name);
        TextView meta = text(plugin.kind + " · v" + plugin.version + " · " + plugin.id, 11, palette.onSurfaceVariant);
        texts.addView(meta);
        header.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(config.isPluginEnabled(plugin.id));
        sw.setThumbTintList(new ColorStateList(
                new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                new int[]{ palette.outline, palette.primary }));
        sw.setTrackTintList(new ColorStateList(
                new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                new int[]{ palette.surfaceVariant, withAlpha(palette.primary, 0x55) }));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            config.setPluginEnabled(plugin.id, isChecked);
            config.save(this);
        });
        header.addView(sw);
        card.addView(header);

        if (plugin.description != null && !plugin.description.isEmpty()) {
            TextView d = text(plugin.description, 12, palette.onSurfaceVariant);
            d.setPadding(0, Ui.dp(this, 6), 0, 0);
            card.addView(d);
        }
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, Ui.dp(this, 8), 0, 0);
        if (plugin.panel) {
            TextView open = button("打开面板", true, 14, 7);
            open.setOnClickListener(v -> {
                if (!config.isPluginEnabled(plugin.id)) {
                    AppUtil.toast(this, "插件已禁用");
                    return;
                }
                openPlugin(plugin, null);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = Ui.dp(this, 6);
            buttons.addView(open, lp);
        }
        TextView delete = button("删除", false, 14, 7);
        delete.setOnClickListener(v -> confirmDelete(plugin));
        buttons.addView(delete, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(buttons);

        if (plugin.widgets != null && !plugin.widgets.isEmpty()) {
            TextView label = text("桌面小组件", 12, palette.primary);
            label.setTypeface(typeface, android.graphics.Typeface.BOLD);
            label.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));
            card.addView(label);
            for (final PluginInfo.WidgetDef def : plugin.widgets) {
                LinearLayout wrow = new LinearLayout(this);
                wrow.setOrientation(LinearLayout.HORIZONTAL);
                wrow.setGravity(Gravity.CENTER_VERTICAL);
                wrow.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
                TextView wname = text(def.name + "\n" + def.widthDp + "×" + def.heightDp + " dp", 13,
                        palette.onSurface);
                wrow.addView(wname, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView add = button("添加到桌面", false, 12, 6);
                add.setOnClickListener(v -> addWidget(plugin, def));
                wrow.addView(add);
                card.addView(wrow);
            }
        }
        return card;
    }

    private void openPlugin(PluginInfo plugin, PluginInfo.WidgetDef def) {
        Intent intent = new Intent(this, PluginPanelActivity.class);
        intent.putExtra(PluginPanelActivity.EXTRA_PLUGIN_ID, plugin.id);
        if (def != null) {
            intent.putExtra(PluginPanelActivity.EXTRA_ENTRY, def.entry);
            intent.putExtra(PluginPanelActivity.EXTRA_TITLE, def.name);
        }
        startActivity(intent);
    }

    private void addWidget(PluginInfo plugin, PluginInfo.WidgetDef def) {
        if (!config.isPluginEnabled(plugin.id)) {
            AppUtil.toast(this, "插件已禁用");
            return;
        }
        Config.Item item = new Config.Item();
        item.type = "webwidget";
        item.pluginId = plugin.id;
        item.widgetId = def.id;
        item.w = def.widthDp;
        item.h = def.heightDp;
        config.items.add(item);
        config.save(this);
        AppUtil.toast(this, "已添加到桌面");
    }

    private void confirmDelete(final PluginInfo plugin) {
        new AlertDialog.Builder(this)
                .setTitle("删除插件")
                .setMessage("删除“" + plugin.name + "”？它的插件数据也会一起删除。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (d, w) -> {
                    PluginManager.remove(this, plugin.id);
                    config.items.removeIf(item -> "webwidget".equals(item.type) && plugin.id.equals(item.pluginId));
                    config.save(this);
                    recreate();
                }).show();
    }

    private void installBuiltin() {
        File target = new File(DataStore.pluginsDir(this), PluginManager.BUNDLED_EXAMPLE);
        if (target.exists()) {
            AppUtil.toast(this, "内置示例已经安装");
        } else if (!PluginManager.installBundledExample(this)) {
            AppUtil.toast(this, "安装内置示例失败");
            return;
        } else {
            AppUtil.toast(this, "已安装内置示例");
        }
        Config cfg = Config.load(this);
        cfg.setPluginEnabled(PluginManager.BUNDLED_EXAMPLE, true);
        cfg.save(this);
        recreate();
    }

    private void pickZip() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, REQ_ZIP);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开文件选择器");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ZIP && resultCode == RESULT_OK && data != null && data.getData() != null) {
            String error = PluginManager.installZip(this, data.getData());
            if (error == null) {
                AppUtil.toast(this, "插件已安装");
                recreate();
            } else {
                AppUtil.toast(this, error);
            }
        }
    }

    private void addButton(LinearLayout parent, String text, View.OnClickListener listener) {
        TextView b = button(text, false, 16, 8);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 6);
        parent.addView(b, lp);
    }

    private int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }
}
