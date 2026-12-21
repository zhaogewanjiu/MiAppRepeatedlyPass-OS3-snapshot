# 未提交到源码仓库的二进制依赖和产物

本 GitHub 源码仓库有意排除 JAR/AAR/APK 二进制文件。原本地包包含下表所列文件。公开再分发前，应先确认每个文件的来源和再分发条件；本项目的 MIT 许可证本身并不自动覆盖第三方 SDK 或 R8 二进制文件。

| 原包内路径 | 字节数 | SHA-256 |
|---|---:|---|
| `deps/android-api35.jar` | 27092450 | `4566663c3876e022b4fa4ced8c8697c4ab1688267f090114fd92d027b32e619b` |
| `deps/android-classes.jar` | 4236962 | `3333588d26fedb3b30c0ab91a0b608bfceb3a08090d3c2d0945342cb3c55b455` |
| `deps/api-classes.jar` | 17065 | `a515dd7a53cd7a47c05e101dff77d61acb3091a97b20a885b9ea3494412db985` |
| `deps/api.aar` | 30582 | `423484a6e1807e7a423c4b88fcd8176d104318259d91791877fed88fe91479d0` |
| `deps/interface-classes.jar` | 19998 | `08711eceb0ffb64cbade3536fa7bb48a5fe3420dfdb1e3edde12cea006ae207f` |
| `deps/interface.aar` | 18321 | `4e0b76d6050be1d3dc0d35525180ad7d9b60a47fd8d8fe1d18c2bdc840be9ddb` |
| `deps/r8.jar` | 18012736 | `204b2fc2b0f4e888dc0ef748b58090def1bf4185068d36abbb94841dbc7107a8` |
| `deps/service-classes.jar` | 23106 | `b07bc86b9da1e9adc4fd967d5f27a37f1907e8234594a20e6928c78981f0f37f` |
| `deps/service.aar` | 37937 | `a665e4af4638924047f5d5cb610553e15bc2c0ea2ce64a27afb6dee257ff014c` |
| `release/MiAppXSpace-v31.apk` | 217936 | `55953ed0dbfdfa240fb2dd4b87f93b88dcaed098199cf3ffb63f616bba693a7a` |
| `rollback-v30.apk` | 217936 | `ac5a44b22fd447b4d6c16e55438d16aeb1cb036daa0e4c7a7090eca8556ed271` |
