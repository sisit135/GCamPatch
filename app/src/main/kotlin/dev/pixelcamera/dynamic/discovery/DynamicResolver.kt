package dev.pixelcamera.dynamic.discovery

import dev.pixelcamera.dynamic.patch.FlagPolicy
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.enums.UsingType
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.zip.ZipFile

/** No obfuscated class, method or field names are used as discovery inputs. */
object DynamicResolver {
    private val nativeLoaded by lazy { System.loadLibrary("dexkit"); true }
    fun resolve(apks: List<String>, loader: ClassLoader): ScanResult {
        val evidence = mutableListOf<String>()
        return withDex(apks) { bridges ->
            // Stable flag strings -> declaration classes -> static descriptor types.
            val types = linkedMapOf<String, MutableSet<String>>()
            bridges.forEach { (_, bridge) ->
                FlagPolicy.anchors.forEach { key ->
                    val declarations = bridge.findClass { matcher { usingEqStrings(listOf(key)) } }
                    declarations.forEach { declaration ->
                        declaration.fields.filter { Modifier.isStatic(it.modifiers) }
                            .map { it.typeName }.distinct()
                            .filterNot { it.startsWith("java.") || it.startsWith("android.") }
                            .forEach { types.getOrPut(it) { linkedSetOf() }.add(key) }
                    }
                }
            }
            val viable = types.filter { (name, keys) ->
                keys.size >= 2 && runCatching { keyField(Class.forName(name, false, loader)) != null }.getOrDefault(false)
            }
            evidence += "${viable.size} descriptor types with >=2 stable flag anchors and one key field"
            val groups = linkedMapOf<String, MutableSet<MethodRef>>()
            bridges.forEach { (apk, bridge) ->
                viable.forEach { (type, keys) ->
                    val methods = bridge.findMethod {
                        matcher { returnType("boolean"); paramTypes(type) }
                    }.filter { !Modifier.isAbstract(it.modifiers) && !Modifier.isStatic(it.modifiers) }
                    methods.forEach { method ->
                        val ref = MethodRef(method.className, method.methodName, type)
                        if (runCatching { ref.resolve(loader) }.isSuccess) {
                            groups.getOrPut("${ref.owner}|$type") { linkedSetOf() }.add(ref)
                        }
                    }
                    evidence += "$type: ${keys.sorted().joinToString()}, ${methods.size} boolean readers in ${apk.substringAfterLast('/')}"
                }
            }
            val family = selectReaderFamily(groups.values)
            if (family == null) return@withDex ScanResult(emptyList(), evidence,
                "Skipped: expected one reader family, found ${groups.values.count { it.size in 2..4 }}. Capture diagnostics and refine fingerprints.")
            ScanResult(family, evidence,
                "Resolved ${family.size} readers. Runtime installation is reported in LSPosed logs.")
        }
    }

    fun creatorGetters(apks: List<String>, loader: ClassLoader, readers: List<MethodRef>): List<Method> =
        withDex(apks) { bridges ->
            val readerOwner = readers.map { it.owner }.distinct().singleOrNull()
                ?: return@withDex emptyList()
            val readerNames = readers.map { it.name }.toSet()
            val argument = readers.map { it.argument }.distinct().singleOrNull()
                ?: return@withDex emptyList()
            val anchors = listOf("camera.enable_granite", "camera.enable_biotite", "camera.enable_slate")
            val groups = bridges.values.flatMap { bridge ->
                bridge.findClass { matcher { usingEqStrings(anchors) } }.map { holder ->
                    holder.methods.filter { candidate ->
                        Modifier.isStatic(candidate.modifiers) && candidate.returnTypeName == "boolean" &&
                            candidate.paramTypeNames == listOf(readerOwner) &&
                            candidate.invokes.filter {
                                it.className == readerOwner && it.paramTypeNames == listOf(argument) &&
                                    it.returnTypeName == "boolean"
                            }.map { it.methodName }.toSet() == readerNames
                    }
                }
            }
            groups.singleOrNull()?.takeIf { it.size == 7 }?.map { it.getMethodInstance(loader) }.orEmpty()
        }

    fun brightnessSetter(apks: List<String>, loader: ClassLoader): Method? = withDex(apks) { bridges ->
        val layout = "Landroid/view/WindowManager\$LayoutParams;"
        val candidates = bridges.values.flatMap { bridge ->
            bridge.findMethod {
                matcher {
                    returnType("void")
                    paramTypes("float")
                    addUsingField("${layout}->screenBrightness:F", UsingType.Write)
                    addInvoke("Landroid/view/Window;->setAttributes(${layout})V")
                }
            }.filter { method ->
                !Modifier.isStatic(method.modifiers) && method.callers.any {
                    it.className == method.className && it.descriptor.endsWith("(I)V")
                }
            }
        }
        candidates.singleOrNull()?.getMethodInstance(loader)
    }

    fun videoEncoder(apks: List<String>, loader: ClassLoader): Constructor<*>? = withDex(apks) { bridges ->
        bridges.values.flatMap { bridge ->
            bridge.findMethod {
                matcher {
                    name("<init>")
                    paramCount(10, 20)
                    usingEqStrings("bitrate", "capture-rate", "color-format")
                    addInvoke("Landroid/media/MediaFormat;->setInteger(Ljava/lang/String;I)V")
                    addInvoke("Landroid/media/MediaCodec;->configure(Landroid/media/MediaFormat;Landroid/view/Surface;Landroid/media/MediaCrypto;I)V")
                }
            }
        }.singleOrNull()?.getConstructorInstance(loader)
    }

    fun videoRequestFactory(apks: List<String>, loader: ClassLoader): Method? = withDex(apks) { bridges ->
        val builder = "Landroid/hardware/camera2/CaptureRequest\$Builder;"
        bridges.values.flatMap { bridge ->
            bridge.findMethod {
                matcher {
                    usingEqStrings("CXCP#createCaptureRequest-")
                    addInvoke("Landroid/hardware/camera2/CameraDevice;->createCaptureRequest(I)$builder")
                    addInvoke("${builder}->build()Landroid/hardware/camera2/CaptureRequest;")
                }
            }
        }.singleOrNull()?.getMethodInstance(loader)
    }

    fun proDragCallbacks(apks: List<String>, loader: ClassLoader, focusLabel: Int, focusSlider: Int): Map<String, Method> =
        withDex(apks) { bridges ->
            val gesture = bridges.values.flatMap { bridge ->
                bridge.findClass {
                    matcher {
                        superClass("java.lang.Enum")
                        usingEqStrings("HORIZONTAL_DRAG", "DRAG_END", "TAP_GESTURE")
                    }
                }
            }.singleOrNull() ?: return@withDex emptyMap()
            val anchors = listOf("ISO" to "isoSlider", "Shutter speed" to "shutterSpeedSlider")
            val controllers = anchors.map { (label, anchor) ->
                val matches = bridges.values.flatMap { bridge ->
                    bridge.findMethod { matcher { paramCount(0); usingEqStrings(anchor) } }
                }
                label to matches.singleOrNull()?.declaredClass
            }.toMutableList()
            if (focusLabel != 0 && focusSlider != 0) {
                val matches = bridges.values.flatMap { bridge ->
                    bridge.findMethod {
                        matcher {
                            paramCount(0)
                            usingNumbers(focusLabel, focusSlider)
                            addInvoke("Landroid/content/res/Resources;->getString(I)Ljava/lang/String;")
                        }
                    }
                }
                controllers += "Focus" to matches.singleOrNull()?.declaredClass
            }
            val valueTypes = mapOf("ISO" to "int", "Shutter speed" to "long", "Focus" to "float")
            controllers.mapNotNull { (label, controller) ->
                val candidates = controller?.methods.orEmpty().filter { method ->
                    method.paramTypeNames == listOf(valueTypes.getValue(label), "boolean", gesture.name) &&
                        method.returnTypeName == "void" && !Modifier.isStatic(method.modifiers) &&
                        if (label == "Focus") {
                            // Focus clamps the value before checking the commit argument.
                            method.opCodes.contains(0x39) && method.invokes.any {
                                it.descriptor == "Landroid/util/Range;->getLower()Ljava/lang/Comparable;"
                            }
                        } else {
                            // if-nez (commit), then goto (return).
                            method.opCodes.take(2) == listOf(0x39, 0x28)
                        }
                }
                candidates.singleOrNull()?.let { label to it.getMethodInstance(loader) }
            }.toMap()
        }

    data class JpegTargets(
        val requestProvider: Method,
        val requestOption: Constructor<*>,
        val encoderOptions: Constructor<*>,
        val encoderQuality: Method,
    )

    fun jpegTargets(apks: List<String>, loader: ClassLoader): JpegTargets? = withDex(apks) { bridges ->
        val requestKey = "android.hardware.camera2.CaptureRequest\$Key"
        val jpegKey = "Landroid/hardware/camera2/CaptureRequest;->JPEG_QUALITY:Landroid/hardware/camera2/CaptureRequest\$Key;"
        val providers = bridges.values.flatMap { bridge ->
            bridge.findMethod {
                matcher {
                    paramCount(0)
                    returnType("java.lang.Object")
                    addUsingField(jpegKey, UsingType.Read)
                    addInvoke("Ljava/lang/Byte;->valueOf(B)Ljava/lang/Byte;")
                    addInvoke { name("<init>"); paramTypes(requestKey, "java.lang.Object") }
                }
            }
        }
        val provider = providers.singleOrNull() ?: return@withDex null
        val requestOption = provider.invokes.distinctBy { it.descriptor }.singleOrNull {
            it.methodName == "<init>" && it.paramTypeNames == listOf(requestKey, "java.lang.Object")
        } ?: return@withDex null
        // The SWIG JNI bridge retains its native symbol names across obfuscation.
        val encoder = "Lcom/google/googlex/gcam/JpgEncodeOptions;"
        val jni = "Lcom/google/googlex/gcam/GcamModuleJNI;"
        val setters = bridges.values.flatMap { bridge ->
            bridge.findMethod {
                matcher {
                    paramTypes("int")
                    returnType("void")
                    addInvoke("${jni}->JpgEncodeOptions_quality_set(J${encoder}I)V")
                }
            }
        }
        val setter = setters.singleOrNull() ?: return@withDex null
        val optionsClass = setter.declaredClass?.takeIf { it.descriptor == encoder } ?: return@withDex null
        val constructor = optionsClass.methods.singleOrNull { method ->
            method.methodName == "<init>" && method.paramCount == 0 &&
                method.invokes.any { it.descriptor == "${jni}->new_JpgEncodeOptions()J" }
        } ?: return@withDex null
        JpegTargets(
            provider.getMethodInstance(loader),
            requestOption.getConstructorInstance(loader),
            constructor.getConstructorInstance(loader),
            setter.getMethodInstance(loader).apply { isAccessible = true },
        )
    }

    private inline fun <T> withDex(apks: List<String>, block: (Map<String, DexKitBridge>) -> T): T {
        check(nativeLoaded)
        val bridges = linkedMapOf<String, DexKitBridge>()
        try {
            apks.forEach { apk ->
                val hasDex = ZipFile(apk).use { zip ->
                    zip.entries().asSequence().any { it.name.matches(Regex("classes[0-9]*\\.dex")) }
                }
                if (hasDex) bridges[apk] = DexKitBridge.create(apk)
            }
            return block(bridges)
        } finally {
            bridges.values.forEach { runCatching { it.close() } }
        }
    }
}
