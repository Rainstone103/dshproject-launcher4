package com.dsh.launcher4;

public class ShellResult {
    public final int code;
    public final String output;

    public ShellResult(int code, String output) {
        this.code = code;
        this.output = output == null ? "" : output;
    }

    public boolean success() {
        return code == 0;
    }
}
