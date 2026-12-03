# Validation

## 2026-12-03 Pixel 9 on GrapheneOS

| Device and app | Reported value |
| --- | --- |
| Device | Google Pixel 9 (`tokay`) |
| OS | GrapheneOS, Android 17 |
| Build fingerprint | `google/tokay/tokay:17/CP4A.261105.040.A1/2026111801:user/release-keys` |
| Camera package | `com.google.android.GoogleCamera` |
| Camera version | `10.4.117.936816638.14` (`versionCode` `69481630`) |
| SDK levels | `minSdk` 37, `targetSdk` 37 |
| Installed | Jul 2, 2026 at 1:27 PM |
| Updated | Nov 24, 2026 at 4:26 AM |

| Feature | Device result |
| --- | --- |
| Pro controls | Tester confirmed working. |
| AV1 | Tester confirmed working. Verification of the saved video codec and HDR fallback is pending. |
| Video bitrate | Verification of saved recordings with `ffprobe` is pending. |
| JPEG quality | Verification of saved JPEGs with ImageMagick is pending. |

## 2026-11-24 video controls

- DexKit 2.3.0 built for Linux resolved the encoder constructor and CameraPipe request factory on both stock builds `69481630` and `69703284`. Reflection used JVM stubs.
- `testDebugUnitTest lintDebug assembleDebug` passed with twelve JVM tests. Lint reports framework reflection in the stabilization hook.
- Recording on a Pixel and verification of saved bitrates, AV1 compatibility, and stabilization remain pending.

## 2026-11-24 test build

- The tester confirmed that the **AV1** option appeared under **Video format** on GrapheneOS with Camera `10.4.117.936816638.14` (build `69481630`) after resolving a code-injection block. Saved-file codec and HDR fallback checks are pending.
- DexKit 2.3.0 built for Linux ran the module's Pro slider and JPEG matchers against stock Camera build `69703284`. Reflection used JVM stubs for the matched Android classes. All seven expected targets resolved. The Pro scan still found ISO and shutter speed when the focus resources were absent, and the JPEG matcher rejected the module APK.
- `testDebugUnitTest lintDebug assembleDebug` passed with ten JVM tests. `apksigner` verified the APK and confirmed the signer matches the previous test build. Xposed metadata declares API 101 and the stock Camera scope.
- APK SHA-256 is `a9b763374f34a5642224b7c28dec1d3c7bfc06f7fbcd104ca0822e696d9aae29`.
- Xposed execution on a Pixel, live slider response and saved JPEG quality require device tests.

## 2026-11-08 reconstruction

Validated on 2026-11-08 with JDK 21, Gradle 8.11.1, AGP 8.10.1 and Android Platform 36 / Build Tools 35.0.0.

- `testDebugUnitTest lintDebug assembleDebug`: passed.
- 10 unit tests: zero failures/errors.
- Android lint: zero errors; see build reports for warnings.
- APK signature verified with apksigner (v2).
- Packaged Xposed entry, API 101 metadata and stock camera scope inspected.
- APK: `app/build/outputs/apk/debug/app-debug.apk` (27,876,870 bytes).
- APK SHA-256: `55a8117092c1291df859803f001cad2585545389a29c11b6ae2d186efa072d15`.

This is a reconstruction from the chat, not a byte-for-byte recovery of commit `1fdfeb3`. Its Git history and module debug signing key are new. Original Camera signing is unaffected. No stock APK or rooted Pixel was supplied; actual discovery, hook execution, framework preference transport, capture output and Photos RPC support remain unverified on-device.

The reconstruction was originally staged in a separate review worktree against an empty baseline.
