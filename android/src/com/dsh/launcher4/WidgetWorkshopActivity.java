package com.dsh.launcher4;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class WidgetWorkshopActivity extends BaseActivity {
    private static final int REQ_ZIP = 2401;
    private long appliedRevision;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        appliedRevision = config.revision;
        build();
    }

    private void build() {
        config = Config.load(this);
        palette = Ui.settingsPalette(this, config);
        typeface = Ui.typeface(this, config);
        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar("自制小组件工坊", true));

        TextView desc = text("自制小组件是 HTML/CSS/JS 包，保存在 Android/data/com.dsh.launcher4/files/plugins/。"
                + "可以在这里新建、导入 ZIP、编辑、预览，然后添加到桌面；长按桌面空白处或桌面上的小组件也可以进入编辑流程。"
                + "大文件夹和自制小组件都可以自由调整尺寸。", 12, palette.onSurfaceVariant);
        desc.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 16), Ui.dp(this, 8));
        content.addView(desc);

        LinearLayout actions = card();
        addButton(actions, "新建小组件", v -> {
            Intent intent = new Intent(this, WidgetEditorActivity.class);
            startActivity(intent);
        });
        addButton(actions, "导入小组件 ZIP…", v -> pickZip());
        addButton(actions, "AI 生成提示词", v -> {
            Intent intent = new Intent(this, PromptActivity.class);
            intent.putExtra(PromptActivity.EXTRA_TYPE, "widget");
            startActivity(intent);
        });
        addButton(actions, "插件管理", v -> startActivity(new Intent(this, PluginActivity.class)));
        content.addView(actions);

        List<Object[]> widgets = new ArrayList<>();
        for (PluginInfo plugin : PluginManager.list(this)) {
            for (PluginInfo.WidgetDef def : plugin.widgets) {
                widgets.add(new Object[]{plugin, def});
            }
        }
        if (widgets.isEmpty()) {
            LinearLayout empty = card();
            empty.addView(text("还没有自制小组件。点击“新建小组件”，或先安装内置示例插件。",
                    13, palette.onSurfaceVariant));
            content.addView(empty);
        }
        for (Object[] pair : widgets) {
            final PluginInfo plugin = (PluginInfo) pair[0];
            final PluginInfo.WidgetDef def = (PluginInfo.WidgetDef) pair[1];
            content.addView(widgetCard(plugin, def));
        }

        LinearLayout data = card();
        data.addView(text("目录：\n" + DataStore.pluginsDir(this).getAbsolutePath(), 11,
                palette.onSurfaceVariant));
        content.addView(data);

        ScrollView scroll = scrollWithMaxWidth(content, 720);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        Ui.applyWindowBackground(this, palette);
    }

    private View widgetCard(final PluginInfo plugin, final PluginInfo.WidgetDef def) {
        LinearLayout card = card();
        TextView name = text(def.name, 16, palette.onSurface);
        name.setTypeface(typeface, android.graphics.Typeface.BOLD);
        card.addView(name);
        card.addView(text(plugin.name + " · v" + plugin.version + " · " + def.widthDp + "×" + def.heightDp
                + " dp" + (config.isPluginEnabled(plugin.id) ? "" : " · 已禁用"), 11, palette.onSurfaceVariant));

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, Ui.dp(this, 8), 0, 0);
        TextView add = button("添加到桌面", true, 12, 7);
        add.setOnClickListener(v -> {
            if (!config.isPluginEnabled(plugin.id)) {
                AppUtil.toast(this, "插件已禁用，请先到插件管理启用");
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
            appliedRevision = config.revision;
            AppUtil.toast(this, "已添加到桌面");
        });
        TextView preview = button("预览", false, 12, 7);
        preview.setOnClickListener(v -> {
            Intent intent = new Intent(this, PluginPanelActivity.class);
            intent.putExtra(PluginPanelActivity.EXTRA_PLUGIN_ID, plugin.id);
            intent.putExtra(PluginPanelActivity.EXTRA_ENTRY, def.entry);
            intent.putExtra(PluginPanelActivity.EXTRA_TITLE, def.name);
            startActivity(intent);
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = Ui.dp(this, 6);
        row1.addView(add, lp1);
        row1.addView(preview, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row1);

        if (plugin.isWidgetKind()) {
            LinearLayout row2 = new LinearLayout(this);
            row2.setOrientation(LinearLayout.HORIZONTAL);
            row2.setPadding(0, Ui.dp(this, 6), 0, 0);
            TextView edit = button("编辑", false, 12, 7);
            edit.setOnClickListener(v -> {
                Intent intent = new Intent(this, WidgetEditorActivity.class);
                intent.putExtra(WidgetEditorActivity.EXTRA_PLUGIN_ID, plugin.id);
                intent.putExtra(WidgetEditorActivity.EXTRA_WIDGET_ID, def.id);
                startActivity(intent);
            });
            TextView delete = button("删除", false, 12, 7);
            delete.setOnClickListener(v -> confirmDelete(plugin));
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp2.rightMargin = Ui.dp(this, 6);
            row2.addView(edit, lp2);
            row2.addView(delete, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(row2);
        }
        return card;
    }

    private void confirmDelete(final PluginInfo plugin) {
        new AlertDialog.Builder(this)
                .setTitle("删除小组件")
                .setMessage("删除“" + plugin.name + "”及其所有小组件？")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (d, w) -> {
                    PluginManager.remove(this, plugin.id);
                    recreate();
                }).show();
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
                AppUtil.toast(this, "小组件包已导入");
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

    @Override
    protected void onResume() {
        super.onResume();
        Config current = Config.load(this);
        if (current.revision != appliedRevision) {
            recreate();
        }
    }
}
