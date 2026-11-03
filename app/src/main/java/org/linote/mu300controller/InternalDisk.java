package org.linote.mu300controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The target's internal disk, found the way upstream finds it (issue #396).
 *
 * misc says which disk the device really boots its partitions off - mmcblk0 on an eMMC unit, sda on a UFS one - and
 * sysfs says how big that disk's logical block is. Everything the make-room path reads or writes on the whole disk is
 * named through this class; nothing here may quietly fall back to "mmcblk0" when the device did not answer.
 */
final class InternalDisk {
    private static final String DISK_PATTERN = "(?:mmcblk[0-9]|sd[a-z])";
    private final String name;
    private final String partitionPrefix;
    private final int blockBytes, headSectors, tailSectors;

    private InternalDisk(String name, String partitionPrefix, int blockBytes) {
        this.name = name;
        this.partitionPrefix = partitionPrefix;
        this.blockBytes = blockBytes;
        this.headSectors = GptTable.headSectorsFor(blockBytes);
        this.tailSectors = GptTable.tailSectorsFor(blockBytes);
    }

    /** lbsText is sysfs queue/logical_block_size; empty means the device would not say, which upstream reads as 512. */
    static InternalDisk of(String diskName, String lbsText) {
        if (diskName == null || !diskName.matches(DISK_PATTERN))
            throw new IllegalArgumentException("无法确定目标的内部磁盘（不是 eMMC 的 mmcblkN，也不是 UFS 的 sd[a-z]）：" + diskName);
        String lbs = lbsText == null ? "" : lbsText.trim();
        int blockBytes;
        if (lbs.isEmpty()) blockBytes = 512;
        else if ("4096".equals(lbs)) blockBytes = 4096;
        else if ("512".equals(lbs)) blockBytes = 512;
        else throw new IllegalArgumentException("目标的逻辑块大小不是上游支持的 512 或 4096 字节：" + lbsText);
        // mmcblkN partitions are mmcblkNpX; an sdX disk names them sdXN
        String prefix = diskName.startsWith("mmcblk") ? diskName + "p" : diskName;
        return new InternalDisk(diskName, prefix, blockBytes);
    }

    /** Read-only: ask Android where misc lives and how big the disk's logical block is, as upstream's android-disk does. */
    static String probeScript() {
        return "set -e; d=$(readlink -f /dev/block/by-name/misc); d=$(readlink -f /sys/class/block/${d##*/}/..); "
                + "echo DISK=${d##*/}; echo LBS=$(cat /sys/block/${d##*/}/queue/logical_block_size 2>/dev/null)";
    }

    static InternalDisk parseProbe(List<String> lines) {
        String disk = "", lbs = "";
        for (String line : lines) {
            if (line.startsWith("DISK=")) disk = line.substring(5).trim();
            else if (line.startsWith("LBS=")) lbs = line.substring(4).trim();
        }
        return of(disk, lbs);
    }

    String name() { return name; }
    String partitionPrefix() { return partitionPrefix; }
    int blockBytes() { return blockBytes; }
    int headSectors() { return headSectors; }
    int tailSectors() { return tailSectors; }
    int headBytes() { return headSectors * GptTable.SECTOR; }
    int tailBytes() { return tailSectors * GptTable.SECTOR; }
    String devicePath() { return "/dev/block/" + name; }
    /** sysfs keeps its sizes in 512-byte sectors whatever the logical block size is */
    long toSectors(long bytes) { return bytes / GptTable.SECTOR; }

    /** A partition node belongs to this disk only if it carries this disk's own prefix. */
    boolean acceptsNode(String node) {
        if (node == null) return false;
        return node.matches(literal(partitionPrefix) + "[0-9]+");
    }

    boolean isUfs() { return !name.startsWith("mmcblk"); }

    /**
     * What identifies the unit: the eMMC's 128-bit CID, or - a UFS has no CID - its manufacturer and serial number
     * from the USB/string descriptors, hashed to the same 32 hex digits, exactly as upstream's resume_facts does.
     */
    String identityCid(String node, String rawCid, String ufsDescriptors) {
        if (!acceptsNode(node))
            throw new IllegalArgumentException("userdata 分区节点与探测到的内部磁盘 " + name + " 不符：" + node);
        if (isUfs()) {
            if (!node.matches("sd[a-z][0-9]+")) throw new IllegalArgumentException("UFS 分区节点异常：" + node);
            String ufs = ufsDescriptors == null ? "" : ufsDescriptors.trim();
            int colon = ufs.indexOf(':');
            if (colon <= 0 || colon != ufs.lastIndexOf(':') || colon == ufs.length() - 1)
                throw new IllegalStateException("UFS 设备未同时给出 manufacturer 与 serial 描述符，无法生成稳定身份；拒绝缩容。");
            return sha256Prefix32("ufs:" + ufs);
        }
        String cid = rawCid == null ? "" : rawCid.trim().toLowerCase(Locale.ROOT);
        if (!cid.matches("[0-9a-f]{32}"))
            throw new IllegalStateException("无法读取有效 128-bit eMMC CID；拒绝缩容。");
        return cid;
    }

    private static String sha256Prefix32(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format(Locale.ROOT, "%02x", x & 255));
            return b.substring(0, 32);
        } catch (Exception e) {
            throw new IllegalStateException("无法计算 UFS 身份摘要：" + e.getMessage());
        }
    }

    private static String literal(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ("\\.[]{}()*+-?^$|".indexOf(c) >= 0) b.append('\\');
            b.append(c);
        }
        return b.toString();
    }

    /** The disk's partitions as sysfs lists them: /sys/block/&lt;disk&gt;/&lt;prefix&gt;*. */
    String sysfsPartitionGlob() { return "/sys/block/" + name + "/" + partitionPrefix + "*"; }
}
