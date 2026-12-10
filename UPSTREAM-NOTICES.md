# 上游代码与许可证说明

本独立 APK 内嵌了 MU300 Linux 作者仓库 `dikeckaan/mu300-linux` 的 WebUSB 设备端 helper 脚本副本，文件位于 `app/src/main/assets/upstream/device/`。自上游 v2026.11.02.1 起，作者的 `site/tools/stage.sh` 暂存 6 个设备脚本：`tools/android-web.sh`、`tools/storage.sh`、`tools/android-boot-image.sh`、`tools/android-mount-mu300root.sh`、`tools/android-usb.sh`，以及从 `tools/` 迁到 `android/magisk/mu300-linux-switch/` 的 `switch.sh`；本目录与之一致。该目录带有由作者站点构建流程生成的 `SHA256SUMS`，用于校验这些原样拷贝的脚本。项目内 `app/src/main/assets/upstream/LICENSE` 保留了作者仓库根目录的 MIT 许可证原文；作者版权声明适用于其开源软件副本。

本项目的 Android Java 代码另行移植了作者的 `tools/resize-last-partition.py`、`tools/resume.py` 和 `tools/resume.sh` 所体现的 GPT 校验、make-room 事务和恢复检查逻辑。上游来源链接：<https://github.com/dikeckaan/mu300-linux>、<https://github.com/dikeckaan/mu300-linux/blob/main/install.sh>、<https://github.com/dikeckaan/mu300-linux/blob/main/tools/resize-last-partition.py>、<https://github.com/dikeckaan/mu300-linux/blob/main/tools/resume.py>、<https://github.com/dikeckaan/mu300-linux/blob/main/tools/resume.sh>。缩容仍是作者明确标注的实验性路径。

作者许可证明确指出 `kernel/patches/*.patch` 修改 GPL-2.0 内核代码。本 APK 不包含这些内核补丁、GPL 内核源代码或内核二进制；用户选择的官方 Magisk ZIP 仍由作者 GitHub Release 动态下载并按其官方发布校验清单验证。

## 本地源码中的当前 helper 快照

本地工作树内嵌的 `android-web.sh` 已同步到上游预发布 `v2026.12.09.1`，提交 `8fb6350518c6b49b983f6bff511704a2bc166488`（上游 Release 元数据：<https://api.github.com/repos/dikeckaan/mu300-linux/releases/tags/v2026.12.09.1>；对应源码：<https://github.com/dikeckaan/mu300-linux/blob/8fb6350518c6b49b983f6bff511704a2bc166488/tools/android-web.sh>），并更新内嵌 `SHA256SUMS`。Android 端仍在运行时从上游正式 Release 获取 Magisk ZIP 和校验清单；本地预发布 helper 快照不等于将预发布 ZIP 设为默认安装包。

v0.5.3 APK 与源码 ZIP 已在本地构建并通过校验；构建 APK 的本地签名密钥保存在被忽略的 `signing/` 目录中，不属于仓库源码或 Release 资产。
