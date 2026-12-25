package com.dsh.launcher4;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Small local video player backed by the platform MediaPlayer/VideoView. */
public class VideoActivity extends BaseActivity {
    public static final String EXTRA_URI = "uri";
    public static final String EXTRA_PATH = "path";
    public static final String EXTRA_TITLE = "title";
    private static final int REQ_VIDEO = 4102;

    private VideoView videoView;
    private TextView titleView;
    private TextView statusView;
    private TextView hintView;
    private ListView listView;
    private final List<Video> videos = new ArrayList<>();
    private BaseAdapter adapter;
    private String cachePath;

    private static class Video {
        String title;
        long duration;
        Uri uri;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent intent = getIntent();
        String uri = intent == null ? null : intent.getStringExtra(EXTRA_URI);
        String path = intent == null ? null : intent.getStringExtra(EXTRA_PATH);
        String title = intent == null ? null : intent.getStringExtra(EXTRA_TITLE);
        if ((uri != null && !uri.isEmpty()) || (path != null && !path.isEmpty())) {
            buildPlayer(uri, path, title);
        } else {
            buildLibrary();
        }
    }

    private void buildPlayer(String uriString, String path, String title) {
        LinearLayout root = vertical(palette.bg);
        root.addView(toolbar("视频播放器", true));
        titleView = text(title == null || title.isEmpty() ? "视频" : title, 17, palette.onSurface);
        titleView.setTypeface(typeface, android.graphics.Typeface.BOLD);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4));
        root.addView(titleView);
        statusView = text("正在准备…", 12, palette.onSurfaceVariant);
        statusView.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 6));
        root.addView(statusView);
        videoView = new VideoView(this);
        videoView.setBackgroundColor(0xFF000000);
        root.addView(videoView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Ui.applyInsets(root, false);
        Ui.applyTypeface(root, typeface);
        Ui.applyWindowBackground(this, palette);
        MediaUtil.prepare(this, uriString, path, new MediaUtil.Callback() {
            @Override public void onReady(Uri uri, String filePath, String tmpPath) {
                if (isFinishing()) return;
                cachePath = tmpPath;
                try {
                    if (uri != null) videoView.setVideoURI(uri);
                    else videoView.setVideoPath(filePath);
                    MediaController controller = new MediaController(VideoActivity.this);
                    videoView.setMediaController(controller);
                    videoView.setOnPreparedListener(mp -> {
                        statusView.setText("正在播放");
                        videoView.start();
                    });
                    videoView.setOnCompletionListener(mp -> statusView.setText("播放完成"));
                    videoView.setOnErrorListener((mp, what, extra) -> {
                        statusView.setText("无法播放此视频（" + what + "/" + extra
                                + "）。可能是本机系统解码器不支持该格式，AVI/HEVC 取决于设备解码器。");
                        return true;
                    });
                    videoView.requestFocus();
                    videoView.start();
                } catch (Throwable e) {
                    statusView.setText("无法打开视频：" + e.getMessage());
                }
            }
            @Override public void onError(String message) {
                if (!isFinishing()) statusView.setText(message);
            }
        });
    }

    private void buildLibrary() {
        LinearLayout root = vertical(palette.bg);
        root.addView(toolbar("视频", true));
        TextView note = text("本机视频列表，使用系统 MediaPlayer/VideoView 播放。H.264/H.265(HEVC) 依赖设备硬件/系统解码器；AVI 是否可播放也取决于系统支持。",
                12, palette.onSurfaceVariant);
        note.setPadding(0, 0, 0, Ui.dp(this, 6));
        root.addView(note);
        hintView = text("", 13, palette.onSurfaceVariant);
        hintView.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        root.addView(hintView);
        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return videos.size(); }
            @Override public Object getItem(int position) { return videos.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout row = new LinearLayout(VideoActivity.this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(Ui.dp(VideoActivity.this, 14), Ui.dp(VideoActivity.this, 9),
                        Ui.dp(VideoActivity.this, 14), Ui.dp(VideoActivity.this, 9));
                Video v = videos.get(position);
                TextView name = text(v.title, 15, palette.onSurface);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(name);
                TextView sub = text(formatDuration(v.duration), 12, palette.onSurfaceVariant);
                row.addView(sub);
                return row;
            }
        };
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= videos.size()) return;
            Video v = videos.get(position);
            Intent intent = new Intent(this, VideoActivity.class);
            intent.putExtra(EXTRA_URI, v.uri.toString());
            intent.putExtra(EXTRA_TITLE, v.title);
            startActivity(intent);
        });
        root.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Ui.applyInsets(root, false);
        Ui.applyTypeface(root, typeface);
        Ui.applyWindowBackground(this, palette);
        String permission = neededPermission();
        if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{permission}, REQ_VIDEO);
            hintView.setText("需要授予读取视频权限后显示本机视频");
        } else {
            loadLibrary();
        }
    }

    private String neededPermission() {
        return Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_VIDEO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_VIDEO) return;
        if (grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadLibrary();
        } else {
            hintView.setText("未授予读取视频权限；文件快捷方式的“内置视频播放器”仍可使用");
        }
    }

    private void loadLibrary() {
        hintView.setText("正在读取本机视频…");
        new Thread(() -> {
            final List<Video> found = queryVideos();
            runOnUiThread(() -> {
                if (isFinishing()) return;
                videos.clear();
                videos.addAll(found);
                adapter.notifyDataSetChanged();
                hintView.setText(found.isEmpty() ? "没有找到视频文件" : ("共 " + found.size() + " 个视频"));
            });
        }, "launcher4-video-scan").start();
    }

    private List<Video> queryVideos() {
        List<Video> result = new ArrayList<>();
        try {
            String[] projection = {
                    MediaStore.Video.Media._ID,
                    MediaStore.Video.Media.TITLE,
                    MediaStore.Video.Media.DURATION,
                    MediaStore.Video.Media.DISPLAY_NAME
            };
            try (Cursor c = getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    projection, null, null, null)) {
                if (c != null) {
                    int idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID);
                    int titleCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE);
                    int durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION);
                    int nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME);
                    while (c.moveToNext()) {
                        long id = c.getLong(idCol);
                        String title = c.getString(titleCol);
                        String name = c.getString(nameCol);
                        if (title == null || title.trim().isEmpty()) title = name;
                        if (title == null || title.trim().isEmpty()) title = "视频";
                        Video v = new Video();
                        v.title = title;
                        v.duration = c.getLong(durCol);
                        v.uri = ContentUris.withAppendedId(
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id);
                        result.add(v);
                    }
                }
            }
        } catch (Throwable ignored) {}
        Collections.sort(result, (a, b) -> a.title.compareToIgnoreCase(b.title));
        return result;
    }

    private String formatDuration(long ms) {
        int total = (int) Math.max(0, ms / 1000L);
        return String.format(Locale.ROOT, "%02d:%02d", total / 60, total % 60);
    }

    @Override
    protected void onPause() {
        if (videoView != null && videoView.isPlaying()) {
            try { videoView.pause(); } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (videoView != null) {
            try { videoView.stopPlayback(); } catch (Throwable ignored) {}
        }
        if (cachePath != null) {
            try { new File(cachePath).delete(); } catch (Throwable ignored) {}
            cachePath = null;
        }
        super.onDestroy();
    }
}
