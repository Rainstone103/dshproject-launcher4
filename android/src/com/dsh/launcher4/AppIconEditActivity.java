package com.dsh.launcher4;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;

/** Secondary page for changing one app's icon. */
public class AppIconEditActivity extends BaseActivity {
    public static final String EXTRA_COMPONENT = "component";
    private static final int REQ_IMAGE = 4201;

    private String component;
    private AppInfo app;
    private ImageView preview;
    private TextView status;
    private TextView aiButton;
    private TextView cropButton;
    private volatile boolean generating;

    private static class TargetPack {
        String id;
        String label;
        String style = "";
        File dir;
        boolean existing;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        component = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_COMPONENT);
        if (component == null || component.trim().isEmpty()) {
            finish();
            return;
        }
        component = component.trim();
        android.content.ComponentName cn = android.content.ComponentName.unflattenFromString(component);
        app = AppRepository.get().find(this, cn);
        if (app == null) {
            AppUtil.toast(this, "找不到这个应用");
            finish();
            return;
        }

        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar("更改图标", true));

        LinearLayout header = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        preview = new ImageView(this);
        int size = Ui.dp(this, 58);
        preview.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        Bitmap bmp = IconLoader.getAppIcon(this, app, size, config);
        if (bmp != null) preview.setImageBitmap(bmp);
        row.addView(preview);
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(app.label, 17, palette.onSurface);
        name.setTypeface(typeface, android.graphics.Typeface.BOLD);
        labels.addView(name);
        TextView pkg = text(app.packageName, 11, palette.onSurfaceVariant);
        pkg.setSingleLine(true);
        pkg.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(pkg);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        llp.leftMargin = Ui.dp(this, 12);
        row.addView(labels, llp);
        header.addView(row);
        content.addView(header);

        TextView intro = text("选择这个应用的图标来源。AI 生成会写入本机 AI 图标包；之后仍可在这里重新生成、换本地图片或重新裁剪。"
                + "“重新裁剪”在没有自定义图标时会自动用应用原始图标作为裁剪底图。",
                12, palette.onSurfaceVariant);
        intro.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        content.addView(intro);

        LinearLayout actions = card();
        aiButton = button("AI 生成当前应用的图标（加入图标包）", false, 16, 9);
        aiButton.setOnClickListener(v -> generateAiIcon());
        actions.addView(aiButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView pick = button("选择本地文件", false, 16, 9);
        pick.setOnClickListener(v -> pickLocalImage());
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(this, 6);
        actions.addView(pick, plp);

        cropButton = button("重新裁剪", false, 16, 9);
        cropButton.setOnClickListener(v -> recrop());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(this, 6);
        actions.addView(cropButton, clp);

        if (config.icons.containsKey(component)) {
            TextView reset = button("清除自定义图标（回到图标包 / 系统图标）", false, 14, 9);
            reset.setOnClickListener(v -> resetIcon());
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = Ui.dp(this, 6);
            actions.addView(reset, rlp);
        }
        content.addView(actions);

        status = text("", 12, palette.onSurfaceVariant);
        status.setPadding(0, Ui.dp(this, 2), 0, 0);
        content.addView(status);
        updateCropButton();

        ScrollView scroll = scrollWithMaxWidth(content, 720);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        Ui.applyWindowBackground(this, palette);
    }

    private void updateCropButton() {
        if (cropButton != null) cropButton.setAlpha(1f);
    }

    private void pickLocalImage() {
        if (generating) return;
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_IMAGE);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开图片选择器");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_IMAGE || resultCode != RESULT_OK || data == null
                || data.getData() == null) return;
        File file = new File(DataStore.iconsDir(this),
                "icon-" + Math.abs(component.hashCode()) + "-" + System.currentTimeMillis() + ".img");
        if (!DataStore.copyUri(this, data.getData(), file)) {
            AppUtil.toast(this, "读取图片失败");
            return;
        }
        config.icons.put(component, "icons/" + file.getName());
        config.iconCrops.remove(component);
        IconLoader.clearCache();
        config.save(this);
        openCropAndFinish();
    }

    private void recrop() {
        if (generating) return;
        if (!config.icons.containsKey(component)) {
            if (!createOriginalIconSource()) return;
        }
        openCropAndFinish();
    }

    /** Saves the app's original (not custom / not pack) icon as a crop source. */
    private boolean createOriginalIconSource() {
        try {
            android.content.ComponentName cn = android.content.ComponentName.unflattenFromString(component);
            if (cn == null) {
                AppUtil.toast(this, "无法读取应用图标");
                return false;
            }
            Drawable raw;
            try {
                raw = getPackageManager().getActivityIcon(cn);
            } catch (Throwable e) {
                raw = null;
            }
            int size = Ui.dp(this, 256);
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            if (raw != null) {
                raw.setBounds(0, 0, size, size);
                raw.draw(canvas);
            } else {
                Bitmap fallback = IconLoader.getAppIcon(this, app, size, config);
                if (fallback != null) canvas.drawBitmap(fallback, 0, 0, null);
            }
            File dir = DataStore.iconsDir(this);
            File file = new File(dir, "icon-" + Math.abs(component.hashCode())
                    + "-orig-" + System.currentTimeMillis() + ".png");
            try (FileOutputStream out = new FileOutputStream(file)) {
                if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw new java.io.IOException("PNG 写入失败");
                }
            }
            bmp.recycle();
            config.icons.put(component, "icons/" + file.getName());
            config.iconCrops.remove(component);
            IconLoader.clearCache();
            config.save(this);
            return true;
        } catch (Throwable e) {
            AppUtil.toast(this, "读取原始图标失败：" + e.getMessage());
            return false;
        }
    }

    private void openCropAndFinish() {
        try {
            Intent crop = new Intent(this, IconCropActivity.class);
            crop.putExtra(IconCropActivity.EXTRA_COMPONENT, component);
            startActivity(crop);
            finish();
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开裁剪界面");
        }
    }

    private void resetIcon() {
        if (generating) return;
        config.icons.remove(component);
        config.iconCrops.remove(component);
        IconLoader.clearCache();
        config.save(this);
        finish();
    }

    private TargetPack targetPack() {
        TargetPack t = new TargetPack();
        t.id = "ai-" + System.currentTimeMillis();
        t.label = "AI 图标包";
        t.style = PromptStore.load(this, "icon_style");
        if (t.style.isEmpty()) t.style = "扁平插画";
        String active = config.iconPackPackage;
        if (active != null && active.startsWith("local:")) {
            String id = active.substring(6);
            File dir = new File(new File(DataStore.root(this), "ai-iconpacks"), id);
            File packFile = new File(dir, "pack.json");
            if (packFile.isFile()) {
                try {
                    JSONObject pack = new JSONObject(DataStore.readText(packFile));
                    t.id = id;
                    t.label = pack.optString("label", "AI 图标包");
                    String style = pack.optString("style", "");
                    t.style = style == null || style.trim().isEmpty()
                            ? PromptStore.load(this, "icon_style") : style;
                    if (t.style.isEmpty()) t.style = "扁平插画";
                    t.dir = dir;
                    t.existing = true;
                } catch (Throwable ignored) {
                }
            }
        }
        return t;
    }

    private void generateAiIcon() {
        if (generating) return;
        final AiConfig ai = AiConfig.load(this);
        if (ai.image.apiKey == null || ai.image.apiKey.trim().isEmpty()
                || ai.image.model == null || ai.image.model.trim().isEmpty()) {
            new android.app.AlertDialog.Builder(this, palette.dark
                    ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                    : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                    .setTitle("还没有配置生图 API")
                    .setMessage("请先到“设置 → AI / API → 生图 API”填写厂商、API Key 和模型。")
                    .setPositiveButton("去配置", (d, w) -> {
                        Intent intent = new Intent(this, AiEndpointActivity.class);
                        intent.putExtra(AiEndpointActivity.EXTRA_KIND, AiConfig.KIND_IMAGE);
                        startActivity(intent);
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        final TargetPack target = targetPack();
        final String label = app.label;
        final String style = target.style;
        generating = true;
        aiButton.setEnabled(false);
        if (cropButton != null) cropButton.setEnabled(false);
        status.setText("AI 正在生成 64×64 图标…");
        new Thread(() -> {
            try {
                String prompt = PromptStore.fill(PromptStore.load(this, "icon_image"),
                        "APP", label, "STYLE", style);
                byte[] image = AiClient.generateImage(ai.image, prompt, "64x64");
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    finishGeneratedIcon(target, image);
                });
            } catch (Throwable e) {
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    generating = false;
                    aiButton.setEnabled(true);
                    if (cropButton != null) cropButton.setEnabled(true);
                    String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                    status.setText("AI 生成失败：" + msg);
                    AppUtil.toast(this, "AI 生成失败");
                });
            }
        }, "ai-app-icon").start();
    }

    private void finishGeneratedIcon(TargetPack target, byte[] image) {
        try {
            if (target.dir == null) {
                target.dir = new File(new File(DataStore.root(this), "ai-iconpacks"), target.id);
            }
            DataStore.ensure(target.dir);
            File packFile = new File(target.dir, "pack.json");
            JSONObject pack = packFile.isFile()
                    ? new JSONObject(DataStore.readText(packFile)) : new JSONObject();
            JSONObject components = pack.optJSONObject("components");
            if (components == null) components = new JSONObject();
            String fileName = "icon-" + Math.abs(component.hashCode()) + ".png";
            try (FileOutputStream out = new FileOutputStream(new File(target.dir, fileName))) {
                out.write(image);
                out.flush();
            }
            components.put(component, fileName);
            pack.put("id", target.id);
            pack.put("label", target.label);
            pack.put("components", components);
            pack.put("style", target.style);
            DataStore.writeText(new File(target.dir, "pack.json"), pack.toString());
            config.iconPackPackage = "local:" + target.id;
            config.iconPackName = target.label;
            // The pack icon must win over a previous custom icon for this app.
            config.icons.remove(component);
            config.iconCrops.remove(component);
            IconLoader.clearCache();
            IconPackManager.clearCache();
            config.save(this);
            AppUtil.toast(this, "AI 图标已加入图标包");
            finish();
        } catch (Throwable e) {
            generating = false;
            aiButton.setEnabled(true);
            if (cropButton != null) cropButton.setEnabled(true);
            String msg = e.getMessage() == null ? e.toString() : e.getMessage();
            status.setText("保存 AI 图标失败：" + msg);
            AppUtil.toast(this, "保存失败");
        }
    }
}
