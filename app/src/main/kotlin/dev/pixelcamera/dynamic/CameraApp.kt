package dev.pixelcamera.dynamic

import android.app.Application
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import dev.pixelcamera.dynamic.patch.FlagPolicy
import dev.pixelcamera.dynamic.patch.JpegQuality
import dev.pixelcamera.dynamic.patch.VideoBitrate
import dev.pixelcamera.dynamic.patch.VideoStabilization

class CameraApp : Application(), XposedServiceHelper.OnServiceListener {
    var connected by mutableStateOf(false)
        private set
    private var service: XposedService? = null
    val prefs: SharedPreferences by lazy { getSharedPreferences(GROUP, MODE_PRIVATE) }
    override fun onCreate() {
        super.onCreate()
        XposedServiceHelper.registerListener(this)
    }
    override fun onServiceBind(service: XposedService) {
        this.service = service
        runCatching { sync() }.onSuccess { connected = true }
    }
    override fun onServiceDied(service: XposedService) {
        this.service = null
        connected = false
    }
    fun enabled(id: String) = prefs.getBoolean(id, false)
    fun set(id: String, value: Boolean) {
        prefs.edit().putBoolean(id, value).apply()
        runCatching { sync() }.onFailure { connected = false }
    }
    fun jpegQuality() = JpegQuality.fromPercent(prefs.getInt(JpegQuality.KEY, 0))

    fun setJpegQuality(quality: JpegQuality) {
        prefs.edit().putInt(JpegQuality.KEY, quality.percent).apply()
        runCatching { sync() }.onFailure { connected = false }
    }

    fun setVideoOption(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
        runCatching { sync() }.onFailure { connected = false }
    }

    private fun sync() {
        val remote = service?.getRemotePreferences(GROUP) ?: return
        val edit = remote.edit()
        edit.putBoolean("enabled", enabled("enabled"))
        FlagPolicy.features.forEach { edit.putBoolean(it.id, enabled(it.id)) }
        edit.putBoolean(BRIGHTNESS, enabled(BRIGHTNESS))
        edit.putInt(JpegQuality.KEY, jpegQuality().percent)
        edit.putString(VideoBitrate.KEY, prefs.getString(VideoBitrate.KEY, VideoBitrate.STOCK.name))
        edit.putString(VideoStabilization.KEY, prefs.getString(VideoStabilization.KEY, VideoStabilization.STANDARD.name))
        check(edit.commit()) { "Remote preference sync failed" }
    }
    companion object {
        const val BRIGHTNESS = "max_brightness"
        const val GROUP = "camera_patches"
        const val CAMERA = "com.google.android.GoogleCamera"
    }
}
