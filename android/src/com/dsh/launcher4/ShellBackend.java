package com.dsh.launcher4;

import java.io.File;

public interface ShellBackend {
    String name();
    ShellResult run(String command);
    ShellResult run(String command, File stdin);
}
