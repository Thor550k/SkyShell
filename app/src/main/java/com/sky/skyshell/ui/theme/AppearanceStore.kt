package com.sky.skyshell.ui.theme

import android.content.SharedPreferences
import androidx.compose.runtime.*
import org.json.JSONObject
import java.util.UUID

internal data class Swatch(val name: String, val hex: String)
internal const val CUSTOM = "color1-"

class AppearanceStore internal constructor(
    internal val prefs: SharedPreferences,
    private val localLooks: SharedPreferences = prefs
) {
    internal var looks by mutableStateOf(localLooks.all.mapNotNull { (id, raw) ->
        if (!id.startsWith("look1-") || raw !is String) return@mapNotNull null
        runCatching { id to Look.decode(raw) }.getOrNull()
    }.take(24).toMap())
        private set

    internal fun saveLook(look: Look, id: String? = null): String {
        require(id in looks || id == null && looks.size < 24)
        val key = id ?: "look1-" + UUID.randomUUID()
        localLooks.edit().putString(key, look.encode()).apply()
        looks = looks + (key to look)
        return key
    }

    internal fun deleteLook(id: String) {
        require(id in looks)
        localLooks.edit().remove(id).apply()
        looks = looks - id
    }

    internal var transparency by mutableIntStateOf(prefs.getInt("glass_extra_v1", 0).coerceIn(0,30))
        private set
    internal var gradient by mutableStateOf(runCatching {
        Gradient(prefs.getString("start_v1", "24368F")!!, prefs.getString("end_v1", "80236D")!!,
            Direction.valueOf(prefs.getString("direction_v1", "Diagonal")!!), prefs.getBoolean("gradient_v1", false))
    }.getOrDefault(Gradient()))
        private set

    internal fun adjustGlass(amount: Int, save: Boolean = true) {
        transparency = amount.coerceIn(0,30)
        if (save) prefs.edit().putInt("glass_extra_v1", transparency).apply()
    }

    internal fun setBackdrop(next: Gradient) {
        gradient = next
        prefs.edit().putString("start_v1", next.start).putString("end_v1", next.end)
            .putString("direction_v1", next.direction.name).putBoolean("gradient_v1", next.enabled).apply()
    }

    internal var adaptive by mutableStateOf(prefs.getBoolean("adaptive_v1", false))
        private set

    internal fun useArtwork(enabled: Boolean) {
        adaptive = enabled
        prefs.edit().putBoolean("adaptive_v1", enabled).apply()
    }

    internal var colors by mutableStateOf(prefs.all.mapNotNull { (id, raw) ->
        if (!id.startsWith(CUSTOM) || raw !is String) return@mapNotNull null
        runCatching {
            val data = JSONObject(raw)
            id to Swatch(data.getString("name"), requireNotNull(normalizeHex(data.getString("hex"))))
        }.getOrNull()
    }.take(32).toMap())
        private set

    internal fun saveColor(id: String?, name: String, input: String): String {
        require(name.isNotBlank() && (id in colors || id == null && colors.size < 32))
        val key = id ?: CUSTOM + UUID.randomUUID()
        val swatch = Swatch(name.trim().take(40), requireNotNull(normalizeHex(input)))
        colors = colors + (key to swatch)
        val data = JSONObject().put("name", swatch.name).put("hex", swatch.hex)
        prefs.edit().putString(key, data.toString()).apply()
        return key
    }

    internal fun removeColor(id: String) {
        require(id in colors)
        colors = colors - id
        val edit = prefs.edit().remove(id)
        if (prefs.getString("accent_choice", "") == id) edit.putString("accent_choice", ACCENT_ICE)
        edit.apply()
    }
}
