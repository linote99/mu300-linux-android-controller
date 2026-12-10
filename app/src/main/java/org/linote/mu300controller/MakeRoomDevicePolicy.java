package org.linote.mu300controller;

import java.util.Locale;

/** Device boundary for the controller's unverified, destructive userdata-resize path. */
final class MakeRoomDevicePolicy {
    private MakeRoomDevicePolicy() { }

    static boolean allows(String helperDevice, String model, String product) {
        String helper = normalize(helperDevice);
        String modelFamily = family(model), productFamily = family(product);
        if (modelFamily.isEmpty() || !modelFamily.equals(productFamily)) return false;
        if ("f50".equals(helper))
            return "f50".equals(modelFamily) || "mu300".equals(modelFamily);
        if ("u30air".equals(helper)) return "u30air".equals(modelFamily);
        return false;
    }

    static String refusal(String helperDevice, String model, String product) {
        if (isUnverifiedM3(model, product))
            return "MU5352/M3 已识别为普通安装设备，但控制器未在该机型实机验证 userdata 缩容；仅允许普通安装。";
        return "实验性 userdata 缩容只对已知 F50/MU300 或旧 U30 Air 的精确身份组合开放；未知、近似或 helper 不匹配身份均拒绝继续。";
    }

    private static String family(String value) {
        switch (normalize(value)) {
            case "f50": case "ztef50": return "f50";
            case "mu300": case "ztemu300": return "mu300";
            case "u30air": case "zteu30air": return "u30air";
            default: return "";
        }
    }

    private static boolean isUnverifiedM3(String model, String product) {
        String m = normalize(model), p = normalize(product);
        return ("mu5352".equals(m) && "mu5352".equals(p)) || m.startsWith("m3") || p.startsWith("m3");
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
