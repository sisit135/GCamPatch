package dev.pixelcamera.dynamic

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.hardware.camera2.CaptureRequest
import android.media.MediaCodecList
import android.media.MediaFormat
import android.util.Log
import dev.pixelcamera.dynamic.discovery.DynamicResolver
import dev.pixelcamera.dynamic.discovery.TargetCache
import dev.pixelcamera.dynamic.discovery.keyField
import dev.pixelcamera.dynamic.patch.FlagPolicy
import dev.pixelcamera.dynamic.patch.JpegQuality
import dev.pixelcamera.dynamic.patch.VideoBitrate
import dev.pixelcamera.dynamic.patch.VideoHooks
import dev.pixelcamera.dynamic.patch.VideoStabilization
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import java.io.File
import java.lang.reflect.Executable
import java.util.concurrent.atomic.AtomicBoolean

class CameraModule : XposedModule() {
    private val started = AtomicBoolean()
    override fun onPackageReady(param: PackageReadyParam) {
        if (param.packageName != CameraApp.CAMERA) return
        val preferences = runCatching { getRemotePreferences(CameraApp.GROUP) }.getOrElse {
            Log.e(TAG, "Remote preferences unavailable; skipping", it)
            return
        }
        if (!preferences.getBoolean("enabled", false)) return
        val attach = Application::class.java.getDeclaredMethod("attach", Context::class.java)
        hook(attach).intercept(object : XposedInterface.Hooker {
            override fun intercept(chain: XposedInterface.Chain): Any? {
                val result = chain.proceed()
                if (started.compareAndSet(false, true)) {
                    val context = chain.args[0] as Context
                    runCatching { install(context, param.classLoader, preferences) }
                        .onFailure { Log.e(TAG, "Discovery/install failed; camera methods left unchanged where unhooked", it) }
                }
                return result
            }
        })
    }
    private fun install(context: Context, loader: ClassLoader, preferences: SharedPreferences) {
        val apks = listOf(context.applicationInfo.sourceDir) + context.applicationInfo.splitSourceDirs.orEmpty()
        val video = VideoHooks(this, preferences)
        if (VideoBitrate.from(preferences.getString(VideoBitrate.KEY, null)) != VideoBitrate.STOCK) {
            runCatching { video.installBitrate(apks, loader) }
                .onFailure { Log.w(TAG, "Video bitrate discovery/install failed", it) }
        }
        if (VideoStabilization.from(preferences.getString(VideoStabilization.KEY, null)) != VideoStabilization.STANDARD) {
            runCatching { video.installStabilization(context, apks, loader) }
                .onFailure { Log.w(TAG, "Video stabilization discovery/install failed", it) }
        }
        if (preferences.getBoolean(CameraApp.BRIGHTNESS, false)) {
            runCatching {
                val setter = DynamicResolver.brightnessSetter(apks, loader)
                if (setter == null) {
                    Log.i(TAG, "Brightness skipped: expected one viewfinder setter")
                } else {
                    deoptimize(setter)
                    hook(setter).intercept(object : XposedInterface.Hooker {
                        override fun intercept(chain: XposedInterface.Chain): Any? =
                            if (preferences.getBoolean("enabled", false) && preferences.getBoolean(CameraApp.BRIGHTNESS, false))
                                chain.proceed(arrayOf<Any>(1f))
                            else chain.proceed()
                    })
                    Log.i(TAG, "Installed viewfinder brightness hook on $setter")
                }
            }.onFailure { Log.w(TAG, "Brightness discovery/install failed", it) }
        }
        if (preferences.getBoolean("pro", false)) {
            runCatching { installProDrag(context, apks, loader, preferences) }
                .onFailure { Log.w(TAG, "Pro slider discovery/install failed", it) }
        }
        if (readJpegQuality(preferences) != JpegQuality.STOCK) {
            runCatching { installJpegQuality(apks, loader, preferences) }
                .onFailure { Log.w(TAG, "JPEG quality discovery/install failed", it) }
        }
        val hasAv1Encoder by lazy {
            runCatching {
                // Camera uses the first encoder registered for this MIME in ALL_CODECS.
                MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.firstOrNull { codec ->
                    codec.isEncoder && MediaFormat.MIMETYPE_VIDEO_AV1 in codec.supportedTypes
                }?.isHardwareAccelerated == true
            }.getOrDefault(false)
        }
        val fingerprint = TargetCache.fingerprint(apks, BuildConfig.VERSION_CODE)
        val file = File(context.codeCacheDir, "pixel-camera-dynamic/targets.json")
        val cached = TargetCache.read(file, fingerprint, loader)
        val targets = cached ?: DynamicResolver.resolve(apks, loader).let { scan ->
            Log.i(TAG, scan.report())
            if (!scan.resolved) return
            runCatching { TargetCache.write(file, fingerprint, scan.targets) }
                .onFailure { Log.w(TAG, "Could not cache scan", it) }
            scan.targets
        }
        val methods = targets.map { it.resolve(loader) }
        val fields = methods.map { requireNotNull(keyField(it.parameterTypes.single())) }
        var installed = 0
        methods.zip(fields).forEach { (method, field) ->
            runCatching {
                deoptimize(method)
                hook(method).intercept(object : XposedInterface.Hooker {
                    override fun intercept(chain: XposedInterface.Chain): Any? {
                        val replacement = runCatching {
                            if (!preferences.getBoolean("enabled", false)) return@runCatching null
                            val argument = chain.args.firstOrNull() ?: return@runCatching null
                            val key = field.get(argument) as? String ?: return@runCatching null
                            FlagPolicy.override(key) { preferences.getBoolean(it, false) && (it != "av1" || hasAv1Encoder) }
                        }.getOrNull()
                        return replacement ?: chain.proceed()
                    }
                })
                installed++
            }.onFailure { Log.e(TAG, "Failed to hook $method", it) }
        }
        if (preferences.getBoolean("creator", false)) {
            runCatching {
                val getters = DynamicResolver.creatorGetters(apks, loader, targets)
                getters.forEach { getter ->
                    deoptimize(getter)
                    hook(getter).intercept(object : XposedInterface.Hooker {
                        override fun intercept(chain: XposedInterface.Chain): Any? =
                            if (preferences.getBoolean("enabled", false) && preferences.getBoolean("creator", false))
                                true
                            else chain.proceed()
                    })
                }
                Log.i(TAG, "Installed ${getters.size}/7 Creator getters")
            }.onFailure { Log.w(TAG, "Creator getter installation failed", it) }
        }
        Log.i(TAG, "Installed $installed/${methods.size} readers; cache=${cached != null}; process=${Application.getProcessName()}")
    }

    private fun installProDrag(context: Context, apks: List<String>, loader: ClassLoader, preferences: SharedPreferences) {
        val resources = context.resources
        val callbacks = DynamicResolver.proDragCallbacks(
            apks, loader,
            resources.getIdentifier("auto_focus_button_desc", "string", context.packageName),
            resources.getIdentifier("focus_controls_slider", "id", context.packageName),
        )
        for (label in listOf("ISO", "Shutter speed", "Focus")) {
            val method = callbacks[label]
            if (method == null) {
                Log.i(TAG, "$label live dragging skipped: no unique slider callback")
                continue
            }
            runCatching {
                deoptimize(method)
                hook(method).intercept { chain ->
                    val gesture = chain.args[2] as? Enum<*>
                    if (preferences.getBoolean("enabled", false) && preferences.getBoolean("pro", false) &&
                        chain.args[1] == false && gesture?.name == "HORIZONTAL_DRAG"
                    ) {
                        chain.proceed(arrayOf(chain.args[0], true, gesture))
                    } else {
                        chain.proceed()
                    }
                }
                Log.i(TAG, "Installed $label live dragging on $method")
            }.onFailure { Log.w(TAG, "Failed to install $label live dragging", it) }
        }
    }

    private fun installJpegQuality(apks: List<String>, loader: ClassLoader, preferences: SharedPreferences) {
        val targets = DynamicResolver.jpegTargets(apks, loader)
        if (targets == null) {
            Log.i(TAG, "JPEG quality skipped: Camera2 and Gcam encoder targets must both resolve")
            return
        }
        val ready = AtomicBoolean()
        val requestQuality = ThreadLocal<JpegQuality>()
        val handles = mutableListOf<XposedInterface.HookHandle>()
        fun register(target: Executable, interceptor: XposedInterface.Hooker) {
            deoptimize(target)
            handles += hook(target).intercept(interceptor)
        }
        fun quality() = if (ready.get()) readJpegQuality(preferences) else JpegQuality.STOCK
        try {
            register(targets.requestOption) { chain ->
                val quality = requestQuality.get()
                val key = chain.args[0]
                if (quality != null && key == CaptureRequest.JPEG_QUALITY && chain.args[1] is Byte) {
                    chain.proceed(arrayOf(key, quality.percent.toByte()))
                } else {
                    chain.proceed()
                }
            }
            register(targets.requestProvider) { chain ->
                val quality = quality()
                if (quality == JpegQuality.STOCK) {
                    chain.proceed()
                } else {
                    val previous = requestQuality.get()
                    requestQuality.set(quality)
                    try {
                        chain.proceed()
                    } finally {
                        if (previous == null) requestQuality.remove() else requestQuality.set(previous)
                    }
                }
            }
            register(targets.encoderQuality) { chain ->
                val quality = quality()
                if (quality == JpegQuality.STOCK) chain.proceed()
                else chain.proceed(arrayOf<Any>(quality.percent))
            }
            register(targets.encoderOptions) { chain ->
                val result = chain.proceed()
                val quality = quality()
                if (quality != JpegQuality.STOCK) {
                    runCatching { targets.encoderQuality.invoke(chain.thisObject, quality.percent) }
                        .onFailure { Log.w(TAG, "Failed to set initial Gcam JPEG quality", it) }
                }
                result
            }
        } catch (failure: Throwable) {
            handles.asReversed().forEach { handle ->
                runCatching { handle.unhook() }.onFailure { Log.w(TAG, "JPEG hook rollback failed", it) }
            }
            throw failure
        }
        ready.set(true)
        Log.i(TAG, "Installed JPEG quality hooks on ${targets.requestProvider} and ${targets.encoderQuality.declaringClass.name}")
    }

    private fun readJpegQuality(preferences: SharedPreferences): JpegQuality = runCatching {
        if (preferences.getBoolean("enabled", false)) JpegQuality.fromPercent(preferences.getInt(JpegQuality.KEY, 0))
        else JpegQuality.STOCK
    }.getOrDefault(JpegQuality.STOCK)

    companion object { const val TAG = "PixelCameraDynamic" }
}
