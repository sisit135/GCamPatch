package dev.pixelcamera.dynamic.patch

/** Exact keys intentionally avoid upstream's broad startsWith overrides. */
object FlagPolicy {
    data class Feature(val id: String, val title: String, val description: String, val flags: Map<String, Boolean>)
    val features = listOf(
        Feature("looks", "Camera Looks", "Enable the Sauce feature gate. Additional pipeline patches may be needed.",
            mapOf("camera.sauce_enabled" to true, "camera.sauce_eligible" to true,
                "camera.sauce_onboarding_enabled" to true)),
        Feature("pro", "Pro controls", "Enable manual controls and apply ISO, shutter speed and focus while dragging on supported versions.",
            mapOf("camera.ark_enabled" to true, "camera.ark_focus_available" to true,
                "camera.ark_edge_hex" to true, "camera.ark_shutter_speed_available" to true,
                "camera.ark_ISO_available" to true, "camera.ark_lens_selector_available" to true,
                "camera.chameleon" to true, "camera.enable_show_cct" to true)),
        Feature("creator", "Creator suite", "Enable creator drawer, teleprompter, audio and framing gates.",
            listOf("granite", "biotite", "mica", "slate", "basalt").associate { "camera.enable_$it" to true } +
                mapOf("camera.biotite_auto_scroll" to true)),
        Feature("av1", "AV1 video format", "Expose the stock format selector when a hardware AV1 encoder is available.",
            mapOf("camcorder.jellybean_setting" to true, "camcorder_jellybean_feature" to true)),
        Feature("quick_access", "Quick access", "Enable the quick access gate. Does not inject new controls or resources.",
            mapOf("camera.quick_access_customization_enabled" to true,
                "camera.quick_access_tick_sliders_enabled" to true)),
    )
    val anchors = features.flatMap { it.flags.keys }.toSet()
    fun override(key: String, enabled: (String) -> Boolean): Boolean? =
        features.firstOrNull { key in it.flags && enabled(it.id) }?.flags?.get(key)
}
