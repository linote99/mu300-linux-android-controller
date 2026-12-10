# Research notes — Android OTG controller direction

## Corrected target

The controller APK is installed on a *separate Android phone/tablet* acting as USB host, connected over USB OTG to the target ZTE MU300/F50/U30 Air. The target runs rooted Android with USB debugging enabled. Do not use the previous same-device APK as the product path. The previous project `/workspace/mu300-linux-android-installer` was based on the wrong assumption and should not be delivered as this task's solution.

## Official web installer behavior

- Official Chinese page: https://kaandikec.com/mu300-linux/zh/web-installer/
- Official install guide: https://kaandikec.com/mu300-linux/zh/install/
- Official implementation notes: https://github.com/dikeckaan/mu300-linux/blob/main/docs/web-installer.md
- Official web device client: https://github.com/dikeckaan/mu300-linux/blob/main/site/assets/web-installer/device.js
- Official helper: https://github.com/dikeckaan/mu300-linux/blob/main/tools/android-web.sh

The website is a USB ADB client. It pushes a fixed helper to `/data/local/tmp/mu300-web`, verifies helper checksums, authenticates via ADB, probes Android and root, receives the selected official Magisk ZIP, verifies the release SHA-256 on target, then runs the ZIP's own installer under root. It first runs `MU300_DRY_RUN=1` to show a target-derived plan, then asks for `INSTALL` before doing the real install. Choices are passed in `MU300_ANSWERS`; progress events use `MU300_PROGRESS=1`. The official code is at the links above; do not invent partition write commands.

Official page says Android Chrome + OTG can in principle run the web page, but it is not designed or tested for mobile; controller Android/OTG and U30 Air were not tested by upstream. The webpage's end-to-end tested case was F50 + macOS Chrome, not U30 Air. Target needs root/Magisk 26+, USB debugging, and target-side ADB authorization. First-time ADB host key authorization may require tapping Allow on target; U30 Air has no screen, so the user must already have a way to authorize the key or use an existing authorized host key. Android OTG power stability is important.

## Existing local reference only

The untouched `/workspace/openwrt-android-installer` contains generic ADB-over-USB host protocol classes that can be examined or copied into the separate new project as reference: `UsbAdbTransport.java`, `AdbConnection.java`, `AdbKey.java`, plus Android USB enumeration/permission flow around `JobManager.java` lines 700–830. They implement ADB packets, RSA authorization, shell, and sync push. Do not edit that project. Its install logic is an OpenWrt package installer and is not a substitute for upstream MU300 Linux web installer logic.

## Current upstream release checked

At the time of inspection the official latest tag was `v2026.10.26.1`. Current Magisk asset naming is `mu300-magisk-<tag>-<system>-k<kernel>.zip`; OS slugs include `openwrt`, `openwrt-luci`, `ubuntu-24.04`, and `ubuntu-26.04`; Ubuntu 26.04 has no 5.4 kernel ZIP. Latest release metadata and SHA256SUMS should be fetched dynamically at runtime and verified before transferring. Avoid pinning these current values into the app.


## 本轮控制端实现（已完成代码回归；未实机验证）

- 新工程：`/workspace/mu300-linux-android-controller`，包名 `org.linote.mu300controller`；仅使用 USB Host ADB 控制目标，不会在控制端执行 root。
- 当前移植代码以作者 `tools/android-web.sh`、`site/assets/web-installer/device.js`、`flow.js`、`app.js` 与 `docs/INSTALLER-AUTOMATION.md` 为协议来源；helper/checksum 随独立 APK 内嵌，ZIP 先验证 SHA256SUMS，再由 helper 接收、验证 manifest/SHA、dry-run 并展示参数计划，只有用户输入 `INSTALL` 后运行作者 helper 的正式 install job。
- helper job 在 USB 断开后保留于目标；重连读取真实 job 状态并 follow 原任务，未知安装终态会锁定重复安装。密码只经 stdin 传输、不写事务/日志。
- 新增 32GB userdata make-room 的只读预检、GPT 双表移植、容量计算、手机本地事务/15 项备份与 SHA256SUMS、marker/BCB/read-back 与 identity 恢复校验；目标 GPT 写入前必须检查目标新几何 free region。所有破坏性动作要求 ERASE 和后续单独确认重启。
- 尚未在真实 Android/U30 Air/MU300 设备测试；Android/OTG 行为、ADB 授权/供电、helper shell 行为仍是仿真和代码审计范围，不能宣称实机可用。

## 上游 32GB userdata make-room 与续接（作者源码）

- 作者源码仓库：<https://github.com/dikeckaan/mu300-linux>；缩容原实现：<https://github.com/dikeckaan/mu300-linux/blob/main/install.sh>；GPT 头/尾修改器：<https://github.com/dikeckaan/mu300-linux/blob/main/tools/resize-last-partition.py>；事务/恢复实现：<https://github.com/dikeckaan/mu300-linux/blob/main/tools/resume.py> 与 <https://github.com/dikeckaan/mu300-linux/blob/main/tools/resume.sh>；自动化协议：<https://github.com/dikeckaan/mu300-linux/blob/main/docs/INSTALLER-AUTOMATION.md>。
- 32GB userdata make-room 是作者标注的实验性行为，不是 Magisk ZIP 默认安装路径。上游在确认目标、槽位、分区表和加密状态后，先把 GPT head/tail、misc head、两槽 boot 和两槽 boot chain 备份到控制端并逐项校验 SHA-256；事务记录会绑定设备序列号、eMMC CID、槽位、userdata/GPT 几何、容量、预留区域、token 与 ZIP 内工具/负载身份。
- 上游写入顺序不可变：备份 GPT → 主 GPT → 在新 Linux region 写入 4096 字节 token marker → misc 中写入 2048 字节 recovery wipe_data BCB；每一步都读回校验。resume 会检查 recovery 请求已被清理、设备身份/GPT/region/token 与保存事务一致，再调用同一安装器；prepared-request 状态拒绝续接。
- 缩容会清除 Android userdata，应要求用户先自行备份所有 Android 个人数据。APK 本机备份 GPT head/tail、misc head、两槽 boot 和两槽 boot chain 并逐项 SHA-256 校验；不备份完整 eMMC。任何身份、加密、GPT、CRC 或 read-back 不一致都必须停止；无真实设备验证时不得声称可安全实机运行。
- 上游 Magisk ZIP 的打包清单来自 <https://github.com/dikeckaan/mu300-linux/blob/main/tools/make-magisk-zips.sh> 与 <https://github.com/dikeckaan/mu300-linux/blob/main/android/magisk/computer/files.txt>；resume identity 使用 ZIP 内 computer/tools 与 computer/boot 文件以及 mu300/manifest 的 payload 哈希。保留作者许可证和必要版权；不得把 GPL 内核复制进 APK。

## Android helper 空闲区和状态语义复核

- 最新本地源码相应位置：<https://github.com/dikeckaan/mu300-linux/blob/main/tools/android-web.sh> 的 `status`/`region_probe`/`region_find_existing`；<https://github.com/dikeckaan/mu300-linux/blob/main/tools/storage.sh> 的空闲区 16 点采样与 region bounds。
- APK 的 make-room 首次预检要求 helper status 与 Java GPT/sysfs 两方 geometries 相同、`last_end` 等于 GPT 最后一分区 end+1、`mu300root` 分区数为 0、没有 `/data` foreign image、没有 existing Linux filesystem，并独立 raw-read 16 点确认目标 region 每点仅为 NUL/0xFF；unknown dirty 值按 fail-closed 处理。
- Python/Android identity JSON 采用有序键与紧凑编码；local recovery 每次重用前复核完整备份及 SHA256SUMS、ZIP SHA、system/manifest、设备 serial/CID/node、slot、GPT usable range、marker、BCB 和 region geometry。源码参考版本为当日克隆的上游 main；正式交付前需固定 commit SHA，防止分支变化。


## 上游同步记录（2026-11-03）

- 对齐的上游发布：`v2026.11.02.1`，`target_commitish` = `041819a4c75e9244fa42e1e405212f8d61e5fed5`（发布 2026-11-02）。此前实现的参考版本是 `v2026.10.26.1`。
- 内核 7.2 退役：上游 `docs/INSTALLER-AUTOMATION.md` 的 `MU300_ANS_KERNEL` 只接受 `5.4`/`6.18`/`7.3`，7.2 按 7.3 处理并附提示；发布资产共 11 个 Magisk ZIP（openwrt/openwrt-luci/ubuntu-24.04 各 3 个内核，ubuntu-26.04 只有 6.18/7.3）。
- 设备脚本 6 个：新增 `tools/android-usb.sh`；`switch.sh` 的来源路径已迁到 `android/magisk/mu300-linux-switch/switch.sh`。`android-web.sh` 的 `usb` 子命令输出 `MU300-WEB-USB switch|keep|skip CONFIG BOOT_ID`，本版仅在传输层对齐，UI 未提供该动作。
- 内部磁盘（issue #396）：`tools/storage.sh` 新增 `internal_disk`，`android-web.sh`/`android-mount-mu300root.sh` 内联同一段探测；IDISK 取 misc 所在磁盘，ILBS 取 `queue/logical_block_size`，4096 块时 `GPT_HEAD=48`/`GPT_TAIL=40`（仍是 512 字节扇区口径）。dd 一律 `bs=512`，只换设备名与扇区数。
- `tools/resize-last-partition.py` 的口径：所有对外数字都是 512 字节扇区；`k = lbs/512`，主头在偏移 `lbs`，条目偏移 `entries_lba*lbs`，备份头在转储最后一个块；条目 LBA 折算为 `first*k` 与 `(last+1)*k-1`；`usable_end = (ph.last+1)*k-1`；改末端要求 `(new_last+1)%k==0`，磁盘扇区数必须是 k 的整数倍。APK 的 `GptTable` 照此实现，并额外要求 sysfs 声明的块大小与转储中主头位置一致，否则 fail-closed。
- region 边界：上游 `resume_region`/`storage.sh` 为 `((disk - GPT_TAIL - 1)/4096 - 1)*4096`；`region_in_bounds` 用 `disk - GPT_TAIL - 1`。
- 设备身份：`tools/resume.sh` 的 `resume_facts` 里 UFS 没有 CID，改用 `string_descriptors` 的 `manufacturer:serial`，取 `sha256("ufs:"+该串)` 的前 32 位十六进制；节点合法形式为 `mmcblk[0-9]p[0-9]*` 或 `sd[a-z][0-9]*`。APK 另加一条上游没有的约束：userdata 节点必须属于探测到的那块磁盘。
- helper 的文件名规则：`take` 要求 `name_ok` 且匹配 `mu300-magisk-*.zip`；`ZIP_MAX` 默认 314572800（300 MiB）。自定义 ZIP 路径因此只能放宽“是否在当前官方发布清单内”，不能放宽“文件名形状”，否则设备直接 `bad-name`。
- 构建：JDK 21 产物会被 build-tools 34 的 d8（R8 8.2.2）拒绝（`String.length()` NPE）；build-tools 35 的 d8 正常。`build.sh`/`verify-build.sh` 的 build-tools 版本现可用 `BUILD_TOOLS_VERSION` 覆盖，默认仍是 34.0.0。另注意 build-tools 35 的 `aapt2 dump badging` 把 `sdkVersion:` 改为 `minSdkVersion:`。
- 本仓库仍未在真实 Android/U30 Air/MU300 设备上验证；以上都是代码与仿真层面的对齐。


## 本地源码同步记录（2026-12-10）

- 上游 GitHub Release API 确认 `v2026.12.09.1` 为预发布，`target_commitish` 为 `8fb6350518c6b49b983f6bff511704a2bc166488`：<https://api.github.com/repos/dikeckaan/mu300-linux/releases/tags/v2026.12.09.1>。本轮将该提交的 `tools/android-web.sh` 同步到 APK 内嵌脚本并更新 `SHA256SUMS`；Android 控制端仍动态读取上游正式 Release 的 ZIP，不把预发布包设为默认下载目标。
- 官方 helper 对精确 `MU5352/MU5352 + ro.board.platform=ums9620` 的设备提示识别为 U30 Air，仅用于普通安装提示，最终仍由 helper 决定支持性。实验性 userdata 缩容 fail-closed：helper、model 与 product 必须各自属于同一组精确身份别名（F50、MU300 或旧 U30 Air）；仅子串相似、混合家族、MU5352/M3、未知型号或 helper 不匹配均拒绝。来源：<https://github.com/dikeckaan/mu300-linux/blob/8fb6350518c6b49b983f6bff511704a2bc166488/tools/android-web.sh>。
- root 命令封装只探测并缓存 `/debug_ramdisk/su`、`/sbin/su`、`/system/xbin/su`、`/system/bin/su` 中实际存在的绝对路径；不使用 `command -v` 或裸 `su` 回退。探测失败或输出不在白名单时直接拒绝 root 操作；统一用于 helper 校验、预检、事务读写、空间查询和暂存清理。
- UI 参考用户提供的 AirSIM 流程，复用系统深浅色、颜色 token、圆角卡片、主/次/危险按钮、禁用态和 Android 15 system-bar/cutout insets；继续使用现有 Java Views，未引入 Compose。v0.5.3 步骤二显示普通 OpenWrt 的标准 LuCI 管理页，以及 MU300 控制面板版的 Aurora 主题和专用管理页。
- MiUIX 官方仓库将其说明为实验性 Compose Multiplatform UI 库：<https://github.com/compose-miuix-ui/miuix>。Sonatype 的 `miuix-core:0.9.4-rc01` 元数据列出 Kotlin 2.4.10 与 Compose Foundation 1.12.0-rc01 依赖：<https://central.sonatype.com/artifact/top.yukonga.miuix.kmp/miuix-core/0.9.4-rc01>。本项目采用传统 Java Views 和手写 `javac`/`aapt2`/`d8` 构建，无 Kotlin/Gradle/Compose，因此不能把 MiUIX 当作可直接兼容的 View 库；直接采用需要迁移构建链并改造 UI。本轮保留现有构建架构，以原生 View 实现相近视觉规范。
- v0.5.3 运行全部合成测试、root/机型策略测试及 58 项 UI 静态检查通过；六个内嵌上游脚本的 `sh -n` 与 SHA-256 清单检查通过。API 35 / Build Tools 34.0.0 完整构建通过，APK 为 `org.linote.mu300controller`、versionCode 17；签名、对齐、权限与归档检查通过，APK 和源码 ZIP 作为 GitHub Release 资产发布。
- 尚未连接真实设备，因此未实测 ADB 授权、su 路径、深浅色/Android 15 边缘布局、OpenWrt 管理页或缩容行为；不要宣称实机已验证。
