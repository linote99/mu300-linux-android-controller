package org.linote.mu300controller;

public final class MakeRoomDevicePolicySelfTest {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    public static void main(String[] args) {
        check(MakeRoomDevicePolicy.allows("f50", "ZTE F50", "F50"), "exact legacy F50 identity is eligible");
        check(MakeRoomDevicePolicy.allows("f50", "ZTE MU300", "MU300"), "exact MU300 identity is eligible");
        check(MakeRoomDevicePolicy.allows("u30air", "U30 Air", "U30_Air"), "exact legacy U30 Air identity is eligible");
        check(!MakeRoomDevicePolicy.allows("f50", "NotF50", "F50"), "substring lookalike is rejected");
        check(!MakeRoomDevicePolicy.allows("f50", "F50-Pro", "F50"), "model variant is rejected");
        check(!MakeRoomDevicePolicy.allows("f50", "ZTE F50", "MU300"), "mixed F50/MU300 fields are rejected");
        check(!MakeRoomDevicePolicy.allows("f50", "ZTE F50", ""), "one matching field is insufficient");
        check(!MakeRoomDevicePolicy.allows("u30air", "MU5352", "MU5352"), "new MU5352 identity cannot enter userdata shrink");
        check(!MakeRoomDevicePolicy.allows("u30air", "M3 Pro", "M3"), "unverified M3 aliases cannot enter userdata shrink");
        check(!MakeRoomDevicePolicy.allows("v50", "V50", "MU3351"), "unknown helper classification is rejected");
        check(!MakeRoomDevicePolicy.allows("u30air", "", ""), "missing raw identity fails closed");
        check(MakeRoomDevicePolicy.refusal("u30air", "MU5352", "MU5352").contains("仅允许普通安装"),
                "blocked new identity explains normal-install-only policy");
        System.out.println("MakeRoomDevicePolicySelfTest: all checks passed.");
    }
}
