package com.dsh.launcher4;

import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.util.function.Consumer;

public class SettingsActivity extends BaseActivity {
    private static final int REQ_FONT = 2101;
    private static final int REQ_WALLPAPER = 2102;

    private TextView defaultStatus;
    private TextView wallpaperValue;
    private TextView fontValue;
    private TextView systemCleanupStatus;
    private long appliedRevision;
    private ScrollView settingsScroll;
    private static int pendingScrollY = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        appliedRevision = config.revision;
        build();
    }

    private void build() {
        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar("Launcher4 设置", true));

        // Default home
        content.addView(sectionLabel("默认桌面"));
        LinearLayout homeCard = card();
        defaultStatus = text("", 14, palette.onSurface);
        homeCard.addView(defaultStatus);
        LinearLayout homeButtons = new LinearLayout(this);
        homeButtons.setOrientation(LinearLayout.HORIZONTAL);
        homeButtons.setGravity(Gravity.CENTER_VERTICAL);
        TextView setHome = button("设为默认桌面", true, 12, 8);
        setHome.setOnClickListener(v -> HomeRole.request(this));
        TextView switchHome = button("切换桌面", false, 12, 8);
        switchHome.setOnClickListener(v -> HomeRole.switchHome(this));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = Ui.dp(this, 6);
        homeButtons.addView(setHome, lp1);
        homeButtons.addView(switchHome, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 8);
        homeCard.addView(homeButtons, slp);
        TextView homeHint = text("“切换桌面”会列出可用的桌面应用（如系统桌面）；系统不提供切换入口时，会尝试用 Shizuku 直接设置。", 11,
                palette.onSurfaceVariant);
        homeHint.setPadding(0, Ui.dp(this, 6), 0, 0);
        homeCard.addView(homeHint);
        content.addView(homeCard);

        // Appearance
        content.addView(sectionLabel("外观"));
        LinearLayout appearance = card();
        addChoice(appearance, "主题", "跟随系统、浅色或深色", new String[]{"跟随系统", "浅色", "深色"},
                new String[]{"system", "light", "dark"}, config.themeMode, value -> {
                    config.themeMode = value;
                    saveAndRecreate();
                });
        addChoice(appearance, "图标形状", "桌面和应用列表里的应用图标", new String[]{"圆角方形", "圆形"},
                new String[]{"squircle", "circle"}, config.iconShape, value -> {
                    config.iconShape = value;
                    IconLoader.clearCache();
                    saveAndRecreate();
                });
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            addSwitch(appearance, "主题图标", "使用应用的单色图层，跟随壁纸/系统主题色；不支持的应用保持原图标",
                    config.themedIcons, value -> {
                        config.themedIcons = value;
                        IconLoader.clearCache();
                        persist();
                    });
        }
        String packLabel = config.iconPackPackage == null || config.iconPackPackage.isEmpty()
                ? "系统默认" : (config.iconPackName == null || config.iconPackName.isEmpty()
                ? config.iconPackPackage : config.iconPackName);
        addButton(appearance, "图标包 / 主题包：" + packLabel + "（点击选择）",
                v -> startActivity(new Intent(this, IconPackActivity.class)));
        addChoice(appearance, "设置样式", "原生安卓17：Launcher4 的设置外观并接管系统设置入口；不修改：桌面“设置”和系统设置入口都直接进入原生系统设置",
                new String[]{"原生安卓17", "不修改"},
                new String[]{"aosp17", "default"}, config.settingsStyle, value -> {
                    config.settingsStyle = value;
                    saveAndRecreate();
                });

        appearance.addView(settingRow("字体", "系统默认，或导入 TTF/OTF 仅用于 Launcher4"));
        fontValue = text("", 13, palette.onSurfaceVariant);
        appearance.addView(fontValue);
        LinearLayout fontButtons = new LinearLayout(this);
        fontButtons.setOrientation(LinearLayout.HORIZONTAL);
        TextView pickFont = button("选择字体文件", false, 14, 7);
        pickFont.setOnClickListener(v -> pickFont());
        TextView resetFont = button("恢复系统字体", false, 14, 7);
        resetFont.setOnClickListener(v -> {
            config.fontPath = "";
            config.fontName = "";
            saveAndRecreate();
        });
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        flp.rightMargin = Ui.dp(this, 6);
        fontButtons.addView(pickFont, flp);
        fontButtons.addView(resetFont, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        appearance.addView(fontButtons);
        content.addView(appearance);

        // Wallpaper
        content.addView(sectionLabel("壁纸"));
        LinearLayout wallpaper = card();
        wallpaperValue = text("", 14, palette.onSurface);
        wallpaper.addView(wallpaperValue);
        addButton(wallpaper, "跟随系统壁纸（含动态壁纸）", v -> {
            config.wallpaperMode = "system";
            persist();
            updateStateLabels();
        });
        addButton(wallpaper, "选择桌面壁纸图片…", v -> pickWallpaper());
        addButton(wallpaper, "打开系统壁纸选择器", v -> {
            config.wallpaperMode = "system";
            persist();
            updateStateLabels();
            try {
                startActivity(new Intent(Intent.ACTION_SET_WALLPAPER));
            } catch (Throwable e) {
                AppUtil.toast(this, "无法打开系统壁纸选择器");
            }
        });
        addButton(wallpaper, "第三方 / 系统动态壁纸…", v -> startActivity(new Intent(this, LiveWallpaperListActivity.class)));
        content.addView(wallpaper);

        // Desktop behavior
        content.addView(sectionLabel("桌面"));
        LinearLayout desktop = card();
        addSwitch(desktop, "上滑进入抽屉", "在桌面空白处或应用图标上向上滑动打开应用抽屉",
                config.swipeUpDrawer, value -> {
                    config.swipeUpDrawer = value;
                    applyDrawerGestureSettings();
                });
        addSwitch(desktop, "按抽屉按钮进入抽屉", "在 Dock 显示“应用”抽屉按钮；关闭后按钮隐藏",
                config.drawerButtonDrawer, value -> {
                    config.drawerButtonDrawer = value;
                    applyDrawerGestureSettings();
                });
        TextView drawerHint = text("两个开关都关闭时自动切换为平铺模式：所有应用直接铺在桌面，Dock 不显示抽屉按钮。",
                12, palette.onSurfaceVariant);
        drawerHint.setPadding(Ui.dp(this, 4), Ui.dp(this, 2), Ui.dp(this, 4), Ui.dp(this, 10));
        desktop.addView(drawerHint);
        addChoice(desktop, "应用抽屉排序", "按名称或按安装日期排列",
                new String[]{"按名称", "按安装日期"}, new String[]{"name", "install"},
                config.appSortMode, value -> {
                    config.appSortMode = value;
                    saveAndRecreate();
                });
        addSwitch(desktop, "应用抽屉倒序", "按名称时 Z→A；按安装日期时新→旧", config.appSortDescending,
                value -> {
                    config.appSortDescending = value;
                    persist();
                });
        addSwitch(desktop, "网格吸附", "图标和小组件放下时自动对齐网格；关闭后可以像素级自由摆放", config.gridSnap, value -> {
            config.gridSnap = value;
            saveAndRecreate();
        });
        addButton(desktop, "桌面网格密度：" + gridLabel() + "（点击选择）", v -> showGridDialog());
        addSwitch(desktop, "切换布局时自动修改应用位置",
                "开启后切换桌面网格密度（或重新保存网格）会把已有图标重新对齐到新网格",
                config.autoReflowOnGridChange, value -> {
                    config.autoReflowOnGridChange = value;
                    config.pendingGridReflow = value;
                    persist();
                });
        addIconSizeControl(desktop);
        addSwitch(desktop, "把空白处点击转发给动态壁纸", "系统动态壁纸可响应桌面点击（需要壁纸支持）", config.wallpaperTap,
                value -> {
                    config.wallpaperTap = value;
                    persist();
                });
        addSwitch(desktop, "允许单应用普通文件夹（默认关）",
                "关闭后，普通文件夹只剩 1 个应用时会自动撤掉文件夹，图标回到文件夹原位置",
                config.allowSingleAppFolder, value -> {
                    config.allowSingleAppFolder = value;
                    persist();
                });
        addSwitch(desktop, "网页小组件省内存模式（默认开）",
                "开启后：网页小组件不在当前页，或离开桌面 30 秒后，会销毁 WebView 只保留占位图；"
                        + "回到该页 / 桌面时重建。关闭则 WebView 常驻，切换更顺滑但更占内存",
                config.webWidgetUnload, value -> {
                    config.webWidgetUnload = value;
                    persist();
                });
        addSwitch(desktop, "省电模式（默认关）",
                "开启后：不做后台图标预加载，网页小组件离开桌面就释放；"
                        + "系统省电或低内存时也会自动按此处理",
                config.powerSave, value -> {
                    config.powerSave = value;
                    persist();
                });
        addButton(desktop, "应用图标与长按菜单", v -> startActivity(new Intent(this, IconSettingsActivity.class)));
        addButton(desktop, "系统应用分身（Shizuku）…", v -> startActivity(new Intent(this, CloneAppsActivity.class)));
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            addButton(desktop, "Shizuku 浏览 Android/data（桌面文件快捷方式）", v -> {
                Intent intent = new Intent(this, ShizukuFilesActivity.class);
                intent.putExtra(ShizukuFilesActivity.EXTRA_PAGE, 0);
                startActivity(intent);
            });
        }
        addButton(desktop, "添加应用小组件", v -> startActivity(new Intent(this, WidgetPickerActivity.class)));
        addButton(desktop, "自制小组件工坊", v -> startActivity(new Intent(this, WidgetWorkshopActivity.class)));
        content.addView(desktop);

        // System helpers that are safe to remove for the current user only
        content.addView(sectionLabel("系统组件（Shizuku）"));
        LinearLayout cleanup = card();
        cleanup.addView(text("通过 Shizuku 优先卸载当前用户的 SystemHelper 和快应用组件；卸载失败时依次尝试禁用、挂起。"
                + "只影响当前用户，不修改系统分区；快应用框架被移除后，依赖快应用的入口可能失效。", 12, palette.onSurfaceVariant));
        addButton(cleanup, "禁用 / 卸载 SystemHelper", v -> runSystemCleanup(false));
        addButton(cleanup, "禁用 / 卸载 快应用", v -> runSystemCleanup(true));
        systemCleanupStatus = text("", 12, palette.onSurfaceVariant);
        systemCleanupStatus.setPadding(0, Ui.dp(this, 8), 0, 0);
        cleanup.addView(systemCleanupStatus);
        content.addView(cleanup);

        content.addView(sectionLabel("安装器（CrossProfileTest）"));
        LinearLayout cts = card();
        cts.addView(text("内置 CTS15 自动版：Launcher4 首次显示桌面时会自动安装并运行一次，"
                + "它会自动执行 Cross Profile Test 的 Open Settings 动作，用于尝试切回内置 AOSP 安装器。"
                + "会覆盖官方 Cross Profile Test App（同测试签名，versionCode 35）。"
                + "该测试签名绕过仅在部分 ColorOS 等系统有效，HyperOS 3 等可能无效，并可能改变 OEM 功能。",
                12, palette.onSurfaceVariant));
        addButton(cts, "安装并运行 CTS15 自动版", v -> CtsIntegration.runNow(this));
        content.addView(cts);

        // Built-in media players (internal, not entries in the app drawer)
        content.addView(sectionLabel("内置媒体"));
        LinearLayout media = card();
        media.addView(text("内置轻量音乐/视频播放器，使用系统 MediaPlayer/VideoView；"
                + "首次打开音乐/视频列表时需要授予读取媒体权限。也可在桌面文件快捷方式的"
                + "“打开方式”中选择内置播放器。", 12, palette.onSurfaceVariant));
        addButton(media, "打开内置音乐播放器", v -> startActivity(new Intent(this, MusicActivity.class)));
        addButton(media, "打开内置视频播放器", v -> startActivity(new Intent(this, VideoActivity.class)));
        content.addView(media);

        // AI APIs
        content.addView(sectionLabel("AI / API"));
        LinearLayout ai = card();
        ai.addView(text("为 AI 生成图标包、插件提示词等接入主流厂商。选择厂商、填写 API Key、获取并选择模型；也支持自接 OpenAI 兼容 / Anthropic / Gemini API。密钥保存在本机 Launcher4 数据目录。",
                12, palette.onSurfaceVariant));
        addButton(ai, "LLM API（对话 / 提示词）…", v -> {
            Intent intent = new Intent(this, AiEndpointActivity.class);
            intent.putExtra(AiEndpointActivity.EXTRA_KIND, AiConfig.KIND_LLM);
            startActivity(intent);
        });
        addButton(ai, "生图 API…", v -> {
            Intent intent = new Intent(this, AiEndpointActivity.class);
            intent.putExtra(AiEndpointActivity.EXTRA_KIND, AiConfig.KIND_IMAGE);
            startActivity(intent);
        });
        addButton(ai, "TTS API（语音合成）…", v -> {
            Intent intent = new Intent(this, AiEndpointActivity.class);
            intent.putExtra(AiEndpointActivity.EXTRA_KIND, AiConfig.KIND_TTS);
            startActivity(intent);
        });
        content.addView(ai);

        // Plugins
        content.addView(sectionLabel("插件与扩展"));
        LinearLayout plugins = card();
        addButton(plugins, "插件管理", v -> startActivity(new Intent(this, PluginActivity.class)));
        addButton(plugins, "AI 生成插件（提示词接口）", v -> startActivity(new Intent(this, PromptActivity.class)));
        addButton(plugins, "安装 / 更新应用（Shizuku / Root）", v -> startActivity(new Intent(this, InstallActivity.class)));
        content.addView(plugins);

        // Data
        content.addView(sectionLabel("数据"));
        LinearLayout data = card();
        String path = DataStore.root(this).getAbsolutePath();
        data.addView(text("所有 Launcher4 数据在：\n" + path, 12, palette.onSurfaceVariant));
        addButton(data, "复制数据目录", v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Launcher4 data path", path));
                AppUtil.toast(this, "已复制");
            }
        });
        content.addView(data);

        content.addView(sectionLabel("关于"));
        LinearLayout about = card();
        about.addView(text("Launcher4 " + versionName() + " · " + getPackageName(), 13, palette.onSurface));
        about.addView(text("轻量桌面：没有常驻服务；没有插件、自制小组件或桌面小组件时不会启动 WebView 计时器。",
                12, palette.onSurfaceVariant));
        content.addView(about);

        ScrollView scroll = scrollWithMaxWidth(content, 720);
        settingsScroll = scroll;
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        Ui.applyWindowBackground(this, palette);
        updateStateLabels();
        if (pendingScrollY >= 0) {
            final int restoreY = pendingScrollY;
            pendingScrollY = -1;
            scroll.post(() -> scroll.scrollTo(0, restoreY));
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable e) {
            return "?";
        }
    }

    private void updateStateLabels() {
        if (defaultStatus != null) {
            defaultStatus.setText("当前默认桌面：" + (Config.isDefaultHome(this) ? "Launcher4" : "不是 Launcher4"));
        }
        if (wallpaperValue != null) {
            wallpaperValue.setText("壁纸：" + ("custom".equals(config.wallpaperMode) ? "自定义桌面图片（仅 Launcher4）" : "跟随系统壁纸（含动态壁纸）"));
        }
        if (fontValue != null) {
            fontValue.setText("当前字体：" + (config.fontName == null || config.fontName.isEmpty() ? "系统默认" : config.fontName));
        }
    }

    private void addButton(LinearLayout parent, String text, View.OnClickListener listener) {
        TextView b = button(text, false, 16, 8);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 6);
        parent.addView(b, lp);
    }

    private void addChoice(LinearLayout parent, String title, String subtitle, String[] labels,
                           String[] values, String current, Consumer<String> callback) {
        parent.addView(settingRow(title, subtitle));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, Ui.dp(this, 4));
        int n = Math.min(labels.length, values.length);
        for (int i = 0; i < n; i++) {
            final String value = values[i];
            boolean selected = value.equals(current);
            TextView b = button(labels[i], selected, 8, 6);
            b.setTextSize(12);
            b.setMaxLines(2);
            b.setGravity(Gravity.CENTER);
            b.setOnClickListener(v -> callback.accept(value));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = i == 0 ? 0 : Ui.dp(this, 4);
            row.addView(b, lp);
        }
        parent.addView(row);
    }

    private void addSwitch(LinearLayout parent, String title, String subtitle, boolean checked,
                           Consumer<Boolean> callback) {
        Switch sw = new Switch(this);
        sw.setChecked(checked);
        ColorStateList track = new ColorStateList(
                new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                new int[]{ palette.surfaceVariant, withAlpha(palette.primary, 0x55) });
        ColorStateList thumb = new ColorStateList(
                new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                new int[]{ palette.outline, palette.primary });
        sw.setTrackTintList(track);
        sw.setThumbTintList(thumb);
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> callback.accept(isChecked));
        LinearLayout row = settingRow(title, subtitle);
        row.addView(sw);
        parent.addView(row);
    }

    private int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }


    private String gridLabel() {
        if (config.homeColumns <= 0 || config.homeRows <= 0) return "自动";
        return config.homeColumns + "×" + config.homeRows;
    }

    private void showGridDialog() {
        final String[] labels = {
                "自动（按屏幕计算）",
                "3×5", "3×6", "4×5", "4×6", "5×5", "5×6",
                "6×9", "6×10", "6×11", "7×8", "7×9", "8×8", "8×9"
        };
        final int[][] values = {
                {0, 0},
                {3, 5}, {3, 6}, {4, 5}, {4, 6}, {5, 5}, {5, 6},
                {6, 9}, {6, 10}, {6, 11}, {7, 8}, {7, 9}, {8, 8}, {8, 9}
        };
        int current = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i][0] == config.homeColumns && values[i][1] == config.homeRows) {
                current = i;
                break;
            }
        }
        final int[] selected = {current};
        new AlertDialog.Builder(this, dialogTheme())
                .setTitle("桌面网格密度（列×行）")
                .setSingleChoiceItems(labels, current, (dialog, which) -> selected[0] = which)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (dialog, which) -> {
                    int index = Math.max(0, Math.min(values.length - 1, selected[0]));
                    int newCols = values[index][0];
                    int newRows = values[index][1];
                    config.homeColumns = newCols;
                    config.homeRows = newRows;
                    config.pendingGridReflow = config.autoReflowOnGridChange;
                    saveAndRecreate();
                }).show();
    }

    private void addIconSizeControl(LinearLayout parent) {
        parent.addView(settingRow("桌面图标大小", "只在关闭“网格吸附”后可调；开启网格吸附时使用自动大小"));
        final TextView value = text("", 13, palette.primary);
        value.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 4));
        final SeekBar seek = new SeekBar(this);
        seek.setMax(80);
        seek.setMin(28);
        int current = config.iconSizeDp > 0 ? Math.max(28, Math.min(80, config.iconSizeDp)) : 48;
        seek.setProgress(current);
        seek.setEnabled(!config.gridSnap);
        seek.setAlpha(config.gridSnap ? 0.4f : 1f);
        value.setText(config.iconSizeDp > 0 ? (config.iconSizeDp + " dp") : "自动（拖动后设为手动）");
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                config.iconSizeDp = s.getProgress();
                persist();
            }
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                value.setText(progress + " dp");
                config.iconSizeDp = progress;
            }
        });
        parent.addView(value);
        parent.addView(seek);
        TextView auto = button("恢复自动图标大小", false, 14, 7);
        auto.setEnabled(!config.gridSnap);
        auto.setAlpha(config.gridSnap ? 0.4f : 1f);
        auto.setOnClickListener(v -> {
            config.iconSizeDp = 0;
            saveAndRecreate();
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Ui.dp(this, 4);
        parent.addView(auto, alp);
    }

    private int dialogTheme() {
        return palette.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }

    private void persist() {
        config.save(this);
        appliedRevision = config.revision;
    }

    private void saveAndRecreate() {
        if (settingsScroll != null) pendingScrollY = settingsScroll.getScrollY();
        persist();
        SystemSettingsAlias.apply(this, config);
        recreate();
    }

    private void applyDrawerGestureSettings() {
        config.modeChosen = true;
        boolean drawerMode = config.swipeUpDrawer || config.drawerButtonDrawer;
        String newMode = drawerMode ? "drawer" : "single";
        if (!newMode.equals(config.launcherMode)) {
            config.launcherMode = newMode;
            ModeManager.applyMode(this, config);
        }
        persist();
    }

    private void pickFont() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, REQ_FONT);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开字体文件选择器");
        }
    }

    private void pickWallpaper() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_WALLPAPER);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开图片选择器");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode == REQ_FONT) {
            Uri uri = data.getData();
            String name = displayName(uri, "font.ttf");
            String safe = name.replace('/', '_').replace('\\', '_');
            File file = new File(DataStore.fontsDir(this), System.currentTimeMillis() + "-" + safe);
            if (!DataStore.copyUri(this, uri, file)) {
                AppUtil.toast(this, "读取字体失败");
                return;
            }
            try {
                Typeface tf = Typeface.createFromFile(file);
                if (tf == null) throw new Throwable();
            } catch (Throwable e) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
                AppUtil.toast(this, "这不是可用的字体文件");
                return;
            }
            config.fontPath = "fonts/" + file.getName();
            config.fontName = name;
            saveAndRecreate();
        } else if (requestCode == REQ_WALLPAPER) {
            Uri uri = data.getData();
            File file = new File(DataStore.wallpapersDir(this), "wallpaper-" + System.currentTimeMillis() + ".img");
            if (!DataStore.copyUri(this, uri, file)) {
                AppUtil.toast(this, "读取图片失败");
                return;
            }
            config.wallpaperMode = "custom";
            config.wallpaperPath = "wallpapers/" + file.getName();
            saveAndRecreate();
        }
    }

    private String displayName(Uri uri, String fallback) {
        try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.isEmpty()) return name;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private void runSystemCleanup(final boolean quickApp) {
        if (!ShizukuShell.hasPermission()) {
            AppUtil.toast(this, "需要 Shizuku 授权才能禁用 / 卸载系统组件");
            return;
        }
        if (systemCleanupStatus != null) systemCleanupStatus.setText("正在通过 Shizuku 处理…");
        new Thread(() -> {
            final String report = SystemDebloat.cleanup(getApplicationContext(), quickApp);
            runOnUiThread(() -> {
                if (systemCleanupStatus != null) systemCleanupStatus.setText(report);
                AppUtil.toast(this, "处理完成");
            });
        }, "launcher4-system-cleanup").start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Config current = Config.load(this);
        if (current.revision != appliedRevision) {
            if (settingsScroll != null) pendingScrollY = settingsScroll.getScrollY();
            recreate();
            return;
        }
        updateStateLabels();
    }
}
