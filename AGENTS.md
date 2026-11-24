# Working on GCamPatch

GCamPatch builds Pixel Camera Dynamic, an Android module for the original signed Camera package. It uses libxposed API 101, DexKit 2.3.0, Kotlin and Compose. The runtime entry point is `CameraModule.kt` and the settings screen is `ui/MainActivity.kt`.

## Build and verify

- Use JDK 21, Android SDK Platform 36 and Build Tools 35.0.0. Set `ANDROID_HOME` to your SDK.
- Run `./gradlew testDebugUnitTest lintDebug assembleDebug` from the repository root.
- Put matcher evidence and supported builds in [docs/PORTING.md](docs/PORTING.md). Record device model, Camera build and what was observed in [VALIDATION.md](VALIDATION.md). A resolved DexKit match alone is a static result.
- Use Conventional Commits, for example `fix(av1): preserve the camera encoder check`.

## Runtime changes

- Match Camera methods with stable strings, signatures, resource names and call relationships. Treat obfuscated names in docs as observations. Skip ambiguous matches.
- Keep new patches off by default. Keep each patch scoped to the feature it changes. Validate required targets before hooking and preserve the stock path when a patch is disabled or unsupported.
- Increment `TargetCache.SCHEMA` when the cached flag-reader matcher changes.
- Keep APKs, extracted DEX files, local build output and signing keys outside the source tree.

## Licensing

- GCamPatch source is GPL-3.0-only. Retain upstream copyright, license and modification notices. Record source revisions and changes in [NOTICE](NOTICE).
- Review the distribution terms in [docs/DISTRIBUTION.md](docs/DISTRIBUTION.md) before publishing an APK.
