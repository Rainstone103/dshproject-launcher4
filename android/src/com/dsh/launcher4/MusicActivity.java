package com.dsh.launcher4;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Small local audio player: open a file shortcut or browse MediaStore audio. */
public class MusicActivity extends BaseActivity {
    public static final String EXTRA_URI = "uri";
    public static final String EXTRA_PATH = "path";
    public static final String EXTRA_TITLE = "title";
    private static final int REQ_AUDIO = 4101;

    private MediaPlayer player;
    private SeekBar seekBar;
    private TextView statusView;
    private TextView timeView;
    private TextView playPause;
    private TextView titleView;
    private boolean prepared;
    private boolean playing;
    private String cachePath;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable progressTask = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            if (player != null) handler.postDelayed(this, 500L);
        }
    };
    private ListView listView;
    private TextView hintView;
    private final List<Track> tracks = new ArrayList<>();
    private BaseAdapter adapter;

    private static class Track {
        String title;
        String artist;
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
        root.addView(toolbar("音乐播放器", true));
        titleView = text(title == null || title.isEmpty() ? "音频" : title, 19, palette.onSurface);
        titleView.setTypeface(typeface, android.graphics.Typeface.BOLD);
        titleView.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), 0);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        root.addView(titleView);
        statusView = text("正在准备…", 13, palette.onSurfaceVariant);
        statusView.setPadding(Ui.dp(this, 18), Ui.dp(this, 6), Ui.dp(this, 18), 0);
        root.addView(statusView);

        seekBar = new SeekBar(this);
        seekBar.setMax(1000);
        try {
            if (seekBar.getProgressDrawable() != null) {
                seekBar.getProgressDrawable().mutate().setTint(palette.primary);
            }
            if (seekBar.getThumb() != null) seekBar.getThumb().mutate().setTint(palette.primary);
        } catch (Throwable ignored) {}
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = Ui.dp(this, 18);
        slp.rightMargin = Ui.dp(this, 18);
        slp.topMargin = Ui.dp(this, 20);
        root.addView(seekBar, slp);
        timeView = text("00:00 / 00:00", 12, palette.onSurfaceVariant);
        timeView.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), 0);
        root.addView(timeView);

        playPause = button("暂停", true, 18, 10);
        playPause.setEnabled(false);
        playPause.setOnClickListener(v -> togglePlay());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = Ui.dp(this, 18);
        blp.rightMargin = Ui.dp(this, 18);
        blp.topMargin = Ui.dp(this, 16);
        root.addView(playPause, blp);

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {}
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                if (player != null && prepared) {
                    long dur = Math.max(1, player.getDuration());
                    player.seekTo((int) (dur * s.getProgress() / 1000L));
                }
            }
        });

        setContentView(root);
        Ui.applyInsets(root, false);
        Ui.applyTypeface(root, typeface);
        Ui.applyWindowBackground(this, palette);
        MediaUtil.prepare(this, uriString, path, new MediaUtil.Callback() {
            @Override public void onReady(Uri uri, String filePath, String tmpPath) {
                if (isFinishing()) return;
                cachePath = tmpPath;
                startSource(uri, filePath);
            }
            @Override public void onError(String message) {
                if (isFinishing()) return;
                statusView.setText(message);
                if (playPause != null) playPause.setEnabled(false);
            }
        });
    }

    private void startSource(Uri uri, String path) {
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            if (uri != null) player.setDataSource(this, uri);
            else player.setDataSource(path);
            player.setOnPreparedListener(mp -> {
                if (isFinishing()) return;
                prepared = true;
                playing = true;
                seekBar.setEnabled(true);
                seekBar.setMax(1000);
                mp.start();
                statusView.setText("正在播放");
                playPause.setEnabled(true);
                playPause.setText("暂停");
                handler.removeCallbacks(progressTask);
                handler.post(progressTask);
            });
            player.setOnCompletionListener(mp -> {
                playing = false;
                playPause.setText("播放");
                statusView.setText("播放完成");
            });
            player.setOnErrorListener((mp, what, extra) -> {
                playing = false;
                prepared = false;
                statusView.setText("无法播放此音频（" + what + "/" + extra + "）");
                playPause.setEnabled(false);
                return true;
            });
            player.prepareAsync();
        } catch (Throwable e) {
            statusView.setText("无法打开音频：" + e.getMessage());
            playPause.setEnabled(false);
        }
    }

    private void togglePlay() {
        if (player == null || !prepared) return;
        if (playing) {
            player.pause();
            playing = false;
            playPause.setText("播放");
            statusView.setText("已暂停");
        } else {
            player.start();
            playing = true;
            playPause.setText("暂停");
            statusView.setText("正在播放");
        }
    }

    private void updateProgress() {
        if (player == null || !prepared) return;
        try {
            int duration = player.getDuration();
            int position = player.getCurrentPosition();
            if (duration > 0) {
                seekBar.setProgress((int) (position * 1000L / duration));
                timeView.setText(formatTime(position) + " / " + formatTime(duration));
            }
        } catch (Throwable ignored) {}
    }

    private String formatTime(int ms) {
        int total = Math.max(0, ms) / 1000;
        return String.format(Locale.ROOT, "%02d:%02d", total / 60, total % 60);
    }

    private void buildLibrary() {
        LinearLayout root = vertical(palette.bg);
        root.addView(toolbar("音乐", true));
        TextView note = text("本机音频列表。点击即可播放；也可以从桌面文件快捷方式的“打开方式”选择“内置音乐播放器”。",
                12, palette.onSurfaceVariant);
        note.setPadding(0, 0, 0, Ui.dp(this, 6));
        root.addView(note);
        hintView = text("", 13, palette.onSurfaceVariant);
        hintView.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
        root.addView(hintView);
        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return tracks.size(); }
            @Override public Object getItem(int position) { return tracks.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout row = new LinearLayout(MusicActivity.this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(Ui.dp(MusicActivity.this, 14), Ui.dp(MusicActivity.this, 9),
                        Ui.dp(MusicActivity.this, 14), Ui.dp(MusicActivity.this, 9));
                Track t = tracks.get(position);
                TextView name = text(t.title, 15, palette.onSurface);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(name);
                TextView sub = text(t.artist == null || t.artist.isEmpty() ? "未知艺术家" : t.artist,
                        12, palette.onSurfaceVariant);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(sub);
                return row;
            }
        };
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= tracks.size()) return;
            Track t = tracks.get(position);
            Intent intent = new Intent(this, MusicActivity.class);
            intent.putExtra(EXTRA_URI, t.uri.toString());
            intent.putExtra(EXTRA_TITLE, t.title);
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
            requestPermissions(new String[]{permission}, REQ_AUDIO);
            hintView.setText("需要授予读取音频权限后显示本机音乐");
        } else {
            loadLibrary();
        }
    }

    private String neededPermission() {
        return Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_AUDIO) return;
        if (grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadLibrary();
        } else {
            hintView.setText("未授予读取音频权限；文件快捷方式的“内置音乐播放器”仍可使用");
        }
    }

    private void loadLibrary() {
        hintView.setText("正在读取本机音频…");
        new Thread(() -> {
            final List<Track> found = queryTracks();
            runOnUiThread(() -> {
                if (isFinishing()) return;
                tracks.clear();
                tracks.addAll(found);
                adapter.notifyDataSetChanged();
                hintView.setText(found.isEmpty() ? "没有找到音频文件" : ("共 " + found.size() + " 个音频"));
            });
        }, "launcher4-music-scan").start();
    }

    private List<Track> queryTracks() {
        List<Track> result = new ArrayList<>();
        try {
            String[] projection = {
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.DISPLAY_NAME
            };
            try (Cursor c = getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection, null, null, null)) {
                if (c != null) {
                    int idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
                    int titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
                    int artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
                    int nameCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME);
                    while (c.moveToNext()) {
                        long id = c.getLong(idCol);
                        String title = c.getString(titleCol);
                        String name = c.getString(nameCol);
                        if (title == null || title.trim().isEmpty()) title = name;
                        if (title == null || title.trim().isEmpty()) title = "音频";
                        Track t = new Track();
                        t.title = title;
                        t.artist = c.getString(artistCol);
                        t.uri = ContentUris.withAppendedId(
                                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
                        result.add(t);
                    }
                }
            }
        } catch (Throwable ignored) {}
        Collections.sort(result, (a, b) -> a.title.compareToIgnoreCase(b.title));
        return result;
    }

    @Override
    protected void onPause() {
        if (player != null && playing) {
            try {
                player.pause();
                playing = false;
                if (playPause != null) {
                    playPause.setText("播放");
                    statusView.setText("已暂停");
                }
            } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(progressTask);
        if (player != null) {
            try {
                player.reset();
                player.release();
            } catch (Throwable ignored) {}
            player = null;
        }
        if (cachePath != null) {
            try { new File(cachePath).delete(); } catch (Throwable ignored) {}
            cachePath = null;
        }
        super.onDestroy();
    }
}
