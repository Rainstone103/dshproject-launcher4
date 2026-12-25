package com.dsh.launcher4;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Per-app icon overrides and the per-app "keep third-party long-press menu" switch. */
public class IconSettingsActivity extends BaseActivity {
    private static final int REQ_ICON = 2201;
    private ListView listView;
    private AppAdapter adapter;
    private final List<AppInfo> apps = new ArrayList<>();
    private AppInfo pendingApp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = vertical(palette.bg);
        root.addView(toolbar("应用图标与长按菜单", true));

        TextView desc = text("点击一行应用可更换图标；右侧开关决定长按应用时，是否自动展开该应用自己的第三方选单（应用快捷方式）。"
                + "本页只影响 Launcher4 的长按菜单，不修改应用本身。\n\n"
                + "默认保留：DSH Go、微信、高德地图、Shizuku、Dhizuku、MT管理器，以及包名/名称含 dsh 的应用和常见 GitHub 开源应用；其他应用默认不显示。",
                12, palette.onSurfaceVariant);
        desc.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 10));
        root.addView(desc);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 6));
        TextView reset = button("恢复默认长按菜单设置", false, 14, 8);
        reset.setOnClickListener(v -> {
            config.appMenus.clear();
            config.save(this);
            if (adapter != null) adapter.notifyDataSetChanged();
            AppUtil.toast(this, "已恢复默认");
        });
        bar.addView(reset);
        root.addView(bar);

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setBackgroundColor(Color.TRANSPARENT);
        listView.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        adapter = new AppAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < apps.size()) {
                AppInfo app = apps.get(position);
                Intent intent = new Intent(this, AppIconEditActivity.class);
                intent.putExtra(AppIconEditActivity.EXTRA_COMPONENT, app.key());
                startActivity(intent);
            }
        });
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < apps.size()) {
                AppInfo app = apps.get(position);
                if (config.icons.containsKey(app.key())) {
                    config.icons.remove(app.key());
                    IconLoader.clearCache();
                    config.save(this);
                    adapter.notifyDataSetChanged();
                    AppUtil.toast(this, "已恢复默认图标");
                } else {
                    AppUtil.toast(this, "点击一行可更换图标");
                }
            }
            return true;
        });
        root.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Ui.applyInsets(root, false);
        Ui.applyTypeface(root, typeface);
        Ui.applyWindowBackground(this, palette);
        reloadApps();
    }

    private void reloadApps() {
        apps.clear();
        apps.addAll(AppRepository.get().getApps(this));
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void pickIcon() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_ICON);
        } catch (Throwable e) {
            pendingApp = null;
            AppUtil.toast(this, "无法打开图片选择器");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_ICON || resultCode != RESULT_OK || data == null || data.getData() == null) {
            pendingApp = null;
            return;
        }
        if (pendingApp == null) return;
        File file = new File(DataStore.iconsDir(this),
                "icon-" + Math.abs(pendingApp.key().hashCode()) + "-" + System.currentTimeMillis() + ".img");
        if (!DataStore.copyUri(this, data.getData(), file)) {
            AppUtil.toast(this, "读取图片失败");
            pendingApp = null;
            return;
        }
        config.icons.put(pendingApp.key(), "icons/" + file.getName());
        IconLoader.clearCache();
        config.save(this);
        pendingApp = null;
        if (adapter != null) adapter.notifyDataSetChanged();
        AppUtil.toast(this, "图标已更新");
    }

    private class AppAdapter extends BaseAdapter {
        @Override public int getCount() { return apps.size(); }
        @Override public AppInfo getItem(int position) { return apps.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            AppInfo app = getItem(position);
            LinearLayout row = new LinearLayout(IconSettingsActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(IconSettingsActivity.this, 14), Ui.dp(IconSettingsActivity.this, 8),
                    Ui.dp(IconSettingsActivity.this, 12), Ui.dp(IconSettingsActivity.this, 8));
            row.setBackground(Ui.clickable(IconSettingsActivity.this, palette.bg,
                    Ui.dp(IconSettingsActivity.this, 14), 0x22FFFFFF));

            ImageView image = new ImageView(IconSettingsActivity.this);
            int size = Ui.dp(IconSettingsActivity.this, 42);
            image.setLayoutParams(new LinearLayout.LayoutParams(size, size));
            image.setImageBitmap(IconLoader.getAppIcon(IconSettingsActivity.this, app, size, config));
            row.addView(image);

            LinearLayout texts = new LinearLayout(IconSettingsActivity.this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(Ui.dp(IconSettingsActivity.this, 10), 0, 0, 0);
            TextView name = new TextView(IconSettingsActivity.this);
            name.setText(app.label);
            name.setTextSize(15);
            name.setTextColor(palette.onSurface);
            name.setSingleLine(true);
            name.setTypeface(typeface);
            texts.addView(name);
            TextView sub = new TextView(IconSettingsActivity.this);
            sub.setText(app.packageName + (config.icons.containsKey(app.key()) ? " · 自定义图标" : ""));
            sub.setTextSize(11);
            sub.setTextColor(palette.onSurfaceVariant);
            sub.setSingleLine(true);
            sub.setTypeface(typeface);
            sub.setPadding(0, Ui.dp(IconSettingsActivity.this, 2), 0, 0);
            texts.addView(sub);
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Switch sw = new Switch(IconSettingsActivity.this);
            sw.setContentDescription("长按显示第三方选单");
            sw.setChecked(config.keepThirdPartyMenu(app.packageName, app.label));
            ColorStateList track = new ColorStateList(
                    new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                    new int[]{ palette.surfaceVariant, withAlpha(palette.primary, 0x55) });
            ColorStateList thumb = new ColorStateList(
                    new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                    new int[]{ palette.outline, palette.primary });
            sw.setTrackTintList(track);
            sw.setThumbTintList(thumb);
            sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
                config.appMenus.put(app.packageName, isChecked);
                config.save(IconSettingsActivity.this);
            });
            row.addView(sw);
            return row;
        }
    }

    private int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    @Override
    protected void onResume() {
        super.onResume();
        reloadApps();
    }
}
