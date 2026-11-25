package dev.pixelcamera.dynamic.patch

import android.content.Context
import android.content.SharedPreferences
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaCrypto
import android.media.MediaFormat
import android.os.Build
import android.util.Log
import android.view.Surface
import dev.pixelcamera.dynamic.CameraModule
import dev.pixelcamera.dynamic.discovery.DynamicResolver
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.util.concurrent.ConcurrentHashMap

internal class VideoHooks(
    private val xposed: XposedInterface,
    private val preferences: SharedPreferences,
) {
    fun installBitrate(apks: List<String>, loader: ClassLoader) {
        val constructor = DynamicResolver.videoEncoder(apks, loader)
        if (constructor == null) {
            Log.i(CameraModule.TAG, "Video bitrate skipped: expected one CDR encoder constructor")
            return
        }
        val configure = MediaCodec::class.java.getMethod(
            "configure", MediaFormat::class.java, Surface::class.java, MediaCrypto::class.java, Int::class.javaPrimitiveType,
        )
        val inEncoder = ThreadLocal<Boolean>()
        installGroup {
            add(configure) { chain ->
                if (inEncoder.get() != true) return@add chain.proceed()
                val preset = VideoBitrate.from(setting(VideoBitrate.KEY))
                val format = chain.args[0] as? MediaFormat
                if (preset != VideoBitrate.STOCK && format != null &&
                    (chain.args[3] as Int) and MediaCodec.CONFIGURE_FLAG_ENCODE != 0
                ) {
                    val adjusted = runCatching {
                        adjustedFormat(chain.thisObject as MediaCodec, format, preset)
                    }.getOrNull()
                    if (adjusted != null) {
                        return@add chain.proceed(chain.args.toTypedArray().apply { this[0] = adjusted })
                    }
                }
                chain.proceed()
            }
            add(constructor) { chain ->
                val previous = inEncoder.get()
                inEncoder.set(true)
                try {
                    chain.proceed()
                } finally {
                    if (previous == null) inEncoder.remove() else inEncoder.set(previous)
                }
            }
        }
        Log.i(CameraModule.TAG, "Installed video bitrate hook for $constructor")
    }

    fun installStabilization(context: Context, apks: List<String>, loader: ClassLoader) {
        val requestFactory = DynamicResolver.videoRequestFactory(apks, loader)
        if (requestFactory == null) {
            Log.i(CameraModule.TAG, "Video stabilization skipped: expected one CameraPipe request factory")
            return
        }
        val cameraManager = context.getSystemService(CameraManager::class.java)
        val cameraDevice = Class.forName("android.hardware.camera2.impl.CameraDeviceImpl")
        val create = cameraDevice.getMethod("createCaptureRequest", Int::class.javaPrimitiveType)
        val build = CaptureRequest.Builder::class.java.getMethod("build")
        val builders = ThreadLocal<MutableMap<CaptureRequest.Builder, String>>()
        val characteristics = ConcurrentHashMap<String, CameraCharacteristics>()
        installGroup {
            add(build) { chain ->
                val builder = chain.thisObject as CaptureRequest.Builder
                val cameraId = builders.get()?.remove(builder) ?: return@add chain.proceed()
                val mode = VideoStabilization.from(setting(VideoStabilization.KEY))
                if (mode != VideoStabilization.STANDARD) {
                    runCatching {
                        val camera = characteristics.getOrPut(cameraId) { cameraManager.getCameraCharacteristics(cameraId) }
                        setStabilization(builder, camera, mode)
                    }.onFailure { Log.w(CameraModule.TAG, "Could not apply video stabilization mode", it) }
                }
                chain.proceed()
            }
            add(create) { chain ->
                val builder = chain.proceed() as CaptureRequest.Builder
                if (chain.args[0] == CameraDevice.TEMPLATE_RECORD) {
                    builders.get()?.put(builder, (chain.thisObject as CameraDevice).id)
                }
                builder
            }
            add(requestFactory) { chain ->
                val previous = builders.get()
                builders.set(mutableMapOf())
                try {
                    chain.proceed()
                } finally {
                    if (previous == null) builders.remove() else builders.set(previous)
                }
            }
        }
        Log.i(CameraModule.TAG, "Installed video stabilization hook for $requestFactory")
    }

    private fun setting(key: String): String? = runCatching {
        if (preferences.getBoolean("enabled", false)) preferences.getString(key, null) else null
    }.getOrNull()

    private fun adjustedFormat(codec: MediaCodec, format: MediaFormat, preset: VideoBitrate): MediaFormat? {
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
        if (!mime.startsWith("video/")) return null
        val capabilities = codec.codecInfo.getCapabilitiesForType(mime)
        val ceiling = capabilities.videoCapabilities?.bitrateRange?.upper ?: return null
        val stock = format.getInteger(MediaFormat.KEY_BIT_RATE)
        val width = format.getInteger(MediaFormat.KEY_WIDTH)
        val height = format.getInteger(MediaFormat.KEY_HEIGHT)
        val fps = if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
            format.getNumber(MediaFormat.KEY_FRAME_RATE)?.toInt() ?: 0
        } else 0
        val target = preset.target(stock, width, height, fps, ceiling)
        if (target == stock) return null
        return MediaFormat(format).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, target)
            if (Build.VERSION.SDK_INT >= 31 && capabilities.isFeatureSupported(CodecCapabilities.FEATURE_QpBounds)) {
                setInteger(MediaFormat.KEY_VIDEO_QP_MIN, preset.qpMin)
                setInteger(MediaFormat.KEY_VIDEO_QP_MAX, preset.qpMax)
            }
        }
    }

    private fun setStabilization(
        builder: CaptureRequest.Builder,
        camera: CameraCharacteristics,
        mode: VideoStabilization,
    ) {
        val eisKey = CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE
        val oisKey = CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE
        val eisOff = CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
        val oisMode = if (mode == VideoStabilization.OIS_ONLY) CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
        else CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF
        val eisSupported = camera.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)?.contains(eisOff) == true
        val oisSupported = camera.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)?.contains(oisMode) == true
        if (!eisSupported || (mode == VideoStabilization.OIS_ONLY && !oisSupported)) return
        val priorEis = builder.get(eisKey)
        builder.set(eisKey, eisOff)
        if (oisSupported) {
            try {
                builder.set(oisKey, oisMode)
            } catch (failure: IllegalArgumentException) {
                builder.set(eisKey, priorEis)
                throw failure
            }
        }
    }

    private fun installGroup(register: HookGroup.() -> Unit) {
        val group = HookGroup()
        try {
            group.register()
        } catch (failure: Throwable) {
            group.handles.asReversed().forEach { runCatching { it.unhook() } }
            throw failure
        }
    }

    private inner class HookGroup {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        fun add(target: Executable, interceptor: XposedInterface.Hooker) {
            xposed.deoptimize(target)
            handles += xposed.hook(target).intercept(interceptor)
        }
    }
}
