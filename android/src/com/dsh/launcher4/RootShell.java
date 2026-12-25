package com.dsh.launcher4;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

public class RootShell implements ShellBackend {
    @Override
    public String name() {
        return "Root";
    }

    public static boolean isAvailable() {
        Process process = null;
        try {
            process = new ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start();
            boolean done = process.waitFor(8, TimeUnit.SECONDS);
            if (!done) {
                process.destroy();
                return false;
            }
            if (process.exitValue() != 0) return false;
            String output = ShellUtil.read(process.getInputStream());
            return output.contains("uid=0");
        } catch (Throwable e) {
            if (process != null) {
                try { process.destroy(); } catch (Throwable ignored) {}
            }
            return false;
        }
    }

    @Override
    public ShellResult run(String command) {
        return run(command, null);
    }

    @Override
    public ShellResult run(String command, File stdin) {
        Process process = null;
        try {
            process = new ProcessBuilder("su", "-c", command).start();
            return runProcess(process, stdin);
        } catch (Throwable e) {
            return new ShellResult(-1, "Root 执行失败：" + e.getMessage());
        }
    }

    private ShellResult runProcess(Process process, File stdin) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        Thread tOut = new Thread(() -> readTo(process.getInputStream(), out));
        Thread tErr = new Thread(() -> readTo(process.getErrorStream(), err));
        tOut.start();
        tErr.start();
        try {
            if (stdin != null) {
                try (java.io.OutputStream os = process.getOutputStream()) {
                    ShellUtil.copy(stdin, os);
                }
            } else {
                try { process.getOutputStream().close(); } catch (Throwable ignored) {}
            }
            boolean done = process.waitFor(300, TimeUnit.SECONDS);
            if (!done) process.destroy();
            try { tOut.join(5000); tErr.join(5000); } catch (InterruptedException ignored) {}
            return new ShellResult(done ? process.exitValue() : -1,
                    ShellUtil.join(out.toString("UTF-8"), err.toString("UTF-8")));
        } catch (Throwable e) {
            try { process.destroy(); } catch (Throwable ignored) {}
            return new ShellResult(-1, ShellUtil.join(out.toString(), e.getMessage()));
        }
    }

    private static void readTo(InputStream in, ByteArrayOutputStream out) {
        if (in == null) return;
        try (InputStream src = in) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = src.read(buf)) > 0) out.write(buf, 0, n);
        } catch (Throwable ignored) {
        }
    }
}
