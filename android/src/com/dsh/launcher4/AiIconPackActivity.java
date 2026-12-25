package com.dsh.launcher4;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Generates a local icon pack by calling the configured image (and optional LLM) API. */
public class AiIconPackActivity extends BaseActivity {
    private EditText styleEdit;
    private EditText nameEdit;
    private Switch useLlmSwitch;
    private TextView progress;
    private TextView generateButton;
    private TextView cancelButton;
    private final List<AppInfo> apps = new ArrayList<>();
    private final List<CheckBox> checks = new ArrayList<>();
    private volatile boolean generating;
    private volatile boolean cancelRequested;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout content = vertical(0);
        content.setBackgroundColor(palette.bg);
        content.addView(toolbar("AI 生成图标包", true));
        content.addView(text("会为每个选中的应用调用一次生图 API；选中的越多越慢，也可能产生费用。"
                + "列表只包含桌面（含 Dock 和桌面文件夹）上已有的应用，先为桌面图标生成图标包。"
                + "配置了 LLM 时可让它为每个图标写提示词，否则使用“风格提示词 + 应用名”。"
                + "生图优先请求 64×64，若接口不接受该尺寸会尝试 128×128，再不行则不传 size 让接口自行决定。"
                + "结果保存为本机 AI 图标包；之后可在单个应用的“更改图标”页面里用 AI 生成图标并加入这个图标包。", 12,
                palette.onSurfaceVariant));

        content.addView(label("图标包名称"));
        nameEdit = field(false);
        nameEdit.setSingleLine(true);
        nameEdit.setText("AI 图标包");
        content.addView(nameEdit);

        content.addView(label("统一风格提示词"));
        styleEdit = field(false);
        styleEdit.setSingleLine(false);
        styleEdit.setMinLines(2);
        styleEdit.setMaxLines(4);
        styleEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        styleEdit.setText("精致扁平插画，柔和渐变，统一圆角构图，无文字");
        content.addView(styleEdit);

        LinearLayout llmRow = settingRow("用 LLM 生成图标提示词",
                "LLM 未配置时自动跳过，使用模板提示词");
        useLlmSwitch = new Switch(this);
        AiConfig aiConfig = AiConfig.load(this);
        boolean llmReady = aiConfig.llm.apiKey != null && !aiConfig.llm.apiKey.trim().isEmpty()
                && aiConfig.llm.model != null && !aiConfig.llm.model.trim().isEmpty();
        useLlmSwitch.setChecked(llmReady);
        llmRow.addView(useLlmSwitch);
        content.addView(llmRow);

        LinearLayout selectRow = new LinearLayout(this);
        selectRow.setGravity(Gravity.CENTER_VERTICAL);
        selectRow.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        TextView all = button("全选", false, 10, 6);
        all.setOnClickListener(v -> setAllChecked(true));
        TextView none = button("全不选", false, 10, 6);
        none.setOnClickListener(v -> setAllChecked(false));
        selectRow.addView(all, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.leftMargin = Ui.dp(this, 8);
        selectRow.addView(none, nlp);
        content.addView(selectRow);

        content.addView(label("选择桌面上的应用"));
        List<AppInfo> list = desktopApps();
        if (list.isEmpty()) {
            TextView empty = text("桌面上还没有应用。请先把应用放到桌面，或在单个应用的“更改图标”里用 AI 生成。",
                    13, palette.onSurfaceVariant);
            empty.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            content.addView(empty);
        }
        for (AppInfo app : list) {
            apps.add(app);
            CheckBox cb = new CheckBox(this);
            cb.setText(app.label);
            cb.setTextColor(palette.onSurface);
            cb.setTextSize(14);
            cb.setTypeface(typeface);
            cb.setButtonTintList(ColorStateList.valueOf(palette.primary));
            cb.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            checks.add(cb);
            content.addView(cb);
        }

        progress = text("", 13, palette.onSurfaceVariant);
        progress.setPadding(0, Ui.dp(this, 10), 0, 0);
        content.addView(progress);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        buttons.setPadding(0, Ui.dp(this, 12), 0, 0);
        generateButton = button("开始生成", true, 14, 9);
        generateButton.setOnClickListener(v -> startGeneration());
        cancelButton = button("取消生成", false, 14, 9);
        cancelButton.setEnabled(false);
        cancelButton.setOnClickListener(v -> {
            cancelRequested = true;
            progress.setText("正在取消…");
        });
        buttons.addView(generateButton, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        buttons.addView(cancelButton, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(buttons);

        ScrollView scroll = scrollWithMaxWidth(content, 720, true);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        Ui.applyWindowBackground(this, palette);
    }

    private List<AppInfo> desktopApps() {
        Set<String> keys = new LinkedHashSet<>();
        if (config != null && config.items != null) {
            for (Config.Item item : config.items) {
                if (item == null) continue;
                if ("app".equals(item.type) && item.component != null && !item.component.isEmpty()) {
                    keys.add(item.component);
                } else if ("folder".equals(item.type) && item.children != null) {
                    for (String key : item.children) {
                        if (key != null && !key.isEmpty()) keys.add(key);
                    }
                }
            }
        }
        if (config != null && config.dock != null) {
            for (String key : config.dock) {
                if (key != null && !key.isEmpty()) keys.add(key);
            }
        }
        List<AppInfo> result = new ArrayList<>();
        for (AppInfo app : AppRepository.get().getApps(this)) {
            if (app == null || getPackageName().equals(app.packageName)) continue;
            if (keys.contains(app.key())) result.add(app);
        }
        return result;
    }

    private TextView label(String value) {
        TextView tv = text(value, 14, palette.onSurface);
        tv.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        return tv;
    }

    private EditText field(boolean single) {
        EditText edit = new EditText(this);
        edit.setTextSize(15);
        edit.setTextColor(palette.onSurface);
        edit.setHintTextColor(palette.onSurfaceVariant);
        edit.setBackground(Ui.shape(palette.surfaceVariant, Ui.dp(this, 14)));
        edit.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        edit.setTypeface(typeface);
        if (single) edit.setSingleLine(true);
        return edit;
    }

    private void setAllChecked(boolean checked) {
        for (CheckBox cb : checks) cb.setChecked(checked);
    }

    private void startGeneration() {
        if (generating) return;
        List<AppInfo> selected = new ArrayList<>();
        for (int i = 0; i < apps.size(); i++) {
            if (checks.get(i).isChecked()) selected.add(apps.get(i));
        }
        if (selected.isEmpty()) {
            AppUtil.toast(this, "请先选择至少一个应用");
            return;
        }
        final AiConfig ai = AiConfig.load(this);
        if (ai.image.apiKey == null || ai.image.apiKey.trim().isEmpty()
                || ai.image.model == null || ai.image.model.trim().isEmpty()) {
            new android.app.AlertDialog.Builder(this, palette.dark
                    ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                    : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                    .setTitle("还没有配置生图 API")
                    .setMessage("请先到“设置 → AI / API → 生图 API”填写厂商、API Key 和模型。")
                    .setPositiveButton("去配置", (d, w) -> {
                        android.content.Intent intent = new android.content.Intent(this, AiEndpointActivity.class);
                        intent.putExtra(AiEndpointActivity.EXTRA_KIND, AiConfig.KIND_IMAGE);
                        startActivity(intent);
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        final String style = styleEdit.getText().toString().trim();
        final String packName = nameEdit.getText().toString().trim().isEmpty()
                ? "AI 图标包" : nameEdit.getText().toString().trim();
        final boolean useLlm = useLlmSwitch.isChecked()
                && ai.llm.apiKey != null && !ai.llm.apiKey.trim().isEmpty()
                && ai.llm.model != null && !ai.llm.model.trim().isEmpty();
        generating = true;
        cancelRequested = false;
        generateButton.setEnabled(false);
        cancelButton.setEnabled(true);
        progress.setText("准备中…");
        new Thread(() -> generate(selected, style, packName, useLlm, ai), "ai-icon-pack").start();
    }

    private void generate(List<AppInfo> selected, String style, String packName,
                          boolean useLlm, AiConfig ai) {
        String id = "ai-" + System.currentTimeMillis();
        File root = new File(DataStore.root(this), "ai-iconpacks");
        File dir = new File(root, id);
        DataStore.ensure(dir);
        JSONObject components = new JSONObject();
        int success = 0;
        String lastError = null;
        for (int i = 0; i < selected.size(); i++) {
            if (cancelRequested || isFinishing()) break;
            AppInfo app = selected.get(i);
            final int index = i;
            runOnUiThread(() -> {
                if (!isFinishing()) progress.setText("生成中 " + (index + 1) + "/" + selected.size()
                        + "：" + app.label);
            });
            try {
                String prompt;
                if (useLlm) {
                    try {
                        prompt = AiClient.chat(ai.llm,
                                "You write concise image-generation prompts for Android app icons. "
                                        + "Output only one prompt, no explanation, no markdown.",
                                "App: " + app.label + "\nStyle: " + style
                                        + "\nDescribe a clean square app icon with a centered symbol, "
                                        + "recognizable at small size, no text, no watermark, no UI chrome.");
                    } catch (Throwable e) {
                        prompt = null;
                    }
                } else {
                    prompt = null;
                }
                if (prompt == null || prompt.trim().isEmpty()) {
                    prompt = "Android app icon for " + app.label + ", " + style
                            + ", centered symbol, clean flat/vector illustration, no text, no watermark, 1:1";
                }
                byte[] image = AiClient.generateImage(ai.image, prompt, "64x64");
                String fileName = "icon-" + index + ".png";
                try (FileOutputStream out = new FileOutputStream(new File(dir, fileName))) {
                    out.write(image);
                    out.flush();
                }
                components.put(app.key(), fileName);
                success++;
            } catch (Throwable e) {
                lastError = e.getMessage() == null ? e.toString() : e.getMessage();
            }
        }
        final int done = success;
        final String error = lastError;
        final boolean canceled = cancelRequested;
        try {
            if (done > 0 && !canceled) {
                JSONObject pack = new JSONObject();
                pack.put("id", id);
                pack.put("label", packName);
                pack.put("components", components);
                pack.put("style", style);
                DataStore.writeText(new File(dir, "pack.json"), pack.toString());
                Config c = Config.load(this);
                c.iconPackPackage = "local:" + id;
                c.iconPackName = packName;
                c.save(this);
                IconLoader.clearCache();
                IconPackManager.clearCache();
            }
        } catch (Throwable e) {
            lastError = e.getMessage() == null ? e.toString() : e.getMessage();
        }
        final String finalError = lastError;
        runOnUiThread(() -> {
            generating = false;
            cancelButton.setEnabled(false);
            generateButton.setEnabled(true);
            if (done > 0 && !canceled) {
                progress.setText("已生成 " + done + " 个图标并应用。");
                AppUtil.toast(this, "AI 图标包已生成：" + packName);
                finish();
            } else if (canceled) {
                progress.setText("已取消，生成了 " + done + " 个图标。");
            } else {
                progress.setText("没有生成成功" + (finalError == null ? "" : "：" + finalError));
            }
        });
    }
}
