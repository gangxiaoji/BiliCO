package erl.bilico.data.settings

import erl.bilico.feature.video.StageDanmakuCompensation
import kotlin.test.Test
import kotlin.test.assertEquals

class DanmakuSettingsTest {

    @Test
    fun defaultFontScalesAre100ForBothModes() {
        val settings = DanmakuSettings()
        assertEquals(100, settings.fontScale)
        assertEquals(100, settings.fontScaleFullscreen)
        assertEquals(100, settings.effectiveFontScale(fullscreen = false))
        assertEquals(100, settings.effectiveFontScale(fullscreen = true))
    }

    @Test
    fun effectiveFontScaleSelectsAndClampsIndependentValues() {
        val settings = DanmakuSettings(fontScale = 85, fontScaleFullscreen = 135)
        assertEquals(85, settings.effectiveFontScale(fullscreen = false))
        assertEquals(135, settings.effectiveFontScale(fullscreen = true))

        val outOfRange = DanmakuSettings(fontScale = 20, fontScaleFullscreen = 280)
        assertEquals(50, outOfRange.effectiveFontScale(fullscreen = false))
        assertEquals(200, outOfRange.effectiveFontScale(fullscreen = true))
    }

    @Test
    fun resolveDanmakuFontScalesMigratesMissingFullscreenFromBase() {
        assertEquals(100 to 100, resolveDanmakuFontScales(null, null))
        assertEquals(135 to 135, resolveDanmakuFontScales(135, null))
        assertEquals(75 to 75, resolveDanmakuFontScales(75, null))
        assertEquals(85 to 125, resolveDanmakuFontScales(85, 125))
        assertEquals(100 to 140, resolveDanmakuFontScales(null, 140))
        assertEquals(200 to 200, resolveDanmakuFontScales(250, null))
        assertEquals(50 to 200, resolveDanmakuFontScales(30, 260))
    }

    @Test
    fun fontScalePreferenceKeysStayStable() {
        assertEquals("danmaku_font_scale", SettingsKeys.KEY_DANMAKU_FONT.name)
        assertEquals("danmaku_font_scale_fs", SettingsKeys.KEY_DANMAKU_FONT_FS.name)
    }

    @Test
    fun stageDanmakuCompensationSwitchesEffectiveFullscreenAtHiddenMidpoint() {
        var active = false
        var fullscreen = false
        var progress = 0f
        val comp = StageDanmakuCompensation(
            activeProvider = { active },
            fullscreenProvider = { fullscreen },
            progressProvider = { progress },
            scaleProvider = { 1f },
        )

        assertEquals(false, comp.effectiveFullscreen(fallbackFullscreen = false))
        assertEquals(true, comp.effectiveFullscreen(fallbackFullscreen = true))

        active = true
        fullscreen = true
        progress = 0f
        assertEquals(false, comp.effectiveFullscreen(fallbackFullscreen = true))
        progress = 0.34f
        assertEquals(false, comp.effectiveFullscreen(fallbackFullscreen = true))
        progress = 0.35f
        assertEquals(true, comp.effectiveFullscreen(fallbackFullscreen = true))
        progress = 1f
        assertEquals(true, comp.effectiveFullscreen(fallbackFullscreen = true))

        fullscreen = false
        progress = 1f
        assertEquals(true, comp.effectiveFullscreen(fallbackFullscreen = false))
        progress = 0.56f
        assertEquals(true, comp.effectiveFullscreen(fallbackFullscreen = false))
        progress = 0.55f
        assertEquals(false, comp.effectiveFullscreen(fallbackFullscreen = false))
        progress = 0f
        assertEquals(false, comp.effectiveFullscreen(fallbackFullscreen = false))
    }
}
