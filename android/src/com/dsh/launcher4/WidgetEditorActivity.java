package com.dsh.launcher4;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;

public class WidgetEditorActivity extends BaseActivity {
    public static final String EXTRA_PLUGIN_ID = "plugin_id";
    public static final String EXTRA_WIDGET_ID = "widget_id";

    private EditText nameEdit;
    private EditText widthEdit;
    private EditText heightEdit;
    private EditText htmlEdit;
    private String editingPluginId;
    private String editingWidgetId;
    private PluginInfo editingPlugin;
    private PluginInfo.WidgetDef editingWidget;

    private static final String TEMPLATE = "<!doctype html>\n"
            + "<html lang=\"zh-CN\"><head>\n"
            + "<meta charset=\"utf-8\">\n"
            + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n"
            + "<style>\n"
            + "  html,body{margin:0;height:100%;overflow:hidden;background:transparent;"
            + "font-family:system-ui,-apple-system,\"Noto Sans SC\",sans-serif;color:#fff;}\n"
            + "  .card{box-sizing:border-box;height:100%;padding:14px 18px;border-radius:28px;"
            + "background:rgba(22,22,26,.55);border:1px solid rgba(255,255,255,.1);"
            + "text-shadow:0 2px 10px rgba(0,0,0,.35);display:flex;flex-direction:column;justify-content:center;}\n"
            + "  .big{font-size:34px;font-weight:650;letter-spacing:-1px;}\n"
            + "  .small{margin-top:8px;font-size:12px;opacity:.75;}\n"
            + "  button{border:0;border-radius:999px;padding:8px 14px;background:#8ab4f8;color:#06213d;"
            + "font-weight:600;margin-top:10px;}\n"
            + "</style></head><body>\n"
            + "<div class=\"card\">\n"
            + "  <div class=\"big\" id=\"title\">我的小组件</div>\n"
            + "  <div class=\"small\" id=\"time\"></div>\n"
            + "  <button id=\"btn\">点一下</button>\n"
            + "</div>\n"
            + "<script>\n"
            + "const host = window.LauncherHost;\n"
            + "function tick(){ const d=new Date(); document.getElementById('time').textContent=d.toLocaleString(); }\n"
            + "tick();\n"
            + "// 省电提示：不要用很短的 setInterval；这里每分钟对齐更新一次。\n"
            + "function schedule(){ const d=new Date(); setTimeout(()=>{tick();schedule();}, 60000 - d.getSeconds()*1000 - d.getMilliseconds()); }\n"
            + "schedule();\n"
            + "document.getElementById('btn').onclick=()=>{ if(host) host.toast('小组件按钮工作正常'); };\n"
            + "</script></body></html>\n";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        editingPluginId = getIntent().getStringExtra(EXTRA_PLUGIN_ID);
        editingWidgetId = getIntent().getStringExtra(EXTRA_WIDGET_ID);
        if (editingPluginId != null && !editingPluginId.isEmpty()) {
            editingPlugin = PluginManager.find(this, editingPluginId);
            if (editingPlugin != null) {
                editingWidget = editingWidgetId == null ? null : editingPlugin.findWidget(editingWidgetId);
                if (editingWidget == null && !editingPlugin.widgets.isEmpty()) {
                    editingWidget = editingPlugin.widgets.get(0);
                    editingWidgetId = editingWidget.id;
                }
            }
        }
        build();
    }

    private void build() {
        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar(editingPlugin == null ? "新建小组件" : "编辑小组件", true));

        TextView desc = text("自制小组件只使用 HTML/CSS/JS，保存到 Launcher4 数据目录。"
                + "可用 window.LauncherHost 调用 getApps()、openApp()、storageGet()/storageSet()、toast()、close()。",
                12, palette.onSurfaceVariant);
        desc.setPadding(Ui.dp(this, 2), 0, Ui.dp(this, 2), Ui.dp(this, 8));
        content.addView(desc);

        content.addView(fieldLabel("名称"));
        nameEdit = field(false);
        nameEdit.setText(editingWidget == null ? "我的小组件" : editingWidget.name);
        content.addView(nameEdit);

        LinearLayout sizeRow = new LinearLayout(this);
        sizeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout wCol = new LinearLayout(this);
        wCol.setOrientation(LinearLayout.VERTICAL);
        wCol.addView(fieldLabel("宽度（dp）"));
        widthEdit = field(true);
        widthEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
        widthEdit.setText(String.valueOf(editingWidget == null ? 220 : editingWidget.widthDp));
        wCol.addView(widthEdit);
        LinearLayout hCol = new LinearLayout(this);
        hCol.setOrientation(LinearLayout.VERTICAL);
        hCol.setPadding(Ui.dp(this, 8), 0, 0, 0);
        hCol.addView(fieldLabel("高度（dp）"));
        heightEdit = field(true);
        heightEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
        heightEdit.setText(String.valueOf(editingWidget == null ? 120 : editingWidget.heightDp));
        hCol.addView(heightEdit);
        sizeRow.addView(wCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sizeRow.addView(hCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(sizeRow);

        content.addView(fieldLabel("HTML / CSS / JS"));
        htmlEdit = new EditText(this);
        htmlEdit.setTextIsSelectable(true);
        htmlEdit.setGravity(Gravity.TOP | Gravity.START);
        htmlEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        htmlEdit.setBackground(Ui.shape(palette.surfaceVariant, Ui.dp(this, 14)));
        htmlEdit.setTextColor(palette.onSurface);
        htmlEdit.setHintTextColor(palette.onSurfaceVariant);
        htmlEdit.setTextSize(12);
        htmlEdit.setTypeface(Typeface.MONOSPACE);
        htmlEdit.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        htmlEdit.setMinLines(14);
        htmlEdit.setMaxLines(30);
        htmlEdit.setVerticalScrollBarEnabled(true);
        htmlEdit.setHorizontallyScrolling(false);
        String html = TEMPLATE;
        if (editingPlugin != null && editingWidget != null) {
            File ef = editingPlugin.widgetEntryFile(editingWidget);
            String loaded = ef == null ? null : DataStore.readText(ef);
            if (loaded != null && !loaded.isEmpty()) html = loaded;
        }
        htmlEdit.setText(html);
        content.addView(htmlEdit);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, Ui.dp(this, 12), 0, 0);
        TextView save = button("保存", false, 14, 9);
        save.setOnClickListener(v -> save(false));
        TextView saveAdd = button("保存并添加到桌面", true, 14, 9);
        saveAdd.setOnClickListener(v -> save(true));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = Ui.dp(this, 6);
        actions.addView(save, lp1);
        actions.addView(saveAdd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(actions);

        TextView ai = button("让 AI 帮我写（复制提示词）", false, 14, 9);
        ai.setOnClickListener(v -> {
            Intent intent = new Intent(this, PromptActivity.class);
            intent.putExtra(PromptActivity.EXTRA_TYPE, "widget");
            intent.putExtra(PromptActivity.EXTRA_NAME, nameEdit.getText().toString());
            startActivity(intent);
        });
        content.addView(ai, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = scrollWithMaxWidth(content, 760, true);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        htmlEdit.setTypeface(Typeface.MONOSPACE);
        Ui.applyWindowBackground(this, palette);
    }

    private TextView fieldLabel(String value) {
        TextView tv = text(value, 13, palette.onSurfaceVariant);
        tv.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        return tv;
    }

    private EditText field(boolean singleLine) {
        EditText et = new EditText(this);
        et.setSingleLine(singleLine);
        et.setBackground(Ui.shape(palette.surfaceVariant, Ui.dp(this, 14)));
        et.setTextColor(palette.onSurface);
        et.setHintTextColor(palette.onSurfaceVariant);
        et.setTextSize(15);
        et.setTypeface(typeface);
        et.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        return et;
    }

    private void save(boolean addToDesktop) {
        String name = nameEdit.getText().toString().trim();
        if (name.isEmpty()) name = "我的小组件";
        int width;
        int height;
        try {
            width = Integer.parseInt(widthEdit.getText().toString().trim());
            height = Integer.parseInt(heightEdit.getText().toString().trim());
        } catch (Throwable e) {
            AppUtil.toast(this, "宽度和高度需要是数字");
            return;
        }
        width = Math.max(60, Math.min(1600, width));
        height = Math.max(40, Math.min(1600, height));
        String html = htmlEdit.getText().toString();
        if (html.trim().isEmpty()) {
            AppUtil.toast(this, "HTML 不能为空");
            return;
        }
        try {
            PluginInfo plugin = editingPlugin;
            String pluginId;
            String widgetId;
            File dir;
            JSONObject manifest;
            JSONArray widgets;
            JSONObject widgetObj = null;
            String entry;
            if (plugin == null) {
                pluginId = "widget-" + System.currentTimeMillis();
                dir = new File(DataStore.pluginsDir(this), pluginId);
                if (dir.exists()) pluginId = pluginId + "-" + System.nanoTime();
                dir = new File(DataStore.pluginsDir(this), pluginId);
                if (!dir.mkdirs()) {
                    AppUtil.toast(this, "无法创建插件目录");
                    return;
                }
                widgetId = "main";
                entry = "index.html";
                manifest = new JSONObject();
                manifest.put("schema", 1);
                manifest.put("id", pluginId);
                manifest.put("name", name);
                manifest.put("version", "1.0.0");
                manifest.put("description", "Launcher4 自制小组件");
                manifest.put("kind", "widget");
                manifest.put("entry", entry);
                manifest.put("permissions", new JSONArray(new String[]{"apps", "open", "storage", "ui"}));
                widgets = new JSONArray();
                widgetObj = new JSONObject();
                widgetObj.put("id", widgetId);
                widgetObj.put("name", name);
                widgetObj.put("entry", entry);
                widgetObj.put("widthDp", width);
                widgetObj.put("heightDp", height);
                widgetObj.put("permissions", new JSONArray(new String[]{"apps", "open", "storage", "ui"}));
                widgets.put(widgetObj);
                manifest.put("contributes", new JSONObject().put("widgets", widgets));
            } else {
                pluginId = plugin.id;
                dir = plugin.dir;
                widgetId = editingWidgetId == null ? (plugin.widgets.isEmpty() ? "main" : plugin.widgets.get(0).id)
                        : editingWidgetId;
                manifest = new JSONObject(DataStore.readText(new File(dir, "plugin.json")));
                JSONObject contributes = manifest.optJSONObject("contributes");
                if (contributes == null) {
                    contributes = new JSONObject();
                    manifest.put("contributes", contributes);
                }
                widgets = contributes.optJSONArray("widgets");
                if (widgets == null) {
                    widgets = new JSONArray();
                    contributes.put("widgets", widgets);
                }
                for (int i = 0; i < widgets.length(); i++) {
                    JSONObject wo = widgets.optJSONObject(i);
                    if (wo != null && widgetId.equals(wo.optString("id", ""))) {
                        widgetObj = wo;
                        break;
                    }
                }
                if (widgetObj == null) {
                    widgetObj = new JSONObject();
                    widgetObj.put("id", widgetId);
                    widgetObj.put("entry", "index.html");
                    widgets.put(widgetObj);
                }
                widgetObj.put("name", name);
                widgetObj.put("widthDp", width);
                widgetObj.put("heightDp", height);
                entry = widgetObj.optString("entry", "index.html");
                if (entry == null || entry.isEmpty() || entry.contains("..") || entry.startsWith("/")) entry = "index.html";
                widgetObj.put("entry", entry);
                if ("widget".equals(plugin.kind) && widgets.length() == 1) {
                    manifest.put("name", name);
                }
                manifest.put("kind", plugin.kind);
                manifest.put("entry", manifest.optString("entry", "index.html"));
            }
            if (!dir.isDirectory() && !dir.mkdirs()) {
                AppUtil.toast(this, "无法写入插件目录");
                return;
            }
            DataStore.writeText(new File(dir, "plugin.json"), manifest.toString(2));
            File entryFile = new File(dir, entry);
            DataStore.writeText(entryFile, html);
            Config cfg = Config.load(this);
            cfg.setPluginEnabled(pluginId, true);
            if (addToDesktop) {
                Config.Item item = new Config.Item();
                item.type = "webwidget";
                item.pluginId = pluginId;
                item.widgetId = widgetId;
                item.w = width;
                item.h = height;
                cfg.items.add(item);
            }
            cfg.save(this);
            AppUtil.toast(this, "已保存");
            finish();
        } catch (Throwable e) {
            AppUtil.toast(this, "保存失败：" + e.getMessage());
        }
    }
}
