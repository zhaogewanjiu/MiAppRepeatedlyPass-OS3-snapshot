# MiApp XSpace — HyperOS 3 v31 offline-build source

Source snapshot for the local HyperOS 3 adaptation (v31), based on [isxlan0/MiAppRepeatedlyPass](https://github.com/isxlan0/MiAppRepeatedlyPass). This is a modified fork snapshot, not the upstream repository.

## Included

- `src/main/java/...`: Java source
- `src/main/assets/`: system Hook rules
- `src/native/`: native badge/title adaptation source
- `build.py`: offline build entry point
- `build-tools/build_os3.py`: javac + D8 build helper
- `DEPENDENCIES.md`: hashes of binary dependencies and APK artifacts excluded from this source repository

## Not included

JAR/AAR dependencies, `rollback-v30.apk`, and the tested `release/MiAppXSpace-v31.apk` are not committed to this source repository. To reproduce the offline build, place the dependency files listed in `DEPENDENCIES.md` under `deps/`, and place the resource/base `rollback-v30.apk` in the repository root. Verify their SHA-256 values first.

No signing private key, device database, LSPosed configuration, runtime log, or `/data` file is included.

## Build

Requirements: Linux/macOS, Python 3, JDK 21 (`javac` on `PATH` or `JAVA_HOME` set), Java runtime for D8, and Android build-tools `zipalign` on `PATH`.

```bash
cd MiApp-XSpace-v31-offline-src
python3 build.py
```

The build produces `MiAppXSpace-v31-unsigned-aligned.apk`. It is unsigned and must be signed with your own key before installation. Signing with a different key may prevent updating an existing installation signed with another key.

## Version notes

- v31: module home adds “创建下一个分身”, creating 998, then 997, then 996.
- v29: two-column rounded-card chooser.
- v28: startup protection, duplicate-start exclusion, and cooldown.
