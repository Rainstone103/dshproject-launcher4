package com.dsh.launcher4;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

public class PromptActivity extends BaseActivity {
    public static final String EXTRA_TYPE = "type";
    public static final String EXTRA_NAME = "name";
    public static final String EXTRA_DESC = "desc";

    private String type = "plugin";
    private EditText nameEdit;
    private EditText descEdit;
    private EditText widthEdit;
    private EditText heightEdit;
    private TextView output;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        type = getIntent().getStringExtra(EXTRA_TYPE);
        if (type == null || type.isEmpty()) type = "plugin";
        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar("AI 生成插件提示词", true));

        content.addView(text("把下面的提示词复制/分享给任意 AI，再让它生成一个 Launcher4 插件 ZIP。"
                + "生成后可回到“插件管理 → 安装插件 ZIP…”导入；自制小组件也可用同一套格式。", 12,
                palette.onSurfaceVariant));

        content.addView(fieldLabel("插件 / 小组件名称"));
        nameEdit = field(false);
        nameEdit.setText(getIntent().getStringExtra(EXTRA_NAME) == null ? "我的插件" :
                getIntent().getStringExtra(EXTRA_NAME));
        content.addView(nameEdit);

        content.addView(fieldLabel("类型"));
        RadioGroup rg = new RadioGroup(this);
        rg.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton p = new RadioButton(this);
        p.setText("面板插件");
        p.setTextColor(palette.onSurface);
        p.setButtonTintList(ColorStateList.valueOf(palette.primary));
        p.setId(View.generateViewId());
        RadioButton w = new RadioButton(this);
        w.setText("自制小组件");
        w.setTextColor(palette.onSurface);
        w.setButtonTintList(ColorStateList.valueOf(palette.primary));
        w.setId(View.generateViewId());
        rg.addView(p);
        rg.addView(w);
        if ("widget".equals(type)) w.setChecked(true);
        else p.setChecked(true);
        rg.setOnCheckedChangeListener((group, checkedId) -> {
            type = checkedId == w.getId() ? "widget" : "plugin";
        });
        content.addView(rg);

        content.addView(fieldLabel("想让插件做什么？"));
        descEdit = field(false);
        descEdit.setSingleLine(false);
        descEdit.setMinLines(3);
        descEdit.setMaxLines(8);
        descEdit.setGravity(Gravity.TOP | Gravity.START);
        descEdit.setHint("例如：做一个显示时间、日期、电量的桌面小组件；点击后打开设置。");
        String pre = getIntent().getStringExtra(EXTRA_DESC);
        if (pre != null) descEdit.setText(pre);
        content.addView(descEdit);

        LinearLayout sizeRow = new LinearLayout(this);
        sizeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout wc = new LinearLayout(this);
        wc.setOrientation(LinearLayout.VERTICAL);
        wc.addView(fieldLabel("小组件宽度（dp）"));
        widthEdit = field(true);
        widthEdit.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        widthEdit.setText("220");
        wc.addView(widthEdit);
        LinearLayout hc = new LinearLayout(this);
        hc.setOrientation(LinearLayout.VERTICAL);
        hc.setPadding(Ui.dp(this, 8), 0, 0, 0);
        hc.addView(fieldLabel("高度（dp）"));
        heightEdit = field(true);
        heightEdit.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        heightEdit.setText("120");
        hc.addView(heightEdit);
        sizeRow.addView(wc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sizeRow.addView(hc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(sizeRow);

        TextView gen = button("生成提示词", true, 18, 9);
        gen.setOnClickListener(v -> output.setText(buildPrompt()));
        content.addView(gen, marginTop(Ui.dp(this, 12)));

        content.addView(fieldLabel("提示词"));
        output = text("", 12, palette.onSurface);
        output.setTextIsSelectable(true);
        output.setTypeface(android.graphics.Typeface.MONOSPACE);
        output.setBackground(Ui.shape(palette.surfaceVariant, Ui.dp(this, 14)));
        output.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        content.addView(output);
        output.setText(buildPrompt());

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, Ui.dp(this, 10), 0, 0);
        TextView copy = button("复制提示词", true, 14, 9);
        copy.setOnClickListener(v -> copyPrompt());
        TextView share = button("分享给 AI", false, 14, 9);
        share.setOnClickListener(v -> sharePrompt());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = Ui.dp(this, 6);
        actions.addView(copy, lp1);
        actions.addView(share, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(actions);

        ScrollView scroll = scrollWithMaxWidth(content, 760, true);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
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

    private LinearLayout.LayoutParams marginTop(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = top;
        return lp;
    }

    private String buildPrompt() {
        String name = nameEdit.getText().toString().trim();
        if (name.isEmpty()) name = "我的插件";
        String desc = descEdit.getText().toString().trim();
        if (desc.isEmpty()) desc = "做一个实用的小组件";
        String width = widthEdit.getText().toString().trim();
        String height = heightEdit.getText().toString().trim();
        String id = "my-plugin-" + Math.abs(name.hashCode() % 100000);
        return "你是 Android 启动器 Launcher4 的插件开发者。请为 Launcher4 写一个可直接安装的 HTML/CSS/JS "
                + (("widget".equals(type)) ? "自制小组件" : "面板插件")
                + "，输出所有文件的完整内容和相对路径，最后打成 ZIP（或告诉我如何在 DSH Playground 里打 ZIP）。\n\n"
                + "用户需求：" + desc + "\n名称：" + name + "\n"
                + ("widget".equals(type) ? "小组件建议尺寸：" + width + "dp × " + height + "dp\n" : "")
                + "\n【Launcher4 插件格式，必须严格遵守】\n"
                + "插件是 ZIP，根目录或唯一顶层目录里要有 plugin.json。最小结构：\n"
                + "plugin.json\n"
                + (("widget".equals(type))
                    ? "  {\n    \"schema\":1, \"id\":\"" + id + "\", \"name\":\"" + name + "\",\n"
                      + "    \"version\":\"1.0.0\", \"description\":\"...\", \"kind\":\"widget\",\n"
                      + "    \"entry\":\"index.html\", \"permissions\":[\"storage\",\"ui\"],\n"
                      + "    \"contributes\":{\"widgets\":[{\"id\":\"main\",\"name\":\"" + name + "\",\n"
                      + "      \"entry\":\"index.html\",\"widthDp\":" + width + ",\"heightDp\":" + height + ",\n"
                      + "      \"permissions\":[\"storage\",\"ui\"]}]}\n  }\n"
                    : "  {\n    \"schema\":1, \"id\":\"" + id + "\", \"name\":\"" + name + "\",\n"
                      + "    \"version\":\"1.0.0\", \"description\":\"...\", \"kind\":\"plugin\",\n"
                      + "    \"entry\":\"index.html\", \"panel\":{\"title\":\"" + name + "\"},\n"
                      + "    \"permissions\":[\"apps\",\"open\",\"storage\",\"ui\"],\n"
                      + "    \"contributes\":{\"widgets\":[]}\n  }\n")
                + "index.html（可增加 CSS/JS 文件，但必须相对路径引用）\n\n"
                + "【window.LauncherHost 可用 API】\n"
                + "LauncherHost.getPluginInfo() 返回 JSON 字符串\n"
                + "LauncherHost.getApps() 返回已安装可启动应用的 JSON 数组（需要 apps 权限）\n"
                + "LauncherHost.openApp(component) / openPackage(pkg) / openUrl(url)（需要 open 权限）\n"
                + "LauncherHost.storageGet(key) / storageSet(key,value)（需要 storage 权限，按插件隔离）\n"
                + "LauncherHost.toast(message)（需要 ui 权限）\n"
                + "LauncherHost.close()\n\n"
                + "【硬性要求】\n"
                + "1. 只使用 HTML/CSS/JS，不依赖构建步骤、npm、Node 或远程服务器。\n"
                + "2. 所有资源使用相对路径；不要引用本机绝对路径。\n"
                + "3. 小组件必须适配任意宽高比，body 透明，圆角卡片，文字用 system-ui 字体，跟随系统深浅色可读。\n"
                + "4. 不要用短间隔 setInterval（省电），用分钟对齐的 setTimeout 或按需刷新；不要在后台常驻轮询。\n"
                + "5. 使用最少的权限；需要读取应用列表就声明 apps，需要打开应用才声明 open。\n"
                + "6. 代码要能在 Android WebView（较新 Chromium）直接运行，不用模块打包。\n"
                + "7. 完成后给出：文件树 + 每个文件完整内容 + 安装方法。\n";
    }

    private void copyPrompt() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Launcher4 plugin prompt", output.getText()));
            AppUtil.toast(this, "提示词已复制");
        }
    }

    private void sharePrompt() {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, "Launcher4 插件提示词");
        intent.putExtra(Intent.EXTRA_TEXT, output.getText().toString());
        try {
            startActivity(Intent.createChooser(intent, "分享给 AI"));
        } catch (Throwable e) {
            AppUtil.toast(this, "无法分享");
        }
    }
}
