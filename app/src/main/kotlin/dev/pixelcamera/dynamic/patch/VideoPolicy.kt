package dev.pixelcamera.dynamic.patch

enum class VideoBitrate(val label: String, val qpMin: Int = 0, val qpMax: Int = 0) {
    STOCK("Stock"),
    HIGH("High", 12, 24),
    ULTRA("Ultra", 10, 20);

    fun target(stock: Int, width: Int, height: Int, fps: Int, encoderMax: Int): Int {
        if (this == STOCK || stock <= 0 || encoderMax <= stock) return stock
        val pixels = width.toLong() * height
        val highFrameRate = fps >= 48 || stock > 54_837_760
        val requested = when {
            pixels >= 0x700000 && highFrameRate -> if (this == HIGH) 100_000_000L else 150_000_000L
            pixels >= 0x700000 -> if (this == HIGH) 70_000_000L else 110_000_000L
            pixels >= 0x1c0000 -> if (this == HIGH) 35_000_000L else 50_000_000L
            this == HIGH -> stock.toLong() + stock / 2 + stock / 8
            else -> stock.toLong() * 2 + stock / 8
        }
        return requested.coerceIn(stock.toLong(), encoderMax.toLong()).toInt()
    }

    companion object {
        const val KEY = "video_bitrate"
        fun from(value: String?) = entries.firstOrNull { it.name == value } ?: STOCK
    }
}

enum class VideoStabilization(val label: String) {
    STANDARD("Standard"),
    OIS_ONLY("OIS only"),
    OFF("Off");

    companion object {
        const val KEY = "video_stabilization"
        fun from(value: String?) = entries.firstOrNull { it.name == value } ?: STANDARD
    }
}
