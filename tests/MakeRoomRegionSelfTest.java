package org.linote.mu300controller;

import java.util.HashMap;
import java.util.Map;

/** make-room region bounds per disk, and the resume transaction's tie to one specific disk. */
public final class MakeRoomRegionSelfTest {
    private static final long DISK = 122159104L;   // 512-byte sectors, as sysfs counts
    private static final long FIRST = 12275712L;   // userdata start, 512-byte sectors
    private static final long UD_START = 10000L;   // for the transaction fixtures below

    private static void ok(boolean b, String m) { if (!b) throw new AssertionError(m); }
    private static void failsWith(Runnable r, String m) {
        try { r.run(); } catch (RuntimeException expected) { return; }
        throw new AssertionError(m);
    }

    /** upstream tools/storage.sh: the region ends at ((disk - GPT_TAIL - 1) / 4096 - 1) * 4096 */
    private static long upstreamRegionEnd(long gptTailSectors) {
        return ((DISK - gptTailSectors - 1) / 4096 - 1) * 4096;
    }

    public static void main(String[] args) {
        InternalDisk emmc = InternalDisk.of("mmcblk0", "512");
        InternalDisk ufs = InternalDisk.of("sda", "4096");

        // an eMMC keeps exactly what the 0.4.0 build computed
        MakeRoomProtocol.Split e4 = MakeRoomProtocol.split("4", DISK, FIRST, DISK - 34, "openwrt", emmc);
        ok(e4.regionEnd == upstreamRegionEnd(33), "eMMC region end follows its 33-sector backup GPT");
        ok(e4.regionEnd == 122150912L, "eMMC region end keeps its exact value");
        ok(e4.regionSectors % 4096 == 0, "the region stays on the upstream 2 MiB grid");
        ok(e4.userdataSectors >= 4L * 1024 * 1024 * 1024 / 512, "Android keeps at least 4 GiB");

        // the same request on a 4096-byte-block disk must respect that disk's 40-sector backup GPT
        MakeRoomProtocol.Split u4 = MakeRoomProtocol.split("4", DISK, FIRST, DISK - 41, "openwrt", ufs);
        ok(u4.regionEnd == upstreamRegionEnd(40), "a 4K disk's region end uses its 40-sector backup GPT");
        ok(u4.regionEnd <= DISK - 41, "a 4K disk's region never reaches its backup GPT");
        ok((u4.newUserdataEnd + 1) % 8 == 0, "a 4K disk's new userdata end is the last sector of a logical block");
        ok(u4.newUserdataEnd < u4.regionStart, "the region starts after the shrunk userdata");
        ok(u4.regionEnd == e4.regionEnd, "both disks land on the same 2 MiB grid here");

        // a usable end that is fine for one disk can sit inside the other disk's backup GPT
        failsWith(() -> MakeRoomProtocol.split("4", DISK, FIRST, DISK - 34, "openwrt", ufs),
                "a 4K disk refuses a usable end that reaches into its backup GPT");
        MakeRoomProtocol.split("4", DISK, FIRST, DISK - 41, "openwrt", emmc);

        // a disk whose size is not a whole logical block cannot be resized at all
        failsWith(() -> MakeRoomProtocol.split("4", DISK + 1, FIRST, DISK + 1 - 41, "openwrt", ufs),
                "a sector count that is not a whole 4K block is refused");
        failsWith(() -> MakeRoomProtocol.split("4", DISK - 3, FIRST, DISK - 44, "openwrt", ufs),
                "an odd sector count is refused for a 4K disk");

        // the transaction is bound to the disk it was prepared on
        Map<String, String> tx = transaction(emmc);
        Map<String, String> f = deviceFacts(emmc);
        byte[] marker = MakeRoomProtocol.marker("0123456789abcdef0123456789abcdef");
        MakeRoomProtocol.validate(tx, facts(f, emmc), marker, new byte[2048], "abc123", "0.5.0");

        Map<String, String> movedDisk = new HashMap<>(tx); movedDisk.put("disk_name", "sda");
        failsWith(() -> MakeRoomProtocol.validate(movedDisk, facts(f, emmc), marker, new byte[2048], "abc123", "0.5.0"),
                "a transaction bound to another disk refuses resume");
        Map<String, String> movedLbs = new HashMap<>(tx); movedLbs.put("block_bytes", "4096");
        failsWith(() -> MakeRoomProtocol.validate(movedLbs, facts(f, emmc), marker, new byte[2048], "abc123", "0.5.0"),
                "a transaction bound to another block size refuses resume");
        Map<String, String> movedTail = new HashMap<>(tx); movedTail.put("gpt_tail", "40");
        failsWith(() -> MakeRoomProtocol.validate(movedTail, facts(f, emmc), marker, new byte[2048], "abc123", "0.5.0"),
                "a transaction bound to another backup GPT size refuses resume");
        failsWith(() -> MakeRoomProtocol.validate(tx, facts(f, ufs), marker, new byte[2048], "abc123", "0.5.0"),
                "resuming an eMMC transaction with a UFS device refuses");
        Map<String, String> noBounds = new HashMap<>(tx); noBounds.remove("gpt_tail");
        failsWith(() -> MakeRoomProtocol.validate(noBounds, facts(f, emmc), marker, new byte[2048], "abc123", "0.5.0"),
                "a transaction without GPT bounds refuses resume");

        System.out.println("MakeRoomRegionSelfTest: all checks passed (no USB or device access).");
    }

    private static Map<String, String> transaction(InternalDisk d) {
        Map<String, String> r = new HashMap<>();
        r.put("state", "prepared"); r.put("serial", "serial1"); r.put("slot", "a");
        r.put("cid", "0123456789abcdef0123456789abcdef"); r.put("node", d.partitionPrefix() + "12");
        r.put("start", Long.toString(UD_START)); r.put("disk", Long.toString(DISK));
        r.put("disk_name", d.name()); r.put("block_bytes", Integer.toString(d.blockBytes()));
        r.put("gpt_head", Integer.toString(d.headSectors())); r.put("gpt_tail", Integer.toString(d.tailSectors()));
        r.put("target", Long.toString(101482496L)); r.put("need", Long.toString(8388608L));
        r.put("usable_end", Long.toString(122155070L)); r.put("region_start", "113762304");
        r.put("region_end", "122150912"); r.put("gpt_first", Long.toString(UD_START));
        r.put("gpt_end", "101492495"); r.put("system", "openwrt");
        r.put("token", "0123456789abcdef0123456789abcdef"); r.put("identity", "abc123");
        r.put("controller_version", "0.5.0");
        return r;
    }

    private static Map<String, String> deviceFacts(InternalDisk d) {
        Map<String, String> v = new HashMap<>();
        v.put("serial", "serial1"); v.put("slot", "a"); v.put("cid", "0123456789abcdef0123456789abcdef");
        v.put("node", d.partitionPrefix() + "12"); v.put("start", Long.toString(UD_START));
        v.put("disk", Long.toString(DISK));
        return v;
    }

    private static MakeRoomProtocol.Facts facts(Map<String, String> v, InternalDisk d) {
        return new MakeRoomProtocol.Facts(v, 101482496L, DISK, UD_START, 101492495L, 122155070L,
                113762304L, 122150912L, d);
    }
}
