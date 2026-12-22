# Android distribution checks

Castachio for Google TV uses [GPLv3](../LICENSE). Distribute each signed preview with its matching source kit and SHA-256 checksums.

## Build and verify

Run from the Android directory with JDK 21, Python 3.10+, curl, Perl, make, tar, Android SDK 36, NDK 28.2.13676358 and Android SDK CMake 3.22.1. Set `JAVA_HOME` and `ANDROID_HOME` first. Use a fresh checkout for a release so stale native outputs cannot enter the package.

```sh
./gradlew testDebugUnitTest assembleDebug bundleRelease
python3 distribution/verify-package.py app/build/outputs/apk/debug/app-debug.apk app/build/outputs/bundle/release/app-release.aab
python3 distribution/source-kit.py
```

Release builds are unsigned by default. To sign a reviewed build locally, add `-PcastachioSignRelease=true` to the Gradle invocation. This requires a PKCS12 keystore at `~/.config/castachio/upload.p12` with alias `castachio-upload` and the shared store and key password in `~/.config/castachio/upload.password`. Restrict both files to the signing user and back them up outside the checkout. Verify the signer with `apksigner verify --print-certs` before distribution.

Gradle runs `build-native.py` before packaging. The verifier checks packaged notices against local texts, native bytes against the new build and 64-bit ELF load segments against 16 KB. It also checks uncompressed library offsets in standalone APKs. AABs need a separate check of the generated APKs. See [Android’s page size guide](https://developer.android.com/guide/practices/page-sizes) for bundletool, zipalign and a runtime test on a device with a 16 KB page size. Static checks alone cannot prove runtime behavior.

The kit is `distribution/build/castachio-android-source.zip`. Run the kit command again after any changes. Its inputs are the current Android sources and resources, build scripts, wrapper, distribution files, native source archives and Maven sources. Gradle and the Android SDK still require normal installation and artifact access. No publisher signing key is needed. The script compares the release runtime and desugaring dependencies with `dependencies.sha256`. Review new dependencies and regenerate their source pins and notices if they change. Do not copy the report over the lock without checking it.

To check the kit, extract it in a fresh directory, run `shasum -a 256 -c SHA256SUMS`, then repeat the build commands there. The native build reads the included source cache under `distribution/build/sources`. To relink a modified libplist, supply the replacement source ZIP with the same archive layout and update its local hash in `distribution/native-sources.sha256` before building. Install the resulting debug APK on a separate test device. The archive's sorted inputs and fixed ZIP metadata allow reproducible source snapshots. This is separate from signed APK reproducibility.

## Source and notices

* [AirPlayer v0.3.0](https://github.com/seancheung/airplayer/releases/tag/v0.3.0) is at [374f2545](https://github.com/seancheung/airplayer/tree/374f2545fbb0927c566921e76a03c68827dc93a1). The pinned [submodules](https://github.com/seancheung/airplayer/tree/374f2545fbb0927c566921e76a03c68827dc93a1/app/src/main/cpp/third_party) include UxPlay, Apple ALAC, libplist and openssl-cmake. The last is kept for provenance. Castachio builds [OpenSSL 3.5.10](https://github.com/openssl/openssl/releases/tag/openssl-3.5.10) directly. The dated changes are recorded in [the bundled notices](assets/THIRD-PARTY-NOTICES.txt) and applied by the native build script.
* The app includes the AirPlayer GPL text and both font licenses. The distribution assets add the [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0) license, the LGPL, MIT notices, R8 terms, the [NDK C++ runtime](https://developer.android.com/ndk/guides/cpp-support) license sections from NDK r28c NOTICE.toolchain and OpenJDK license files including the Classpath Exception. Both font name tables match the [OFL](https://openfontlicense.org/open-font-license-official-text/) notices.
* Maven sources come from Google Maven or Maven Central. For the desugared library, the kit includes [Google’s 2.1.5 preparation commit](https://github.com/google/desugar_jdk_libs/commit/73170c345e6a762fc6a1f0301bb15218850023ef). The R8 configuration is build metadata and the listenablefuture compatibility artifact is empty. Neither supplies runtime classes. System toolchains, test-only dependency source archives and private signing files are outside the kit.

## Before sharing

1. Confirm rights to the app, artwork and third-party material. Review [GPLv3 sections 1, 5 and 6](https://spdx.org/licenses/GPL-3.0-only.html), [LGPL 2.1 section 6](https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html), branding, platform and installation requirements.
2. Keep a versioned copy of each signed artifact, source ZIP, revision and SHA-256 values together. The Android app notice names the ZIP for this version. Update its filename and dated changes for each release.
3. Before any external testing, make the matching ZIP available to every recipient at no extra charge. Provide a working link beside the binary or listing and in the test instructions. Verify access from a recipient account and retain older versions. A private Git URL alone cannot serve public recipients. Do not restrict redistribution of the GPL-covered work.
