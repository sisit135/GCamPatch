package dev.pixelcamera.dynamic.patch
import org.junit.Assert.*
import org.junit.Test
class FlagPolicyTest {
    @Test fun disabledFeaturesDoNotChangeStockBehavior() {
        FlagPolicy.anchors.forEach { assertNull(FlagPolicy.override(it) { false }) }
    }
    @Test fun onlyExactReviewedKeysAreOverridden() {
        assertEquals(true, FlagPolicy.override("camera.sauce_enabled") { it == "looks" })
        assertNull(FlagPolicy.override("camera.sauce.unknown_pipeline_flag") { true })
        assertNull(FlagPolicy.override("camera.lasagna.use_darwinn") { true })
        assertNull(FlagPolicy.override("camera.gouda.mantis") { true })
    }
    @Test fun originalSignedPackageIntegrationsAreNeverDisabled() {
        listOf("camera.lasagna.use_darwinn", "camera.gouda.mantis", "camera.lasagna.motion_model",
            "camera.lasagna.saliency_model").forEach { key -> assertNull(FlagPolicy.override(key) { true }) }
    }
    @Test fun featureSwitchesAreIndependent() {
        assertNull(FlagPolicy.override("camera.enable_granite") { it == "looks" })
        assertEquals(true, FlagPolicy.override("camera.enable_granite") { it == "creator" })
    }
}
