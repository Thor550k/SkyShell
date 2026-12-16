package com.sky.skyshell.ui.theme

import android.content.SharedPreferences
import android.graphics.Typeface
import androidx.compose.runtime.*
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.*
import java.io.*
import java.nio.ByteBuffer
import java.security.MessageDigest

internal const val FONT_LIMIT = 12 * 1024 * 1024
internal const val FONT_PREFIX = "font1-"
private val fontId = Regex("font1-[0-9a-f]{64}")
private const val CHOICE = "font_choice"
internal val LocalFontVault = staticCompositionLocalOf<FontVault?> { null }

internal fun displayName(value: String) = value.substringAfterLast('/').substringAfterLast('\\')
    .filterNot(Char::isISOControl).trim().take(48).ifBlank { "Imported font" }

private fun InputStream.boundedBytes(): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(32768)
    while (true) {
        val n = read(buffer)
        if (n == -1) break
        require(n > 0 && output.size() + n <= FONT_LIMIT) { "Select a font up to 12 MiB." }
        output.write(buffer, 0, n)
    }
    return output.toByteArray()
}

private fun identity(bytes: ByteArray) = FONT_PREFIX + MessageDigest.getInstance("SHA-256")
    .digest(bytes).joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

// Bound the sfnt directory before asking Android to load the actual face.
private fun validate(bytes: ByteArray) {
    require(bytes.size >= 12)
    val data = ByteBuffer.wrap(bytes)
    val version = data.int
    require(version == 0x10000 || version == 0x4F54544F)
    val tables = data.short.toInt()
    require(tables in 1..256 && bytes.size >= 12 + 16 * tables)
    val names = mutableSetOf<String>()
    repeat(tables) { i ->
        val p = 12 + 16 * i
        val tag = String(bytes, p, 4, Charsets.US_ASCII)
        val offset = data.getInt(p + 8)
        val length = data.getInt(p + 12)
        require(names.add(tag) && length >= 0 && offset >= 12 + 16 * tables && offset <= bytes.size - length)
        if (tag == "head") require(length >= 54 && data.getInt(offset + 12) == 0x5f0f3cf5)
        if (tag == "maxp") require(length >= 6 && data.getShort(offset + 4).toInt() != 0)
    }
    require(names.containsAll(listOf("head", "maxp", "cmap", "name", "hhea", "hmtx")))
    require(if (version == 0x10000) "glyf" in names && "loca" in names else "CFF " in names || "CFF2" in names)
}

// Only the digest is used for paths. Display names never reach a filesystem API.
class FontVault internal constructor(private val prefs: SharedPreferences, private val folder: File) {
    internal var names by mutableStateOf(prefs.all.mapNotNull { (key, value) ->
        if (fontId.matches(key) && value is String) key to displayName(value) else null
    }.take(20).toMap())
        private set
    internal var selected by mutableStateOf(prefs.getString(CHOICE, "SYSTEM").orEmpty())
        private set
    internal var active by mutableStateOf<FontFamily?>(null)
        private set
    private val cache = android.util.LruCache<String, FontFamily>(3)

    private fun file(id: String): File {
        require(fontId.matches(id))
        return File(folder, id)
    }

    private fun load(file: File): FontFamily =
        FontFamily(requireNotNull(Typeface.Builder(file).build()) { "Android could not load this font." })

    internal suspend fun import(name: String, open: () -> InputStream): String = withContext(NonCancellable) {
        val id = withContext(Dispatchers.IO) {
            val bytes = open().use { it.boundedBytes() }
            validate(bytes)
            val key = identity(bytes)
            val target = file(key)
            require(key in names || names.size < 20) { "Remove a font before adding another." }
            check(folder.isDirectory || folder.mkdirs())
            val tmp = File.createTempFile("incoming-", ".tmp", folder)
            try {
                tmp.writeBytes(bytes)
                val family = load(tmp)
                check(tmp.renameTo(target))
                cache.put(key, family)
            } finally { tmp.delete() }
            key
        }
        if (id !in names) rename(id, displayName(name.substringBeforeLast('.')))
        id
    }

    internal suspend fun resolve(id: String, verify: Boolean = false): FontFamily? = withContext(Dispatchers.IO) {
        if (id !in names) return@withContext null
        if (!verify) cache.get(id)?.let { return@withContext it }
        try {
            val target = file(id)
            val bytes = target.inputStream().use { it.boundedBytes() }
            require(identity(bytes) == id)
            validate(bytes)
            cache.get(id) ?: load(target).also { cache.put(id, it) }
        } catch (_: Exception) {
            cache.remove(id)
            null
        }
    }

    internal fun select(id: String, family: FontFamily? = null) {
        selected = if (family != null && id in names) id else normalizeFontName(id)
        active = if (selected == id) family else null
        prefs.edit().putString(CHOICE, selected).apply()
    }

    internal suspend fun restore() {
        val id = selected
        if (!id.startsWith(FONT_PREFIX)) return
        val face = resolve(id, verify = true)
        if (selected == id) select(id, face)
    }

    internal fun rename(id: String, value: String) {
        require(fontId.matches(id))
        val name = displayName(value)
        names = names + (id to name)
        prefs.edit().putString(id, name).apply()
    }

    internal suspend fun remove(id: String) = withContext(NonCancellable) {
        require(id in names)
        withContext(Dispatchers.IO) {
            val target = file(id)
            check(!target.exists() || target.delete())
        }
        cache.remove(id)
        names = names - id
        if (selected == id) select("SYSTEM")
        prefs.edit().remove(id).apply()
    }
}
