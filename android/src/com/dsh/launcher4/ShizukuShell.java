package com.dsh.launcher4;

import android.content.pm.PackageManager;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

public class ShizukuShell implements ShellBackend {
    @Override
    public String name() {
        return "Shizuku";
    }

    public static boolean isBinderReady() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable e) {
            return false;
        }
    }

    public static boolean hasPermission() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable e) {
            return false;
        }
    }

    public static boolean isRoot() {
        try {
            return isBinderReady() && Shizuku.getUid() == 0;
        } catch (Throwable e) {
            return false;
        }
    }

    @Override
    public ShellResult run(String command) {
        return run(command, null);
    }

    @Override
    public ShellResult run(String command, File stdin) {
        if (!isBinderReady()) return new ShellResult(-1, "Shizuku 未连接");
        if (!hasPermission()) return new ShellResult(-1, "Shizuku 未授权");
        Process process = null;
        try {
            IShizukuService service = IShizukuService.Stub.asInterface(Shizuku.getBinder());
            process = service == null ? null : new ShizukuProcess(service, command);
            if (process == null) return new ShellResult(-1, "Shizuku 服务不可用");
            return runProcess(process, stdin);
        } catch (Throwable e) {
            return new ShellResult(-1, "Shizuku 执行失败：" + e.getMessage());
        }
    }

    /** Minimal Process wrapper around a remote process, without package-private constructors. */
    private static class ShizukuProcess extends Process {
        private final IRemoteProcess remote;
        private final InputStream out;
        private final InputStream err;
        private final OutputStream in;

        ShizukuProcess(IShizukuService service, String command) throws Exception {
            this.remote = service.newProcess(
                    new String[]{"/system/bin/sh", "-c", command}, null, null);
            if (remote == null) throw new IllegalStateException("newProcess returned null");
            ParcelFileDescriptor outPfd = remote.getInputStream();
            ParcelFileDescriptor errPfd = remote.getErrorStream();
            ParcelFileDescriptor inPfd = remote.getOutputStream();
            this.out = outPfd == null ? null : new ParcelFileDescriptor.AutoCloseInputStream(outPfd);
            this.err = errPfd == null ? null : new ParcelFileDescriptor.AutoCloseInputStream(errPfd);
            this.in = inPfd == null ? null : new ParcelFileDescriptor.AutoCloseOutputStream(inPfd);
        }

        @Override public OutputStream getOutputStream() { return in; }
        @Override public InputStream getInputStream() { return out; }
        @Override public InputStream getErrorStream() { return err; }
        @Override public int waitFor() throws InterruptedException {
            try {
                return remote.waitForTimeout(300L, TimeUnit.SECONDS.name()) ? remote.exitValue() : -1;
            } catch (Throwable e) {
                throw new InterruptedException(String.valueOf(e.getMessage()));
            }
        }
        @Override public int exitValue() {
            try { return remote.exitValue(); } catch (Throwable e) { return -1; }
        }
        @Override public void destroy() {
            try { remote.destroy(); } catch (Throwable ignored) {}
            try { if (out != null) out.close(); } catch (Throwable ignored) {}
            try { if (err != null) err.close(); } catch (Throwable ignored) {}
            try { if (in != null) in.close(); } catch (Throwable ignored) {}
        }
    }

    public static ShellResult runProcess(Process process, File stdin) {
        ByteArrayOutputStream outBuf = new ByteArrayOutputStream();
        ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
        Thread tOut = new Thread(() -> readTo(process.getInputStream(), outBuf));
        Thread tErr = new Thread(() -> readTo(process.getErrorStream(), errBuf));
        tOut.start();
        tErr.start();
        try {
            if (stdin != null) {
                try (OutputStream os = process.getOutputStream()) {
                    ShellUtil.copy(stdin, os);
                }
            } else {
                try { process.getOutputStream().close(); } catch (Throwable ignored) {}
            }
            boolean finished = true;
            if (process instanceof ShizukuProcess) {
                int code = process.waitFor();
                try { tOut.join(5000); tErr.join(5000); } catch (InterruptedException ignored) {}
                String out = new String(outBuf.toByteArray(), StandardCharsets.UTF_8);
                String err = new String(errBuf.toByteArray(), StandardCharsets.UTF_8);
                return new ShellResult(code, ShellUtil.join(out, err));
            }
            Process p = process;
            try {
                finished = p.waitFor(300, TimeUnit.SECONDS);
            } catch (Throwable e) {
                finished = false;
            }
            if (!finished) {
                try { p.destroy(); } catch (Throwable ignored) {}
            }
            try { tOut.join(5000); tErr.join(5000); } catch (InterruptedException ignored) {}
            String out = new String(outBuf.toByteArray(), StandardCharsets.UTF_8);
            String err = new String(errBuf.toByteArray(), StandardCharsets.UTF_8);
            int code = finished ? p.exitValue() : -1;
            return new ShellResult(code, ShellUtil.join(out, err));
        } catch (Throwable e) {
            try { process.destroy(); } catch (Throwable ignored) {}
            String out = new String(outBuf.toByteArray(), StandardCharsets.UTF_8);
            String err = new String(errBuf.toByteArray(), StandardCharsets.UTF_8);
            return new ShellResult(-1, ShellUtil.join(out + "\n" + err, e.getMessage()));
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
