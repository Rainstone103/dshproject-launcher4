package com.dsh.launcher4;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Common application groups and filters for the AI icon-pack picker. */
public final class AppPresets {
    private AppPresets() {}
    public static final long WEEK_MS = 7L * 24L * 60L * 60L * 1000L;

    public interface Matcher {
        boolean matches(AppInfo app);
    }

    public static final class Category {
        public final String title;
        final String[] packages;
        final String[] labels;
        final boolean suManagers;

        Category(String title, String[] packages, String[] labels, boolean suManagers) {
            this.title = title;
            this.packages = packages;
            this.labels = labels;
            this.suManagers = suManagers;
        }

        public boolean matches(AppInfo app) {
            if (app == null) return false;
            String pkg = app.packageName == null ? "" : app.packageName.toLowerCase(Locale.ROOT);
            for (String p : packages) {
                if (p != null && p.toLowerCase(Locale.ROOT).equals(pkg)) return true;
            }
            String label = app.label == null ? "" : app.label.trim().toLowerCase(Locale.ROOT);
            for (String l : labels) {
                if (l != null && l.trim().toLowerCase(Locale.ROOT).equals(label)) return true;
            }
            if (suManagers) {
                String hay = pkg + " " + label;
                String[] needles = {"magisk", "kernelsu", "apatch", "supersu", "superuser",
                        "kingroot", "kingouser", "root管理器", "root管理", "root权限",
                        "超级用户", "授权管理", "su管理器", "面具"};
                for (String n : needles) if (hay.contains(n)) return true;
            }
            return false;
        }
    }

    public static Set<String> desktopKeys(Config config) {
        Set<String> keys = new LinkedHashSet<>();
        if (config == null) return keys;
        if (config.items != null) {
            for (Config.Item item : config.items) {
                if (item == null) continue;
                if ("app".equals(item.type) && item.component != null && !item.component.isEmpty()) {
                    keys.add(item.component);
                } else if ("folder".equals(item.type) && item.children != null) {
                    for (String key : item.children) {
                        if (key != null && !key.isEmpty()) keys.add(key);
                    }
                }
            }
        }
        if (config.dock != null) {
            for (String key : config.dock) {
                if (key != null && !key.isEmpty()) keys.add(key);
            }
        }
        return keys;
    }

    public static boolean isSystemApp(Context context, AppInfo app) {
        if (context == null || app == null) return false;
        try {
            ApplicationInfo ai = context.getPackageManager().getApplicationInfo(app.packageName, 0);
            int flags = ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
            return (ai.flags & flags) != 0;
        } catch (Throwable e) {
            return false;
        }
    }

    public static boolean isRecent(AppInfo app) {
        if (app == null) return false;
        long t = Math.max(app.firstInstallTime, app.lastUpdateTime);
        return t > 0 && System.currentTimeMillis() - t <= WEEK_MS;
    }

    public static List<Category> categories() {
        List<Category> list = new ArrayList<>();
        list.add(new Category("社交：微信 / QQ / 钉钉 / 企业微信",
                new String[]{"com.tencent.mm", "com.tencent.mobileqq", "com.alibaba.android.rimet",
                        "com.tencent.wework", "com.tencent.tim"},
                new String[]{"微信", "QQ", "钉钉", "企业微信"}, false));
        list.add(new Category("视频：B站 / 抖音 / YouTube / 快手",
                new String[]{"tv.danmaku.bili", "com.bilibili.app.in", "com.ss.android.ugc.aweme",
                        "com.ss.android.ugc.aweme.lite", "com.google.android.youtube",
                        "com.smile.gifmaker", "com.kuaishou.nebula"},
                new String[]{"哔哩哔哩", "B站", "抖音", "YouTube", "快手"}, false));
        list.add(new Category("影音：腾讯视频 / 爱奇艺 / Disney+",
                new String[]{"com.tencent.qqlive", "com.qiyi.video", "com.qiyi.video.lite",
                        "com.disney.disneyplus"},
                new String[]{"腾讯视频", "爱奇艺", "Disney+", "Disney"}, false));
        list.add(new Category("音乐：QQ音乐 / 网易云音乐 / 汽水音乐 / 酷狗音乐",
                new String[]{"com.tencent.qqmusic", "com.netease.cloudmusic", "com.luna.music",
                        "com.kugou.android", "com.kugou.android.lite"},
                new String[]{"QQ音乐", "网易云音乐", "汽水音乐", "酷狗音乐"}, false));
        list.add(new Category("玩机：Shizuku / Dhizuku / MT管理器 / SU管理器 / 搞机工具箱",
                new String[]{"moe.shizuku.privileged.api", "com.rosan.dhizuku", "bin.mt.plus",
                        "com.cz.gj2x", "com.topjohnwu.magisk", "me.weishu.kernelsu",
                        "me.bmax.apatch", "eu.chainfire.supersu", "com.kingroot.kinguser",
                        "com.kingouser.com"},
                new String[]{"Shizuku", "Dhizuku", "MT管理器", "搞机工具箱", "Magisk", "KernelSU",
                        "APatch", "SuperSU", "超级用户", "授权管理", "SU管理器"}, true));
        list.add(new Category("邮箱：163邮箱 / QQ邮箱 / Gmail / 谷歌邮箱",
                new String[]{"com.netease.mail", "com.netease.mobimail", "com.tencent.androidqqmail",
                        "com.google.android.gm", "com.microsoft.office.outlook"},
                new String[]{"网易邮箱", "163邮箱", "QQ邮箱", "Gmail", "谷歌邮箱", "Outlook"}, false));
        list.add(new Category("网盘：百度网盘 / 夸克网盘 / Google Drive",
                new String[]{"com.baidu.netdisk", "com.quark.browser",
                        "com.quark.clouddriver.browser", "com.google.android.apps.docs"},
                new String[]{"百度网盘", "夸克", "夸克网盘", "Google Drive", "云端硬盘"}, false));
        list.add(new Category("论坛：小红书 / 小黑盒 / X / 百度贴吧",
                new String[]{"com.xingin.xhs", "com.max.xiaoheihe", "com.twitter.android",
                        "com.baidu.tieba"},
                new String[]{"小红书", "小黑盒", "X", "百度贴吧", "Twitter"}, false));
        list.add(new Category("AI：DSH Go / Trae手机版 / 豆包 / DeepSeek / 文心一言 / Claude / Grok / GPT / Gemini / GLM",
                new String[]{"com.deepseek.chat", "com.larus.nova", "com.baidu.newapp",
                        "com.anthropic.claude", "ai.x.grok", "com.openai.chatgpt",
                        "com.google.android.apps.bard", "com.zhipu.chatglm", "com.zhipuai",
                        "com.trae.mobile", "com.trae.app", "com.dsh.go", "com.dsh.dshgo",
                        "com.deepseek.harness", "com.deepseek.dsh"},
                new String[]{"DSH Go", "DSH", "DSHGo", "DeepSeek Harness", "Trae", "Trae手机版",
                        "豆包", "DeepSeek", "文心一言", "文小言", "Claude", "Grok", "ChatGPT",
                        "GPT", "Gemini", "智谱清言", "GLM"}, false));
        return list;
    }
}
