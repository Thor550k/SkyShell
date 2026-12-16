package com.sky.skyshell.ui.theme

import androidx.compose.runtime.snapshots.Snapshot
import org.json.JSONObject

internal data class Look(
    val name: String,
    val accent: String = ACCENT_ICE,
    val hex: String = "",
    val adaptive: Boolean = false,
    val glass: String = GLASS_STYLE_BLACK,
    val font: String = "SYSTEM",
    val transparency: Int = 0,
    val gradient: Gradient = Gradient(),
    val shape: String = "ROUNDED",
    val size: String = "MEDIUM",
    val border: Boolean = false,
    val screen: ScreenAnimationChoice = ScreenAnimationChoice.SKY_SHELL_FLOW,
    val tab: TabAnimationChoice = TabAnimationChoice.DIRECTIONAL_DROP,
    val song: SongAnimationChoice = SongAnimationChoice.CROSSFADE,
    val speed: MotionSpeedChoice = MotionSpeedChoice.NORMAL,
    val reduced: Boolean = false
) {
    init {
        require(name.isNotBlank() && name.length <= 40 && transparency in 0..30)
        require(!accent.startsWith(CUSTOM) || normalizeHex(hex) == hex)
    }

    fun encode(): String = JSONObject().put("version",1).put("name",name)
        .put("accent",accent).put("hex",hex).put("adaptive",adaptive).put("glass",glass)
        .put("font",font).put("transparency",transparency)
        .put("start",gradient.start).put("end",gradient.end).put("direction",gradient.direction.name)
        .put("gradient",gradient.enabled).put("shape",shape).put("size",size).put("border",border)
        .put("screen",screen.storedName).put("tab",tab.storedName).put("song",song.storedName)
        .put("speed",speed.storedName).put("reduced",reduced).toString()

    companion object {
        fun decode(value: String): Look = with(JSONObject(value)) {
            require(getInt("version") == 1)
            Look(getString("name"), getString("accent"), getString("hex"), getBoolean("adaptive"),
                getString("glass"), getString("font"), getInt("transparency"),
                Gradient(getString("start"),getString("end"),Direction.valueOf(getString("direction")),getBoolean("gradient")),
                getString("shape"), getString("size"), getBoolean("border"),
                ScreenAnimationChoice.fromStoredName(getString("screen")),
                TabAnimationChoice.fromStoredName(getString("tab")),
                SongAnimationChoice.fromStoredName(getString("song")),
                MotionSpeedChoice.fromStoredName(getString("speed")),getBoolean("reduced"))
        }
    }
}

internal class LookControls(
    private val accent: SkyShellAccentState,
    private val font: SkyShellFontState,
    private val art: SkyShellAlbumArtState,
    private val motion: SkyShellAnimationState
) {
    private val store = requireNotNull(accent.store)

    fun capture(name: String) = Look(name.trim(), accent.selectedAccentName,
        store.colors[accent.selectedAccentName]?.hex.orEmpty(), store.adaptive,
        accent.selectedGlassStyleName, font.selectedFontName, store.transparency,
        store.gradient, art.selectedShapeName, art.selectedSizeName, art.isBorderEnabled,
        motion.screenAnimation, motion.tabAnimation, motion.songAnimation, motion.motionSpeed, motion.reduceMotion)

    suspend fun apply(look: Look): String {
        val imported = look.font.startsWith(FONT_PREFIX)
        val face = if (imported) font.vault?.resolve(look.font, verify = true) else null
        val notices = mutableListOf<String>()
        // Read files before publishing. Every Compose consumer sees one configuration.
        Snapshot.withMutableSnapshot {
            val saved = store.colors[look.accent]
            val choice = when {
                !look.accent.startsWith(CUSTOM) -> look.accent
                saved == null -> {
                    notices += "Accent unavailable. Using Ice."
                    ACCENT_ICE
                }
                saved.hex == look.hex -> look.accent
                else -> store.colors.entries.firstOrNull { it.value.hex == look.hex }?.key ?:
                    if (store.colors.size < 32) {
                        notices += "Saved a copy of the original color."
                        store.saveColor(null, look.name, look.hex)
                    } else {
                        notices += "No free color slot. Using Ice."
                        ACCENT_ICE
                    }
            }
            if (imported && face != null) font.vault?.select(look.font, face)
            else {
                if (imported) notices += "Font unavailable. Using System Default."
                font.setFont(if (imported) "SYSTEM" else look.font)
            }
            accent.setAccent(choice)
            accent.setGlassStyle(look.glass)
            store.useArtwork(look.adaptive)
            store.adjustGlass(look.transparency)
            store.setBackdrop(look.gradient)
            art.setShape(look.shape)
            art.setSize(look.size)
            art.setBorderEnabled(look.border)
            motion.setScreenAnimation(look.screen)
            motion.setTabAnimation(look.tab)
            motion.setSongAnimation(look.song)
            motion.setMotionSpeed(look.speed)
            motion.setReduceMotion(look.reduced)
        }
        return notices.joinToString(" ").ifBlank { "Appearance applied." }
    }
}
