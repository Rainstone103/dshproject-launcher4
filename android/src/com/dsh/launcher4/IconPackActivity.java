package com.dsh.launcher4;

import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Selects a standard appfilter icon pack; Launcher4 reads its icons read-only. */
public class IconPackActivity extends BaseActivity {
    private LinearLayout list;
    private TextView loading;
    private boolean scanning;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar("图标包 / 主题包", true));

        LinearLayout intro = card();
        intro.addView(text("读取已安装图标包的标准 appfilter.xml。选择后，图标包覆盖到的应用使用图标包图标；"
                + "未覆盖的应用继续使用系统图标；打开“主题图标”时会使用单色主题图标。", 13,
                palette.onSurfaceVariant));
        content.addView(intro);

        LinearLayout themeCard = card();
        themeCard.addView(settingRow("主题图标", "使用应用的单色图层，跟随壁纸/系统主题色；Android 13 及以上"));
        final Switch themed = new Switch(this);
        themed.setChecked(config.themedIcons);
        themed.setEnabled(Build.VERSION.SDK_INT >= 33);
        themeCard.addView(themed);
        themed.setOnCheckedChangeListener((buttonView, checked) -> {
            config.themedIcons = checked;
            IconLoader.clearCache();
            persist();
        });
        content.addView(themeCard);

        LinearLayout actions = card();
        TextView none = button("不使用图标包（系统默认图标）", false, 16, 8);
        none.setOnClickListener(v -> selectPack("", ""));
        actions.addView(none);
        TextView ai = button("AI 生成图标包…", false, 16, 8);
        ai.setOnClickListener(v -> startActivity(new android.content.Intent(this, AiIconPackActivity.class)));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Ui.dp(this, 6);
        actions.addView(ai, alp);
        TextView refresh = button("重新扫描图标包", false, 16, 8);
        refresh.setOnClickListener(v -> scan());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 6);
        actions.addView(refresh, rlp);
        content.addView(actions);

        loading = text("正在扫描图标包…", 13, palette.onSurfaceVariant);
        loading.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        content.addView(loading);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        content.addView(list);

        ScrollView scroll = scrollWithMaxWidth(content, 720);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        Ui.applyWindowBackground(this, palette);
        scan();
    }

    private void scan() {
        if (scanning) return;
        scanning = true;
        loading.setVisibility(View.VISIBLE);
        loading.setText("正在扫描图标包…");
        list.removeAllViews();
        new Thread(() -> {
            final List<IconPackManager.Pack> packs = IconPackManager.findPacks(this);
            runOnUiThread(() -> {
                scanning = false;
                if (isFinishing()) return;
                loading.setVisibility(View.GONE);
                if (packs.isEmpty()) {
                    TextView empty = text("没有找到图标包。请安装支持标准 appfilter.xml 的图标包/主题包后再试。",
                            13, palette.onSurfaceVariant);
                    empty.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
                    list.addView(empty);
                    return;
                }
                for (IconPackManager.Pack pack : packs) {
                    list.addView(packRow(pack));
                }
            });
        }, "launcher4-iconpack-scan").start();
    }

    private View packRow(final IconPackManager.Pack pack) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(Ui.clickable(this, palette.surface, Ui.dp(this, 20), 0x33FFFFFF));
        ImageView icon = new ImageView(this);
        int size = Ui.dp(this, 44);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(size, size);
        ilp.rightMargin = Ui.dp(this, 12);
        if (pack.appIcon != null) icon.setImageDrawable(pack.appIcon);
        row.addView(icon, ilp);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView label = text(pack.label, 15, palette.onSurface);
        label.setTypeface(typeface, Typeface.BOLD);
        if (pack.packageName.equals(config.iconPackPackage)) {
            label.setText("✓ " + pack.label);
        }
        texts.addView(label);
        String subLine = pack.local
                ? ("AI 生成 · " + pack.mappedCount + " 个应用图标")
                : (pack.mappedCount + " 个应用图标 · " + pack.packageName);
        TextView sub = text(subLine, 11, palette.onSurfaceVariant);
        sub.setPadding(0, Ui.dp(this, 2), 0, 0);
        texts.addView(sub);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(v -> selectPack(pack.packageName, pack.label));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(this, 16);
        lp.rightMargin = Ui.dp(this, 16);
        lp.bottomMargin = Ui.dp(this, 8);
        row.setLayoutParams(lp);
        return row;
    }

    private void selectPack(String pkg, String label) {
        try {
            Config cfg = Config.load(this);
            cfg.iconPackPackage = pkg == null ? "" : pkg;
            cfg.iconPackName = label == null ? "" : label;
            cfg.save(this);
            IconLoader.clearCache();
            AppUtil.toast(this, pkg == null || pkg.isEmpty()
                    ? "已恢复系统默认图标" : "已选择图标包：" + label);
            finish();
        } catch (Throwable e) {
            AppUtil.toast(this, "保存图标包失败");
        }
    }

    private void persist() {
        config.save(this);
    }
}
