package com.dsh.launcher4;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import rikka.shizuku.Shizuku;

/** Browse Android/data (and Android/{data,obb,media}) through Shizuku shell. */
public class ShizukuFilesActivity extends BaseActivity {
    public static final String EXTRA_PAGE = "page";
    public static final String EXTRA_START = "start";
    public static final String EXTRA_ROOT = "root";
    public static final String EXTRA_MODE = "mode";
    public static final String MODE_FILE = "file";
    public static final String MODE_FOLDER = "folder";
    public static final String MODE_ANY = "any";
    private static final String ROOT_LIMIT = "/sdcard/Android";
    private static final String START_PATH = "/sdcard/Android/data";
    private static final int REQ_SHIZUKU_PERMISSION = 2701;

    private ListView listView;
    private TextView pathView;
    private TextView statusView;
    private TextView emptyView;
    private TextView upButton;
    private final List<Entry> entries = new ArrayList<>();
    private EntryAdapter adapter;
    private String currentPath = START_PATH;
    private String browseRoot = ROOT_LIMIT;
    private String mode = MODE_ANY;
    private int targetPage;
    private boolean loading;

    private static class Entry {
        String name;
        String path;
        boolean directory;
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
        targetPage = getIntent().getIntExtra(EXTRA_PAGE, 0);
        String root = getIntent().getStringExtra(EXTRA_ROOT);
        String start = getIntent().getStringExtra(EXTRA_START);
        String requestedMode = getIntent().getStringExtra(EXTRA_MODE);
        if (root != null && !root.trim().isEmpty()) browseRoot = root.trim();
        if (start != null && !start.trim().isEmpty()) currentPath = start.trim();
        if (requestedMode != null && !requestedMode.trim().isEmpty()) mode = requestedMode.trim();
        if (!withinRoot(currentPath)) currentPath = browseRoot;
        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar(pickerTitle(), true));

        String modeNote = MODE_FILE.equals(mode)
                ? "点击文件把它作为桌面快捷方式加入，点击文件夹进入。"
                : MODE_FOLDER.equals(mode)
                ? "点击进入文件夹，长按文件夹或点顶部按钮把文件夹加入桌面。"
                : "点击文件加入桌面，点击文件夹进入；长按可把文件或文件夹加入桌面。";
        TextView note = text(modeNote + "通过 Shizuku（ADB/Shell，不需要 Root）浏览 Android/data 等目录；"
                + "这里只读取你主动选择的路径，不自动扫描。", 12, palette.onSurfaceVariant);
        note.setPadding(0, 0, 0, Ui.dp(this, 8));
        content.addView(note);

        LinearLayout statusCard = card();
        statusView = text("", 12, palette.onSurfaceVariant);
        statusCard.addView(statusView);
        addButton(statusCard, "打开 Shizuku", v -> openShizuku());
        addButton(statusCard, "请求 Shizuku 授权", v -> requestShizuku());
        addButton(statusCard, "刷新", v -> {
            updateStatus();
            loadDirectory();
        });
        content.addView(statusCard);

        LinearLayout pathRow = new LinearLayout(this);
        pathRow.setOrientation(LinearLayout.HORIZONTAL);
        pathRow.setGravity(Gravity.CENTER_VERTICAL);
        pathRow.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        pathView = text(currentPath, 12, palette.onSurface);
        pathView.setSingleLine(true);
        pathView.setEllipsize(android.text.TextUtils.TruncateAt.START);
        pathRow.addView(pathView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        upButton = button("上一级", false, 12, 6);
        upButton.setOnClickListener(v -> {
            File parent = new File(currentPath).getParentFile();
            if (parent != null && withinRoot(parent.getAbsolutePath())) {
                currentPath = parent.getAbsolutePath();
                loadDirectory();
            } else {
                AppUtil.toast(this, "已到浏览根目录（" + browseRoot + "）");
            }
        });
        pathRow.addView(upButton);
        content.addView(pathRow);

        TextView addFolder = button("添加当前文件夹到桌面", true, 16, 8);
        addFolder.setOnClickListener(v -> addEntry(currentPath, true));
        if (MODE_FILE.equals(mode)) addFolder.setVisibility(View.GONE);
        content.addView(addFolder, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout listWrap = new FrameLayout(this);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        listLp.topMargin = Ui.dp(this, 6);
        content.addView(listWrap, listLp);

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setBackgroundColor(Color.TRANSPARENT);
        listView.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        adapter = new EntryAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= entries.size()) return;
            Entry entry = entries.get(position);
            if (entry.directory) {
                currentPath = entry.path;
                loadDirectory();
            } else if (MODE_FOLDER.equals(mode)) {
                AppUtil.toast(this, "当前是选择文件夹模式");
            } else {
                addEntry(entry.path, false);
            }
        });
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= entries.size()) return false;
            Entry entry = entries.get(position);
            if (entry.directory && MODE_FILE.equals(mode)) {
                AppUtil.toast(this, "当前是选择文件模式");
                return true;
            }
            if (!entry.directory && MODE_FOLDER.equals(mode)) {
                AppUtil.toast(this, "当前是选择文件夹模式");
                return true;
            }
            new android.app.AlertDialog.Builder(this, dialogTheme())
                    .setTitle(entry.name)
                    .setItems(new String[]{entry.directory ? "添加此文件夹到桌面" : "添加此文件到桌面"},
                            (d, which) -> addEntry(entry.path, entry.directory))
                    .show();
            return true;
        });
        listWrap.addView(listView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        emptyView = new TextView(this);
        emptyView.setText("没有可显示的文件。\n请确认 Shizuku 已授权，或检查当前目录权限。");
        emptyView.setTextColor(palette.onSurfaceVariant);
        emptyView.setTextSize(13);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setVisibility(View.GONE);
        listWrap.addView(emptyView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(content);
        Ui.applyInsets(content, false);
        Ui.applyTypeface(content, typeface);
        Ui.applyWindowBackground(this, palette);

        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
            Shizuku.addBinderDeadListener(binderDeadListener);
            Shizuku.addRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {}
        updateStatus();
        if (ShizukuShell.hasPermission()) loadDirectory();
    }

    private void onShizukuChanged() {
        updateStatus();
        if (ShizukuShell.hasPermission()) loadDirectory();
    }

    private void updateStatus() {
        if (statusView == null) return;
        boolean ready = ShizukuShell.isBinderReady();
        boolean granted = ShizukuShell.hasPermission();
        if (!ready) statusView.setText("Shizuku：未连接。请先打开 Shizuku 并启动服务。");
        else if (!granted) statusView.setText("Shizuku：已连接但未授权。点击“请求 Shizuku 授权”。");
        else statusView.setText("Shizuku：已授权（" + (ShizukuShell.isRoot() ? "Root 模式" : "ADB/Shell 模式") + "）");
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

    private void loadDirectory() {
        if (loading) return;
        if (!ShizukuShell.hasPermission()) {
            updateStatus();
            return;
        }
        loading = true;
        if (pathView != null) pathView.setText(currentPath);
        final String path = currentPath;
        new Thread(() -> {
            String cmd = "cd " + ShellUtil.quote(path) + " || exit 1; "
                    + "for f in * .[!.]*; do [ -e \"$f\" ] || continue; "
                    + "if [ -d \"$f\" ]; then printf 'D\\t%s\\n' \"$f\"; "
                    + "else printf 'F\\t%s\\n' \"$f\"; fi; done";
            ShellResult result = new ShizukuShell().run(cmd);
            final List<Entry> found = new ArrayList<>();
            if (result.success()) {
                String output = result.output == null ? "" : result.output;
                for (String raw : output.split("\n")) {
                    String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
                    int tab = line.indexOf('\t');
                    if (tab <= 0) continue;
                    Entry e = new Entry();
                    e.directory = line.substring(0, tab).contains("D");
                    e.name = line.substring(tab + 1);
                    if (e.name.isEmpty()) continue;
                    e.path = path.endsWith("/") ? path + e.name : path + "/" + e.name;
                    found.add(e);
                }
            }
            final boolean ok = result.success();
            final String error = result.output;
            runOnUiThread(() -> {
                loading = false;
                if (!ok) {
                    emptyView.setText("读取失败：" + error);
                    emptyView.setVisibility(View.VISIBLE);
                    entries.clear();
                    if (adapter != null) adapter.notifyDataSetChanged();
                    return;
                }
                Collator collator = Collator.getInstance(Locale.getDefault());
                Collections.sort(found, (a, b) -> {
                    if (a.directory != b.directory) return a.directory ? -1 : 1;
                    return collator.compare(a.name, b.name);
                });
                entries.clear();
                entries.addAll(found);
                emptyView.setText("这个文件夹是空的");
                emptyView.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
                if (adapter != null) adapter.notifyDataSetChanged();
            });
        }, "launcher4-shizuku-files").start();
    }

    private void addEntry(String path, boolean directory) {
        try {
            File file = new File(path);
            String name = file.getName();
            if (name == null || name.isEmpty()) name = directory ? "文件夹" : "文件";
            Config cfg = Config.load(this);
            Config.Item item = new Config.Item();
            item.type = "file";
            item.filePath = path;
            item.fileName = name;
            item.fileUri = "";
            item.treeUri = "";
            item.fileIsDirectory = directory;
            item.fileMime = directory ? "vnd.android.document/directory" : mimeFromName(name);
            item.page = targetPage;
            cfg.items.add(item);
            cfg.save(this);
            AppUtil.toast(this, "已添加到桌面");
            finish();
        } catch (Throwable e) {
            AppUtil.toast(this, "添加失败：" + e.getMessage());
        }
    }

    private String pickerTitle() {
        if (MODE_FILE.equals(mode)) return "选择文件";
        if (MODE_FOLDER.equals(mode)) return "选择文件夹";
        return "文件选择器";
    }

    private boolean withinRoot(String path) {
        if (path == null) return false;
        String p = path;
        String root = browseRoot;
        while (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1);
        while (root.length() > 1 && root.endsWith("/")) root = root.substring(0, root.length() - 1);
        return p.equals(root) || p.startsWith(root + "/");
    }

    private String mimeFromName(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        String mime = android.webkit.MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(name.substring(dot + 1).toLowerCase(Locale.ROOT));
        return mime == null ? "" : mime;
    }

    private int dialogTheme() {
        return palette.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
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

    private class EntryAdapter extends BaseAdapter {
        @Override public int getCount() { return entries.size(); }
        @Override public Entry getItem(int position) { return entries.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Entry entry = getItem(position);
            LinearLayout row = new LinearLayout(ShizukuFilesActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(ShizukuFilesActivity.this, 10), Ui.dp(ShizukuFilesActivity.this, 9),
                    Ui.dp(ShizukuFilesActivity.this, 10), Ui.dp(ShizukuFilesActivity.this, 9));
            ImageView icon = new ImageView(ShizukuFilesActivity.this);
            int size = Ui.dp(ShizukuFilesActivity.this, 28);
            icon.setLayoutParams(new LinearLayout.LayoutParams(size, size));
            icon.setImageResource(entry.directory ? R.drawable.ic_folder : R.drawable.ic_file);
            icon.setColorFilter(palette.primary);
            row.addView(icon);
            TextView name = new TextView(ShizukuFilesActivity.this);
            name.setText(entry.name);
            name.setTextSize(14);
            name.setTextColor(palette.onSurface);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setTypeface(typeface);
            name.setPadding(Ui.dp(ShizukuFilesActivity.this, 12), 0, 0, 0);
            row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            return row;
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
