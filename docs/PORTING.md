# Runtime porting matrix

The module uses DexKit to discover hooks in the original signed Camera APK at runtime.

| Upstream area | Status / remaining work |
| --- | --- |
| Boolean feature readers | Structural DexKit discovery implemented; target-device validation required |
| Looks eligibility/enablement/onboarding | Exact-key overrides implemented |
| Pro availability / focus / shutter / ISO / CCT | Exact-key overrides plus live dragging for ISO, shutter speed and manual focus |
| Creator granite / biotite / mica / slate / basalt | Exact-key overrides and seven Creator availability getters implemented |
| Quick access | Exact-key overrides implemented; custom controls/resources not ported |
| Real Looks manager/state/UI providers | Not ported; discover construction and implementation types |
| Extra Looks and selection callbacks | Not ported; discover factories and call relationships |
| Portrait and TPU routing | Original paths preserved; clone fallback intentionally excluded |
| Motion / Lasagna | Stock behavior preserved; no clone-specific disabling |
| Save to Project | Stock IPC retained; compatible Photos RPC service still required |
| Provider identity/checks | Original authorities and signature checks preserved |
| RAW dimensions and photo saving fixes | Not ported; device capture negotiation evidence required |
| 10x zoom controls | Not ported; discover entry factories and UI integration |
| Native Tomte/Halide/grain changes | Not ported; separate symbol/ABI strategy required |
| AV1 video format picker | **Done and validated on device**. The tester confirmed that AV1 appears in **Video format** on GrapheneOS with Camera 10.4.117 (build `69481630`). |
| AV1 recording | Saved-file codec and HDR fallback verification pending. |
| Video bitrate | Stock, High and Ultra presets for the matched camcorder encoder. The bitrate stays within the encoder range and at or above stock. QP limits apply when the encoder advertises support. |
| Video stabilization | Standard, OIS only and Off in the module dashboard. Overrides apply to CameraPipe recording-template requests and use the active camera's advertised stabilization modes. |
| True 50 MP capture | Stock app controls and sensor-mode requests traced. Device and lens support still need verification. |
| Max display brightness | Module toggle overrides the viewfinder brightness setter. The preference lives in the module UI. |
| JPEG quality and denoise | The dashboard sets Camera2 and Gcam JPEG quality to 98% or 100%. Stock is the default. Denoise tuning is pending. |
| HDR/neural model options | Per-device policies pending |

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

On Camera 10.4 build `69481630`, the encoder is `qmf` and the request factory is `rx.b`. On 11.1 build `69703284`, they are `uuy` and `th.a`. The encoder matcher combines the bitrate, capture-rate and color-format strings with the MediaCodec configure call. The request factory matcher combines the CameraPipe trace string with the Camera2 request creation and build calls.

High targets 35 Mbps at 1080p, 70 Mbps at 4K30, and 100 Mbps at 4K60. Ultra targets 50, 110, and 150 Mbps. The module clamps the requested increase to the active codec's advertised range. Stabilization uses the framework CameraDeviceImpl to associate each recording request with its camera ID. The upstream standalone patch also overrides camcorder session parameters. Device testing is pending for recording requests and saved files. [Upstream video controls](https://github.com/Akshayykadam/Pixel-Camera/tree/10b75fab7c4036a836061d3619aea1a9c0845bec#key-features-unlocked)

## True 50 MP

The upstream app patch changes the visibility of the resolution control and skips the Pro-device resolution reset. In the stock 11.1 APK, `rdb.C` writes the fallback resolution selection and disables the resolution control. The method itself operates on app state. Both stock builds query the maximum-resolution stream map and have a Camera2 capture path that sets `SENSOR_PIXEL_MODE` to maximum resolution. The app can request that mode when the camera exposes it. The camera HAL and sensor determine which per-camera stream sizes and combinations can be configured.

The upstream audit attributes non-Pro behavior to `android.permission.CAMERA_HEADLESS_SYSTEM_SERVICE`. Neither inspected stock base manifest requests that permission. The DEX and manifests provide no evidence that this named permission gates 50 MP. To confirm true capture on a device, record the active camera ID, maximum-resolution JPEG and RAW sizes, the returned capture result's sensor pixel mode, and the saved image dimensions. [Upstream 50 MP audit](https://github.com/Akshayykadam/Pixel-Camera/blob/10b75fab7c4036a836061d3619aea1a9c0845bec/CAMERA_ROOT_CAUSE_FIXES_AND_AUDIT.md#18-issue-18-true-50mp-full-resolution-capture-on-pro-devices--device-gating-v109) · [Android Camera2 sensor pixel mode](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest#SENSOR_PIXEL_MODE)

## Validation limits

The inspected base APK is Google Camera 11.1.040.982810059.19 (69703284), SHA-256 `63e3c67b99e086fa1b4507b8825b185eb8f1e9ff07256ae1a96982466d8a0f24`. Android Build Tools verified the signer SHA-256 `f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83`. The base contains four DEX files. The 24 split APKs in this XAPK contain no DEX. [Malavida download](https://www.malavida.com/en/soft/google-camera/android/download) · [APKMirror certificate record](https://www.apkmirror.com/apk/google-inc/camera/pixel-camera-11-1-040-982810059-19-release/)

Static inspection found the flag readers `ksf.q(kps)` and `ksf.x(kps)`. Seven static boolean methods in the class declaring the granite, biotite and slate keys call both readers. Two instance methods taking a float write the window brightness and apply window attributes. Only `tcc.f(float)` has a same-class caller taking an integer and returning void. These obfuscated names document the observed build. Runtime matching uses the structural evidence.

| Hook | Baseline method | Discovery evidence |
| --- | --- | --- |
| Pro ISO and shutter speed | `qjs.w(int, boolean, syz)`, `qkv.w(long, boolean, syz)` | `isoSlider` and `shutterSpeedSlider` identify the controllers. The callbacks share the `HORIZONTAL_DRAG` gesture enum and begin with a commit check. |
| Pro focus | `qjd.u(float, boolean, syz)` | The focus slider ID and autofocus button description identify the controller. Its callback reads the focus range and checks the commit argument. |
| Camera2 JPEG quality | `pbe.a()`, `vaz(CaptureRequest.Key, Object)` | The provider reads `CaptureRequest.JPEG_QUALITY`, boxes it as a byte, and calls the option constructor. The constructor override is scoped to that provider and key. |
| Gcam JPEG quality | `JpgEncodeOptions()`, `JpgEncodeOptions.b(int)` | Calls into the named JNI allocator and JPEG quality setter identify the two Java wrappers. |

Live Pro sliders and saved JPEG quality still need device validation. JVM tests cover policy isolation, inherited and ambiguous key fields, reader-family selection and cache invalidation.
