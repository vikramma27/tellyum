package tellyum.app

import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsProperties
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runners.MethodSorters
import tellyum.app.data.PlanDesk
import tellyum.core.*
import java.io.File
import java.time.LocalDate

/** An invented diet plan goes the whole way: made into a PDF by this phone, read, checked, started, eaten from, replaced and still there. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class PlanTest {
    @get:Rule val stuck = Stuck(); @get:Rule val r = createEmptyComposeRule(); private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App; private lateinit var a: ActivityScenario<Main>
    @After fun close() { if (::a.isInitialized) a.close() }
    private fun shot(n: String) { r.waitForIdle(); Thread.sleep(500); val b = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return; val d = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }; File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun wait(t: String, part: Boolean = false, ms: Long = 20_000) = try { r.waitUntil(ms) { r.onAllNodesWithText(t, substring = part).fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { missing(t); throw e }
    /** What stood there instead: a picture, and the words with their places. */
    private fun missing(t: String) { runCatching { shot("missing") }; runCatching { r.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().forEach { n -> val x = n.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.EditableText)?.text ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(); if (x != null) android.util.Log.e("Journey", "missing '$t', there: ${x.take(60)} ${n.boundsInRoot}") } } }
    private fun touch(t: String) { wait(t); val n = r.onAllNodesWithText(t).filter(hasClickAction() or hasAnyAncestor(hasClickAction())).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); r.waitForIdle() }
    private fun icon(d: String) { r.waitUntil(15_000) { r.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty() }; val n = r.onAllNodesWithContentDescription(d).onFirst(); runCatching { n.performScrollTo() }; n.rest().performClick(); r.waitForIdle() }
    private fun fresh() { runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); app.desk.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1") } }; InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = false; app.companion.cards.value = emptyList(); app.planDraft = null }; a = ActivityScenario.launch(Main::class.java); r.waitForIdle() }

    private val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"); private val slots = listOf("Breakfast 8:30 am", "Lunch 1:00 pm", "Evening 4:30 pm", "Dinner 7:30 pm")
    private fun food(d: Int, s: Int) = listOf(listOf("2 idli + 1 cup sambar", "1 dosa + 2 tsp chutney", "2 chapathi + dal 100 g")[d % 3], listOf("rice 100 g + rasam", "2 chapathi / rice 100 g")[d % 2], listOf("5 almond", "1 apple")[d % 2], listOf("2 dosa", "3 idli", "1 chapathi")[d % 3])[s]
    private fun table(title: String): File { val doc = PdfDocument(); val p = doc.startPage(PdfDocument.PageInfo.Builder(842, 595, 1).create()); val c = p.canvas; val t = Paint().apply { textSize = 10f; isAntiAlias = true }; val b = Paint(t).apply { typeface = Typeface.DEFAULT_BOLD }; val l = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 1f }; c.drawText(title, 40f, 40f, Paint(b).apply { textSize = 20f }); c.drawText("Goal calories: 1500 kcal   Protein: 70 g", 40f, 62f, t); val w = 185f; val h = 46f
        for (i in 0..7) { val y = 80f + i * h; c.drawRect(40f, y, 100f, y + h, l); if (i > 0) c.drawText(days[i - 1], 43f, y + 26f, b.let { Paint(it).apply { textSize = 9f } }); for (s in 0..3) { val x = 100f + s * w; c.drawRect(x, y, x + w, y + h, l); c.drawText(if (i == 0) slots[s] else food(i - 1, s), x + 6f, y + 26f, if (i == 0) b else t) } }
        c.drawText("Foods to avoid", 40f, 480f, b); c.drawText("• Pickle", 40f, 498f, t); c.drawText("• Fried snacks", 40f, 514f, t); doc.finishPage(p)
        return File(app.cacheDir, "camera").apply { mkdirs() }.let { File(it, "made-${title.hashCode()}.pdf") }.also { f -> f.outputStream().use(doc::writeTo); doc.close() } }
    private fun bring(f: File) { InstrumentationRegistry.getInstrumentation().runOnMainSync { app.desk.take(android.net.Uri.fromFile(f)) } }
    private fun diets() = app.store.diets.value

    @Test fun a_readOnThePhone() { fresh(); bring(table("Meera's plan")); r.waitUntil(60_000) { app.desk.state.value !is PlanDesk.State.Busy }; val s = app.desk.state.value; assertTrue("$s", s is PlanDesk.State.Done); val p = (s as PlanDesk.State.Done).reading.plan; assertEquals(1500, p.kcal); assertEquals(70, p.protein)
        for (i in 0..6) { val d = p.week.single { it.days == 1 shl i }; assertEquals(days[i], listOf(Slot.BREAKFAST, Slot.LUNCH, Slot.EVENING, Slot.DINNER), d.meals.map { it.slot }); d.meals.forEachIndexed { k, m -> assertEquals("${days[i]} $k", food(i, k), m.text) }; assertEquals(510, d.meals[0].start); assertEquals(1170, d.meals[3].start) }; assertTrue(p.rules.any { it.kind == RuleKind.AVOID && "ickle" in it.text }) }

    @Test fun b_theWholeWay() { fresh(); touch("Kitchen"); touch("Diet plan"); wait("Choose the PDF"); shot("70-plan-add"); bring(table("First plan")); wait("Is this your plan?"); shot("71-plan-check"); touch("4 weeks"); touch("Yes, start with it"); wait("Your plan is ready"); r.waitUntil(10_000) { diets().size == 1 }
        val (id, p) = diets().single(); assertEquals(today(), p.day); assertEquals(today() + 27, p.to); assertEquals(1500, app.store.targetOn(today())!!.kcal); assertNotNull(app.desk.file(p.file)); shot("72-plan"); icon("Back"); wait("Your plan"); shot("73-today-plan")
        // Any meal of the day can be taken, whatever the clock says.
        r.onAllNodesWithContentDescription("Breakfast, 8:30 am", substring = true).onFirst().performScrollTo().performClick(); touch("I ate this"); r.waitUntil(10_000) { runBlocking { app.store.list(today(), today(), "meal") }.size == 1 }; val m = runBlocking { app.store.list(today(), today(), "meal") }.single().body as Meal; assertEquals("$id/BREAKFAST", m.plan); assertEquals(Origin.PLAN, m.origin); assertEquals(MealType.BREAKFAST, m.type); r.onAllNodes(isRoot()).onFirst(); shot("74-eaten")
        // The next plan: the old one ends the day before and stays, and can tell how it went.
        runBlocking { app.store.put(p.copy(day = today() - 21, to = today() + 6), id); app.store.put(m.copy(day = today() - 2)) }; touch("Kitchen"); touch("Diet plan"); touch("Add a new plan"); bring(table("Second plan")); wait("Is this your plan?"); touch("Yes, start with it"); r.waitUntil(10_000) { diets().size == 2 }; val old = diets().first { it.first == id }.second; assertEquals(today() - 1, old.to); assertEquals("Second plan", Plans.on(diets(), today())!!.second.title); wait("Other plans"); touch("First plan"); wait("How it went", ms = 10_000); shot("75-old-plan") }

    @Test fun c_questionsAndWarnings() { fresh(); val f = app.foods.value; runBlocking { app.store.put(DietPlan(today() - 2, today() + 20, "Plan", kcal = 1500, week = listOf(PlanDay(meals = listOf(Plans.meal(Slot.LUNCH, 780, null, "rice 100 g + rasam", f)))), rules = listOf(PlanRule(RuleKind.AVOID, "Pickle")))) }; r.waitUntil(8000) { diets().size == 1 }
        icon("Tell what you ate"); wait("What did you eat?"); r.onNode(hasSetTextAction()).performTextInput("What's for lunch?"); icon("Send"); wait("rice 100 g + rasam", true); r.onNode(hasSetTextAction()).performTextInput("can I eat pickle"); icon("Send"); wait("Your plan advises against it", true); shot("76-plan-questions"); /* The keyboard is gone for good, and the bar is back. */ wait("Kitchen", ms = 8000); Thread.sleep(2500); wait("Kitchen", ms = 100); wait("Your plan advises against it", true); shot("76-settled") }

    @Test fun d_notAPlan() { fresh(); touch("Kitchen"); touch("Diet plan"); val f = File(app.cacheDir, "x.pdf").apply { writeText("hello, not a pdf") }; bring(f); wait("not a PDF I can open", true); val doc = PdfDocument(); val p = doc.startPage(PdfDocument.PageInfo.Builder(400, 400, 1).create()); p.canvas.drawColor(Color.LTGRAY); doc.finishPage(p); f.outputStream().use(doc::writeTo); doc.close(); bring(f); wait("only pictures of pages", true); shot("77-plan-scan") }

    /** The weigh-in is on Wednesday until somebody picks another day, and the day is kept. */
    @Test fun e_weightDay() { fresh(); touch("You"); touch("Reminders"); InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("pm grant ${app.packageName} android.permission.POST_NOTIFICATIONS").close(); Thread.sleep(500); touch("Weight"); wait("Wednesday, 7:00 am"); r.waitUntil(8000) { app.store.prefs.value.reminders.any { it.kind == "weight" && it.on && it.days == 4 } }; shot("78-weight-day"); touch("Wednesday, 7:00 am"); touch("Fri"); touch("Save"); wait("Friday, 7:00 am"); r.waitUntil(8000) { app.store.prefs.value.reminders.single { it.kind == "weight" }.days == 16 }; touch("Friday, 7:00 am"); shot("79-weight-picker") }
}
