package org.linote.mu300controller;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;

/** 4096-byte logical block (UFS, upstream issue #396) geometry, ported from tools/resize-last-partition.py. */
public final class DiskGeometrySelfTest {
    private static final int SEC = 512, N = 128, ES = 128;
    private static final long DISK = 122159104L; // 512-byte sectors (sysfs), whole 4096-byte blocks

    private static void ok(boolean b, String m) { if (!b) throw new AssertionError(m); }
    private static void failsWith(Runnable r, String m) {
        try { r.run(); } catch (RuntimeException expected) { return; }
        throw new AssertionError(m);
    }
    private static long crc(byte[] b, int off, int n) { CRC32 c = new CRC32(); c.update(b, off, n); return c.getValue(); }
    private static void u32(byte[] b, int o, long v) { ByteBuffer.wrap(b, o, 4).order(ByteOrder.LITTLE_ENDIAN).putInt((int) v); }
    private static void u64(byte[] b, int o, long v) { ByteBuffer.wrap(b, o, 8).order(ByteOrder.LITTLE_ENDIAN).putLong(v); }

    private static void header(byte[] b, int off, int lbs, long cur, long bak, long first, long last, long entLba, long ecrc) {
        byte[] sig = "EFI PART".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(sig, 0, b, off, 8);
        u32(b, off + 8, 0x10000); u32(b, off + 12, 92); u32(b, off + 16, 0);
        u64(b, off + 24, cur); u64(b, off + 32, bak); u64(b, off + 40, first); u64(b, off + 48, last);
        Arrays.fill(b, off + 56, off + 72, (byte) 0x77); u64(b, off + 72, entLba);
        u32(b, off + 80, N); u32(b, off + 84, ES); u32(b, off + 88, ecrc);
        u32(b, off + 16, 0); u32(b, off + 16, crc(b, off, 92));
    }

    /** one GPT entry; first/last are LBAs of the disk's own block size */
    private static void entry(byte[] a, int i, String name, long firstLba, long lastLba) {
        int o = i * ES;
        Arrays.fill(a, o, o + 16, (byte) (i + 1));
        Arrays.fill(a, o + 16, o + 32, (byte) (0x50 + i));
        u64(a, o + 32, firstLba); u64(a, o + 40, lastLba);
        byte[] n = (name + "\0").getBytes(StandardCharsets.UTF_16LE);
        System.arraycopy(n, 0, a, o + 56, n.length);
    }

    /** head+tail dump of a disk whose logical block size is lbs, exactly as upstream takes it. */
    private static byte[][] dump(long lbs) {
        int k = (int) (lbs / SEC);
        int headSectors = (lbs == 4096) ? 48 : 34, tailSectors = (lbs == 4096) ? 40 : 33;
        long diskLbas = DISK / k;
        long entryBlocks = (N * ES) / lbs;              // 4 blocks on 4096, 8 sectors on 512
        long first = (long) headSectors / k;             // first usable LBA
        long last = diskLbas - 1 - entryBlocks - 1;      // last usable LBA (backup table sits after it)
        byte[] entries = new byte[N * ES];
        entry(entries, 0, "system", 2048 / k, 4095 / k);
        entry(entries, 1, "misc", 4096 / k, 8191 / k);
        entry(entries, 2, "userdata", 12275712 / k, last);
        long ecrc = crc(entries, 0, entries.length);
        byte[] head = new byte[headSectors * SEC], tail = new byte[tailSectors * SEC];
        header(head, (int) lbs, (int) lbs, 1, diskLbas - 1, first, last, 2, ecrc);
        System.arraycopy(entries, 0, head, 2 * (int) lbs, entries.length);
        System.arraycopy(entries, 0, tail, tail.length - (int) lbs - entries.length, entries.length);
        header(tail, tail.length - (int) lbs, (int) lbs, diskLbas - 1, 1, first, last, diskLbas - 1 - entryBlocks, ecrc);
        return new byte[][] { head, tail };
    }

    public static void main(String[] args) {
        byte[][] b = dump(4096);
        GptTable g = new GptTable(b[0], b[1], DISK);
        ok(g.logicalBlockBytes() == 4096, "primary header found at 4096 bytes");
        ok(g.usableEnd() == DISK - 41, "usable end is the last sector before the backup GPT of a 4K disk");
        GptTable.Partition ud = g.userdataLast();
        ok(ud.first == 12275712L, "GPT entry first LBA scales to 512-byte sectors");
        ok(ud.last == g.usableEnd(), "GPT entry last LBA scales to the last sector of its block");
        GptTable.Partition misc = null;
        for (GptTable.Partition p : g.partitions()) if ("misc".equals(p.name)) misc = p;
        ok(misc != null && misc.first == 4096L && misc.last == 8191L, "every entry's LBAs scale to 512-byte sectors");

        // upstream refuses an end that is not the last sector of a logical block
        failsWith(() -> g.resizeUserdataEnd(20000000L), "a new end inside a 4096-byte block is refused");
        GptTable shrunk = g.resizeUserdataEnd(20000007L); // (20000007+1) % 8 == 0
        ok(shrunk.userdataLast().last == 20000007L, "block-aligned new end round-trips through LBAs");
        ok(shrunk.logicalBlockBytes() == 4096, "edited table keeps the 4096-byte geometry");
        shrunk.verifyFreeRegion(113762304L, DISK - 41);
        failsWith(() -> shrunk.verifyFreeRegion(113762304L, DISK - 39), "region reaching a 4K backup GPT is refused");

        // regression: the 512-byte dump still reads as 512
        byte[][] e = dump(512);
        GptTable g512 = new GptTable(e[0], e[1], DISK);
        ok(g512.logicalBlockBytes() == 512, "34/33 dump reads as a 512-byte disk");
        ok(g512.usableEnd() == DISK - 34, "512-byte usable end keeps the old bound");
        ok(g512.userdataLast().last == g512.usableEnd(), "512-byte userdata end scales identically");

        // the declared block size must agree with the dump or nothing is trusted
        final byte[][] declared = b;
        failsWith(() -> new GptTable(declared[0], declared[1], DISK, 512), "a 4K dump declared 512-byte is refused");
        failsWith(() -> new GptTable(e[0], e[1], DISK, 4096), "a 512 dump declared 4K is refused");
        new GptTable(b[0], b[1], DISK, 4096);
        new GptTable(e[0], e[1], DISK, 512);
        // wrong dump length for the block size
        failsWith(() -> new GptTable(b[0], Arrays.copyOf(b[1], 33 * SEC), DISK, 4096), "short 4K tail dump refused");

        System.out.println("DiskGeometrySelfTest: all checks passed (no USB or device access).");
    }
}
