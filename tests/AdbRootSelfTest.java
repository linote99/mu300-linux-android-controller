package org.linote.mu300controller;

import java.util.Arrays;
import java.util.Collections;

public final class AdbRootSelfTest {
    public static void main(String[] args) {
        check("/debug_ramdisk/su".equals(AdbRoot.parsePath(Collections.singletonList("/debug_ramdisk/su"))),
                "first upstream fallback path");
        check("/system/bin/su".equals(AdbRoot.parsePath(Collections.singletonList("/system/bin/su"))),
                "last upstream fallback path");
        check(AdbRoot.parsePath(Collections.singletonList("su")) == null,
                "bare PATH-resolved su is not trusted");
        check(AdbRoot.parsePath(Arrays.asList("permission denied", "/tmp/attacker/su")) == null,
                "probe errors and unknown executable paths fail closed");
        check(AdbRoot.parsePath(Collections.<String>emptyList()) == null,
                "empty probe output fails closed");
        check(!AdbRoot.probeScript().contains("command -v su")
                        && AdbRoot.probeScript().contains("[ -x \"$p\" ]"),
                "probe checks only fixed absolute executable paths");
        check("'/system/bin/su' -c 'id -u'".equals(AdbRoot.command("/system/bin/su", "id -u")),
                "absolute su path is safely quoted");
        String quoted = AdbRoot.command("/system/bin/su", "echo 'ok'");
        check(quoted.startsWith("'/system/bin/su' -c ") && quoted.contains("'\\''") && quoted.endsWith("'"),
                "root command arguments are shell-quoted");
        rejects("su", "id -u", "bare PATH command is rejected");
        rejects("/tmp/attacker/su", "id -u", "untrusted su path is rejected");
        System.out.println("AdbRootSelfTest: all checks passed.");
    }

    private static void rejects(String path, String command, String label) {
        try {
            AdbRoot.command(path, command);
            throw new AssertionError(label);
        } catch (IllegalArgumentException expected) { }
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
