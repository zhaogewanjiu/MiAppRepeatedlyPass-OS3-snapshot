# MiApp XSpace — HyperOS 3 v31 离线构建源码

这是本地 HyperOS 3 适配版 v31 的源码快照，基于 [isxlan0/MiAppRepeatedlyPass](https://github.com/isxlan0/MiAppRepeatedlyPass)。这是修改版分支快照，不是上游仓库。

## 包含内容

- `src/main/java/...`：Java 源码
- `src/main/assets/`：系统 Hook 规则
- `src/native/`：原生角标和名称适配源码
- `build.py`：离线构建入口
- `build-tools/build_os3.py`：javac 与 D8 构建工具
- `DEPENDENCIES.md`：未提交到源码仓库的二进制依赖和 APK 产物哈希清单

## 未包含内容

JAR/AAR 依赖、`rollback-v30.apk` 和已测试的 `release/MiAppXSpace-v31.apk` 未提交到本源码仓库。如需复现离线构建，请把 `DEPENDENCIES.md` 列出的依赖文件放到 `deps/`，并把作为资源和基础包的 `rollback-v30.apk` 放到本目录根部。构建前先核对各文件的 SHA-256。

本目录不包含签名私钥、设备数据库、LSPosed 配置、运行日志或 `/data` 文件。

## 构建方法

环境要求：Linux/macOS、Python 3、JDK 21（`javac` 位于 `PATH` 中，或已设置 `JAVA_HOME`）、用于运行 D8 的 Java 运行环境，以及位于 `PATH` 中的 Android build-tools `zipalign`。

```bash
cd MiApp-XSpace-v31-offline-src
python3 build.py
```

构建产物为 `MiAppXSpace-v31-unsigned-aligned.apk`。该 APK 未签名，安装前必须使用自己的密钥签名。若签名密钥与已安装版本不同，可能无法覆盖更新。

## 版本说明

- v31：模块主页新增“创建下一个分身”，依次创建 998、997、996。
- v29：双列圆角卡片选择框。
- v28：启动保护、重复启动互斥和冷却。
