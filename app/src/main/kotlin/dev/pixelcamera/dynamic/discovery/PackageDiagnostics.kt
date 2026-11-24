package dev.pixelcamera.dynamic.discovery

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import dev.pixelcamera.dynamic.CameraApp
import java.security.MessageDigest

/** Read-only facts. A signer digest is evidence for comparison, not OEM certificate validation. */
object PackageDiagnostics {
    private const val PHOTOS = "com.google.android.apps.photos"
    fun report(context: Context): String = buildString {
        listOf(CameraApp.CAMERA, PHOTOS).forEach { name ->
            appendLine(runCatching {
                val pkg = context.packageManager.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES)
                val flags = pkg.applicationInfo?.flags ?: 0
                val signers = pkg.signingInfo?.apkContentsSigners.orEmpty().map { signer ->
                    MessageDigest.getInstance("SHA-256").digest(signer.toByteArray())
                        .joinToString("") { "%02x".format(it) }
                }
                "$name ${pkg.versionName} (${pkg.longVersionCode})\n" +
                    "system=${flags and ApplicationInfo.FLAG_SYSTEM != 0}, " +
                    "updatedSystem=${flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0}\n" +
                    "signerSHA256=${signers.joinToString()} (not independently verified)"
            }.getOrElse { "$name: ${it.javaClass.simpleName}" })
        }
        val endpoints = context.packageManager.queryIntentServices(
            Intent("io.grpc.action.BIND").setPackage(PHOTOS), 0,
        ).mapNotNull { it.serviceInfo }.filter { it.exported }
        appendLine("Photos exported gRPC binding services: ${endpoints.size}")
        endpoints.forEach { appendLine("  ${it.name}") }
        appendLine("Binding-service visibility does not prove VideoShareabilityPhotosServer implements the required RPCs.")
        appendLine("Motion, native TPU/model routing, original content-provider checks and Photos IPC are preserved. Hardware/privilege/service support is not inferred from signing alone.")
    }
}
