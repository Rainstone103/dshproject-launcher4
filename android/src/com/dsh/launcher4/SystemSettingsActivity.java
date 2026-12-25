package com.dsh.launcher4;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import rikka.shizuku.Shizuku;

/**
 * Launcher4's Settings surface. The top-level layout and icon palette follow
 * AOSP Android 17 Settings (expressive homepage categories): large title,
 * search, groups of tall rows with 40dp circular pastel icons.
 */
public class SystemSettingsActivity extends BaseActivity {
    private static final int REQ_SHIZUKU_PERMISSION = 2601;

    private Switch wifiSwitch;
    private Switch bluetoothSwitch;
    private Switch developerSwitch;
    private Switch adbSwitch;
    private TextView wifiSubtitle;
    private TextView bluetoothSubtitle;
    private TextView developerSubtitle;
    private TextView adbSubtitle;
    private TextView statusView;
    private TextView shizukuSubtitle;
    private LinearLayout shizukuBanner;
    private boolean binding;
    private boolean refreshing;
    private final List<SearchEntry> searchEntries = new ArrayList<>();

    private static class IconStyle {
        final int bgLight;
        final int bgDark;
        final int fg;
        IconStyle(int bgLight, int bgDark, int fg) {
            this.bgLight = bgLight;
            this.bgDark = bgDark;
            this.fg = fg;
        }
    }

    private static final IconStyle BLUE = new IconStyle(0xFFD0E4FF, 0xFFA1C9FF, 0xFF04409F);
    private static final IconStyle BLUE_VARIANT = new IconStyle(0xFFBDE9FF, 0xFF67D4FF, 0xFF004D68);
    private static final IconStyle CYAN = new IconStyle(0xFFACEDFF, 0xFF60D5F3, 0xFF004E5D);
    private static final IconStyle GREEN = new IconStyle(0xFFBEEFBB, 0xFF80DA88, 0xFF00522C);
    private static final IconStyle GREY = new IconStyle(0xFFE3E3E3, 0xFFC7C7C7, 0xFF474747);
    private static final IconStyle ORANGE = new IconStyle(0xFFFFDCC3, 0xFFFFB683, 0xFF753403);
    private static final IconStyle PINK = new IconStyle(0xFFFFD8EF, 0xFFFFAEE4, 0xFF8D0053);
    private static final IconStyle PURPLE = new IconStyle(0xFFEEDCFE, 0xFFD9BAFD, 0xFF5629A4);
    private static final IconStyle RED = new IconStyle(0xFFFFDADC, 0xFFFFB3AE, 0xFF8A1A16);
    private static final IconStyle YELLOW = new IconStyle(0xFFFFE07C, 0xFFFCBD00, 0xFF6D3A01);

    private static class SearchEntry {
        String title;
        String subtitle;
        int iconRes;
        IconStyle style;
        Runnable action;
    }

    private static class RowParts {
        LinearLayout row;
        TextView title;
        TextView subtitle;
    }

    private final Shizuku.OnBinderReceivedListener binderReceivedListener =
            () -> runOnUiThread(this::onShizukuChanged);
    private final Shizuku.OnBinderDeadListener binderDeadListener =
            () -> runOnUiThread(this::onShizukuChanged);
    private final Shizuku.OnRequestPermissionResultListener permissionListener =
            (requestCode, grantResult) -> {
                if (requestCode == REQ_SHIZUKU_PERMISSION) runOnUiThread(this::onShizukuChanged);
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("default".equals(config.settingsStyle)) {
            SystemSettingsAlias.apply(this, config);
            openNativeSettings();
            finish();
            return;
        }
        LinearLayout content = vertical(palette.bg);

        TextView title = text("设置", 30, palette.onSurface);
        title.setTypeface(typeface, Typeface.BOLD);
        title.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 6));
        content.addView(title);

        LinearLayout search = new LinearLayout(this);
        search.setOrientation(LinearLayout.HORIZONTAL);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setMinimumHeight(Ui.dp(this, 56));
        search.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        search.setBackground(Ui.clickable(this, palette.surfaceVariant, Ui.dp(this, 999), 0x33FFFFFF));
        ImageView searchIcon = new ImageView(this);
        searchIcon.setImageResource(R.drawable.ic_search);
        searchIcon.setColorFilter(palette.onSurfaceVariant);
        int si = Ui.dp(this, 22);
        search.addView(searchIcon, new LinearLayout.LayoutParams(si, si));
        TextView searchHint = text("搜索设置", 16, palette.onSurfaceVariant);
        searchHint.setPadding(Ui.dp(this, 12), 0, 0, 0);
        search.addView(searchHint, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        search.setOnClickListener(v -> showSearchDialog());
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.leftMargin = Ui.dp(this, 16);
        searchLp.rightMargin = Ui.dp(this, 16);
        searchLp.topMargin = Ui.dp(this, 4);
        searchLp.bottomMargin = Ui.dp(this, 8);
        content.addView(search, searchLp);

        shizukuBanner = buildShizukuBanner();
        LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bannerLp.leftMargin = Ui.dp(this, 16);
        bannerLp.rightMargin = Ui.dp(this, 16);
        bannerLp.bottomMargin = Ui.dp(this, 6);
        content.addView(shizukuBanner, bannerLp);

        // AOSP 17 top-level groups (no visible category headings).
        LinearLayout connect = topCard();
        addNavRow(connect, R.drawable.ic_wifi, BLUE_VARIANT, "网络和互联网",
                "WLAN、移动网络、热点", () -> openSystemPage(Settings.ACTION_WIRELESS_SETTINGS));
        addSearchEntry("网络和互联网", "WLAN、移动网络、热点", R.drawable.ic_wifi,
                BLUE_VARIANT, () -> openSystemPage(Settings.ACTION_WIRELESS_SETTINGS));
        addNavRow(connect, R.drawable.ic_bluetooth, BLUE_VARIANT, "已连接的设备",
                "蓝牙、屏幕投射", () -> openSystemPage(Settings.ACTION_BLUETOOTH_SETTINGS));
        addSearchEntry("已连接的设备", "蓝牙、屏幕投射", R.drawable.ic_bluetooth,
                BLUE_VARIANT, () -> openSystemPage(Settings.ACTION_BLUETOOTH_SETTINGS));
        content.addView(connect);

        LinearLayout personal = topCard();
        addNavRow(personal, R.drawable.ic_apps, BLUE, "应用",
                "应用管理、权限和默认应用", () -> openSystemPage(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
        addSearchEntry("应用", "应用管理、权限和默认应用", R.drawable.ic_apps, BLUE,
                () -> openSystemPage(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
        addNavRow(personal, R.drawable.ic_notifications, PINK, "通知",
                "通知历史、免打扰和通知权限", () -> openSystemPage("android.settings.NOTIFICATION_SETTINGS"));
        addSearchEntry("通知", "通知历史、免打扰和通知权限", R.drawable.ic_notifications, PINK,
                () -> openSystemPage("android.settings.NOTIFICATION_SETTINGS"));
        addNavRow(personal, R.drawable.ic_sound, PINK, "声音和振动",
                "音量、铃声和振动", () -> openSystemPage(Settings.ACTION_SOUND_SETTINGS));
        addSearchEntry("声音和振动", "音量、铃声和振动", R.drawable.ic_sound, PINK,
                () -> openSystemPage(Settings.ACTION_SOUND_SETTINGS));
        addNavRow(personal, R.drawable.ic_display, ORANGE, "显示",
                "亮度、壁纸和屏幕超时", () -> openSystemPage(Settings.ACTION_DISPLAY_SETTINGS));
        addSearchEntry("显示", "亮度、壁纸和屏幕超时", R.drawable.ic_display, ORANGE,
                () -> openSystemPage(Settings.ACTION_DISPLAY_SETTINGS));
        addNavRow(personal, R.drawable.ic_palette, ORANGE, "壁纸和样式",
                "壁纸、调色板和图标", () -> openSystemPage(Intent.ACTION_SET_WALLPAPER));
        addSearchEntry("壁纸和样式", "壁纸、调色板和图标", R.drawable.ic_palette, ORANGE,
                () -> openSystemPage(Intent.ACTION_SET_WALLPAPER));
        content.addView(personal);

        LinearLayout system = topCard();
        addNavRow(system, R.drawable.ic_storage, YELLOW, "存储",
                "存储空间和存储管理", () -> openSystemPage(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
        addSearchEntry("存储", "存储空间和存储管理", R.drawable.ic_storage, YELLOW,
                () -> openSystemPage(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
        addNavRow(system, R.drawable.ic_battery, GREEN, "电池",
                "电池优化与省电", () -> openSystemPage(Settings.ACTION_BATTERY_SAVER_SETTINGS));
        addSearchEntry("电池", "电池优化与省电", R.drawable.ic_battery, GREEN,
                () -> openSystemPage(Settings.ACTION_BATTERY_SAVER_SETTINGS));
        addNavRow(system, R.drawable.ic_info, GREY, "关于手机",
                "设备型号、Android 版本和状态", () -> openSystemPage(Settings.ACTION_DEVICE_INFO_SETTINGS));
        addSearchEntry("关于手机", "设备型号、Android 版本和状态", R.drawable.ic_info, GREY,
                () -> openSystemPage(Settings.ACTION_DEVICE_INFO_SETTINGS));
        content.addView(system);

        LinearLayout privacy = topCard();
        addNavRow(privacy, R.drawable.ic_security, CYAN, "安全和隐私",
                "锁屏、指纹和人脸", () -> openSystemPage(Settings.ACTION_SECURITY_SETTINGS));
        addSearchEntry("安全和隐私", "锁屏、指纹和人脸", R.drawable.ic_security, CYAN,
                () -> openSystemPage(Settings.ACTION_SECURITY_SETTINGS));
        addNavRow(privacy, R.drawable.ic_location, CYAN, "位置信息",
                "定位服务和位置权限", () -> openSystemPage(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        addSearchEntry("位置信息", "定位服务和位置权限", R.drawable.ic_location, CYAN,
                () -> openSystemPage(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        addNavRow(privacy, R.drawable.ic_accessibility, PURPLE, "无障碍",
                "屏幕阅读、字幕和交互", () -> openSystemPage(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        addSearchEntry("无障碍", "屏幕阅读、字幕和交互", R.drawable.ic_accessibility, PURPLE,
                () -> openSystemPage(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        content.addView(privacy);

        // Quick controls that require Shizuku, kept below the AOSP-style groups.
        content.addView(sectionHeading("快捷控制"));
        LinearLayout controls = topCard();
        wifiSwitch = makeSwitch();
        RowParts wifi = addRow(controls, R.drawable.ic_wifi, BLUE_VARIANT, "WLAN",
                "已开启", () -> openSystemPage(Settings.ACTION_WIFI_SETTINGS), false);
        wifiSubtitle = wifi.subtitle;
        wifi.row.addView(wifiSwitch);
        wifiSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (binding) return;
            setPrivilegedBoolean("wifi", isChecked, buttonView);
        });
        bluetoothSwitch = makeSwitch();
        RowParts bt = addRow(controls, R.drawable.ic_bluetooth, BLUE_VARIANT, "蓝牙",
                "已开启", () -> openSystemPage(Settings.ACTION_BLUETOOTH_SETTINGS), false);
        bluetoothSubtitle = bt.subtitle;
        bt.row.addView(bluetoothSwitch);
        bluetoothSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (binding) return;
            setPrivilegedBoolean("bluetooth", isChecked, buttonView);
        });
        developerSwitch = makeSwitch();
        RowParts dev = addRow(controls, R.drawable.ic_developer, ORANGE, "开发者选项",
                "已开启", () -> openSystemPage(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), false);
        developerSubtitle = dev.subtitle;
        dev.row.addView(developerSwitch);
        developerSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (binding) return;
            setPrivilegedBoolean("developer", isChecked, buttonView);
        });
        adbSwitch = makeSwitch();
        RowParts adb = addRow(controls, R.drawable.ic_usb, ORANGE, "USB 调试",
                "已开启", () -> openSystemPage(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), false);
        adbSubtitle = adb.subtitle;
        adb.row.addView(adbSwitch);
        adbSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (binding) return;
            setPrivilegedBoolean("adb", isChecked, buttonView);
        });
        addSearchEntry("WLAN", "快捷开关和 WLAN 设置", R.drawable.ic_wifi, BLUE_VARIANT,
                () -> openSystemPage(Settings.ACTION_WIFI_SETTINGS));
        addSearchEntry("蓝牙", "快捷开关和蓝牙设置", R.drawable.ic_bluetooth, BLUE_VARIANT,
                () -> openSystemPage(Settings.ACTION_BLUETOOTH_SETTINGS));
        addSearchEntry("开发者选项", "快捷开关和系统开发者选项", R.drawable.ic_developer, ORANGE,
                () -> openSystemPage(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        addSearchEntry("USB 调试", "开发者选项", R.drawable.ic_usb, ORANGE,
                () -> openSystemPage(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        content.addView(controls);

        // Launcher-specific section.
        content.addView(sectionHeading("Launcher4"));
        LinearLayout launcher = topCard();
        addNavRow(launcher, R.drawable.ic_settings, BLUE, "Launcher4 桌面设置",
                "桌面、抽屉、图标和更多功能", () -> startActivity(new Intent(this, SettingsActivity.class)));
        addSearchEntry("Launcher4 桌面设置", "桌面、抽屉、图标和更多功能", R.drawable.ic_settings, BLUE,
                () -> startActivity(new Intent(this, SettingsActivity.class)));
        RowParts shizuku = addRow(launcher, R.drawable.ic_security, GREEN, "Shizuku 授权",
                "", this::handleShizukuAction, true);
        shizukuSubtitle = shizuku.subtitle;
        addNavRow(launcher, R.drawable.ic_palette, PURPLE, "设置样式",
                styleLabel(), this::showStyleDialog);
        addNavRow(launcher, R.drawable.ic_settings, GREY, "打开原生系统设置",
                "进入 Android 原生 Settings", this::openNativeSettings);
        content.addView(launcher);

        ScrollView scroll = scrollWithMaxWidth(content, 720);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        Ui.applyWindowBackground(this, palette);

        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
            Shizuku.addBinderDeadListener(binderDeadListener);
            Shizuku.addRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {}
        updateStatus();
        refreshStates();
    }

    private LinearLayout buildShizukuBanner() {
        LinearLayout banner = vertical(0);
        banner.setBackground(Ui.shape(palette.primaryContainer, Ui.dp(this, 22)));
        banner.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 10));
        statusView = text("", 13, palette.onPrimaryContainer);
        banner.addView(statusView);
        LinearLayout buttons = horizontal(0);
        TextView auth = button("请求授权", true, 12, 6);
        auth.setOnClickListener(v -> requestShizuku());
        TextView open = button("打开 Shizuku", false, 12, 6);
        open.setOnClickListener(v -> openShizuku());
        buttons.addView(auth);
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        openLp.leftMargin = Ui.dp(this, 8);
        buttons.addView(open, openLp);
        banner.addView(buttons);
        return banner;
    }

    private TextView sectionHeading(String value) {
        TextView tv = text(value, 14, palette.onSurface);
        tv.setTypeface(typeface, Typeface.BOLD);
        tv.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 7));
        return tv;
    }

    private LinearLayout topCard() {
        LinearLayout card = vertical(0);
        card.setBackground(Ui.shape(palette.surface, Ui.dp(this, 28)));
        card.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(this, 16);
        lp.rightMargin = Ui.dp(this, 16);
        lp.bottomMargin = Ui.dp(this, 8);
        card.setLayoutParams(lp);
        return card;
    }

    private RowParts addRow(LinearLayout parent, int iconRes, IconStyle style, String title,
                            String subtitle, Runnable action, boolean chevron) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 80));
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12));
        if (action != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackground(Ui.clickableTransparent(this, Ui.dp(this, 24), 0x33FFFFFF));
            row.setOnClickListener(v -> action.run());
        }
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(style.fg);
        icon.setBackground(Ui.shape(palette.dark ? style.bgDark : style.bgLight, Ui.dp(this, 999)));
        int box = Ui.dp(this, 40);
        icon.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        row.addView(icon, new LinearLayout.LayoutParams(box, box));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = text(title, 16, palette.onSurface);
        texts.addView(titleView);
        TextView subtitleView = text(subtitle == null ? "" : subtitle, 14, palette.onSurfaceVariant);
        subtitleView.setPadding(0, Ui.dp(this, 2), 0, 0);
        if (subtitle == null || subtitle.isEmpty()) subtitleView.setVisibility(View.GONE);
        texts.addView(subtitleView);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.leftMargin = Ui.dp(this, 14);
        row.addView(texts, textLp);

        if (chevron) {
            ImageView chev = new ImageView(this);
            chev.setImageResource(R.drawable.ic_chevron_right);
            chev.setColorFilter(palette.onSurfaceVariant);
            int cs = Ui.dp(this, 24);
            row.addView(chev, new LinearLayout.LayoutParams(cs, cs));
        }
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = Ui.dp(this, 1);
        rowLp.bottomMargin = Ui.dp(this, 1);
        parent.addView(row, rowLp);

        RowParts parts = new RowParts();
        parts.row = row;
        parts.title = titleView;
        parts.subtitle = subtitleView;
        return parts;
    }

    private void addNavRow(LinearLayout parent, int iconRes, IconStyle style, String title,
                           String subtitle, Runnable action) {
        addRow(parent, iconRes, style, title, subtitle, action, true);
    }

    private void addSearchEntry(String title, String subtitle, int iconRes, IconStyle style,
                                Runnable action) {
        SearchEntry e = new SearchEntry();
        e.title = title;
        e.subtitle = subtitle;
        e.iconRes = iconRes;
        e.style = style;
        e.action = action;
        searchEntries.add(e);
    }

    private Switch makeSwitch() {
        Switch sw = new Switch(this);
        sw.setThumbTintList(new ColorStateList(
                new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                new int[]{ palette.outline, palette.primary }));
        sw.setTrackTintList(new ColorStateList(
                new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                new int[]{ palette.surfaceVariant, Color.argb(0x55, Color.red(palette.primary),
                        Color.green(palette.primary), Color.blue(palette.primary)) }));
        return sw;
    }

    private String styleLabel() {
        if ("aosp17".equals(config.settingsStyle)) return "原生安卓17";
        return "不修改";
    }

    private void showStyleDialog() {
        final String[] labels = {"原生安卓17", "不修改"};
        final String[] values = {"aosp17", "default"};
        int current = "aosp17".equals(config.settingsStyle) ? 0 : 1;
        final int[] selected = {current};
        new AlertDialog.Builder(this, dialogTheme())
                .setTitle("设置样式")
                .setSingleChoiceItems(labels, current, (dialog, which) -> selected[0] = which)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (dialog, which) -> {
                    String value = values[Math.max(0, Math.min(1, selected[0]))];
                    config.settingsStyle = value;
                    SystemSettingsAlias.apply(this, config);
                    config.save(this);
                    if ("default".equals(value)) {
                        openNativeSettings();
                        finish();
                    } else {
                        recreate();
                    }
                }).show();
    }

    private void showSearchDialog() {
        LinearLayout box = vertical(0);
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 6), Ui.dp(this, 18), 0);
        final EditText input = new EditText(this);
        input.setHint("搜索设置");
        input.setHintTextColor(palette.onSurfaceVariant);
        input.setTextColor(palette.onSurface);
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setBackground(Ui.shape(palette.surfaceVariant, Ui.dp(this, 999)));
        input.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        input.setTypeface(typeface);
        box.addView(input);

        final ScrollView scroll = new ScrollView(this);
        final LinearLayout results = vertical(0);
        scroll.addView(results);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 340));
        scrollLp.topMargin = Ui.dp(this, 8);
        box.addView(scroll, scrollLp);

        final AlertDialog dialog = new AlertDialog.Builder(this, dialogTheme())
                .setTitle("搜索设置")
                .setView(box)
                .setNegativeButton("取消", null)
                .create();

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderSearch(s == null ? "" : s.toString(), results, dialog);
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        dialog.setOnShowListener(d -> {
            renderSearch("", results, dialog);
            input.requestFocus();
            try {
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
            } catch (Throwable ignored) {}
        });
        dialog.show();
    }

    private void renderSearch(String query, LinearLayout results, final AlertDialog dialog) {
        results.removeAllViews();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.getDefault());
        int shown = 0;
        for (final SearchEntry e : searchEntries) {
            if (!q.isEmpty()
                    && !(e.title.toLowerCase(Locale.getDefault()).contains(q)
                    || (e.subtitle != null && e.subtitle.toLowerCase(Locale.getDefault()).contains(q)))) {
                continue;
            }
            addRow(results, e.iconRes, e.style, e.title, e.subtitle, () -> {
                dialog.dismiss();
                if (e.action != null) e.action.run();
            }, true);
            shown++;
        }
        if (shown == 0) {
            TextView empty = text("没有找到匹配的设置", 14, palette.onSurfaceVariant);
            empty.setPadding(Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 8));
            results.addView(empty);
        }
    }

    private void updateStatus() {
        if (statusView == null) return;
        boolean ready = ShizukuShell.isBinderReady();
        boolean granted = ShizukuShell.hasPermission();
        String desc;
        if (!ready) desc = "Shizuku：未连接。请先打开 Shizuku 并启动服务。";
        else if (!granted) desc = "Shizuku：已连接但未授权。授权后 WLAN、蓝牙和开发者开关才可使用。";
        else desc = "Shizuku：已授权（" + (ShizukuShell.isRoot() ? "Root 模式" : "ADB/Shell 模式") + "）";
        statusView.setText(desc);
        if (shizukuBanner != null) shizukuBanner.setVisibility(granted ? View.GONE : View.VISIBLE);
        if (shizukuSubtitle != null) {
            shizukuSubtitle.setText(!ready ? "未连接" : granted ? "已授权" : "未授权");
            shizukuSubtitle.setVisibility(View.VISIBLE);
        }
        setSwitchesEnabled(granted);
    }

    private void setSwitchesEnabled(boolean enabled) {
        if (wifiSwitch != null) wifiSwitch.setEnabled(enabled);
        if (bluetoothSwitch != null) bluetoothSwitch.setEnabled(enabled);
        if (developerSwitch != null) developerSwitch.setEnabled(enabled);
        if (adbSwitch != null) adbSwitch.setEnabled(enabled);
    }

    private void onShizukuChanged() {
        updateStatus();
        if (ShizukuShell.hasPermission()) refreshStates();
    }

    private void handleShizukuAction() {
        if (!ShizukuShell.isBinderReady()) openShizuku();
        else if (!ShizukuShell.hasPermission()) requestShizuku();
        else openShizuku();
    }

    private void openShizuku() {
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if (intent != null) startActivity(intent);
            else AppUtil.openUrl(this, "https://shizuku.rikka.app/download/");
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开 Shizuku");
        }
    }

    private void requestShizuku() {
        try {
            if (!ShizukuShell.isBinderReady()) {
                AppUtil.toast(this, "Shizuku 未连接，请先打开并启动 Shizuku");
                return;
            }
            if (ShizukuShell.hasPermission()) {
                AppUtil.toast(this, "已经授权");
                return;
            }
            Shizuku.requestPermission(REQ_SHIZUKU_PERMISSION);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法请求 Shizuku 授权");
        }
    }

    private void refreshStates() {
        if (!ShizukuShell.hasPermission() || refreshing) {
            if (!ShizukuShell.hasPermission()) setSwitchesEnabled(false);
            return;
        }
        refreshing = true;
        new Thread(() -> {
            ShellBackend backend = new ShizukuShell();
            final boolean wifi = "1".equals(readSetting(backend, "wifi_on"));
            final boolean bt = "1".equals(readSetting(backend, "bluetooth_on"));
            final boolean dev = "1".equals(readSetting(backend, "development_settings_enabled"));
            final boolean adb = "1".equals(readSetting(backend, "adb_enabled"));
            refreshing = false;
            runOnUiThread(() -> {
                binding = true;
                if (wifiSwitch != null) wifiSwitch.setChecked(wifi);
                if (bluetoothSwitch != null) bluetoothSwitch.setChecked(bt);
                if (developerSwitch != null) developerSwitch.setChecked(dev);
                if (adbSwitch != null) adbSwitch.setChecked(adb);
                binding = false;
                if (wifiSubtitle != null) wifiSubtitle.setText(wifi ? "已开启" : "已关闭");
                if (bluetoothSubtitle != null) bluetoothSubtitle.setText(bt ? "已开启" : "已关闭");
                if (developerSubtitle != null) developerSubtitle.setText(dev ? "已开启" : "已关闭");
                if (adbSubtitle != null) adbSubtitle.setText(adb ? "已开启" : "已关闭");
            });
        }, "launcher4-settings-state").start();
    }

    private String readSetting(ShellBackend backend, String key) {
        ShellResult r = backend.run("settings get global " + key);
        return r.output == null ? "" : r.output.trim();
    }

    private void setPrivilegedBoolean(String type, final boolean on, final CompoundButton source) {
        if (!ShizukuShell.hasPermission()) {
            binding = true;
            source.setChecked(!on);
            binding = false;
            AppUtil.toast(this, "需要 Shizuku 授权");
            return;
        }
        new Thread(() -> {
            ShellBackend backend = new ShizukuShell();
            ShellResult result;
            if ("wifi".equals(type)) {
                result = backend.run("svc wifi " + (on ? "enable" : "disable"));
            } else if ("bluetooth".equals(type)) {
                result = backend.run("cmd bluetooth_manager " + (on ? "enable" : "disable"));
                if (!result.success() && result.output.toLowerCase(Locale.ROOT).contains("usage")) {
                    result = backend.run("svc bluetooth " + (on ? "enable" : "disable"));
                }
            } else if ("developer".equals(type)) {
                result = backend.run("settings put global development_settings_enabled " + (on ? "1" : "0"));
            } else if ("adb".equals(type)) {
                result = backend.run("settings put global adb_enabled " + (on ? "1" : "0"));
            } else {
                result = new ShellResult(1, "");
            }
            try { Thread.sleep(500); } catch (InterruptedException ignored) {}
            final ShellResult finalResult = result;
            final boolean ok = finalResult.success();
            runOnUiThread(() -> {
                if (!ok) AppUtil.toast(this, "修改失败：" + finalResult.output);
                refreshStates();
            });
        }, "launcher4-settings-set").start();
    }

    private void openSystemPage(String action) {
        try {
            startActivity(new Intent(action));
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开该设置页面");
        }
    }

    private void openNativeSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_SETTINGS);
            intent.setPackage("com.android.settings");
            startActivity(intent);
        } catch (Throwable e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Throwable ignored) {
                AppUtil.toast(this, "找不到原生系统设置");
            }
        }
    }

    private int dialogTheme() {
        return palette.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }

    @Override
    protected void onDestroy() {
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener);
            Shizuku.removeBinderDeadListener(binderDeadListener);
            Shizuku.removeRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {}
        super.onDestroy();
    }
}
