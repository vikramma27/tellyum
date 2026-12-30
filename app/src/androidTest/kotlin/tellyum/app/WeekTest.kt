package tellyum.app

import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsProperties
import android.graphics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runners.MethodSorters
import tellyum.core.*
import java.io.File

/** An invented plan is bent in every way: something else, skipped, moved, planned ahead, compared and talked about. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class WeekTest {
    @get:Rule val r = createEmptyComposeRule(); private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App; private lateinit var a: ActivityScenario<Main>
    @After fun close() { if (::a.isInitialized) a.close() }
    private fun shot(n: String) { r.waitForIdle(); Thread.sleep(500); val b = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return; val d = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }; File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun wait(t: String, part: Boolean = false, ms: Long = 20_000) = try { r.waitUntil(ms) { r.onAllNodesWithText(t, substring = part).fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { missing(t); throw e }
    /** What stood there instead: a picture, and the words with their places. */
    private fun missing(t: String) { runCatching { shot("missing") }; runCatching { r.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().forEach { n -> val x = n.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.EditableText)?.text ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(); if (x != null) android.util.Log.e("Journey", "missing '$t', there: ${x.take(60)} ${n.boundsInRoot}") } } }
    private fun touch(t: String) { wait(t); val n = r.onAllNodesWithText(t).filter(hasClickAction() or hasAnyAncestor(hasClickAction())).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); r.waitForIdle() }
    private fun icon(d: String) { r.waitUntil(15_000) { r.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty() }; val n = r.onAllNodesWithContentDescription(d).onFirst(); runCatching { n.performScrollTo() }; n.rest().performClick(); r.waitForIdle() }
    private fun fresh() { runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); app.desk.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1") } }; InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = false; app.companion.cards.value = emptyList(); app.planDraft = null }; a = ActivityScenario.launch(Main::class.java); r.waitForIdle() }

    private val foods get() = app.foods.value
    private fun food(id: String, n: Double, u: String) = Parser(foods).make(foods[id]!!, n, u, 1.0)!!.item()
    private fun plan() { fresh(); val l = listOf(Slot.BREAKFAST to "2 idli + sambar 1 cup", Slot.LUNCH to "curd rice 1 cup", Slot.EVENING to "5 almond", Slot.DINNER to "2 chapati + dal 100 g / 1 dosa").map { (s, t) -> Plans.meal(s, null, null, t, foods) }; runBlocking { app.store.put(Target(today() - 10, 1500, 70, 180, 50, 25, 2500)); app.store.put(DietPlan(today() - 3, today() + 24, "Meera's plan", kcal = 1500, week = listOf(PlanDay(meals = l))), "d") }; wait("Your plan") }
    private fun meals() = runBlocking { app.store.list(today() - 30, today(), "meal") }.map { it.body as Meal };
        private fun plans() = runBlocking { app.store.all<Plan>("plan").first() }.map { it.second };
        private fun fates() = runBlocking { app.store.all<PlanFate>("fate").first() }.map { it.second }
    private fun until(f: () -> Boolean) = try { r.waitUntil(10_000) { f() } } catch (e: Throwable) { missing("a state"); throw e }
    private fun path(s: String) { r.waitUntil(15_000) { r.onAllNodesWithContentDescription(s, substring = true).fetchSemanticsNodes().isNotEmpty() }; r.onAllNodesWithContentDescription(s, substring = true).onFirst().performScrollTo().performClick(); r.waitForIdle() }
    private fun type(t: String) { r.onNode(hasSetTextAction()).performTextInput(t); icon("Send") }
    private fun see(t: String) { wait(t, true); r.onAllNodesWithText(t, substring = true).onFirst().performScrollTo(); r.waitForIdle() }

    @Test fun a_somethingElse() { plan(); path("Lunch, "); wait("Something else"); shot("80-today-actions"); touch("Something else"); wait("What did you have for lunch?"); type("250 g chicken biryani"); wait("Log it"); touch("Log it"); until { meals().size == 1 }; assertEquals("d/LUNCH", meals()[0].plan); assertEquals(MealType.LUNCH, meals()[0].type); until { fates().singleOrNull()?.fate == Fate.CHANGED }; wait("The plan had curd rice", true); shot("81-chat-compared"); icon("Back")
        see("Lunch: plan and plate"); shot("82-today-compared"); touch("Lunch: plan and plate"); wait("Plan and plate"); wait("Fibre"); Thread.sleep(1800); shot("83-compare"); see("What these figures rest on"); shot("84-compare-end"); r.onAllNodesWithText("This week").onFirst().performScrollTo().performClick(); wait("Fibre"); shot("85-compare-week") }

    @Test fun b_skipMoveUndo() { plan(); path("Lunch, "); touch("Skip"); until { fates().singleOrNull()?.fate == Fate.SKIPPED }; wait("Not skipped"); shot("86-skipped"); touch("Not skipped"); until { fates().isEmpty() }; touch("Move"); wait("Where shall it go?"); shot("87-move"); touch("Tomorrow"); touch("Move it"); until { fates().singleOrNull()?.let { it.fate == Fate.MOVED && it.to == today() + 1 } == true }; touch("Undo"); until { fates().isEmpty() }
        path("Lunch, "); touch("I ate this"); until { meals().singleOrNull()?.plan == "d/LUNCH" }; assertTrue(fates().isEmpty()); path("Lunch, "); touch("Not eaten"); until { meals().isEmpty() } }

    @Test fun c_theWeek() { plan(); see("Look at the week"); shot("88-week-offer"); touch("Look at the week"); wait("The week ahead"); Thread.sleep(1200); shot("89-week"); path("Tomorrow"); touch("Plan something else"); wait("What would you like to eat?"); type("250 g chicken biryani"); wait("Chicken biryani"); shot("90-week-wish"); var y = -1f; r.waitUntil(10_000) { Thread.sleep(400); val now = r.onAllNodesWithText("Plan this").onFirst().fetchSemanticsNode().positionInRoot.y; (now == y).also { y = now } } // the keyboard has gone and the panel rests
        touch("Plan this"); until { plans().singleOrNull()?.let { it.day == today() + 1 && it.instead == "d/BREAKFAST" } == true }; see("Your choice"); shot("91-week-both"); see("These seven days hold"); shot("92-week-sums")
        touch("Make the shopping list"); until { app.store.grocery.value.isNotEmpty() }; shot("93-week-shopping"); icon("Back"); path("Tomorrow"); touch("Back to the diet plan"); until { plans().isEmpty() } }

    @Test fun d_theDayAsks() { plan(); runBlocking { app.store.put(Plan(today(), MealType.LUNCH, listOf(food("chicken_biryani", 250.0, "g")), instead = "d/LUNCH")) }; path("Lunch, "); see("I ate my choice"); shot("94-both-choices"); touch("I ate my choice"); until { meals().singleOrNull()?.plan == "d/LUNCH" }; until { plans().single().eaten }; until { fates().singleOrNull()?.fate == Fate.CHANGED } }

    /** A tea at lunch time may or may not be the planned lunch. */
    @Test fun e_whoseMeal() { plan(); runBlocking { app.store.put(Meal(today(), System.currentTimeMillis(), MealType.LUNCH, listOf(food("tea", 1.0, "tumbler")))) }; see("Was that the planned lunch"); shot("95-whose"); touch("No, it was extra"); until { meals().single().plan == Recall.ALONE } }

    @Test fun f_talking() { plan(); val t = today(); val thu = (1..7).first { date(t - it).dayOfWeek == java.time.DayOfWeek.THURSDAY }; val far = date(t + 2).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH); runBlocking { app.store.put(Meal(t - thu, System.currentTimeMillis() - thu * 86_400_000L, MealType.LUNCH, listOf(food("veg_biryani", 1.0, "plate")))) }
        icon("Tell what you ate"); wait("What did you eat?"); type("what did I eat last Thursday"); wait("Vegetable biryani", true); type("when did I last eat biryani"); wait("for lunch: 1 plate", true); shot("96-talk-past"); type("move today's lunch to $far"); wait("Yes"); shot("97-talk-move"); touch("Yes"); until { fates().singleOrNull()?.let { it.fate == Fate.MOVED && it.to == t + 2 } == true }
        type("skip dinner"); wait("Yes"); touch("Yes"); until { fates().any { it.fate == Fate.SKIPPED && it.plan == "d/DINNER" } }; type("plan 8 eggs this week"); wait("Yes"); shot("98-talk-eggs"); touch("Yes"); until { plans().sumOf { p -> p.items.sumOf { it.amount } } == 8.0 }; type("what did I skip"); wait("Skipped:", true); type("no biryani, just checking"); Thread.sleep(1500); shot("99-talk-end") }

    /** Yesterday can be put right on the page of the plan. */
    @Test fun g_dietPage() { plan(); touch("Kitchen"); touch("Diet plan"); val y = date(today() - 1).format(java.time.format.DateTimeFormatter.ofPattern("EEE d", java.util.Locale.ENGLISH)); touch(y); wait("I skipped it"); shot("99-diet-yesterday"); touch("I skipped it"); until { fates().singleOrNull()?.let { it.day == today() - 1 && it.fate == Fate.SKIPPED } == true }; touch("Compare plan and plate"); wait("Skipped: ", true); shot("99-skipped-compared") }
}
