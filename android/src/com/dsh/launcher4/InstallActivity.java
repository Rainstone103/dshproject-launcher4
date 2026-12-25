package com.dsh.launcher4;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

import rikka.shizuku.Shizuku;

public class InstallActivity extends BaseActivity {
    private static final int REQ_FILE = 2501;
    private static final int REQ_SHIZUKU_PERMISSION = 2502;

    private TextView statusView;
    private TextView fileView;
    private TextView logView;
    private Switch downgradeSwitch;
    private File selectedFile;
    private Installer.Plan plan;
    private boolean rootAvailable;
    private boolean rootChecked;
    private volatile boolean installing;

    private final Shizuku.OnBinderReceivedListener binderReceivedListener =
            () -> runOnUiThread(this::updateStatus);
    private final Shizuku.OnBinderDeadListener binderDeadListener =
            () -> runOnUiThread(this::updateStatus);
    private final Shizuku.OnRequestPermissionResultListener permissionListener =
            (requestCode, grantResult) -> {
                if (requestCode == REQ_SHIZUKU_PERMISSION) runOnUiThread(this::updateStatus);
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar("安装 / 更新应用", true));

        content.addView(text("通过 Shizuku 或 Root 使用系统 pm 会话安装应用。默认使用 -r：同签名更新时保留数据。"
                + "支持 APK、XAPK、APKS、APKM，以及内含多个 APK 的 ZIP（包含 splits 和可识别的 OBB）。"
                + "签名不一致、系统应用限制或版本不允许时仍会失败。", 12, palette.onSurfaceVariant));

        LinearLayout statusCard = card();
        statusView = text("", 13, palette.onSurface);
        statusCard.addView(statusView);
        content.addView(statusCard);

        addButton(content, "打开 Shizuku", v -> openShizuku());
        addButton(content, "请求 Shizuku 授权", v -> requestShizukuPermission());
        addButton(content, "检测 Root", v -> checkRoot());
        addButton(content, "选择安装包…", v -> pickFile());

        fileView = text("还没有选择安装包。", 13, palette.onSurfaceVariant);
        fileView.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        content.addView(fileView);

        downgradeSwitch = new Switch(this);
        downgradeSwitch.setText("允许降级（-d）");
        downgradeSwitch.setTextColor(palette.onSurface);
        downgradeSwitch.setChecked(false);
        downgradeSwitch.setThumbTintList(new ColorStateList(
                new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                new int[]{ palette.outline, palette.primary }));
        downgradeSwitch.setTrackTintList(new ColorStateList(
                new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                new int[]{ palette.surfaceVariant, withAlpha(palette.primary, 0x55) }));
        content.addView(downgradeSwitch);

        TextView install = button("安装 / 更新（保留数据）", true, 18, 10);
        install.setOnClickListener(v -> startInstall());
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = Ui.dp(this, 10);
        content.addView(install, ilp);

        logView = text("", 12, palette.onSurfaceVariant);
        logView.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 24));
        content.addView(logView);

        ScrollView scroll = scrollWithMaxWidth(content, 760);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        Ui.applyWindowBackground(this, palette);

        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
            Shizuku.addBinderDeadListener(binderDeadListener);
            Shizuku.addRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {
        }
        updateStatus();
        deleteOldCache();
    }

    private void deleteOldCache() {
        try {
            File cache = new File(DataStore.root(this), "install-cache");
            File[] files = cache.listFiles();
            if (files == null) return;
            long cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L;
            for (File f : files) {
                if (f.lastModified() < cutoff) DataStore.deleteRecursive(f);
            }
        } catch (Throwable ignored) {
        }
    }

    private void updateStatus() {
        if (statusView == null) return;
        StringBuilder sb = new StringBuilder();
        boolean ready = ShizukuShell.isBinderReady();
        boolean granted = ShizukuShell.hasPermission();
        if (!ready) {
            sb.append("Shizuku：未连接。请先安装并启动 Shizuku，再打开本页。\n");
        } else if (!granted) {
            sb.append("Shizuku：已连接，尚未授权。点击“请求 Shizuku 授权”。\n");
        } else {
            sb.append("Shizuku：已授权 · ")
                    .append(ShizukuShell.isRoot() ? "Root 模式" : "ADB/Shell 模式").append("\n");
        }
        if (rootChecked) {
            sb.append("Root：").append(rootAvailable ? "可用" : "不可用").append("\n");
        } else {
            sb.append("Root：未检测（Shizuku 不可用时可检测）\n");
        }
        sb.append("数据目录：").append(DataStore.root(this).getAbsolutePath());
        statusView.setText(sb.toString());
    }

    private void openShizuku() {
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if (intent != null) {
                startActivity(intent);
            } else {
                AppUtil.openUrl(this, "https://shizuku.rikka.app/download/");
            }
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开 Shizuku");
        }
    }

    private void requestShizukuPermission() {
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
            logView.setText("已发送 Shizuku 授权请求，请在 Shizuku 中允许。");
        } catch (Throwable e) {
            AppUtil.toast(this, "无法请求 Shizuku 授权：" + e.getMessage());
        }
    }

    private void checkRoot() {
        logView.setText("正在检测 Root…");
        new Thread(() -> {
            final boolean available = RootShell.isAvailable();
            runOnUiThread(() -> {
                rootAvailable = available;
                rootChecked = true;
                updateStatus();
                logView.setText(available ? "Root 可用" : "Root 不可用");
            });
        }, "launcher4-root-check").start();
    }

    private void pickFile() {
        if (installing) {
            AppUtil.toast(this, "正在安装，请稍候");
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, REQ_FILE);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开文件选择器");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        String name = displayName(uri, "install-" + System.currentTimeMillis() + ".bin");
        if (!name.matches("(?i).*\\.(apk|xapk|apks|apkm|zip|bin)")) name = name + ".apk";
        String safe = ShellUtil.sanitizeFileName(name);
        File target = new File(new File(DataStore.root(this), "install-cache"),
                System.currentTimeMillis() + "-" + safe);
        if (!DataStore.copyUri(this, uri, target)) {
            AppUtil.toast(this, "读取安装包失败");
            return;
        }
        replaceSelected(target);
        preparePlan();
    }

    private void replaceSelected(File file) {
        Installer.cleanup(plan);
        if (selectedFile != null) {
            //noinspection ResultOfMethodCallIgnored
            selectedFile.delete();
        }
        plan = null;
        selectedFile = file;
        fileView.setText("已选择：" + file.getName() + "（" + formatSize(file.length()) + "）");
        logView.setText("正在解析安装包…");
    }

    private void preparePlan() {
        if (selectedFile == null) return;
        final File file = selectedFile;
        new Thread(() -> {
            try {
                final Installer.Plan prepared = Installer.prepare(this, file);
                runOnUiThread(() -> {
                    if (selectedFile != file) {
                        Installer.cleanup(prepared);
                        return;
                    }
                    plan = prepared;
                    StringBuilder sb = new StringBuilder();
                    sb.append("已选择：").append(file.getName())
                            .append("（").append(formatSize(file.length())).append("）\n");
                    sb.append("包名：").append(plan.packageName);
                    if (!plan.versionName.isEmpty()) sb.append(" · ").append(plan.versionName);
                    sb.append("\nAPK 数量：").append(plan.apks.size());
                    if (!plan.obbs.isEmpty()) sb.append(" · OBB 数量：").append(plan.obbs.size());
                    fileView.setText(sb.toString());
                    logView.setText("安装包解析完成。");
                });
            } catch (final Throwable e) {
                runOnUiThread(() -> {
                    if (selectedFile == file) {
                        fileView.setText("无法解析安装包：" + e.getMessage());
                        plan = null;
                    }
                });
            }
        }, "launcher4-prepare").start();
    }

    private void startInstall() {
        if (installing) return;
        if (selectedFile == null) {
            AppUtil.toast(this, "请先选择安装包");
            return;
        }
        if (plan == null) {
            AppUtil.toast(this, "安装包还在解析，请稍候再试");
            return;
        }
        final Installer.Plan installingPlan = plan;
        final boolean allowDowngrade = downgradeSwitch.isChecked();
        installing = true;
        logView.setText("正在选择安装方式并准备安装会话…");

        new Thread(() -> {
            ShellBackend backend = null;
            try {
                if (ShizukuShell.hasPermission()) {
                    backend = new ShizukuShell();
                } else {
                    if (!rootChecked) {
                        rootAvailable = RootShell.isAvailable();
                        rootChecked = true;
                    }
                    if (rootAvailable) backend = new RootShell();
                }
                if (backend == null) {
                    final String msg = "没有可用的 Shizuku 授权或 Root。请先在 Shizuku 中授权，或检测 Root。";
                    runOnUiThread(() -> {
                        logView.setText(msg);
                        AppUtil.toast(this, msg);
                        finishInstall(installingPlan, false);
                    });
                    return;
                }
                final String backendName = backend.name();
                runOnUiThread(() -> {
                    updateStatus();
                    logView.setText("使用 " + backendName + " 安装，请稍候…\n（大包可能需要一些时间）");
                });
                Installer.Outcome outcome = Installer.install(this, installingPlan, backend, allowDowngrade);
                runOnUiThread(() -> {
                    logView.setText(outcome.message);
                    AppUtil.toast(this, outcome.success ? "安装完成" : "安装失败");
                    finishInstall(installingPlan, outcome.success);
                });
            } catch (final Throwable e) {
                runOnUiThread(() -> {
                    logView.setText("安装异常：" + e.getMessage());
                    finishInstall(installingPlan, false);
                });
            }
        }, "launcher4-install").start();
    }

    private void finishInstall(Installer.Plan installingPlan, boolean success) {
        installing = false;
        if (installingPlan == plan) plan = null;
        Installer.cleanup(installingPlan);
        if (selectedFile != null) {
            //noinspection ResultOfMethodCallIgnored
            selectedFile.delete();
            selectedFile = null;
        }
        fileView.setText("还没有选择安装包。");
    }

    private String displayName(Uri uri, String fallback) {
        try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (!TextUtils.isEmpty(name)) return name;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.ROOT, "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.ROOT, "%.1f MB", mb);
        return String.format(Locale.ROOT, "%.2f GB", mb / 1024.0);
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

    private int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    @Override
    protected void onDestroy() {
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener);
            Shizuku.removeBinderDeadListener(binderDeadListener);
            Shizuku.removeRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {
        }
        if (!installing) {
            Installer.cleanup(plan);
            if (selectedFile != null) {
                //noinspection ResultOfMethodCallIgnored
                selectedFile.delete();
            }
        }
        super.onDestroy();
    }
}
