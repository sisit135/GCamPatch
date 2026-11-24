# Minimum viable functionality

The bootstrap has a module entry point, DexKit discovery, feature policies, settings UI, cache, tests and CI. Previous build results are recorded in [VALIDATION.md](../VALIDATION.md). Actual discovery, hook execution and camera output have not been validated on a device.

**First MVP:** on one documented Pixel / Android / stock Camera / Xposed framework combination, enable a basic Camera Looks preset and demonstrate its effect in both the viewfinder and the saved photo. Turning the module off must restore stock behavior. Other feature switches remain experimental until individually verified.

Work through P0 in order. Expand compatibility after the first complete feature works.

## P0 — Required for the first usable build

### 1. Establish a reproducible device baseline

- [ ] Record the Pixel model, Android build, Camera version and APK/split hashes, plus framework name, version and libxposed API support. The upstream research targets Camera `11.1.040.982810059.19`; confirm the actual installed version before adapting fingerprints.
- [ ] Install the module against the original signed `com.google.android.GoogleCamera`, enable its scope and record stock startup/capture behavior with every module switch off.
- [ ] Capture a cold-start log and a stock reference photo. Record which Camera processes actually perform the relevant flag reads.

### 2. Prove that DexKit finds the correct methods

Files: `discovery/DynamicResolver.kt`, `discovery/Targets.kt` under `app/src/main/kotlin/dev/pixelcamera/dynamic/`.

- [ ] Run the resolver against the installed base/split APKs and inspect the returned methods against the decompiled implementation. Confirm the boolean reader family and where the descriptor stores its key.
- [ ] Strengthen matching with actual flag construction, field-use or call relationships. Multiple strings in a declaration class and matching parameter types alone do not prove that a candidate is the intended reader.
- [ ] Verify the assumptions of one String key field and two to four readers against the target APK. Reject unsupported layouts and ambiguous matches with actionable diagnostics; keep obfuscated names out of discovery inputs.
- [ ] Add an Android/native DexKit fixture that tests real queries against renamed descriptor/reader classes, a decoy reader family, inherited keys and resource-only splits. Existing JVM tests do not exercise native discovery.

### 3. Verify bootstrap and settings transport

Files: `CameraModule.kt`, `CameraApp.kt`.

- [ ] Confirm the module loads in the correct Camera process, DexKit's native library loads there, and hooks install before the relevant flags are first consumed. Handle bootstrap-hook failures without disrupting Camera startup.
- [ ] Verify master/feature settings reach `getRemotePreferences()` after Camera is force-stopped and reopened. Test first installation, framework reconnect, module UI closed and device reboot; document the required restart behavior.
- [ ] Record a bounded runtime diagnostic showing an actual allowlisted key being overridden. Confirm unknown keys and disabled features call the original implementation exactly once and preserve its exceptions.
- [ ] Prevent a failed installation from leaving a feature partially active: validate all required targets first, retain hook handles where supported, and roll back or skip the complete feature on installation failure.

### 4. Complete one Camera Looks path

Files: `patch/FlagPolicy.kt`, `CameraModule.kt`; references: [docs/PORTING.md](PORTING.md).

- [ ] Verify which Looks flags are actually read and whether they select the real manager, state provider and UI controls. Do not treat a visible menu as proof that Looks processing works.
- [ ] If flags are insufficient, dynamically discover and hook the required eligibility/provider paths using semantic anchors and validated signatures. Resolve their dependencies before enabling the feature; do not reuse the upstream helper's fixed obfuscated descriptors.
- [ ] Select an existing non-default preset and confirm that selection reaches the capture pipeline and persists as expected across Camera restarts.
- [ ] Compare controlled stock / Looks-off / Looks-on captures. Confirm an actual saved-image effect, a consistent viewfinder preview, successful saving and correct gallery review. Limit the supported modes/lenses to those tested.
- [ ] Keep original signing, provider authorities, Photos IPC and native model/TPU routing intact. Add a device-specific processing workaround only if this original-package setup demonstrates that it needs one.

### 5. Make failure and recovery usable

Files: `ui/MainActivity.kt`, `CameraApp.kt`, `discovery/TargetCache.kt`.

- [ ] Show separate states for framework connection, settings synchronized, discovery resolved and runtime hooks installed. The current UI only confirms connection and a scan; add a minimal runtime-status channel with timestamps/process/version or an explicit log-verification step.
- [ ] Handle package-diagnostic failures as scan errors. `PackageDiagnostics.report()` currently runs outside the scan's `runCatching`; a failure must not leave the user without a useful result.
- [ ] Surface preference-write failures and pending synchronization. Keep unverified features visibly experimental and give a clear force-stop/reopen instruction after settings changes.
- [ ] Revalidate cached targets as rigorously as fresh targets: instance/concrete boolean methods, a consistent descriptor type, distinct readers and a unique key field. Test corrupt/truncated caches, stale APKs/splits, and resolver schema changes; add a practical cache-reset path.
- [ ] Measure cold and cached startup time, including full APK hashing. Reduce repeated work if it causes unacceptable delay; do not move hook installation after the flag reads it must intercept.
- [ ] Verify recovery by disabling the master switch and restarting Camera, including after a failed scan or failed hook install.

### 6. Validate and document the supported result

- [ ] Run `./gradlew testDebugUnitTest lintDebug assembleDebug` from the normal `/workspace` project root and verify packaged Xposed metadata and scope.
- [ ] On the selected device, test cold launch, repeated launches/captures, Camera restart, reboot, feature on/off and a missing/ambiguous fingerprint. Check normal Photo, video, portrait and gallery behavior for regressions where those modes are available.
- [ ] Update `VALIDATION.md` with the tested device/version matrix, discovery evidence, actual installed-hook counts, image comparisons, startup measurements and remaining limitations. Keep build results separate from device results.

## MVP acceptance checklist

- [ ] One documented device/APK/framework combination resolves and installs every required hook without a hardcoded obfuscated-name fallback.
- [ ] One basic Looks preset visibly affects both preview and saved output; captures save reliably in the documented supported mode.
- [ ] Settings survive the documented restart/reboot flow; unknown flags and disabled features retain stock behavior.
- [ ] Unsupported fingerprints skip the feature with a clear reason; disabling the module provides a tested recovery path.
- [ ] The UI/documentation distinguish a successful scan from successful hooks and verified camera functionality.

## P1 — Expand after the first MVP

- [ ] Validate Pro controls individually: focus, shutter, ISO, lens selector and CCT; port only controller hooks proven necessary for actual capture behavior.
- [ ] Validate Creator drawer, teleprompter, audio visualization and framing independently.
- [ ] Validate stock quick-access customization and tick sliders before adding custom controls/resources.
- [ ] Add a second Camera version/device fixture and test rescanning after an APK update. Record supported fingerprints instead of assuming the first layout generalizes.
- [ ] Set up stable module release signing, a release/minification smoke test and reproducible install/update instructions.

## Deferred beyond MVP

Extra Looks, custom exposure controls, 10x zoom entries, resource injection, native Tomte/Halide/grain changes, and HDR/model overrides remain in the porting backlog. Do not import clone-specific Motion disabling, signature bypasses or CPU-only portrait fallbacks by default. Save to Project requires both a compatible Photos RPC implementation and an accepted package identity.

- [x] Validate that the AV1 option appears under **Video format** on GrapheneOS with Camera 10.4.117 (build `69481630`).
- [ ] Verify the codec of a saved AV1 clip and test HDR fallback.
