package org.linote.mu300controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The internal disk of the target: which one it is, its block size, and what identifies the unit (issue #396). */
public final class InternalDiskSelfTest {

    private static void ok(boolean b, String m) { if (!b) throw new AssertionError(m); }
    private static void failsWith(Runnable r, String m) {
        try { r.run(); } catch (RuntimeException expected) { return; }
        throw new AssertionError(m);
    }

    public static void main(String[] args) throws Exception {
        InternalDisk emmc = InternalDisk.of("mmcblk0", "512");
        ok(emmc.blockBytes() == 512 && emmc.headSectors() == 34 && emmc.tailSectors() == 33,
                "an eMMC keeps the 34/33 sector table bounds");
        ok("mmcblk0p".equals(emmc.partitionPrefix()), "eMMC partitions are named mmcblk0pN");
        ok("/dev/block/mmcblk0".equals(emmc.devicePath()), "eMMC device path");
        ok(emmc.headBytes() == 34 * 512 && emmc.tailBytes() == 33 * 512, "dump length in bytes");

        InternalDisk ufs = InternalDisk.of("sda", "4096");
        ok(ufs.blockBytes() == 4096 && ufs.headSectors() == 48 && ufs.tailSectors() == 40,
                "a 4096-byte-block disk takes the first 48 and last 40 sectors of 512 bytes");
        ok("sda".equals(ufs.partitionPrefix()), "UFS partitions are named sdaN");
        ok("/dev/block/sda".equals(ufs.devicePath()), "UFS device path");
        ok(ufs.headBytes() == 48 * 512 && ufs.tailBytes() == 40 * 512, "4K dump length in bytes");

        // an unreadable block size falls back to 512 as upstream does, and the GPT dump has to confirm it later
        ok(InternalDisk.of("mmcblk0", "").blockBytes() == 512, "a missing logical_block_size reads as 512");
        ok(InternalDisk.of("sda", "512").headSectors() == 34, "a 512-byte UFS keeps 34/33");

        // fail closed: nothing here may silently become "mmcblk0" when the device did not say
        failsWith(() -> InternalDisk.of("", "512"), "a disk that was not found is refused");
        failsWith(() -> InternalDisk.of(null, "512"), "a null disk name is refused");
        failsWith(() -> InternalDisk.of("loop0", "512"), "a loop device is not an internal disk");
        failsWith(() -> InternalDisk.of("mmcblk0p12", "512"), "a partition is not a disk");
        failsWith(() -> InternalDisk.of("sda", "1024"), "an unexpected logical block size is refused");
        failsWith(() -> InternalDisk.of("sda", "4096x"), "a non-numeric logical block size is refused");

        // the userdata partition has to sit on the disk that was probed
        ok(emmc.acceptsNode("mmcblk0p12"), "eMMC userdata node accepted");
        ok(!emmc.acceptsNode("sda2"), "a UFS node is not the probed eMMC");
        ok(!emmc.acceptsNode("mmcblk1p12"), "another eMMC index is not the probed disk");
        ok(ufs.acceptsNode("sda2"), "UFS userdata node accepted");
        ok(!ufs.acceptsNode("mmcblk0p12"), "an eMMC node is not the probed UFS");
        ok(!ufs.acceptsNode("sdab2"), "a UFS node needs a partition number");

        // the probe mirrors upstream: misc says which disk, sysfs says the block size
        String script = InternalDisk.probeScript();
        ok(script.contains("/dev/block/by-name/misc"), "the probe asks where misc lives");
        ok(script.contains("class/block/"), "the probe walks to the parent disk");
        ok(script.contains("queue/logical_block_size"), "the probe reads the logical block size");
        ok(!script.contains("rm -"), "the probe writes nothing");

        // identity: an eMMC CID, or a UFS unit's manufacturer and serial hashed to the same 32 hex digits
        String cid = "0123456789abcdef0123456789abcdef";
        ok(cid.equals(emmc.identityCid("mmcblk0p12", cid, "")), "an eMMC keeps its 128-bit CID");
        String ufsHash = ufs.identityCid("sda2", "", "VendorX:123456789");
        ok(ufsHash.matches("[0-9a-f]{32}"), "a UFS identity is 32 hex digits like an eMMC CID");
        ok(ufsHash.equals(sha32("ufs:VendorX:123456789")), "the UFS identity is sha256(\"ufs:manufacturer:serial\")[:32]");
        failsWith(() -> ufs.identityCid("sda2", "", ":"), "a UFS without descriptors is refused");
        failsWith(() -> ufs.identityCid("sda2", "", "VendorX"), "a UFS without a serial number is refused");
        failsWith(() -> emmc.identityCid("mmcblk0p12", "zzz", ""), "a malformed eMMC CID is refused");
        failsWith(() -> emmc.identityCid("mmcblk0p12", "", ""), "a device with no identity at all is refused");
        failsWith(() -> ufs.identityCid("mmcblk0p12", "", "VendorX:1"), "an eMMC node with UFS descriptors is refused");

        System.out.println("InternalDiskSelfTest: all checks passed (no USB or device access).");
    }

    private static String sha32(String s) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder b = new StringBuilder();
        for (byte x : d) b.append(String.format(Locale.ROOT, "%02x", x & 255));
        return b.substring(0, 32);
    }
}
