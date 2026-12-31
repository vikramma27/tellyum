package tellyum.app

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationManager
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runners.MethodSorters
import tellyum.core.*
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** Medicines, home and work, and the messages with their buttons, on a real Android. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class NudgeTest {
    @get:Rule val stuck = Stuck(); @get:Rule val r = createEmptyComposeRule(); private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App; private lateinit var a: ActivityScenario<Main>; private val ui get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    /** Only what a test is about may speak up. */ private val silent = Nudges.usualOnes.map { it.copy(on = false) }
    @After fun close() { runBlocking { Reminders.wipe(app); Places.wipe(app) }; if (::a.isInitialized) a.close() }
    private fun fresh() { runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); Reminders.wipe(app); Places.wipe(app); withContext(Dispatchers.IO) { app.store.set("welcomed", "1") } }; InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = false; app.companion.cards.value = emptyList() }; runBlocking { app.store.put(Prefs(tamil = false, reminders = silent), PREFS) }; a = ActivityScenario.launch(Main::class.java); r.waitForIdle() }
    private fun <T> see(f: () -> T): T = try { f() } catch (e: Throwable) { android.util.Log.e("Journey", "first error", e); runCatching { shot("missing") }; throw e }
    private fun shot(n: String) { r.waitForIdle(); Thread.sleep(700); val b = ui.takeScreenshot() ?: return; val d = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }; File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun wait(t: String, part: Boolean = false, ms: Long = 15_000) = see { r.waitUntil(ms) { r.onAllNodesWithText(t, substring = part).fetchSemanticsNodes().isNotEmpty() } }
    private fun touch(t: String) = see { wait(t); val n = r.onAllNodesWithText(t).filter(hasClickAction() or hasAnyAncestor(hasClickAction())).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); r.waitForIdle() }
    private fun icon(d: String) = see { r.waitUntil(15_000) { r.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty() }; val n = r.onAllNodesWithContentDescription(d).onFirst(); runCatching { n.performScrollTo() }; n.rest().performClick(); r.waitForIdle() }
    private fun type(s: String) = see { val n = r.onAllNodes(hasSetTextAction()).onFirst(); runCatching { n.performScrollTo() }; n.performTextInput(s) }
    private fun until(what: String, f: () -> Boolean) = see { try { r.waitUntil(10_000) { f() } } catch (e: ComposeTimeoutException) { throw AssertionError(what, e) } }
    private fun doses() = runBlocking { app.store.list(today() - 30, today(), "dose") }.map { it.body as Dose }
    private fun shown(): List<Notification> = nm.activeNotifications.filter { it.id == 7 }.map { it.notification }
    private fun title(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun words(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
    private fun press(n: Notification, label: String) = n.actions.single { it.title == label }.actionIntent.send()
    private fun at(h: Int, m: Int) = LocalDate.now().atTime(h, m).atZone(ZoneId.systemDefault())
    /** Looks as if it were that time. The app's own look at the real time is let through first and forgotten. */
    private fun lookAt(h: Int, m: Int) { Thread.sleep(2000); runBlocking { Reminders.wipe(app); Reminders.change(app) { NudgeLog(last = at(h, m).minusHours(1).toInstant().toEpochMilli()) }; Reminders.look(app, at(h, m)) } }
    private val bp = Pill("BP tablet", "5 mg", listOf(PillTime(MealType.BREAKFAST)))
    private fun put(vararg l: Pair<String, Pill>) { runBlocking { app.store.putAll(l.toList()) }; until("the medicines are known") { app.store.pills.value.size == l.size } }

    @Test fun a_saidAskedAndTicked() { fresh(); touch("You"); touch("Medicines"); wait("Which tablets do you take?"); shot("80-pills-empty"); type("BP tablet after breakfast, vitamin D on Sundays after lunch"); icon("Send"); wait("Is this right?"); shot("81-pills-understood"); assertTrue("nothing is saved before the yes", app.store.pills.value.isEmpty()); touch("Remind me"); until("two medicines") { app.store.pills.value.size == 2 }
        wait("What you take"); wait("BP tablet"); shot("82-pills"); icon("BP tablet: taken"); until("the tick is kept") { doses().singleOrNull()?.taken == true }; r.onNodeWithText("What you take").performScrollTo(); shot("83-pill-ticked")
        val id = app.store.pills.value.first { it.second.name == "BP tablet" }.first; runBlocking { for (k in 1..20) if (k % 7 != 3) app.store.put(Dose(today() - k, System.currentTimeMillis() - k * 86_400_000L, id, "BREAKFAST/after", k % 6 != 0), Reminders.doseId(id, today() - k, bp.times[0].key)) }
        r.onAllNodesWithText("BP tablet").onLast().performScrollTo().performClick(); wait("When?"); shot("84-pill-edit"); r.onNodeWithText("Note").performScrollTo(); shot("84-pill-edit-below"); r.onNodeWithText("Remove this medicine").performScrollTo(); shot("84-pill-history"); touch("Remove this medicine"); until("it is gone") { app.store.pills.value.size == 1 }; touch("Undo"); until("and back") { app.store.pills.value.size == 2 } }

    @Test fun b_onTheFirstPage() { fresh(); val now = java.time.LocalTime.now(); val m = maxOf(0, now.hour * 60 + now.minute - 10); put("x1" to bp.copy(times = listOf(PillTime(MealType.OTHER, minute = m))), "x2" to Pill("Vitamin D", times = listOf(PillTime(MealType.OTHER, true, minute = 1439)))); wait("I took it"); r.onNodeWithText("I took it").performScrollTo(); shot("85-today-pills"); touch("I took it"); until("ticked from the first page") { doses().singleOrNull()?.let { it.taken && it.pill == "x1" } == true }; shot("85-today-ticked") }

    @Test fun c_theMessageAndItsButtons() { fresh(); put("x1" to bp); lookAt(9, 30); until("a message is there") { shown().size == 1 }; val n = shown().single(); assertTrue(title(n), "BP tablet" in title(n)); assertEquals(listOf("Taken", "Later", "Skip"), n.actions.map { it.title.toString() })
        assertEquals(Notification.VISIBILITY_PRIVATE, n.visibility); assertFalse("a locked phone names no medicine", "BP" in title(n.publicVersion) + n.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT)); ui.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS); Thread.sleep(1500); shot("86-message")
        press(n, "Taken"); until("taken without opening the app") { doses().singleOrNull()?.taken == true }; until("it says so") { shown().singleOrNull()?.let { "Noted" in title(it) } == true }; Thread.sleep(1000); shot("86-message-taken"); press(shown().single(), "Undo"); until("taken back") { doses().isEmpty() }
        lookAt(9, 30); until("again") { shown().size == 1 }; press(shown().single(), "Later"); until("remembered for later") { runBlocking { Reminders.log(app) }.later.isNotEmpty() }; assertTrue(doses().isEmpty())
        lookAt(9, 30); until("once more") { shown().size == 1 && shown().single().actions.size == 3 }; press(shown().single(), "Skip"); until("not taken, and written down") { doses().singleOrNull()?.taken == false }; ui.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }

    /** Every touch counts, also when they come one after the other. */
    @Test fun c_noTouchIsLost() { fresh(); put("x1" to bp); lookAt(9, 30); until("a message is there") { shown().size == 1 }; val n = shown().single(); val ms = ArrayList<Long>()
        repeat(12) { k -> val t = System.currentTimeMillis(); press(n, "Taken"); until("touch ${k + 1} is kept, before: $ms") { doses().singleOrNull()?.taken == true }; ms += System.currentTimeMillis() - t; until("it says so ${k + 1}") { shown().any { "Noted" in title(it) } }; /* Longer than a double touch. */ Thread.sleep(1000); press(shown().single { "Noted" in title(it) }, "Undo"); until("taken back ${k + 1}") { doses().isEmpty() }; until("and the message is gone ${k + 1}") { shown().none { "Noted" in title(it) } }; Thread.sleep(1000) }; android.util.Log.e("Journey", "milliseconds from touch to tick: $ms") }

    @Test fun d_beforeLeavingHome() { fresh(); put("x1" to bp, "x2" to Pill("Iron tablet", times = listOf(PillTime(MealType.LUNCH)))); runBlocking { Places.change(app) { t -> t.copy(hand = (1..7).associateWith { Hand(560, 1020) }) }; app.store.put(Dose(today() - 1, 1, "x1", bp.times[0].key, false), Reminders.doseId("x1", today() - 1, bp.times[0].key)); app.store.put(Dose(today() - 2, 1, "x1", bp.times[0].key, false), Reminders.doseId("x1", today() - 2, bp.times[0].key)) }; lookAt(9, 0); until("one message") { shown().size == 1 }; val n = shown().single(); assertEquals("Before you go: breakfast tablet", title(n)); val s = words(n); assertTrue(s, s.startsWith("You are about to leave in 20 minutes.")); assertTrue(s, "You missed your breakfast tablet two days in a row" in s); assertTrue(s, "Take the lunch tablet (Iron tablet) with you" in s); assertTrue("never a word about doubling", listOf("double", "two tablets").none { it in s })
        ui.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS); Thread.sleep(1500); shot("87-leaving"); press(n, "Taken"); until("only the one of now is ticked") { doses().filter { it.day == today() }.let { l -> l.size == 1 && l[0].pill == "x1" && l[0].taken } }; ui.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }

    @Test fun e_homeAndWork() { fresh(); touch("You"); touch("Home and work"); wait("When you leave"); shot("88-places"); touch("Monday"); wait("I go out to work"); shot("88-places-times"); touch("Save"); wait("From home 9:00 am, from work 5:00 pm"); shot("88-places-typed"); until("kept for five days") { Places.state.value?.hand?.keys == setOf(1, 2, 3, 4, 5) }; val f = File(app.noBackupFilesDir, "places.json"); assertTrue(f.exists()); assertTrue("not a record: neither synced nor backed up", runBlocking { app.store.everything(true) }.none { "1020" in it.body.toString() && "Hand" in it.body.toString() })
        r.onNodeWithText("I am at home now").performScrollTo(); shot("88-places-below"); touch("Forget all of this"); touch("Forget it"); until("nothing is left") { Places.state.value == Track() && !f.exists() } }

    @Test fun f_reminders() { fresh(); put("x1" to bp); touch("You"); touch("Reminders"); wait("Tomorrow's food"); shot("89-reminders"); touch("Show their names in messages"); until("names are hidden") { !Reminders.named(app.store.prefs.value.reminders) }; r.onNodeWithText("Quiet hours").performScrollTo(); shot("89-reminders-below"); lookAt(9, 30); until("a message") { shown().size == 1 }; val n = shown().single(); assertFalse("BP" in title(n) + words(n)); assertTrue(title(n), "breakfast tablet" in title(n)) }

    @Test fun g_inTheConversation() { fresh(); put("x1" to bp); icon("Tell what you ate"); wait("What did you eat?"); fun say(s: String) { type(s); icon("Send") }
        say("did I take my breakfast tablet today"); wait("no tick, so I do not know", true); say("I took my breakfast tablet"); wait("BP tablet, taken", true); until("ticked by a sentence") { doses().singleOrNull()?.taken == true }; say("I missed my tablet yesterday, should I take two"); wait("your doctor or pharmacist", true); assertEquals(1, doses().size); say("I leave office at 5 pm"); wait("you leave work at 5:00 pm", true); until("known") { Places.state.value?.hand?.get(1)?.work == 1020 }; shot("90-chat")
        say("remind me to take iron tablet after lunch"); wait("Shall I add it", true); assertEquals(1, app.store.pills.value.size); say("yes"); until("added after the yes") { app.store.pills.value.size == 2 }; shot("90-chat-added") }

    @Test fun h_explainedFirst() { fresh(); for ((k, name) in listOf("91-why-places", "91-why-always").withIndex()) { a.onActivity { x -> x.setContent { tellyum.app.ui.Look(1, false) { Box(Modifier.fillMaxSize().background(Color(0xFFFBF7EF)).safeDrawingPadding().padding(top = 24.dp)) { if (k == 0) tellyum.app.ui.WhyPlaces({}) {} else tellyum.app.ui.WhyAlways({}) {} } } } }; wait("Continue"); shot(name) } }

    private fun water() = runBlocking { app.store.list(today(), today(), "water") }.sumOf { (it.body as Water).ml }
    /** Water speaks up by itself, a glass is one touch, and the touch can be taken back. */
    @Test fun q_waterFromTheMessage() { fresh(); runBlocking { app.store.put(Profile(name = "Meena"), PROFILE); app.store.put(Prefs(tamil = false, reminders = silent.filter { it.kind != "water" }), PREFS) }; until("known") { app.store.prefs.value.reminders.size == 3 && app.store.profile.value.name == "Meena" }; lookAt(11, 40); until("a message about water") { shown().any { x -> x.actions?.any { it.title == "Drank a glass" } == true } }; val n = shown().single(); assertEquals(listOf("Drank a glass", "Two glasses", "Later"), n.actions.map { it.title.toString() }); assertEquals("water", n.channelId); android.util.Log.i("Journey", "water: ${title(n)} / ${words(n)}")
        ui.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS); Thread.sleep(1500); shot("97-water"); press(n, "Drank a glass"); until("a glass is written down") { water() == 250 }; until("it says so") { shown().any { "250 ml noted" in title(it) } }; Thread.sleep(1000); shot("97-water-drunk"); press(shown().single(), "Undo"); until("taken back") { water() == 0 }; Thread.sleep(1000)
        lookAt(11, 40); until("again") { shown().any { x -> x.actions?.any { it.title == "Two glasses" } == true } }; press(shown().first(), "Two glasses"); until("two") { water() == 500 }; ui.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }
    /** Lunch was not written down; it was the same as yesterday. */
    @Test fun r_sameAsYesterday() { fresh(); val f = app.foods.value; val i = Parser(f).make(f["idli"]!!, 3.0, "piece", 1.0)!!.item(); runBlocking { app.store.put(Meal(today() - 1, System.currentTimeMillis() - 86_400_000, MealType.LUNCH, listOf(i))); app.store.put(Prefs(tamil = false, reminders = silent.filter { it.kind != "lunch" }), PREFS) }; until("known") { app.store.prefs.value.reminders.size == 3 }; lookAt(14, 30); until("asked") { shown().any { x -> x.actions?.any { it.title == "Same as yesterday" } == true } }; val n = shown().single(); assertTrue(words(n), "Idli" in words(n)); ui.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS); Thread.sleep(1500); shot("98-lunch"); press(n, "Same as yesterday"); until("logged") { runBlocking { app.store.list(today(), today(), "meal") }.size == 1 }; val m = runBlocking { app.store.list(today(), today(), "meal") }.single().body as Meal; assertEquals(3.0, m.items.single().amount, .01); assertEquals(MealType.LUNCH, m.type); ui.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }
    /** Every line in both languages, for every hour: nothing is empty, nothing is cut in half. */
    @Test fun s_everyLine() { fresh(); val f = app.foods.value; val said = HashSet<String>(); for (ta in listOf(false, true)) { InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = ta }; for (d in 0..11) for (h in listOf(8, 11, 15, 19)) for (nth in 0..3) for (asked in 0..2) for (left in listOf(300, 900, 1900)) for (goal in listOf(2000, null)) { val now = LocalDate.now().plusDays(d.toLong()).atTime(h, 0).atZone(ZoneId.systemDefault()); val e = now.toLocalDate().toEpochDay().toInt(); val m = Meal(e, now.minusMinutes(50).toInstant().toEpochMilli(), MealType.LUNCH, listOf(Parser(f).make(f["idli"]!!, 2.0, "piece", 1.0)!!.item()))
        val w = World(now, meals = listOf(m), waterMl = 2000 - left, waterGoal = goal); val (t, x) = NudgeWords.of(Nudge("w", listOf("w"), listOf(Part.Drink(e, nth, asked, left, left > 1000))), w, f, emptyList(), true, "Meena"); assertTrue("$t | $x", t.length in 5..60 && x.length in 8..200 && t.first().let { !it.isLowerCase() } && "null" !in t + x); said += t } }; assertTrue("${said.size}", said.size > 40); InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = false } }

    /** The second half of a double touch meets "Undo", which stands where "Taken" was. */
    @Test fun j_aDoubleTouchIsOneTouch() { fresh(); put("x1" to bp); lookAt(9, 30); until("a message is there") { shown().size == 1 }; val n = shown().single(); press(n, "Taken"); press(n, "Taken"); until("it says so") { shown().any { "Noted" in title(it) } }; press(shown().single { "Noted" in title(it) }, "Undo"); Thread.sleep(1500); assertEquals("still taken", listOf(true), doses().map { it.taken }); press(shown().single { "Noted" in title(it) }, "Undo"); until("a real undo works") { doses().isEmpty() }
        val f = app.foods.value; Thread.sleep(1000); runBlocking { app.store.delete("x1"); app.store.put(Prefs(tamil = false, reminders = silent + Reminder("diet", 0)), PREFS); app.store.put(DietPlan(today() - 2, today() + 20, "Plan", kcal = 1500, week = listOf(PlanDay(meals = listOf(Plans.meal(Slot.LUNCH, 780, null, "rice 100 g", f)))))) }; until("the plan is known") { app.store.diets.value.size == 1 && app.store.pills.value.isEmpty() }; lookAt(13, 5); until("the meal is announced") { shown().any { x -> x.actions?.any { it.title == "Ate it" } == true } }; val m = shown().first { x -> x.actions.any { it.title == "Ate it" } }; press(m, "Ate it"); press(m, "Ate it"); until("logged") { shown().any { "Logged" in title(it) } }; Thread.sleep(1500); assertEquals("one meal, not two", 1, runBlocking { app.store.list(today(), today(), "meal") }.size) }

    @Test fun k_changedWhileItsMessageIsThere() { fresh(); put("x1" to bp, "x2" to Pill("Iron", times = bp.times)); lookAt(9, 30); until("both in one message") { shown().size == 1 && shown().single().actions[0].title == "All taken" }; runBlocking { Reminders.dose(app, "x2", today(), bp.times[0].key, false) }; until("only the open one is left") { shown().singleOrNull()?.let { it.actions[0].title == "Taken" && "Iron" !in title(it) + words(it) } == true }
        runBlocking { savePills(app, listOf("x1" to bp.copy(dose = "10 mg"))) }; until("the new dose") { shown().singleOrNull()?.let { "10 mg" in words(it) && "5 mg" !in words(it) } == true }; shot("93-new-dose"); val old = shown().single(); runBlocking { app.store.delete("x1") }; until("removed, so its message goes") { shown().isEmpty() }; press(old, "Taken"); Thread.sleep(1500); assertEquals("nothing is ticked for a medicine that is gone", listOf("x2"), doses().map { it.pill }) }

    @Test fun l_undoAfterMidnight() { fresh(); put("x1" to bp); val k = listOf("pill/x1/${today() - 1}/${bp.times[0].key}"); runBlocking { Reminders.answered(app, "taken", "night", k) }; assertEquals("it counts for the day it was due", today() - 1, doses().single().day); Thread.sleep(1000); runBlocking { Reminders.answered(app, "undo", "night", k) }; assertTrue(doses().isEmpty()) }

    @Test fun m_afterARestart() { fresh(); put("x1" to bp); lookAt(9, 30); until("a message is there") { shown().size == 1 }; nm.cancelAll(); until("gone, as after a restart") { shown().isEmpty() }; runBlocking { Reminders.back(app, at(9, 40)) }; until("said again") { shown().size == 1 }; press(shown().single(), "Taken"); until("taken") { doses().size == 1 }; until("it says so") { shown().singleOrNull()?.let { "Noted" in title(it) } == true }; nm.cancelAll(); until("the note is gone") { shown().isEmpty() }; runBlocking { Reminders.back(app, at(9, 45)) }; Thread.sleep(1000); assertTrue("answered is answered", shown().isEmpty()) }

    @Test fun n_everySecondDay() { fresh(); touch("You"); touch("Medicines"); wait("Which tablets do you take?"); type("iron tablet every second day after lunch"); icon("Send"); wait("I can only count by weekdays so far. Please pick the days."); assertTrue("never called every day", r.onAllNodesWithText("every day", substring = true).fetchSemanticsNodes().isEmpty()); shot("94-second-day"); touch("Choose when"); wait("When?"); shot("94-second-day-form"); r.onNode(hasText("Save") and hasClickAction()).assertIsNotEnabled(); assertTrue(app.store.pills.value.isEmpty()) }

    @Test fun i_tamil() { fresh(); InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = true }; runBlocking { app.store.put(Prefs(tamil = true, reminders = silent), PREFS) }; put("x1" to bp.copy(name = "BP மாத்திரை")); touch("நீங்கள்"); touch("மருந்துகள்"); wait("நீங்கள் எடுப்பவை"); shot("92-tamil-pills"); icon("பின்"); touch("வீடும் வேலையும்"); wait("எப்போது கிளம்புவீர்கள்"); shot("92-tamil-places"); lookAt(9, 30); until("a message") { shown().size == 1 }; assertEquals(listOf("எடுத்தேன்", "பிறகு", "இன்று வேண்டாம்"), shown().single().actions.map { it.title.toString() }) }

    @Test fun o_everySecondDayInTamil() { fresh(); InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = true }; runBlocking { app.store.put(Prefs(tamil = true, theme = 2, reminders = silent), PREFS) }; touch("நீங்கள்"); touch("மருந்துகள்"); wait("என்ன மாத்திரைகள் எடுக்கிறீர்கள்?"); type("இரும்பு மாத்திரை ஒரு நாள் விட்டு ஒரு நாள் மதியம்"); icon("அனுப்பு"); wait("இப்போதைக்கு வார நாட்களால் மட்டுமே நினைவூட்ட முடியும். நாட்களைத் தேர்ந்தெடுக்கவும்."); shot("95-tamil-second-day"); touch("நேரத்தைத் தேர்ந்தெடு"); wait("எப்போது?"); shot("95-tamil-second-day-form"); assertTrue(app.store.pills.value.isEmpty()) }

    /** A page that asked for a look and stopped at the wrong moment keeps nobody waiting: neither the reminders, nor the places, nor the steps. */
    @OptIn(DelicateCoroutinesApi::class) @Test fun p_aPageThatStopsHoldsNothing() { fresh(); put("x1" to bp)
        class Page(var left: Int) : CoroutineDispatcher() { override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { if (left-- > 0) Dispatchers.Default.dispatch(context, block) } }
        for (turns in 1..6) { val page = Page(turns); val l = listOf(GlobalScope.launch(page) { Reminders.look(app) }, GlobalScope.launch(Page(turns)) { Places.change(app) { it.copy(seen = turns.toLong()) } }, GlobalScope.launch(Page(turns)) { app.steps.look(true) }); Thread.sleep(150)
            runBlocking { withTimeoutOrNull(8000) { Reminders.look(app); Places.change(app) { it.copy(seen = 0) }; app.steps.look(); true } ?: fail("somebody still holds a lock after $turns turns") }; l.forEach { it.cancel() } } }
    /** Messages cannot be heard yet: the first page asks once, and a no is a no. The last test, because an app cannot make its own channel louder again. */
    @Test fun z_mayITapYou() { fresh(); nm.createNotificationChannel(android.app.NotificationChannel("medicines", "Medicines", NotificationManager.IMPORTANCE_NONE)); assertFalse(Reminders.heard(app)); a.close(); runBlocking { app.store.put(Prefs(tamil = false), PREFS) }; a = ActivityScenario.launch(Main::class.java)
        wait("May I tap you on the shoulder?"); shot("96-bell"); touch("No, thanks"); until("gone") { r.onAllNodesWithText("May I tap you on the shoulder?").fetchSemanticsNodes().isEmpty() }; until("kept") { runBlocking(Dispatchers.IO) { app.store.get("bell") } == "1" } }
}
