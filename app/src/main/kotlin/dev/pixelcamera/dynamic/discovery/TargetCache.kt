package dev.pixelcamera.dynamic.discovery

import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

object TargetCache {
    const val SCHEMA = 2
    fun fingerprint(apks: List<String>, moduleVersion: Int): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("$SCHEMA:$moduleVersion".toByteArray())
        apks.sorted().forEach { path ->
            digest.update(File(path).name.toByteArray())
            File(path).inputStream().buffered().use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
    fun read(file: File, fingerprint: String, loader: ClassLoader): List<MethodRef>? = runCatching {
        val json = JSONObject(AtomicFile(file).openRead().bufferedReader().use { it.readText() })
        check(json.getString("fingerprint") == fingerprint)
        val a = json.getJSONArray("targets")
        val targets = (0 until a.length()).map { MethodRef.read(a.getJSONObject(it)) }
        check(targets.size in 2..4 && targets.map { it.owner }.distinct().size == 1)
        targets.forEach { check(keyField(it.resolve(loader).parameterTypes.single()) != null) }
        targets
    }.getOrNull()
    fun write(file: File, fingerprint: String, targets: List<MethodRef>) {
        file.parentFile?.mkdirs()
        val json = JSONObject().put("fingerprint", fingerprint)
            .put("targets", JSONArray().apply { targets.forEach { put(it.json()) } })
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(json.toString().toByteArray())
            atomic.finishWrite(stream)
        } catch (t: Throwable) {
            atomic.failWrite(stream)
            throw t
        }
    }
}
