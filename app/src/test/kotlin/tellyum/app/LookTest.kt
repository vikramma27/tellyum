package tellyum.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test
import tellyum.app.ui.*

class LookTest {
    private fun contrast(a: Color, b: Color): Double { val x = a.luminance() + .05; val y = b.luminance() + .05; return if (x > y) x / y else y / x }
    @Test fun textCanBeRead() { for ((n, i) in listOf("day" to Day, "night" to Night)) { for ((m, c) in listOf("text" to i.text, "quiet" to i.quiet, "leaf" to i.leaf, "turmeric" to i.turmeric, "chilli" to i.chilli, "lake" to i.lake, "fibre" to i.fibre)) for (g in listOf(i.ground, i.raised)) assertTrue("$n $m ${contrast(c, g)}", contrast(c, g) >= 4.5); assertTrue(contrast(i.onLeaf, i.leaf) >= 4.5) } }
    @Test fun tamilIsNoticed() { assertTrue(tellyum.app.ai.Speaker.isTamil("2 இட்லி (78 g)")) }
}
