package dev.pixelcamera.dynamic.patch

enum class JpegQuality(val percent: Int, val label: String) {
    STOCK(0, "Stock"),
    HIGH(98, "98%"),
    MAXIMUM(100, "100%");

    companion object {
        const val KEY = "jpeg_quality"

        fun fromPercent(percent: Int): JpegQuality = entries.firstOrNull { it.percent == percent } ?: STOCK
    }
}
