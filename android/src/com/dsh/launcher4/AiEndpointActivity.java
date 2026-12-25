package com.dsh.launcher4;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Configure one AI capability: LLM chat, image generation or TTS. */
public class AiEndpointActivity extends BaseActivity {
    public static final String EXTRA_KIND = "kind";

    private String kind = AiConfig.KIND_LLM;
    private AiConfig config;
    private AiConfig.Endpoint endpoint;
    private String providerId = "openai";
    private String protocolId = AiProviders.PROTO_OPENAI;
    private TextView providerValue;
    private TextView protocolValue;
    private EditText baseEdit;
    private EditText keyEdit;
    private EditText modelEdit;
    private TextView fetchButton;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        kind = getIntent() == null ? AiConfig.KIND_LLM
                : getIntent().getStringExtra(EXTRA_KIND);
        if (kind == null) kind = AiConfig.KIND_LLM;
        config = AiConfig.load(this);
        endpoint = config.endpoint(kind);
        providerId = endpoint.provider == null || endpoint.provider.isEmpty()
                ? "openai" : endpoint.provider;
        protocolId = endpoint.protocol == null || endpoint.protocol.isEmpty()
                ? AiProviders.PROTO_OPENAI : endpoint.protocol;

        LinearLayout content = vertical(0);
        content.setBackgroundColor(palette.bg);
        content.addView(toolbar(title(), true));
        content.addView(text(info(), 12, palette.onSurfaceVariant));

        content.addView(label("模型厂商"));
        providerValue = button(providerName() + "（点击选择）", false, 12, 8);
        providerValue.setOnClickListener(v -> chooseProvider());
        content.addView(providerValue, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(label("接口协议"));
        protocolValue = button(AiProviders.protocolLabel(protocolId) + "（点击选择）", false, 12, 8);
        protocolValue.setOnClickListener(v -> chooseProtocol());
        content.addView(protocolValue, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(label("API Base URL"));
        baseEdit = field();
        baseEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        baseEdit.setText(endpoint.baseUrl == null ? "" : endpoint.baseUrl);
        baseEdit.setHint("例如 https://api.openai.com/v1");
        content.addView(baseEdit, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(label("API Key"));
        keyEdit = field();
        keyEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyEdit.setText(endpoint.apiKey == null ? "" : endpoint.apiKey);
        keyEdit.setHint("只保存在本机 Launcher4 数据目录");
        content.addView(keyEdit, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(label("模型"));
        modelEdit = field();
        modelEdit.setText(endpoint.model == null ? "" : endpoint.model);
        modelEdit.setHint("可手动填写，或获取模型列表后选择");
        content.addView(modelEdit, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        fetchButton = button("获取模型列表", true, 14, 9);
        fetchButton.setOnClickListener(v -> fetchModels());
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(this, 10);
        content.addView(fetchButton, flp);

        status = text("", 12, palette.onSurfaceVariant);
        status.setPadding(0, Ui.dp(this, 6), 0, 0);
        content.addView(status);
        updateStatus();

        TextView save = button("保存", true, 16, 10);
        save.setOnClickListener(v -> {
            saveFields();
            AppUtil.toast(this, "已保存到本机");
            finish();
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 14);
        content.addView(save, slp);

        ScrollView scroll = scrollWithMaxWidth(content, 720, true);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        Ui.applyWindowBackground(this, palette);
    }

    private String title() {
        if (AiConfig.KIND_IMAGE.equals(kind)) return "生图 API 设置";
        if (AiConfig.KIND_TTS.equals(kind)) return "TTS API 设置";
        return "LLM API 设置";
    }

    private String info() {
        return "选择主流厂商后填入 API Key，点“获取模型列表”，再选择模型即可。"
                + "自定义 / 自接 API 可填写任意 OpenAI 兼容、Anthropic 或 Gemini 接口。"
                + "生图和 TTS 目前支持 OpenAI 兼容接口；密钥仅保存在本机。";
    }

    private String providerName() {
        AiProviders.Preset p = AiProviders.find(providerId);
        return p.name;
    }

    private void updateStatus() {
        if (status == null) return;
        int count = endpoint.modelList().size();
        status.setText(count > 0 ? "已缓存 " + count + " 个模型；可重新获取。" : "尚未获取模型列表。");
    }

    private void chooseProvider() {
        String[] labels = new String[AiProviders.PRESETS.length];
        for (int i = 0; i < labels.length; i++) labels[i] = AiProviders.PRESETS[i].name;
        int current = AiProviders.indexOf(providerId);
        new AlertDialog.Builder(this, dialogTheme())
                .setTitle("选择模型厂商")
                .setSingleChoiceItems(labels, current, (dialog, which) -> {
                    AiProviders.Preset p = AiProviders.byIndex(which);
                    providerId = p.id;
                    protocolId = p.protocol;
                    if (!"custom".equals(p.id)) {
                        baseEdit.setText(p.baseUrl);
                        baseEdit.setSelection(baseEdit.length());
                    } else if (baseEdit.getText() == null || baseEdit.getText().toString().isEmpty()) {
                        baseEdit.setHint("填写自接 API 的 Base URL");
                    }
                    providerValue.setText(providerName() + "（点击选择）");
                    protocolValue.setText(AiProviders.protocolLabel(protocolId) + "（点击选择）");
                    dialog.dismiss();
                }).show();
    }

    private void chooseProtocol() {
        int current = AiProviders.protocolIndex(protocolId);
        new AlertDialog.Builder(this, dialogTheme())
                .setTitle("接口协议")
                .setSingleChoiceItems(AiProviders.PROTOCOL_LABELS, current, (dialog, which) -> {
                    protocolId = AiProviders.protocolIdAt(which);
                    protocolValue.setText(AiProviders.protocolLabel(protocolId) + "（点击选择）");
                    dialog.dismiss();
                }).show();
    }

    private void fetchModels() {
        saveFields();
        final AiConfig.Endpoint request = endpoint;
        fetchButton.setText("获取中…");
        fetchButton.setEnabled(false);
        new Thread(() -> {
            String error = null;
            List<String> models = null;
            try {
                models = AiClient.fetchModels(request);
            } catch (Throwable e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final List<String> result = models;
            final String failure = error;
            runOnUiThread(() -> {
                fetchButton.setText("获取模型列表");
                fetchButton.setEnabled(true);
                if (failure != null) {
                    new AlertDialog.Builder(AiEndpointActivity.this, dialogTheme())
                            .setTitle("获取模型列表失败")
                            .setMessage(failure)
                            .setPositiveButton("知道了", null)
                            .show();
                    return;
                }
                endpoint.setModelList(result);
                config.save(AiEndpointActivity.this);
                updateStatus();
                String[] labels = result.toArray(new String[0]);
                new AlertDialog.Builder(AiEndpointActivity.this, dialogTheme())
                        .setTitle("选择模型")
                        .setItems(labels, (dialog, which) -> {
                            modelEdit.setText(labels[which]);
                            endpoint.model = labels[which];
                            saveFields();
                        })
                        .setNegativeButton("取消", null)
                        .show();
            });
        }, "ai-model-list").start();
    }

    private void saveFields() {
        endpoint.provider = providerId;
        endpoint.baseUrl = baseEdit == null ? endpoint.baseUrl : baseEdit.getText().toString().trim();
        endpoint.protocol = protocolId;
        endpoint.apiKey = keyEdit == null ? endpoint.apiKey : keyEdit.getText().toString().trim();
        endpoint.model = modelEdit == null ? endpoint.model : modelEdit.getText().toString().trim();
        config.save(this);
    }

    private int dialogTheme() {
        return palette.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }

    private TextView label(String value) {
        TextView tv = text(value, 14, palette.onSurface);
        tv.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        return tv;
    }

    private EditText field() {
        EditText edit = new EditText(this);
        edit.setTextSize(15);
        edit.setTextColor(palette.onSurface);
        edit.setHintTextColor(palette.onSurfaceVariant);
        edit.setBackground(Ui.shape(palette.surfaceVariant, Ui.dp(this, 14)));
        edit.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        edit.setSingleLine(true);
        edit.setTypeface(typeface);
        return edit;
    }

    @Override
    protected void onPause() {
        if (endpoint != null) saveFields();
        super.onPause();
    }
}
