package tellyum.app

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runners.MethodSorters
import tellyum.core.*
import java.io.File
import java.time.LocalTime

/** The step counter on a real Android, with a chip of the test's own: a virtual phone has none. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class StepsTest {
    private class Chip : StepSource { val made = MutableStateFlow(20_000L); var on = true; var allows = true; var start = 0L; var boots = 1; private val from = System.currentTimeMillis() - 5 * 3_600_000L
        override val there get() = on
        override fun allowed() = allows
        override fun boot() = boots
        /** The clock of the phone, set to another day. */ var days = 0; override fun now() = System.currentTimeMillis() + days * 86_400_000L
        override fun up() = System.currentTimeMillis() - from + start
        override fun counts() = made.map { Counted(it) }
        /** What the chip brings by itself, only when the test says so. */ val bundles = MutableSharedFlow<Counted>()
        override fun hold(): Flow<Counted> = bundles
        /** So many steps in so many minutes, which have just gone by. */
        fun walk(n: Int, minutes: Int) { start += minutes * 60_000L; made.value += n } }
    @get:Rule val stuck = Stuck(); @get:Rule val r = createEmptyComposeRule(); private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App; private lateinit var a: ActivityScenario<Main>; private val chip = Chip()
    private fun fresh(ta: Boolean = false, screen: Boolean = true, before: suspend () -> Unit = {}) { runBlocking { withTimeout(30_000) { app.started.first { it } }; /* The page of the test before is looked at for a moment longer, and would ask the new chip in the middle of a walk. */ withTimeoutOrNull(5000) { while (androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) delay(50) }; app.steps.source = chip; app.steps.end(); app.store.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1"); app.store.set("steps/no", null) }; before() }; InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = ta; app.companion.cards.value = emptyList() }; if (screen) a = ActivityScenario.launch(Main::class.java); r.waitForIdle() }
    @After fun close() { if (::a.isInitialized) a.close() }
    private fun <T> see(f: () -> T): T = try { f() } catch (e: Throwable) { android.util.Log.e("Journey", "first error", e); runCatching { shot("steps-error") }; throw e }
    private fun shot(n: String) { runCatching { r.waitForIdle() }; Thread.sleep(500); val b = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return; val d = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }; File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun wait(t: String, part: Boolean = false, ms: Long = 15_000) = see { r.waitUntil(ms) { r.onAllNodesWithText(t, substring = part).fetchSemanticsNodes().isNotEmpty() } }
    private fun down(t: String, part: Boolean = false) = see { wait(t, part); r.onAllNodesWithText(t, substring = part).onFirst().performScrollTo(); r.waitForIdle() }
    private fun touch(t: String) = see { wait(t); val n = r.onAllNodesWithText(t).filterToOne(hasClickAction() or hasAnyAncestor(hasClickAction())); n.tap(); r.waitForIdle() }
    /** A little further down the page, for the pictures. */ private fun lift() { r.onAllNodes(isRoot()).onFirst().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .5f, height * .65f), androidx.compose.ui.geometry.Offset(width * .5f, height * .3f), 600) }; r.waitForIdle() }
    private fun icon(d: String) = see { r.waitUntil(15_000) { r.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty() }; r.onAllNodesWithContentDescription(d).onFirst().rest().performClick(); r.waitForIdle() }
    private fun steps() = runBlocking { app.store.list(0, 99_999, "steps").map { it.body as Steps } }
    private suspend fun seed(days: Int = 30) { val t = today(); val f = app.foods.value; val p = Parser(f); val at = System.currentTimeMillis(); fun item(id: String, n: Double, u: String) = p.make(f[id]!!, n, u, 1.0)!!.item()
        app.store.put(Profile("Meena", 1992, 160.0, sex = Sex.FEMALE, build = "soft"), PROFILE); app.store.put(Target(t - 90, 1900, 60, 260, 60, 28, 2200), "target:0"); app.store.put(Weight(t - 3, at, 64.0)); val l = ArrayList<Pair<String, Body>>(); val w = Walking.walker(Profile(heightCm = 160.0), 64.0)
        for (d in 1..days) { val n = 4200 + d * 977 % 5200; val h = (0..23).fold(Hours()) { x, k -> x.plus(k, when (k) { 6 -> n / 2; 18 -> n / 4; in 8..21 -> n / 48; else -> 0 }, when (k) { 6 -> n / 4; 18 -> n / 7; in 8..21 -> n / 80; else -> 0 }) }; l += "steps:${t - d}:old" to Walking.record(t - d, h, 6500, w, Moves.SOME); l += newId() to Meal(t - d, at - d * 86_400_000L, MealType.LUNCH, listOf(item("rice_cooked", 2.0 + n / 4000, "cup"), item("sambar", 2.0, "katori"), item("dosa", 4.0, "piece"))) }
        l += newId() to Meal(t, at, MealType.BREAKFAST, listOf(item("idli", 3.0, "piece"), item("sambar", 1.0, "katori"), item("filter_coffee", 1.0, "tumbler"))); app.store.putAll(l); withTimeout(10_000) { app.store.profile.first { it.name == "Meena" }; app.store.weights.first { it.isNotEmpty() } } }
    /** Steps that were made just now would belong to two days shortly after midnight. */ private fun byDay() = Assume.assumeTrue(LocalTime.now().hour >= 2)

    @Test fun a_askedTurnedOnAndCounted() { byDay(); fresh(); wait("Shall I count your steps, too?"); shot("steps-01-invite"); touch("Turn on"); wait("Which doll is most like you?"); Thread.sleep(700); shot("steps-02-dolls"); icon("Soft"); shot("steps-03-doll-picked"); touch("That one"); wait("Your step goal: 6,000"); r.waitUntil(8000) { app.store.profile.value.build == "soft" }; assertTrue(app.steps.on)
        chip.walk(3200, 32); wait("3,200", ms = 20_000); chip.walk(1000, 8); wait("4,200", ms = 20_000); Thread.sleep(1500); shot("steps-04-road"); assertTrue("not at every step", steps().sumOf { it.count } <= 3200); runBlocking { app.steps.look(true) }; assertEquals("nothing from before it was turned on", 4200, steps().single().count); assertEquals(24, steps().single().hours!!.size); assertTrue(steps().single().kcal!! > 0)
        icon("Back"); wait("4,200 steps"); down("4,200 steps"); shot("steps-05-today") }

    @Test fun b_notNowIsRespected() { fresh(); touch("Not now"); r.waitUntil(8000) { r.onAllNodesWithText("Shall I count your steps, too?").fetchSemanticsNodes().isEmpty() }; assertFalse(app.steps.on); touch("You"); touch("Steps"); wait("Let your phone count"); shot("steps-06-off") }

    @Test fun c_aDayWithHistory() { byDay(); fresh { seed(); app.steps.begin(); chip.walk(5600, 52); app.steps.look(true); /* Another phone in the same pocket. */ app.store.put(Steps(today(), 5400, 6500, 170, 3.5), "steps:${today()}:other"); chip.walk(2400, 20); app.steps.look() }
        wait("8,000 steps"); wait("Walking added", true); shot("steps-10-today"); down("8,000 steps"); lift(); shot("steps-11-today-card"); touch("You"); down("Steps"); shot("steps-12-you"); touch("Steps"); wait("8,000"); Thread.sleep(1500); shot("steps-13-page"); down("Eaten and walked"); shot("steps-14-together"); down("Walking adds room to my goal"); shot("steps-15-switch"); touch("Walking adds room to my goal"); r.waitUntil(8000) { !app.store.profile.value.stepRoom }; assertEquals(0, runBlocking { app.steps.foot(today()) }!!.room); touch("Walking adds room to my goal"); r.waitUntil(8000) { app.store.profile.value.stepRoom }
        down("Touch an hour to see its steps"); lift(); shot("steps-16-day"); touch("Week"); down("On average over", true); shot("steps-17-week"); touch("Month"); down("What stands out"); lift(); shot("steps-18-month"); wait("On your longer walking days", true); touch("Step goal"); wait("This is my goal"); shot("steps-19-goal"); icon("500 more"); touch("This is my goal"); r.waitUntil(8000) { app.store.profile.value.stepGoal != null }; down("Stop counting"); shot("steps-20-end")
        icon("Back"); touch("Today"); touch("Diary"); down("8,000 steps"); shot("steps-21-diary") }

    @Test fun d_backThroughTheDay() { byDay(); fresh { seed(3); app.steps.begin(); chip.walk(6000, 60); app.steps.look() }; touch("You"); touch("Steps"); wait("6,000"); Thread.sleep(3000); val road = r.onAllNodesWithContentDescription("Your road today", substring = true).onFirst(); road.performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(width * .15f, 0f)); moveBy(androidx.compose.ui.geometry.Offset(width * .15f, 0f)) }; shot("steps-22-pulled-back"); wait("By ", true); road.performTouchInput { up() } }

    @Test fun e_restartClearAndTakenBack() { byDay(); fresh { app.steps.begin(); chip.walk(900, 9); /* Nobody looks: the chip brings it. */ withTimeout(10_000) { while (app.steps.state.value.days[today()]?.count != 900) { chip.bundles.emit(Counted(chip.made.value)); delay(100) } } }; chip.made.value = 0; runBlocking { app.steps.look(true) }; chip.made.value = 20_900; runBlocking { app.steps.look(true) }; assertEquals("a slip of the chip", 900, steps().sumOf { it.count })
        chip.boots = 2; chip.start = -5 * 3_600_000L + 600_000; chip.made.value = 150; runBlocking { app.steps.look(true) }; assertEquals("after a restart the counter begins at nothing", 1050, steps().sumOf { it.count })
        chip.allows = false; touch("You"); touch("Steps"); wait("Android no longer allows counting", true); shot("steps-23-taken-back"); chip.allows = true; runBlocking { app.steps.look(true) }; chip.walk(100, 1); runBlocking { app.steps.look(true) }; assertEquals(1150, steps().sumOf { it.count })
        runBlocking { app.steps.end(); app.steps.begin(); chip.walk(100, 1); app.steps.look(true) }; assertEquals("stopped and begun again on the same day", 1250, steps().sumOf { it.count })
        runBlocking { app.store.clear() }; r.waitUntil(8000) { !app.steps.on }; runBlocking { app.steps.look(true) }; assertTrue("deleted is deleted", steps().isEmpty()) }

    /** The chip reports in the very moment in which everything is deleted. */
    @Test fun e_deletedWhileWalking() { byDay(); fresh(); repeat(40) { k -> runBlocking(Dispatchers.Default) { app.steps.begin(); chip.walk(100, 1); app.steps.look(true); val walks = launch { while (isActive) { chip.walk(10, 1); app.steps.look(true) } }; delay((k % 8) * 7L); app.store.clear(); delay(60); walks.cancelAndJoin() }
        r.waitUntil(8000) { !app.steps.on }; assertTrue("round $k: deleted is deleted", steps().isEmpty()); assertNull(app.store.get("steps")) } }

    @Test fun f_noChip() { chip.on = false; fresh(); wait("What was the first thing you ate?"); r.onNodeWithText("Shall I count your steps, too?").assertDoesNotExist(); touch("You"); touch("Steps"); wait("This phone has no step counter", true); shot("steps-24-no-chip") }

    @Test fun g_asked() { byDay(); fresh { seed(8); app.steps.begin(); chip.walk(6000, 60); app.steps.look() }; fun ask(s: String, answer: String) { r.onNode(hasSetTextAction()).performTextInput(s); icon("Send"); wait(answer, true) }
        icon("Tell what you ate"); wait("What did you eat?"); ask("how many steps today", "6,000 steps"); ask("how much did I burn walking this week", "walking took about"); ask("innaikku evlo calorie nadandhu burn aachu", "beyond resting"); ask("I walked 5000 steps", "counts your steps by itself"); ask("I walked 30 minutes", "Shall I log it?"); shot("steps-25-chat") }

    @Test fun h_tamil() { byDay(); fresh(true) { seed(12); app.store.put(Prefs(tamil = true), PREFS); app.steps.begin(); chip.walk(7000, 66); app.steps.look() }; wait("7,000 அடிகள்"); down("7,000 அடிகள்"); shot("steps-30-tamil-today"); touch("நீங்கள்"); touch("அடிகள்"); wait("7,000"); Thread.sleep(1500); shot("steps-31-tamil-page"); down("சாப்பிட்டதும் நடந்ததும்"); lift(); shot("steps-32-tamil-together"); touch("உடல்வாகு"); wait("எந்தப் பொம்மை உங்களைப் போல இருக்கிறது?"); shot("steps-33-tamil-dolls") }

    // ---------- the round of rare cases
    @Test fun i_refusedGivenTakenAway() { byDay(); chip.allows = false; fresh(); touch("Turn on"); wait("Android did not allow it", true); assertFalse(app.steps.on); down("Allow it"); shot("steps-40-refused")
        chip.allows = true; a.moveToState(androidx.lifecycle.Lifecycle.State.STARTED); a.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED); wait("Which doll is most like you?"); touch("Skip"); assertTrue(app.steps.on); assertNull("may be left out", app.store.profile.value.build); chip.walk(1000, 10); wait("1,000", ms = 20_000)
        chip.allows = false; runBlocking { app.steps.look(true) }; chip.walk(2000, 20); runBlocking { app.steps.look(true) }; chip.allows = true; runBlocking { app.steps.look(true) }; chip.walk(300, 3); runBlocking { app.steps.look(true) }; assertEquals("what was walked without leave stays unknown", 1300, steps().sumOf { it.count }) }

    @Test fun j_daysWithoutTheApp() { chip.days = -3; fresh(screen = false) { app.steps.begin(); chip.walk(1000, 10); app.steps.look(true) }; chip.days = 0; chip.walk(9000, 3 * 1440); runBlocking { app.steps.look(true) }
        val l = steps(); assertEquals(10_000, l.sumOf { it.count }); assertEquals((today() - 3..today()).toList(), l.map { it.day }.sorted().filter { it >= today() - 3 }); l.forEach { assertTrue(Record("x", it, 1, 1, "A").sane()) } }

    @Test fun k_clockSetBackIntoAnOldDay() { chip.days = -2; fresh(screen = false) { app.steps.begin(); chip.walk(500, 5); app.steps.look(true) }; chip.days = 0; chip.walk(400, 2 * 1440); runBlocking { app.steps.look(true) }; chip.days = -2; chip.walk(200, 2); runBlocking { app.steps.look(true) }; assertEquals("no step hides behind an older number", 1100, steps().sumOf { it.count }) }

    @Test fun l_onlyTheOtherPhoneCounts() { chip.on = false; fresh { app.store.put(Steps(today(), 3000, 6500, 90, 2.0, 30), "steps:${today()}:other") }; wait("3,000 steps"); touch("You"); touch("Steps"); wait("come from your other phone", true); r.onAllNodesWithText("Turn on").assertCountEquals(0); shot("steps-41-other-phone") }

    @Test fun m_aNewBodyAndGoalChangeNoOldDay() { byDay(); fresh(screen = false) { seed(9); app.steps.begin(); chip.walk(9000, 90); app.steps.look(true) }; val old = (1..9).map { runBlocking { app.steps.foot(today() - it) }!! }; val now = runBlocking { app.steps.foot(today()) }!!; assertTrue(old.any { it.room > 0 })
        runBlocking { app.store.put(Weight(today(), System.currentTimeMillis(), 90.0)); app.store.put(app.store.profile.value.copy(build = "round", heightCm = 175.0, moves = Moves.VERY, stepGoal = 11_000), PROFILE); withTimeout(10_000) { app.store.profile.first { it.stepGoal == 11_000 }; app.store.weights.first { it.lastOrNull()?.second?.kg == 90.0 } }; app.steps.look(true) }
        assertEquals(old, (1..9).map { runBlocking { app.steps.foot(today() - it) }!! }); val x = runBlocking { app.steps.foot(today()) }!!; assertEquals(9000, x.steps); assertEquals(11_000, x.goal); assertTrue("today follows the new body", x.kcal > now.kcal)
        runBlocking { app.store.put(Activity(today(), System.currentTimeMillis(), "walk", 20, kcal = 40)) }; assertEquals("the phone has that walk already", x.kcal, runBlocking { app.steps.foot(today()) }!!.kcal) }

    @Test fun n_aHugeDayTamilAndDark() { Assume.assumeTrue(LocalTime.now().hour >= 6); fun night(on: Boolean) { InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("cmd uimode night " + if (on) "yes" else "no").close(); Thread.sleep(1500) }
        night(true); try { fresh(true) { app.store.put(Prefs(tamil = true), PREFS); app.steps.begin(); chip.walk(52_000, 290); app.steps.look(true) }; assertEquals(52_000, steps().sumOf { it.count }); wait("52,000 அடிகள்"); down("52,000 அடிகள்"); shot("steps-42-huge-dark-today"); touch("நீங்கள்"); touch("அடிகள்"); wait("52,000"); Thread.sleep(2500); shot("steps-43-huge-dark-page"); down("சாப்பிட்டதும் நடந்ததும்"); lift(); shot("steps-44-dark-together"); touch("உடல்வாகு"); wait("எந்தப் பொம்மை உங்களைப் போல இருக்கிறது?"); shot("steps-45-dark-dolls") } finally { night(false) } }

    @Test fun o_theChatClaimsNothingItCannotCount() { fresh(screen = false) { app.steps.begin() }; chip.allows = false
        fun say(s: String) = runBlocking { app.steps.answer(s) }.orEmpty()
        assertTrue(say("I walked 5000 steps"), "Shall I log it" in say("I walked 5000 steps")); assertTrue(say("how many steps today"), "does not let me" in say("how many steps today")); assertNull(runBlocking { app.steps.answer("3 idli and sambar") })
        chip.allows = true; runBlocking { app.steps.look(true) }; chip.walk(700, 7); runBlocking { app.steps.look(true) }; assertFalse("missing" in say("how many steps today")); chip.allows = false; val s = say("how many steps today"); assertTrue(s, "700 steps" in s && "newer steps are missing" in s) }
}
