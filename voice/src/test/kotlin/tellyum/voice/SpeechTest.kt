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
}
