package dev.pixelcamera.dynamic.discovery
import org.junit.Assert.*
import org.junit.Test
private open class BaseFlag(@JvmField val key: String)
private class BooleanFlag(key: String) : BaseFlag(key)
private class AmbiguousFlag(@JvmField val a: String, @JvmField val b: String)
class KeyFieldTest {
    @Test fun findsInheritedKeyWithoutAnObfuscatedFieldName() {
        val flag = BooleanFlag("camera.sauce")
        assertEquals("camera.sauce", keyField(flag.javaClass)?.get(flag))
    }
    @Test fun rejectsAmbiguousDescriptorFields() { assertNull(keyField(AmbiguousFlag::class.java)) }
}
