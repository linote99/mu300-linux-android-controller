#!/usr/bin/env bash
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
javac -encoding UTF-8 -d "$T" \
  "$ROOT/app/src/main/java/org/linote/mu300controller/InstallerProtocol.java" \
  "$ROOT/app/src/main/java/org/linote/mu300controller/InstallerAnswers.java" \
  "$ROOT/app/src/main/java/org/linote/mu300controller/GptTable.java" \
  "$ROOT/app/src/main/java/org/linote/mu300controller/InternalDisk.java" \
  "$ROOT/app/src/main/java/org/linote/mu300controller/MakeRoomProtocol.java" \
  "$ROOT/app/src/main/java/org/linote/mu300controller/MakeRoomDevicePolicy.java" \
  "$ROOT/app/src/main/java/org/linote/mu300controller/AdbRoot.java" \
  "$ROOT/app/src/main/java/org/linote/mu300controller/MagiskVersion.java" \
  "$ROOT/app/src/main/java/org/linote/mu300controller/RemoteJobState.java" \
  "$ROOT/app/src/main/java/org/linote/mu300controller/TargetStageCleanup.java" \
  "$ROOT/tests/SyntheticSelfTest.java" \
  "$ROOT/tests/ProtocolSelfTest.java" \
  "$ROOT/tests/TargetStageCleanupSelfTest.java" \
  "$ROOT/tests/DiskGeometrySelfTest.java" \
  "$ROOT/tests/InternalDiskSelfTest.java" \
  "$ROOT/tests/MakeRoomRegionSelfTest.java" \
  "$ROOT/tests/MakeRoomDevicePolicySelfTest.java" \
  "$ROOT/tests/AdbRootSelfTest.java"
java -cp "$T" org.linote.mu300controller.SyntheticSelfTest
java -cp "$T" org.linote.mu300controller.ProtocolSelfTest
java -cp "$T" org.linote.mu300controller.TargetStageCleanupSelfTest
java -cp "$T" org.linote.mu300controller.DiskGeometrySelfTest
java -cp "$T" org.linote.mu300controller.InternalDiskSelfTest
java -cp "$T" org.linote.mu300controller.MakeRoomRegionSelfTest
java -cp "$T" org.linote.mu300controller.MakeRoomDevicePolicySelfTest
java -cp "$T" org.linote.mu300controller.AdbRootSelfTest
# the embedded upstream device scripts must match their own manifest, and upstream stages exactly these six
D="$ROOT/app/src/main/assets/upstream/device"
[[ $(grep -c . "$D/SHA256SUMS") -eq 6 ]] || { echo "FAIL: SHA256SUMS 应为 6 条上游设备脚本" >&2; exit 1; }
[[ $(ls "$D"/*.sh | wc -l) -eq 6 ]] || { echo "FAIL: 内嵌上游设备脚本应为 6 个" >&2; exit 1; }
for name in android-web.sh storage.sh android-boot-image.sh android-mount-mu300root.sh android-usb.sh switch.sh; do
    [[ -s "$D/$name" ]] || { echo "FAIL: 缺少上游脚本 $name" >&2; exit 1; }
    grep -q "  $name\$" "$D/SHA256SUMS" || { echo "FAIL: SHA256SUMS 未登记 $name" >&2; exit 1; }
done
(cd "$D" && sha256sum -c SHA256SUMS >/dev/null) || { echo "FAIL: 内嵌上游脚本与 SHA256SUMS 不一致" >&2; exit 1; }
echo "upstream assets: 6 device scripts match SHA256SUMS"
bash "$ROOT/tests/ui-check.sh"
