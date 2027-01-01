package tellyum.app

import android.graphics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import tellyum.app.ai.*
import tellyum.core.*
import java.io.File

/** Live talk from hello to goodbye, with an invented person instead of a microphone. */
class LiveTest {
    @get:Rule val stuck = Stuck(); @get:Rule val r = createEmptyComposeRule(); private val ui = InstrumentationRegistry.getInstrumentation(); private val app get() = ui.targetContext.applicationContext as App; private lateinit var a: ActivityScenario<Main>
    /** Says its sentences one after the other; "" is silence, and a sentence that begins with "!" is said while the app still speaks. */
    private class Person(vararg l: String) : LiveParts { val lines = ArrayDeque(l.toList()); val told = java.util.Collections.synchronizedList(ArrayList<String>()); val open = Channel<Unit>(Channel.UNLIMITED); @Volatile var hushed = 0; @Volatile var heads = 0
        override suspend fun listen(head: ShortArray?): FloatArray? { if (head != null) heads++; open.receive(); return if (lines.first().isEmpty()) { lines.removeFirst(); FloatArray(0) } else FloatArray(1600) { .1f } }
        override suspend fun hear(x: FloatArray, ta: Boolean) = lines.removeFirst().removePrefix("!")
        override suspend fun speak(text: String) { told += text; delay(if (lines.firstOrNull()?.startsWith("!") == true) 20_000 else 60) }
        override suspend fun overhear(): ShortArray? { if (lines.firstOrNull()?.startsWith("!") != true) awaitCancellation(); delay(200); return ShortArray(640) }
        override fun hush() { hushed++ }
        fun go(n: Int = 1) = repeat(n) { open.trySend(Unit) } }
    @After fun close() { app.liveParts = null; if (::a.isInitialized) a.close() }
    private fun fresh(p: Person) { runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1"); app.store.set("bell", "1") } }; ui.runOnMainSync { tamil = false; app.companion.cards.value = emptyList(); app.liveParts = p }; a = ActivityScenario.launch(Main::class.java); r.waitForIdle(); icon("Tell what you ate"); see { r.onAllNodes(hasSetTextAction()).onFirst().performTextInput("hello") }; icon("Send"); icon("Live talk"); wait("Touch to talk") }
    private fun shot(n: String) { Thread.sleep(700); val b = ui.uiAutomation.takeScreenshot() ?: return; val d = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }; File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun <T> see(f: () -> T): T = try { f() } catch (e: Throwable) { android.util.Log.e("Journey", "first error", e); runCatching { shot("missing") }; throw e }
    private fun wait(t: String, part: Boolean = false, ms: Long = 15_000) = see { r.waitUntil(ms) { r.onAllNodesWithText(t, substring = part).fetchSemanticsNodes().isNotEmpty() } }
    private fun icon(d: String) = see { r.waitUntil(15_000) { r.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty() }; r.onAllNodesWithContentDescription(d).onFirst().performClick(); r.waitForIdle() }
    private fun begin() = see { r.onAllNodesWithText("Touch to talk").fetchSemanticsNodes(); r.onAllNodes(hasClickAction() and (hasContentDescription("Touch to talk") or hasClickLabel("Touch to talk"))).onFirst().performClick() }
    private fun hasClickLabel(s: String) = SemanticsMatcher("touches: $s") { it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick) { null }?.label == s }
    private fun meals() = runBlocking { app.store.list(0, 99_999, "meal") }.map { it.body as Meal }

    @Test fun a_toldConfirmedAndGoodbye() { val p = Person("two idlis and sambar", "yes", "bye"); fresh(p); begin(); p.go(); wait("Log it"); shot("99-live-card"); assertTrue("nothing is saved before the yes", meals().isEmpty()); p.go(); see { r.waitUntil(10_000) { meals().size == 1 } }; assertEquals(Origin.VOICE, meals().single().origin); p.go(); wait("Touch to talk"); assertTrue(p.told.toString(), p.told.any { "Shall I log it?" in it } && p.told.any { it.startsWith("Logged.") } && p.told.last() == "All right, see you.") }
    @Test fun b_talkedOver() { val p = Person("one dosa", "!no", "bye"); fresh(p); begin(); p.go(2); see { r.waitUntil(10_000) { p.told.any { it == "All right, nothing was logged." } } }; assertEquals("the first words are not lost", 1, p.heads); assertTrue(p.hushed > 0); assertTrue(meals().isEmpty()); p.go(); wait("Touch to talk") }
    @Test fun c_silenceClosesTheMicrophone() { val p = Person("", ""); fresh(p); begin(); p.go(2); wait("I heard nothing for a while, so I stopped listening."); wait("Touch to talk"); shot("99-live-silent") }
    @Test fun d_theEyeIsClosed() { val p = Person("what is this", "bye"); fresh(p); begin(); p.go(); see { r.waitUntil(10_000) { p.told.size >= 2 } }; assertTrue(p.told.last(), "photo reader" in p.told.last() || "camera" in p.told.last()); p.go(); wait("Touch to talk") }
    @Test fun e_goingAwayEndsIt() { val p = Person("one vada"); fresh(p); begin(); see { r.waitUntil(10_000) { p.told.isNotEmpty() } }; wait("I am listening"); shot("99-live"); val before = p.hushed; icon("Back"); see { r.waitUntil(5000) { p.hushed > before } } }
    /** The mark is set by what is left of the app's own voice. */
    @Test fun f_overItsOwnVoice() { val own = CutIn(); repeat(200) { assertFalse(own.hear(if (it % 3 == 0) .04f else .02f)) }; repeat(7) { assertFalse("a spoon", own.hear(.3f)) }; repeat(20) { assertFalse(own.hear(.02f)) }; assertTrue("a person", (1..12).any { own.hear(.2f) }) }
}
