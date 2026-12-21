# MiApp XSpace HyperOS 3 源码快照

本公开仓库包含两套基于 [isxlan0/MiAppRepeatedlyPass](https://github.com/isxlan0/MiAppRepeatedlyPass) 清理后的源码快照。它们是本地修改版快照，不是未经修改的上游镜像。

## 目录说明

- [`MiAppRepeatedlyPass-OS3-snapshot/`](MiAppRepeatedlyPass-OS3-snapshot/)：完整修改版工程快照，包含模块脚本、CI 和原生构建材料，版本线沿用上游 1.0.8。
- [`MiApp-XSpace-v31-offline-src/`](MiApp-XSpace-v31-offline-src/)：HyperOS 3 v31 离线构建源码，不含模块和 CI 材料，包含后续 Java 修改，版本码为 11008。

两个目录的版本、运行标记和构建流程不同，因此有意分开存放。未先核对并处理这些差异前，不要把两套源码直接合并。

## 未提交的二进制文件

原本地包中的 JAR/AAR 依赖和 APK 产物未提交到本仓库。v31 目录中的 `DEPENDENCIES.md` 记录了这些被排除文件的大小和 SHA-256 哈希。本仓库不包含签名私钥、设备数据库、LSPosed 配置、运行日志或 `/data` 文件。

## 校验清单

仓库根目录的 `SHA256SUMS.txt` 覆盖本仓库中的其他所有文件。两个快照目录也各自包含校验清单。
