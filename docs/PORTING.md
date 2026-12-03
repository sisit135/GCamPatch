# Runtime porting matrix

The module uses DexKit to discover hooks in the original signed Camera APK at runtime.

| Feature | Status | Progress and remaining work |
| --- | --- | --- |
| Pro controls | **Working** | User-reported. Includes availability overrides and live dragging for ISO, shutter speed and manual focus. |
| AV1 format picker | **Validated on device** | AV1 appears under **Video format** on GrapheneOS with Camera 10.4.117 (build `69481630`). |
| AV1 recording | **WIP** | Verify the saved codec and HDR fallback. |
| Camera Looks | **WIP** | Flag overrides are in place. Port the manager, UI providers, and preview and capture processing. |
| Creator Suite | **WIP** | Flag overrides and seven availability getters are in place. Verify the tools individually. |
| Quick Access | **WIP** | Flag overrides are in place. Custom controls and UI integration remain. |
| Video bitrate | **WIP** | Stock, High and Ultra are in the module dashboard. Verify saved bitrates and port the in-Camera settings entry. |
| Video stabilization | **WIP** | Standard, OIS only and Off are implemented for CameraPipe recording requests. Verify on-device. |
| Maximum viewfinder brightness | **WIP** | Setter hook implemented. Verify viewfinder transitions and restore behavior. |
| JPEG quality and denoise | **WIP** | Camera2 and Gcam JPEG quality overrides implemented. Verify saved JPEGs and port denoise tuning. |
| Save to Project | **Blocked** | Requires a compatible Photos RPC service. |
| Native Looks and Tomte Grain | **Statically traced** | Frame metadata matches on 10.4 and 11.1. The grain finalizer matches only on the inspected 11.1 build. [Version guards and hook plan](TOMTE.md) |
| 10× zoom, photo-saving fixes and HDR/model options | **Backlog** | Requires target-specific discovery and validation. |

## Add a patch

Choose stable semantic anchors and call relationships, validate all signatures/fields, reject ambiguous matches, and resolve a feature's dependencies before installing hooks. Use independent settings defaulting off. Preserve originals outside the reviewed policy. Add fixtures for renamed and ambiguous matches and verify on-device. Bump the resolver schema after match changes.

## Original signing

Original package signing avoids clone certificate mismatch but does not supply a missing Photos service, sensor capability or permission. Upstream Creator Suite research reports missing `InitializeProjectManagement` / `CreateProject` RPCs despite the root README's signature explanation. A visible `io.grpc.action.BIND` endpoint alone proves neither method exists.

## AV1 on Camera 10.4

APKPure supplied the Google-signed `10.4.117.936816638.14` base APK (build `69481630`). Its SHA-256 is `1584b19281e23788127895ff1754a450fbbf1bac080206159bc0c2e9358ba1a3`. [APKPure release](https://apkpure.net/google-camera/com.google.android.GoogleCamera/download/10.4.117.936816638.14)

Both stock settings XML layouts define **Video format** (`pref_codec_format`) with HEVC, AVC and AV1. On this build, `ncv.a(Context)` adds that preference to the hidden list if either condition fails. `hpu.a(htb)` requires both Jellybean flags through `htb.o(hqs)`. `qst.d()` requires the first encoder for `video/av01` to be hardware accelerated. `ndi.aq()` removes the hidden preference from the settings screen. When it is visible, the screen removes the legacy **Store videos efficiently** switch. `gol.a()` checks the same pair of conditions and maps the saved `av1` value to encoder ID `8`.

The upstream Morphe patch on 11.1 returns true for both flag prefixes at the bytecode reader. GCamBoost applies the same two exact flag overrides on supported Pixel 8 and 9 models, including Camera 10.4. Both rely on Camera's own encoder check. This module resolves the readers with DexKit and also checks the first registered AV1 encoder before overriding the flags. [Morphe AV1 patch](https://github.com/Akshayykadam/Pixel-Camera/blob/78c08f9efb86a938f3b216161cd9626f34c9231b/morphe-patches/patches/src/main/kotlin/app/morphe/patches/pixelcamera/video/Av1VideoEncodingPatch.kt) · [GCamBoost v1.4.1](https://github.com/klab7/GCamBoost/releases/tag/141-1.4.1)

The tester reported that the picker worked on GrapheneOS after resolving a dynamic code injection block.

## Video bitrate and stabilization

On Camera 10.4 build `69481630`, the encoder is `qmf` and the request factory is `rx.b`. On 11.1 build `69703284`, they are `uuy` and `th.a`. The encoder matcher combines the bitrate, capture-rate and color-format strings with the MediaCodec configure call. The module's initial port adjusts the format passed to that call within the matched constructor. Upstream changes the original bitrate write. The controls are in the module dashboard. The request factory matcher combines the CameraPipe trace string with the Camera2 request creation and build calls.

High targets 35 Mbps at 1080p, 70 Mbps at 4K30, and 100 Mbps at 4K60. Ultra targets 50, 110, and 150 Mbps. The module clamps the requested increase to the active codec's advertised range. Stabilization uses the framework CameraDeviceImpl to associate each recording request with its camera ID. The upstream standalone patch also overrides camcorder session parameters. Device testing is pending for recording requests and saved files. [Upstream video controls](https://github.com/Akshayykadam/Pixel-Camera/tree/10b75fab7c4036a836061d3619aea1a9c0845bec#key-features-unlocked)

## Validation limits

The inspected base APK is Google Camera 11.1.040.982810059.19 (69703284), SHA-256 `63e3c67b99e086fa1b4507b8825b185eb8f1e9ff07256ae1a96982466d8a0f24`. Android Build Tools verified the signer SHA-256 `f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83`. The base contains four DEX files. The 24 split APKs in this XAPK contain no DEX. [Malavida download](https://www.malavida.com/en/soft/google-camera/android/download) · [APKMirror certificate record](https://www.apkmirror.com/apk/google-inc/camera/pixel-camera-11-1-040-982810059-19-release/)

Static inspection found the flag readers `ksf.q(kps)` and `ksf.x(kps)`. Seven static boolean methods in the class declaring the granite, biotite and slate keys call both readers. Two instance methods taking a float write the window brightness and apply window attributes. Only `tcc.f(float)` has a same-class caller taking an integer and returning void. These obfuscated names document the observed build. Runtime matching uses the structural evidence.

| Hook | Baseline method | Discovery evidence |
| --- | --- | --- |
| Pro ISO and shutter speed | `qjs.w(int, boolean, syz)`, `qkv.w(long, boolean, syz)` | `isoSlider` and `shutterSpeedSlider` identify the controllers. The callbacks share the `HORIZONTAL_DRAG` gesture enum and begin with a commit check. |
| Pro focus | `qjd.u(float, boolean, syz)` | The focus slider ID and autofocus button description identify the controller. Its callback reads the focus range and checks the commit argument. |
| Camera2 JPEG quality | `pbe.a()`, `vaz(CaptureRequest.Key, Object)` | The provider reads `CaptureRequest.JPEG_QUALITY`, boxes it as a byte, and calls the option constructor. The constructor override is scoped to that provider and key. |
| Gcam JPEG quality | `JpgEncodeOptions()`, `JpgEncodeOptions.b(int)` | Calls into the named JNI allocator and JPEG quality setter identify the two Java wrappers. |

Pro controls are user-reported working. Saved JPEG quality still needs device validation. JVM tests cover policy isolation, inherited and ambiguous key fields, reader-family selection and cache invalidation.
