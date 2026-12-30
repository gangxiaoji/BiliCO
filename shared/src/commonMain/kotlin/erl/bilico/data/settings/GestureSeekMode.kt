package erl.bilico.data.settings

enum class GestureSeekMode(val id: Int, val label: String) {
    SECONDS(0, "按秒数"),

    PERCENT(1, "按百分比"),
    ;

    companion object {
        fun fromId(id: Int): GestureSeekMode =
            entries.firstOrNull { it.id == id } ?: SECONDS
    }
}

data class GestureStepSettings(
    val custom: Boolean = false,
    val seekMode: GestureSeekMode = GestureSeekMode.SECONDS,
    val seekSeconds: Int = DEFAULT_SEEK_SECONDS,
    val seekPercent: Int = DEFAULT_SEEK_PERCENT,
    val volumePercent: Int = DEFAULT_VOLUME_PERCENT,
    val brightnessPercent: Int = DEFAULT_BRIGHTNESS_PERCENT,
) {
    val effective: GestureStepSettings get() = if (custom) this else Defaults

    companion object {
        const val MIN_SEEK_SECONDS = 90
        const val MAX_SEEK_SECONDS = 600
        const val DEFAULT_SEEK_SECONDS = 180

        const val MIN_PERCENT = 10
        const val MAX_PERCENT = 100
        const val DEFAULT_SEEK_PERCENT = 90
        const val DEFAULT_VOLUME_PERCENT = 50
        const val DEFAULT_BRIGHTNESS_PERCENT = 33

        val Defaults = GestureStepSettings(
            custom = false,
            seekMode = GestureSeekMode.SECONDS,
            seekSeconds = DEFAULT_SEEK_SECONDS,
            seekPercent = DEFAULT_SEEK_PERCENT,
            volumePercent = DEFAULT_VOLUME_PERCENT,
            brightnessPercent = DEFAULT_BRIGHTNESS_PERCENT,
        )
    }
}

object DoubleTapSeekSettings {
    const val DEFAULT_ENABLED = false
    const val DEFAULT_SECONDS = 10
    val SECONDS_OPTIONS: List<Int> = listOf(5, 10, 15, 20)

    fun normalizeSeconds(raw: Int): Int {
        val clamped = raw.coerceIn(SECONDS_OPTIONS.first(), SECONDS_OPTIONS.last())
        return if (clamped in SECONDS_OPTIONS) clamped else DEFAULT_SECONDS
    }
}
