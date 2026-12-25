package com.dsh.launcher4;

import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import rikka.shizuku.Shizuku;

/**
 * Lists apps installed in the system's app-clone space (user 999 on ColorOS,
 * XSpace on Xiaomi, Dual Messenger on Samsung) through Shizuku and adds
 * launcher shortcuts for them. The shortcut keeps the clone user id and is
 * launched with `am start --user <id>`, so the clone's private data is used.
 */
public class CloneAppsActivity extends BaseActivity {
    private static final int REQ_SHIZUKU_PERMISSION = 2702;
    private static final Pattern USER_PATTERN =
            Pattern.compile("UserInfo\\{(\\d+):([^:}]*):");

    private TextView statusView;
    private LinearLayout results;
    private boolean loading;

    private static class CloneGroup {
        int userId;
        String name;
        List<AppInfo> apps = new ArrayList<>();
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
        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar("系统应用分身", true));

        TextView note = text("用 Shizuku 读取系统分身空间里已有的应用，并在 Launcher4 桌面创建快捷方式。"
                + "不会修改分身应用的数据；打开分身快捷方式时仍由系统以对应分身用户启动。", 13,
                palette.onSurfaceVariant);
        note.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 10));
        content.addView(note);

        LinearLayout statusCard = card();
        statusView = text("", 13, palette.onSurfaceVariant);
        statusCard.addView(statusView);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        TextView request = button("请求 Shizuku 授权", false, 12, 7);
        request.setOnClickListener(v -> requestShizuku());
        TextView open = button("打开 Shizuku", false, 12, 7);
        open.setOnClickListener(v -> openShizuku());
        TextView refresh = button("刷新", false, 12, 7);
        refresh.setOnClickListener(v -> {
            updateStatus();
            if (ShizukuShell.hasPermission()) loadClones();
        });
        buttons.addView(request);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = Ui.dp(this, 6);
        buttons.addView(open, blp);
        buttons.addView(refresh, blp);
        statusCard.addView(buttons);
        content.addView(statusCard);

        results = vertical(0);
        content.addView(results);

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
        if (ShizukuShell.hasPermission()) loadClones();
    }

    private void onShizukuChanged() {
        updateStatus();
        if (ShizukuShell.hasPermission()) loadClones();
    }

    private void updateStatus() {
        if (statusView == null) return;
        boolean ready = ShizukuShell.isBinderReady();
        boolean granted = ShizukuShell.hasPermission();
        if (!ready) statusView.setText("Shizuku：未连接。请先打开 Shizuku 并启动服务。");
        else if (!granted) statusView.setText("Shizuku：已连接但未授权。读取系统分身需要授权。");
        else statusView.setText("Shizuku：已授权（" + (ShizukuShell.isRoot() ? "Root 模式" : "ADB/Shell 模式")
                + "）。已在系统里创建的应用分身会列在下方。");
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

    private void loadClones() {
        if (loading) return;
        if (!ShizukuShell.hasPermission()) return;
        loading = true;
        results.removeAllViews();
        TextView loadingView = text("正在读取系统分身空间…", 13, palette.onSurfaceVariant);
        loadingView.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        results.addView(loadingView);
        new Thread(() -> {
            final List<CloneGroup> groups = readCloneGroups();
            runOnUiThread(() -> {
                loading = false;
                results.removeAllViews();
                if (groups.isEmpty()) {
                    LinearLayout empty = card();
                    empty.addView(text("没有找到系统应用分身。请先在系统的应用分身设置里创建分身；"
                            + "创建后再刷新。", 14, palette.onSurfaceVariant));
                    results.addView(empty);
                    return;
                }
                for (CloneGroup group : groups) {
                    results.addView(groupCard(group));
                }
            });
        }, "launcher4-clone-scan").start();
    }

    private List<CloneGroup> readCloneGroups() {
        List<CloneGroup> groups = new ArrayList<>();
        ShellBackend backend = new ShizukuShell();
        ShellResult users = backend.run("pm list users");
        List<int[]> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        if (users.output != null) {
            Matcher m = USER_PATTERN.matcher(users.output);
            while (m.find()) {
                try {
                    int id = Integer.parseInt(m.group(1));
                    String name = m.group(2);
                    if (id == 0) continue;
                    if (isCloneUser(id, name)) {
                        ids.add(new int[]{id});
                        names.add(name);
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        if (ids.isEmpty() && users.output != null
                && users.output.toLowerCase(Locale.ROOT).contains("999")) {
            ids.add(new int[]{999});
            names.add("分身");
        }
        for (int i = 0; i < ids.size(); i++) {
            int uid = ids.get(i)[0];
            ShellResult pkgs = backend.run("pm list packages -3 --user " + uid);
            if (pkgs.output == null) continue;
            List<AppInfo> apps = new ArrayList<>();
            for (String line : pkgs.output.split("\\n")) {
                String pkg = line.startsWith("package:") ? line.substring(8).trim() : "";
                if (pkg.isEmpty()) continue;
                AppInfo app = AppRepository.get().findByPackage(this, pkg);
                if (app != null) apps.add(app);
            }
            Collections.sort(apps, (a, b) -> a.label.compareToIgnoreCase(b.label));
            CloneGroup group = new CloneGroup();
            group.userId = uid;
            group.name = names.get(i);
            group.apps = apps;
            groups.add(group);
        }
        return groups;
    }

    private boolean isCloneUser(int id, String name) {
        if (id == 999 || id == 998 || id == 128 || id == 95) return true;
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return n.contains("clone") || n.contains("xspace") || n.contains("分身")
                || n.contains("克隆") || n.contains("双开") || n.contains("dual")
                || n.contains("privacy") || n.contains("私密");
    }

    private View groupCard(CloneGroup group) {
        LinearLayout card = vertical(0);
        card.setBackground(Ui.shape(palette.surface, Ui.dp(this, 24)));
        card.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = Ui.dp(this, 16);
        clp.rightMargin = Ui.dp(this, 16);
        clp.bottomMargin = Ui.dp(this, 10);
        card.setLayoutParams(clp);

        TextView header = text("分身空间 · " + userLabel(group), 13, palette.primary);
        header.setTypeface(typeface, android.graphics.Typeface.BOLD);
        header.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 0));
        card.addView(header);
        TextView count = text(group.apps.isEmpty() ? "这个空间还没有应用"
                : (group.apps.size() + " 个应用"), 11, palette.onSurfaceVariant);
        count.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 6));
        card.addView(count);

        for (final AppInfo app : group.apps) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(this, 64));
            row.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackground(Ui.clickableTransparent(this, Ui.dp(this, 18), 0x33FFFFFF));
            ImageView icon = new ImageView(this);
            int size = Ui.dp(this, 42);
            icon.setLayoutParams(new LinearLayout.LayoutParams(size, size));
            android.graphics.Bitmap bmp = IconLoader.getAppIcon(this, app, size, config);
            if (bmp != null) icon.setImageBitmap(bmp);
            else icon.setImageDrawable(app.icon);
            row.addView(icon);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(Ui.dp(this, 12), 0, 0, 0);
            TextView name = text(app.label + "（分身）", 15, palette.onSurface);
            texts.addView(name);
            TextView sub = text("用户 " + group.userId + " · " + app.packageName, 12,
                    palette.onSurfaceVariant);
            texts.addView(sub);
            row.addView(texts, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setOnClickListener(v -> addCloneShortcut(app, group.userId));
            card.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        TextView write = button("写入应用到此分身空间…", false, 12, 7);
        write.setOnClickListener(v -> chooseAppToWrite(group));
        card.addView(write, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private void chooseAppToWrite(final CloneGroup group) {
        List<AppInfo> all = AppRepository.get().getApps(this);
        if (all.isEmpty()) {
            AppUtil.toast(this, "没有可写入的应用");
            return;
        }
        String[] labels = new String[all.size()];
        for (int i = 0; i < all.size(); i++) {
            labels[i] = all.get(i).label + "  ·  " + all.get(i).packageName;
        }
        new android.app.AlertDialog.Builder(this, palette.dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle("写入应用到用户 " + group.userId)
                .setItems(labels, (dialog, which) -> writeAppToUser(all.get(which), group.userId))
                .setNegativeButton("取消", null)
                .show();
    }

    private void writeAppToUser(final AppInfo app, final int userId) {
        if (app == null) return;
        if (!ShizukuShell.hasPermission()) {
            AppUtil.toast(this, "需要 Shizuku 授权");
            return;
        }
        AppUtil.toast(this, "正在写入用户 " + userId + "…");
        new Thread(() -> {
            ShellBackend backend = new ShizukuShell();
            String pkg = app.packageName;
            ShellResult result = backend.run("pm install-existing --user " + userId + " "
                    + ShellUtil.quote(pkg));
            if (!result.success() || !String.valueOf(result.output).toLowerCase(Locale.ROOT).contains("success")) {
                result = backend.run("cmd package install-existing --user " + userId + " "
                        + ShellUtil.quote(pkg));
            }
            final ShellResult finalResult = result;
            runOnUiThread(() -> {
                String out = finalResult.output == null ? "" : finalResult.output.trim();
                boolean ok = finalResult.success()
                        && out.toLowerCase(Locale.ROOT).contains("success");
                AppUtil.toast(this, ok ? ("已写入分身空间：" + app.label)
                        : ("写入失败：" + (out.isEmpty() ? ("退出码 " + finalResult.code) : out)));
                if (ok) loadClones();
            });
        }, "launcher4-write-clone").start();
    }

    private String userLabel(CloneGroup group) {
        String name = group.name == null ? "" : group.name;
        return name.isEmpty() ? ("用户 " + group.userId) : (name + " · " + group.userId);
    }

    private void addCloneShortcut(AppInfo app, int userId) {
        try {
            Config cfg = Config.load(this);
            for (Config.Item item : cfg.items) {
                if ("app".equals(item.type) && item.userId == userId
                        && app.key().equals(item.component)) {
                    AppUtil.toast(this, "这个分身快捷方式已经在桌面");
                    finish();
                    return;
                }
            }
            Config.Item item = new Config.Item();
            item.type = "app";
            item.component = app.key();
            item.userId = userId;
            item.page = 0;
            item.x = -1f;
            item.y = -1f;
            cfg.items.add(item);
            cfg.save(this);
            AppUtil.toast(this, "已添加分身快捷方式到桌面");
            finish();
        } catch (Throwable e) {
            AppUtil.toast(this, "添加失败：" + e.getMessage());
        }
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
