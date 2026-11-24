package dev.pixelcamera.dynamic.discovery
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
class TargetCacheTest {
    @get:Rule val temporary = TemporaryFolder()
    @Test fun splitAndModuleUpdatesInvalidateFingerprint() {
        val base = temporary.newFile("base.apk").apply { writeText("base fixture") }
        val split = temporary.newFile("split.apk").apply { writeText("split fixture") }
        val paths = listOf(base.path, split.path)
        val original = TargetCache.fingerprint(paths, 1)
        assertEquals(original, TargetCache.fingerprint(paths.reversed(), 1))
        split.writeText("updated split")
        assertNotEquals(original, TargetCache.fingerprint(paths, 1))
        assertNotEquals(TargetCache.fingerprint(paths, 1), TargetCache.fingerprint(paths, 2))
        assertNotEquals(TargetCache.fingerprint(paths, 1), TargetCache.fingerprint(listOf(base.path), 1))
    }
}
