package app.fugueti.launcher.tv.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer

/**
 * The bundled font is a subset (smaller APK): every letter of every translation must still be in it,
 * or Android silently draws that letter with another font.
 */
class FontCoverageTest {

    /** Remote arrows, always drawn by the system font. */
    private val systemGlyphs = "◀▲▼▶".map { it.code }.toSet()

    @Test
    fun `the font has every character of every translation`() {
        val font = fontCharacters(File("src/main/res/font/google_sans_flex.ttf").readBytes())
        assertTrue("font not read", 'a'.code in font)

        val files = File("src/main/res").listFiles().orEmpty()
            .filter { it.name.startsWith("values") }
            .map { File(it, "strings.xml") }
            .filter { it.isFile }
        assertTrue("translations not found", files.size > 1)

        val missing = files.associate { file ->
            file.parentFile!!.name to file.readText().codePoints().toArray()
                .filter { it > ' '.code && it !in font && it !in systemGlyphs }
                .distinct().joinToString("") { String(Character.toChars(it)) }
        }.filterValues { it.isNotEmpty() }
        assertEquals("characters missing from the font", emptyMap<String, String>(), missing)
    }

    /** Characters in the font's cmap table (formats 4 and 12, the Unicode ones). */
    private fun fontCharacters(bytes: ByteArray): Set<Int> {
        val b = ByteBuffer.wrap(bytes)
        fun u16(at: Int) = b.getShort(at).toInt() and 0xFFFF
        val cmap = (0 until u16(4)).map { 12 + it * 16 }
            .first { String(bytes, it, 4, Charsets.US_ASCII) == "cmap" }
            .let { b.getInt(it + 8) }
        val found = mutableSetOf<Int>()
        for (i in 0 until u16(cmap + 2)) {
            val t = cmap + b.getInt(cmap + 4 + i * 8 + 4)
            when (u16(t)) {
                4 -> {
                    val size = u16(t + 6) // segCount * 2
                    for (s in 0 until size step 2) {
                        val end = u16(t + 14 + s)
                        val start = u16(t + 16 + size + s)
                        val delta = u16(t + 16 + 2 * size + s)
                        val rangeAt = t + 16 + 3 * size + s
                        val range = u16(rangeAt)
                        for (c in start..end) {
                            val glyph = if (range == 0) (c + delta) and 0xFFFF else u16(rangeAt + range + 2 * (c - start))
                            if (glyph != 0 && c != 0xFFFF) found += c
                        }
                    }
                }
                12 -> for (g in 0 until b.getInt(t + 12)) {
                    val at = t + 16 + g * 12
                    found += b.getInt(at)..b.getInt(at + 4)
                }
            }
        }
        return found
    }
}
