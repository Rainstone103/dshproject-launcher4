package com.dsh.launcher4;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class Installer {
    public static class ObbInfo {
        public File file;
        public String relative;
    }

    public static class Plan {
        public File source;
        public File workDir;
        public List<File> apks = new ArrayList<>();
        public List<ObbInfo> obbs = new ArrayList<>();
        public String packageName;
        public String versionName;
        public long versionCode;
        public long totalSize;
        public String displayName;
    }

    public static class Outcome {
        public boolean success;
        public String message;
    }

    private Installer() {}

    public static Plan prepare(Context context, File file) throws Exception {
        if (file == null || !file.isFile()) throw new IllegalStateException("找不到安装包");
        Plan plan = new Plan();
        plan.source = file;
        plan.displayName = file.getName();
        String lower = file.getName().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".apk")) {
            plan.apks.add(file);
        } else {
            File work = new File(DataStore.root(context), "install-cache/work-" + System.currentTimeMillis());
            DataStore.ensure(work);
            plan.workDir = work;
            try (ZipFile zip = new ZipFile(file)) {
                int apkIndex = 0;
                int obbIndex = 0;
                List<String> obbEntryPaths = new ArrayList<>();
                List<File> obbFiles = new ArrayList<>();
                java.util.Enumeration<? extends ZipEntry> en = zip.entries();
                while (en.hasMoreElements()) {
                    ZipEntry entry = en.nextElement();
                    if (entry.isDirectory()) continue;
                    String name = entry.getName().replace('\\', '/');
                    String low = name.toLowerCase(Locale.ROOT);
                    if (low.endsWith(".apk")) {
                        String base = ShellUtil.sanitizeFileName(new File(name).getName());
                        if (isWrongAbi(base)) {
                            continue;
                        }
                        File target = new File(work, "apk-" + (apkIndex++) + "-" + base);
                        if (!DataStore.copy(zip.getInputStream(entry), target)) {
                            throw new IllegalStateException("无法解压 " + name);
                        }
                        plan.apks.add(target);
                    } else if (low.endsWith(".obb")) {
                        String base = ShellUtil.sanitizeFileName(new File(name).getName());
                        File target = new File(work, "obb-" + (obbIndex++) + "-" + base);
                        if (!DataStore.copy(zip.getInputStream(entry), target)) {
                            throw new IllegalStateException("无法解压 " + name);
                        }
                        obbEntryPaths.add(name);
                        obbFiles.add(target);
                    }
                }
                if (plan.apks.isEmpty()) throw new IllegalStateException("压缩包里没有 APK");
                inspectApks(context, plan);
                for (int i = 0; i < obbFiles.size(); i++) {
                    String entryName = obbEntryPaths.get(i);
                    ObbInfo obb = new ObbInfo();
                    obb.file = obbFiles.get(i);
                    String rel = null;
                    String pkg = null;
                    String marker = "/obb/";
                    int idx = entryName.indexOf(marker);
                    if (idx >= 0) {
                        String rest = entryName.substring(idx + marker.length());
                        int slash = rest.indexOf('/');
                        if (slash > 0) {
                            pkg = rest.substring(0, slash);
                            rel = rest.substring(slash + 1);
                        }
                    }
                    if (rel == null || rel.isEmpty()) {
                        rel = new File(entryName).getName();
                    }
                    if (pkg != null && plan.packageName != null && !pkg.equals(plan.packageName)) {
                        // Never write OBB into another app's directory.
                        continue;
                    }
                    rel = rel.replace('\\', '/');
                    while (rel.startsWith("/")) rel = rel.substring(1);
                    if (rel.contains("..") || rel.isEmpty()) continue;
                    obb.relative = rel;
                    plan.obbs.add(obb);
                }
            } catch (Throwable e) {
                DataStore.deleteRecursive(work);
                plan.workDir = null;
                if (e instanceof IllegalStateException) throw (IllegalStateException) e;
                throw new IllegalStateException("读取压缩包失败：" + e.getMessage());
            }
        }
        if (plan.apks.isEmpty()) throw new IllegalStateException("没有可安装的 APK");
        inspectApks(context, plan);
        for (File apk : plan.apks) plan.totalSize += apk.length();
        if (plan.totalSize <= 0) throw new IllegalStateException("安装包为空");
        return plan;
    }

    private static void inspectApks(Context context, Plan plan) {
        PackageManager pm = context.getPackageManager();
        String pkg = null;
        String versionName = null;
        long versionCode = 0;
        PackageInfo best = null;
        for (File apk : plan.apks) {
            PackageInfo info = null;
            try {
                info = pm.getPackageArchiveInfo(apk.getAbsolutePath(), 0);
            } catch (Throwable ignored) {
            }
            if (info == null) continue;
            if (pkg == null) pkg = info.packageName;
            if (info.packageName != null && !info.packageName.equals(pkg)) {
                throw new IllegalStateException("压缩包里包含多个包：" + pkg + " / " + info.packageName);
            }
            if (best == null || apk.getName().contains("base")) {
                best = info;
            }
        }
        if (best != null) {
            versionName = best.versionName;
            versionCode = Build.VERSION.SDK_INT >= 28 ? best.getLongVersionCode() : best.versionCode;
            if (pkg == null) pkg = best.packageName;
        }
        if (pkg == null) throw new IllegalStateException("无法识别 APK 包名");
        plan.packageName = pkg;
        plan.versionName = versionName == null ? "" : versionName;
        plan.versionCode = versionCode;
    }

    private static boolean isWrongAbi(String apkName) {
        String n = apkName.toLowerCase(Locale.ROOT);
        String[] abis = Build.SUPPORTED_ABIS;
        String[] tokens = {"arm64_v8a", "armeabi_v7a", "armeabi", "x86_64", "x86", "mips64", "mips"};
        String[] normalized = {"arm64-v8a", "armeabi-v7a", "armeabi", "x86_64", "x86", "mips64", "mips"};
        for (int i = 0; i < tokens.length; i++) {
            if (!n.contains(tokens[i]) && !n.contains(normalized[i])) continue;
            for (String abi : abis) {
                if (abi.equalsIgnoreCase(normalized[i])) return false;
            }
            return true;
        }
        return false;
    }

    public static Outcome install(Context context, Plan plan, ShellBackend backend, boolean allowDowngrade) {
        Outcome outcome = new Outcome();
        if (plan == null || plan.apks.isEmpty()) {
            outcome.message = "没有待安装的 APK";
            return outcome;
        }
        if (backend == null) {
            outcome.message = "没有可用的 Shizuku 或 Root 权限";
            return outcome;
        }
        int session = -1;
        try {
            String create = "pm install-create -r" + (allowDowngrade ? " -d" : "")
                    + " -S " + plan.totalSize;
            ShellResult created = backend.run(create);
            if (!created.success()) {
                outcome.message = "安装会话创建失败：\n" + created.output;
                return outcome;
            }
            session = parseSession(created.output);
            if (session < 0) {
                outcome.message = "无法解析安装会话：\n" + created.output;
                return outcome;
            }
            int index = 0;
            for (File apk : plan.apks) {
                String name = "apk-" + (index++) + ".apk";
                String write = "pm install-write -S " + apk.length() + " " + session + " " + name + " -";
                ShellResult wr = backend.run(write, apk);
                if (!wr.success()) {
                    backend.run("pm install-abandon " + session);
                    outcome.message = "写入 APK 失败（" + apk.getName() + "）：\n" + wr.output;
                    return outcome;
                }
            }
            ShellResult commit = backend.run("pm install-commit " + session);
            boolean commitOk = commit.success() && !commit.output.toLowerCase(Locale.ROOT).contains("failure");
            if (!commitOk) {
                backend.run("pm install-abandon " + session);
                outcome.message = "提交安装失败：\n" + commit.output;
                return outcome;
            }
            session = -1;
            StringBuilder msg = new StringBuilder();
            msg.append("安装 / 更新成功：").append(plan.packageName);
            if (!plan.versionName.isEmpty()) msg.append(" ").append(plan.versionName);
            msg.append("\n已使用 -r 保留应用数据");
            if (allowDowngrade) msg.append("（允许降级）");
            if (!plan.obbs.isEmpty()) {
                List<String> warnings = new ArrayList<>();
                for (ObbInfo obb : plan.obbs) {
                    String dir = "/sdcard/Android/obb/" + plan.packageName + "/"
                            + parentOf(obb.relative);
                    ShellResult mk = backend.run("mkdir -p " + ShellUtil.quote(dir));
                    if (!mk.success()) {
                        warnings.add("无法创建 OBB 目录：" + mk.output);
                        continue;
                    }
                    String target = "/sdcard/Android/obb/" + plan.packageName + "/" + obb.relative;
                    ShellResult cp = backend.run("cat > " + ShellUtil.quote(target) + " && chmod 644 "
                            + ShellUtil.quote(target), obb.file);
                    if (!cp.success()) warnings.add("OBB 写入失败：" + target + " " + cp.output);
                }
                if (!warnings.isEmpty()) {
                    msg.append("\nOBB 数据有警告：");
                    for (String w : warnings) msg.append("\n- ").append(w);
                } else {
                    msg.append("\nOBB 数据已复制");
                }
            }
            outcome.success = true;
            outcome.message = msg.toString();
        } catch (Throwable e) {
            if (session >= 0) {
                try { backend.run("pm install-abandon " + session); } catch (Throwable ignored) {}
            }
            outcome.message = "安装失败：" + e.getMessage();
        }
        return outcome;
    }

    private static String parentOf(String relative) {
        int slash = relative.lastIndexOf('/');
        return slash < 0 ? "" : relative.substring(0, slash);
    }

    private static int parseSession(String output) {
        if (output == null) return -1;
        Matcher m = Pattern.compile("\\[(\\d+)\\]").matcher(output);
        int last = -1;
        while (m.find()) {
            try { last = Integer.parseInt(m.group(1)); } catch (Throwable ignored) {}
        }
        return last;
    }

    public static void cleanup(Plan plan) {
        if (plan == null) return;
        if (plan.workDir != null) DataStore.deleteRecursive(plan.workDir);
    }

    /** Sorts APKs so the base usually comes first; package manager does not require it. */
    public static List<File> orderedApks(Plan plan) {
        List<File> list = new ArrayList<>(plan.apks);
        list.sort((a, b) -> {
            boolean ab = a.getName().toLowerCase(Locale.ROOT).contains("base");
            boolean bb = b.getName().toLowerCase(Locale.ROOT).contains("base");
            if (ab == bb) return 0;
            return ab ? -1 : 1;
        });
        return list;
    }
}
