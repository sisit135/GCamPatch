package dev.pixelcamera.dynamic.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dalvik.system.PathClassLoader
import dev.pixelcamera.dynamic.CameraApp
import dev.pixelcamera.dynamic.discovery.PackageDiagnostics
import dev.pixelcamera.dynamic.discovery.DynamicResolver
import dev.pixelcamera.dynamic.patch.FlagPolicy
import dev.pixelcamera.dynamic.patch.JpegQuality
import dev.pixelcamera.dynamic.patch.VideoBitrate
import dev.pixelcamera.dynamic.patch.VideoStabilization
import dev.pixelcamera.dynamic.ui.theme.PixelCameraTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as CameraApp
        setContent { PixelCameraTheme { CameraScreen(app) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CameraScreen(app: CameraApp) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var revision by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(app.prefs.getString("last_report", "No scan yet. Enable the module for Pixel Camera in LSPosed, then verify.")!!) }
    val scope = rememberCoroutineScope()
    fun verify() {
        if (scanning) return
        scanning = true
        scope.launch {
            try {
                report = withContext(Dispatchers.IO) {
                    val identity = PackageDiagnostics.report(app)
                    identity + "\nDiscovery\n" + runCatching {
                        val info = app.packageManager.getApplicationInfo(CameraApp.CAMERA, 0)
                        val pkg = app.packageManager.getPackageInfo(CameraApp.CAMERA, 0)
                        val apks = listOf(info.sourceDir) + info.splitSourceDirs.orEmpty()
                        val loader = PathClassLoader(apks.joinToString(java.io.File.pathSeparator), app.classLoader)
                        "Pixel Camera ${pkg.versionName} (${pkg.longVersionCode})\n" +
                            DynamicResolver.resolve(apks, loader).report()
                    }.getOrElse { "Scan failed: ${it.javaClass.simpleName}: ${it.message}" }
                }
                app.prefs.edit().putString("last_report", report).apply()
            } finally { scanning = false }
        }
    }
    Scaffold(topBar = { TopAppBar(title = { Text("Pixel Camera Dynamic") }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Dashboard", "Diagnostics", "About").forEachIndexed { index, label ->
                    FilterChip(selected = tab == index, onClick = { tab = index }, label = { Text(label) })
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (tab) {
                    0 -> {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            shape = MaterialTheme.shapes.extraLarge) {
                            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(if (app.connected) "Framework connected" else "Framework disconnected", style = MaterialTheme.typography.headlineSmall)
                                Text(if (app.connected) "Settings synced through the Xposed service. Hook installation is recorded in LSPosed logs."
                                    else "Install in a libxposed API 101 compatible framework and enable the Pixel Camera scope.")
                                Button(onClick = { verify() }, enabled = !scanning) { Text(if (scanning) "Scanning…" else "Verify installed camera") }
                                if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
                            }
                        }
                        key(revision) {
                            ToggleCard("Enable runtime patches", "Off by default. Restart Pixel Camera after changing settings.",
                                app.enabled("enabled")) { app.set("enabled", it); revision++ }
                            ToggleCard("Maximum viewfinder brightness", "Use maximum brightness when Camera updates the viewfinder display.",
                                app.enabled(CameraApp.BRIGHTNESS)) { app.set(CameraApp.BRIGHTNESS, it); revision++ }
                            FlagPolicy.features.forEach { feature ->
                                ToggleCard(feature.title, feature.description, app.enabled(feature.id)) {
                                    app.set(feature.id, it); revision++
                                }
                            }
                            ChoiceCard("Video bitrate", VideoBitrate.entries,
                                VideoBitrate.from(app.prefs.getString(VideoBitrate.KEY, null)), VideoBitrate::label) {
                                app.setVideoOption(VideoBitrate.KEY, it.name)
                                revision++
                            }
                            ChoiceCard("Video stabilization", VideoStabilization.entries,
                                VideoStabilization.from(app.prefs.getString(VideoStabilization.KEY, null)), VideoStabilization::label) {
                                app.setVideoOption(VideoStabilization.KEY, it.name)
                                revision++
                            }
                            ChoiceCard("JPEG quality", JpegQuality.entries, app.jpegQuality(), JpegQuality::label) {
                                app.setJpegQuality(it)
                                revision++
                            }
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Original package integrations", style = MaterialTheme.typography.titleMedium)
                                Text("Motion modes, native TPU routing and Google Photos integration keep their original behavior. Clone-specific disabling patches are excluded.")
                                Text("Save to Project also needs a compatible Photos RPC service. Original signing alone does not supply it.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text("Discovery uses stable flag strings and descriptor structure. Missing or ambiguous reader families are skipped.",
                            style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = {
                            app.packageManager.getLaunchIntentForPackage(CameraApp.CAMERA)?.let { intent ->
                                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                app.startActivity(intent)
                            }
                        }) { Text("Open Pixel Camera") }
                    }
                    1 -> {
                        Text("Method discovery", style = MaterialTheme.typography.headlineMedium)
                        Text("This scan verifies discovery, not live hook installation. Runtime status is in LSPosed / logcat under PixelCameraDynamic.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { verify() }, enabled = !scanning) { Text("Rescan") }
                            OutlinedButton(onClick = {
                                (app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                                    .setPrimaryClip(ClipData.newPlainText("Pixel Camera discovery", report))
                            }) { Text("Copy report") }
                        }
                        if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Card { Text(report, Modifier.padding(16.dp), fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall) }
                    }
                    2 -> {
                        Text("A runtime starting point", style = MaterialTheme.typography.headlineMedium)
                        Text("Pixel Camera Dynamic · 0.1.0\nXposed API 101 + DexKit 2.3.0")
                        Text("Project foundation and Material expressive theme adapted from hxreborn/discover-ads-filter (GPL-3.0). Flag policy derived from Akshayykadam/Pixel-Camera (GPL-3.0).")
                        Text("Source references and the porting matrix are included in the project README and docs. No camera APK or native camera library is bundled.")
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ChoiceCard(title: String, options: List<T>, selection: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Card(shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = selection == option,
                        onClick = { onSelect(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    ) { Text(label(option)) }
                }
            }
        }
    }
}

@Composable
private fun ToggleCard(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Card(shape = MaterialTheme.shapes.extraLarge) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}
