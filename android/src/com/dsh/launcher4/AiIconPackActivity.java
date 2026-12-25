package com.dsh.launcher4;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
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
import java.util.List;
import java.util.Locale;

/** Generates a local icon pack by calling the configured image (and optional LLM) API. */
public class AiIconPackActivity extends BaseActivity {
    private EditText styleEdit;
    private EditText nameEdit;
    private Switch useLlmSwitch;
    private EditText searchEdit;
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
                + "可以搜索指定任意已安装应用，也可以用快捷方式按桌面、最近一周、系统应用或常用应用分类批量勾选。"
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
        String defaultStyle = PromptStore.load(this, "icon_style");
        styleEdit.setText(defaultStyle.isEmpty() ? "扁平插画" : defaultStyle);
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

        content.addView(label("快捷选择"));
        LinearLayout quick = card();
        quick.addView(text("点击按钮只勾选匹配的应用，不会清空已经选中的项目。",
                11, palette.onSurfaceVariant));
        addQuickButton(quick, "桌面上的应用（含 Dock / 桌面文件夹）", this::selectDesktop);
        addQuickButton(quick, "最近 1 周安装或更新过的应用", this::selectRecent);
        addQuickButton(quick, "系统应用（设置 / 应用商店 / 主题商店 / 文件管理等）", this::selectSystem);
        addQuickButton(quick, "常用应用分类…（社交 / 视频 / 影音 / 音乐 / 玩机 / 邮箱 / 网盘 / 论坛 / AI）",
                this::showCommonCategories);
        content.addView(quick);

        content.addView(label("指定应用（可搜索）"));
        searchEdit = field(false);
        searchEdit.setSingleLine(true);
        searchEdit.setHint("搜索应用名或包名");
        content.addView(searchEdit);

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

        for (AppInfo app : allApps()) {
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
        searchEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                applyAppFilter(s == null ? "" : s.toString());
            }
        });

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

    private List<AppInfo> allApps() {
        List<AppInfo> result = new ArrayList<>();
        for (AppInfo app : AppRepository.get().getApps(this)) {
            if (app == null || getPackageName().equals(app.packageName)) continue;
            result.add(app);
        }
        return result;
    }

    private void addQuickButton(LinearLayout parent, String text, Runnable action) {
        TextView b = button(text, false, 14, 8);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 6);
        parent.addView(b, lp);
    }

    private void selectMatching(AppPresets.Matcher matcher) {
        int matched = 0;
        for (int i = 0; i < apps.size(); i++) {
            if (matcher.matches(apps.get(i))) {
                checks.get(i).setChecked(true);
                matched++;
            }
        }
        AppUtil.toast(this, matched > 0 ? ("已勾选 " + matched + " 个匹配应用")
                : "没有找到匹配的已安装应用");
    }

    private void selectDesktop() {
        final java.util.Set<String> keys = AppPresets.desktopKeys(config);
        selectMatching(app -> keys.contains(app.key()));
    }

    private void selectRecent() {
        AppRepository.get().hydrateTimes(this, apps);
        selectMatching(AppPresets::isRecent);
    }

    private void selectSystem() {
        selectMatching(app -> AppPresets.isSystemApp(this, app));
    }

    private void showCommonCategories() {
        final List<AppPresets.Category> categories = AppPresets.categories();
        String[] labels = new String[categories.size()];
        for (int i = 0; i < categories.size(); i++) labels[i] = categories.get(i).title;
        new android.app.AlertDialog.Builder(this, palette.dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle("常用应用分类")
                .setItems(labels, (dialog, which) -> {
                    if (which < 0 || which >= categories.size()) return;
                    final AppPresets.Category category = categories.get(which);
                    selectMatching(category::matches);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void applyAppFilter(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < apps.size(); i++) {
            AppInfo app = apps.get(i);
            boolean show = q.isEmpty()
                    || (app.label != null && app.label.toLowerCase(Locale.ROOT).contains(q))
                    || (app.packageName != null && app.packageName.toLowerCase(Locale.ROOT).contains(q));
            checks.get(i).setVisibility(show ? View.VISIBLE : View.GONE);
        }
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
                                PromptStore.load(this, "icon_llm_system"),
                                PromptStore.fill(PromptStore.load(this, "icon_llm_user"),
                                        "APP", app.label, "STYLE", style));
                    } catch (Throwable e) {
                        prompt = null;
                    }
                } else {
                    prompt = null;
                }
                if (prompt == null || prompt.trim().isEmpty()) {
                    prompt = PromptStore.fill(PromptStore.load(this, "icon_image"),
                            "APP", app.label, "STYLE", style);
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
