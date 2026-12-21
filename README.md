# MiApp XSpace HyperOS 3 source snapshots

This public repository contains two cleaned source snapshots based on [isxlan0/MiAppRepeatedlyPass](https://github.com/isxlan0/MiAppRepeatedlyPass). They are modified local snapshots, not an unmodified upstream mirror.

## Directories

- [`MiAppRepeatedlyPass-OS3-snapshot/`](MiAppRepeatedlyPass-OS3-snapshot/) — complete modified project snapshot, including module scripts, CI, and native build material. Its version lineage follows upstream 1.0.8.
- [`MiApp-XSpace-v31-offline-src/`](MiApp-XSpace-v31-offline-src/) — HyperOS 3 v31 offline-build source. It omits module/CI material, includes later Java changes, and uses versionCode 11008.

The two directories are intentionally kept separate because their versioning, runtime markers, and build flows differ. Do not merge their source trees without reconciling those differences.

## Excluded binaries

JAR/AAR dependencies and APK artifacts from the original local package are not committed here. The v31 directory contains `DEPENDENCIES.md` with the excluded files' sizes and SHA-256 hashes. No signing private key, device database, LSPosed configuration, runtime log, or `/data` file is included.

## Checksums

`SHA256SUMS.txt` at the repository root covers every other file in this repository. Each snapshot directory also contains its own checksum file.
