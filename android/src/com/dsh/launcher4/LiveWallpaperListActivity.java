package com.dsh.launcher4;

import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.graphics.Typeface;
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

/** Lists third-party live wallpapers (WallpaperService), including apps like 兽耳助手. */
public class LiveWallpaperListActivity extends BaseActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout content = vertical(palette.bg);
        content.addView(toolbar("动态壁纸", true));

        LinearLayout intro = card();
        intro.addView(text("只要应用向系统注册了动态壁纸（WallpaperService），就会出现在这里。"
                + "选中后会打开系统预览，确认后 Launcher4 的透明桌面会直接显示该壁纸；"
                + "壁纸自己的交互、动画和声音由该应用负责。", 13, palette.onSurfaceVariant));
        content.addView(intro);

        List<ResolveInfo> services = new ArrayList<>();
        try {
            Intent intent = new Intent("android.service.wallpaper.WallpaperService");
            services = getPackageManager().queryIntentServices(intent, 0);
        } catch (Throwable ignored) {
        }
        Collections.sort(services, (a, b) -> {
            CharSequence la = a.serviceInfo == null ? "" : a.serviceInfo.loadLabel(getPackageManager());
            CharSequence lb = b.serviceInfo == null ? "" : b.serviceInfo.loadLabel(getPackageManager());
            return String.valueOf(la).compareToIgnoreCase(String.valueOf(lb));
        });

        if (services.isEmpty()) {
            LinearLayout card = card();
            card.addView(text("没有找到动态壁纸应用。兽耳助手等应用需要在应用内开启“同步到桌面/动态壁纸”。",
                    13, palette.onSurfaceVariant));
            content.addView(card);
        } else {
            for (ResolveInfo ri : services) {
                if (ri.serviceInfo == null) continue;
                content.addView(serviceRow(ri.serviceInfo));
            }
        }

        LinearLayout more = card();
        TextView sys = button("系统动态壁纸选择器", false, 18, 8);
        sys.setOnClickListener(v -> {
            try {
                config.wallpaperMode = "system";
                config.save(this);
                startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER));
            } catch (Throwable e) {
                AppUtil.toast(this, "无法打开系统动态壁纸选择器");
            }
        });
        more.addView(sys);
        content.addView(more);

        ScrollView scroll = scrollWithMaxWidth(content, 720);
        setContentView(scroll);
        Ui.applyTypeface(scroll, typeface);
        Ui.applyWindowBackground(this, palette);
    }

    private View serviceRow(ServiceInfo si) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        row.setBackground(Ui.clickable(this, palette.surface, Ui.dp(this, 20), 0x33FFFFFF));
        ImageView icon = new ImageView(this);
        int size = Ui.dp(this, 44);
        icon.setLayoutParams(new LinearLayout.LayoutParams(size + Ui.dp(this, 8), size + Ui.dp(this, 8)));
        icon.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        try {
            Drawable d = si.loadIcon(getPackageManager());
            icon.setImageDrawable(d);
        } catch (Throwable ignored) {
        }
        row.addView(icon);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(Ui.dp(this, 10), 0, 0, 0);
        TextView title = text(String.valueOf(si.loadLabel(getPackageManager())), 15, palette.onSurface);
        title.setTypeface(typeface, Typeface.BOLD);
        texts.addView(title);
        TextView sub = text(si.packageName, 11, palette.onSurfaceVariant);
        sub.setPadding(0, Ui.dp(this, 2), 0, 0);
        texts.addView(sub);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(v -> {
            try {
                config.wallpaperMode = "system";
                config.save(this);
                Intent intent = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
                intent.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                        new ComponentName(si.packageName, si.name));
                startActivity(intent);
            } catch (Throwable e) {
                AppUtil.toast(this, "该动态壁纸无法直接打开，改用系统选择器");
                try {
                    startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER));
                } catch (Throwable ignored) {
                }
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 8);
        row.setLayoutParams(lp);
        return row;
    }
}
