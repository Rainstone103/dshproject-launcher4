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
        String kind = "widget".equals(type) ? "自制小组件" : "面板插件";
        String size = "widget".equals(type)
                ? "小组件建议尺寸：" + width + "dp × " + height + "dp" : "";
        String manifest;
        if ("widget".equals(type)) {
            manifest = "  {\n    \"schema\":1, \"id\":\"" + id + "\", \"name\":\"" + name + "\",\n"
                    + "    \"version\":\"1.0.0\", \"description\":\"...\", \"kind\":\"widget\",\n"
                    + "    \"entry\":\"index.html\", \"permissions\":[\"storage\",\"ui\"],\n"
                    + "    \"contributes\":{\"widgets\":[{\"id\":\"main\",\"name\":\"" + name + "\",\n"
                    + "      \"entry\":\"index.html\",\"widthDp\":" + width + ",\"heightDp\":" + height + ",\n"
                    + "      \"permissions\":[\"storage\",\"ui\"]}]}\n  }";
        } else {
            manifest = "  {\n    \"schema\":1, \"id\":\"" + id + "\", \"name\":\"" + name + "\",\n"
                    + "    \"version\":\"1.0.0\", \"description\":\"...\", \"kind\":\"plugin\",\n"
                    + "    \"entry\":\"index.html\", \"panel\":{\"title\":\"" + name + "\"},\n"
                    + "    \"permissions\":[\"apps\",\"open\",\"storage\",\"ui\"],\n"
                    + "    \"contributes\":{\"widgets\":[]}\n  }";
        }
        String template = PromptStore.load(this, "plugin_prompt");
        if (template.isEmpty()) return "提示词模板缺失：assets/prompts/plugin_prompt.txt";
        return PromptStore.fill(template, "KIND", kind, "DESC", desc, "NAME", name,
                "SIZE", size, "MANIFEST", manifest);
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
