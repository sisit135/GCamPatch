# Pixel Camera Dynamic

Pixel Camera runtime patches for Xposed API 101 and DexKit 2.3.0, with a Compose UI adapted from [Discover Ads Filter](https://github.com/hxreborn/discover-ads-filter).

The module ports selected [Pixel-Camera](https://github.com/Akshayykadam/Pixel-Camera) features to the original signed Camera package. DexKit locates targets using stable strings, signatures, resources and call relationships.

## Build and install

Use JDK 21 and Android SDK Platform 36 / Build Tools 35.0.0. Set `ANDROID_HOME` or put `sdk.dir=/your/android/sdk` in `local.properties`.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Release builds require your own signing configuration.

1. Install the module in a libxposed API 101 compatible framework on a rooted Pixel. Legacy Xposed-only frameworks are not supported.
2. Enable its `com.google.android.GoogleCamera` scope. Reboot if your framework requires it.
3. Open the module UI, wait for Framework connected, and verify the installed camera.
4. Review Diagnostics, enable desired features and the master switch. All default off.
5. Force-stop Pixel Camera through Android settings and reopen it after changing settings; Camera may cache flag values.
6. Check LSPosed logs or `adb logcat -s PixelCameraDynamic` for actual hook installation.

A resolved UI scan verifies discovery, not live hook installation or working photo output. Disable the master switch and restart Camera to return to stock behavior; disable the module in the framework if necessary.

## Implemented

- Exact-key policies for Looks, Pro controls, Creator suite, quick access and hardware AV1 video.
- Live dragging for ISO, shutter speed and manual focus under Pro controls.
- Stock, 98% and 100% JPEG quality choices in the module dashboard.
- Structurally matched Creator availability getters and viewfinder brightness control.
- Remote preferences replayed when the framework service connects.
- Dynamic structural method matching with ambiguity rejection.
- APK/split SHA-256, module version and resolver schema cache invalidation.
- Dashboard, verification, copyable diagnostics and a starter-derived Material expressive theme.
- Ten unit tests and a GitHub Actions build.

## Discovery

Stable flag strings identify declaration classes. Their static field types identify possible flag descriptors. A descriptor needs evidence from at least two known strings and exactly one non-static String field in its hierarchy. DexKit searches concrete instance methods returning primitive boolean with that descriptor argument. Exactly one reader family (owner + argument type), containing two to four methods, must remain.

Unknown keys, disabled features, null descriptors and extraction failures proceed to the original method. Original method exceptions are not caught or retried by the policy. There is no obfuscated-name fallback.

Resource-only splits are skipped during DEX discovery; every installed APK/split participates in cache hashing. A cold scan is synchronous after `Application.attach`, before normal Application startup, and adds startup cost. Methods read before attach or already inlined callers may escape interception. Each camera process installs independently. The UI class loader cannot emulate all camera native loading conditions; runtime discovery is authoritative.

## Original signed package strategy

The module does not resign or clone Camera. Hooks execute under Camera's existing UID, permissions, SELinux context and signing identity. The module APK has its own identity.

Standalone clone workarounds are deliberately excluded: Motion/Lasagna disabling, forced portrait CPU fallback, provider identity rewriting and Photos signature bypasses. Native TPU/model routing and original Photos IPC remain intact. Preserving signing does not create hardware support, missing privileges or external services.

Upstream gives conflicting explanations for Save to Project: the root README cites signature rejection, while Creator Suite research reports `UNIMPLEMENTED` from a missing `VideoShareabilityPhotosServer`. Original signing alone cannot implement that Photos RPC. Diagnostics show signer hashes and visible exported binding services, which do not establish OEM certificate authenticity or RPC availability. The diagnostics do not invoke Photos RPCs.

## Scope and extension

See the [porting matrix](docs/PORTING.md) for baseline evidence and remaining upstream features. Increment `TargetCache.SCHEMA` when the cached flag-reader matcher changes.

## Recovery provenance

This working tree was reconstructed from the conversation after the previous environment became unavailable. The original commit `1fdfeb3` and original debug signing key were not recovered. Source behavior and project structure were reconstructed; formatting/documentation may differ. This checkout has new Git history. A rebuilt debug module may require uninstalling the earlier module before installation because its signing key changed; the Camera APK is unaffected. See `VALIDATION.md` for fresh validation; do not reuse the earlier APK hash or device claims.

## Credits

This derivative is GPL-3.0-only. See [LICENSE](LICENSE), [NOTICE](NOTICE) and the [distribution notes](docs/DISTRIBUTION.md).

- Starter/theme: hxreborn/discover-ads-filter, commit `b8ffea825eb6cf1c9f17796db11243d85353fcd2`.
- Flag research: Akshayykadam/Pixel-Camera, commit `78c08f9efb86a938f3b216161cd9626f34c9231b`.
- DexKit Core is LGPLv3. The DexKit Java layer and libxposed use Apache 2.0. Dependencies retain their own licenses.

System typography replaces the starter's font assets. Advertising hooks, AGSA scope, unrelated providers and root restart routines are excluded.
