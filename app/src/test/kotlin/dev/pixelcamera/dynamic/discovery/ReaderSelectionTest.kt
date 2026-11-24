package dev.pixelcamera.dynamic.discovery
import org.junit.Assert.*
import org.junit.Test
class ReaderSelectionTest {
    private fun family(owner: String, arg: String, a: String, b: String) =
        setOf(MethodRef(owner, a, arg), MethodRef(owner, b, arg))
    @Test fun acceptsUniqueFamilyRegardlessOfObfuscatedNames() {
        val renamed = family("renamed.Reader", "renamed.Flag", "alpha", "beta")
        assertEquals(renamed, selectReaderFamily(listOf(renamed))?.toSet())
    }
    @Test fun refusesToChooseBetweenTwoFamilies() {
        assertNull(selectReaderFamily(listOf(family("a", "x", "q", "x"), family("b", "y", "z", "w"))))
    }
    @Test fun missingAndUncorroboratedMatchesAreRejected() {
        assertNull(selectReaderFamily(emptyList()))
        assertNull(selectReaderFamily(listOf(setOf(MethodRef("a", "b", "c")))))
    }
}
