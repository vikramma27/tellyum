package tellyum.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class SpeechTest {
    @Test fun knowsTamil() {
        assertTrue(Speech.isTamil("Protein கம்மி"))
        assertFalse(Speech.isTamil("Protein"))
    }

    @Test fun startsShortAndKeepsNumbersWhole() {
        assertEquals(
            listOf("You've had 1,240 calories so far,", "and protein is a little low.", "Maybe some sundal this evening?"),
            Speech.sentences("You've had 1,240 calories so far, and protein is a little low. Maybe some sundal this evening?"),
        )
        assertEquals(listOf("Dr. Rao says 3.5 g is fine.", "Good."), Speech.sentences("Dr. Rao says 3.5 g is fine. Good."))
    }

    @Test fun dropsMarkdownAndEmoji() {
        assertEquals(
            listOf("Nice!", "You ate 3.5 cups.", "Dinner", "Idli, sambar", "Rasam rice", "Walk 20 min."),
            Speech.sentences("**Nice!** \uD83D\uDCAA You ate 3.5 cups.\n\n## Dinner\n- Idli, sambar\n- *Rasam* rice \uD83D\uDE0B\n1. Walk 20 min."),
        )
        assertEquals(listOf("Food, kcal", "Dosa, 133"), Speech.sentences("| Food | kcal |\n|---|---|\n| Dosa | 133 |"))
        assertEquals(emptyList<String>(), Speech.sentences("... \uD83D\uDE0B"))
    }

    @Test fun cutsEndlessText() {
        val pieces = Speech.sentences("a ".repeat(500))
        assertTrue(pieces.all { it.length <= 200 })
        assertEquals(500, pieces.sumOf { p -> p.count { it == 'a' } })
    }

    @Test fun inverseStftGivesTheSoundBack() {
        val size = 64
        val hop = 16
        val sound = FloatArray(160) { (sin(it * 0.3) + 0.5 * cos(it * 1.1)).toFloat() }
        for (frames in listOf(10, 11)) {
            val real = FloatArray((size / 2 + 1) * frames)
            val imaginary = FloatArray(real.size)
            for (t in 0 until frames) for (k in 0..size / 2) {
                var re = 0.0
                var im = 0.0
                for (i in 0 until size) {
                    val x = sound.getOrElse(t * hop + i - size / 2) { 0f } * (0.5 - 0.5 * cos(2 * PI * i / size))
                    re += x * cos(2 * PI * k * i / size)
                    im -= x * sin(2 * PI * k * i / size)
                }
                real[k * frames + t] = re.toFloat()
                imaginary[k * frames + t] = im.toFloat()
            }
            val back = InverseStft(size, hop).sound(real, imaginary, frames)
            assertEquals(hop * (frames - 1), back.size)
            assertArrayEquals(sound.copyOf(back.size), back, 1e-4f)
        }
    }

    @Test fun levelsLoudness() {
        val quiet = Sound.level(FloatArray(4800) { (0.02 * sin(it * 0.1)).toFloat() })
        assertEquals(0.1, kotlin.math.sqrt(quiet.sumOf { it.toDouble() * it } / quiet.size), 0.01)
        assertTrue(Sound.level(FloatArray(100)).all { it == 0f })
    }

    @Test fun lettersBecomeWords() {
        val pieces = listOf("<unk>", " சா", "ம்", "பா", "ர்", " ச", "ி", "<blk>")
        fun row(vararg p: Pair<Int, Double>): List<Float> { return pieces.indices.map { k -> kotlin.math.ln(p.toMap()[k] ?: 1e-6).toFloat() } }
        val steps = listOf(row(7 to .99), row(5 to .55, 1 to .44), row(2 to .98), row(2 to .98), row(7 to .98), row(3 to .98), row(4 to .6, 7 to .39), row(7 to .99))
        val chances = steps.flatten().toFloatArray()
        fun read(gain: (String, String) -> Double): String { return Letters(pieces, 7, gain, { 0.0 }).read(chances, steps.size, 3).first().text }
        assertEquals("சம்பார்", read { _, _ -> 0.0 })
        // Knowing the word turns the balance.
        assertEquals("சாம்பார்", read { _, w -> if (w == "சாம்பார்") 2.0 else 0.0 })
        assertEquals(listOf(" சா", "ம்"), Letters.pieces("\u2581சா 0\nம் 1\n"))
    }

    @Test fun aMenuIsRead() {
        val bytes = java.io.ByteArrayOutputStream()
        java.io.DataOutputStream(bytes).run {
            writeInt(0x4d454e55); writeInt(2); writeInt(2)
            writeUTF("idli"); writeFloat(0f); writeFloat(0.02f); write(byteArrayOf(100, 0))
            writeUTF("dosa"); writeFloat(0f); writeFloat(0.02f); write(byteArrayOf(0, 100))
        }
        val menu = Menu(bytes.toByteArray().inputStream())
        val (first, second) = menu.read(floatArrayOf(1f, 0f))
        assertEquals("idli", first.first)
        assertEquals(0.881, first.second, 0.001)
        assertEquals(1.0, first.second + second.second, 1e-9)
        // What this person often eats can turn the balance.
        assertEquals("dosa", menu.read(floatArrayOf(1f, 0f)) { if (it == "dosa") 3.0 else 0.0 }.first().first)
    }
}
