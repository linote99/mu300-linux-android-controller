package org.linote.mu300controller;

import java.util.List;

/** Resolves and invokes only su executables at the fixed absolute paths used by the installer. */
final class AdbRoot {
    private static final String[] PATHS = {
            "/debug_ramdisk/su", "/sbin/su", "/system/xbin/su", "/system/bin/su"
    };
    private AdbRoot() { }

    /** Probe only fixed absolute locations; never resolve a PATH entry such as bare "su". */
    static String probeScript() {
        return "for p in /debug_ramdisk/su /sbin/su /system/xbin/su /system/bin/su; do "
                + "[ -x \"$p\" ] && { printf '%s\\n' \"$p\"; exit 0; }; "
                + "done; exit 1";
    }

    /** Returns null unless the probe output contains an exact allow-listed absolute path. */
    static String parsePath(List<String> lines) {
        if (lines != null) for (String raw : lines) {
            if (raw == null) continue;
            String candidate = raw.trim();
            if (allowedPath(candidate)) return candidate;
        }
        return null;
    }

    static String command(String suPath, String command) {
        String path = suPath == null ? "" : suPath.trim();
        if (!allowedPath(path))
            throw new IllegalArgumentException("目标 su 路径不在允许列表中");
        if (command == null || command.isEmpty()) throw new IllegalArgumentException("root 命令为空");
        return quote(path) + " -c " + quote(command);
    }

    private static boolean allowedPath(String candidate) {
        for (String path : PATHS) if (path.equals(candidate)) return true;
        return false;
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }
}
