package tellyum.app

import android.graphics.Bitmap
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

/** What a person does, on a real Android, with the real database. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class JourneyTest {
    @get:Rule val r = createEmptyComposeRule(); private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App; private lateinit var a: ActivityScenario<Main>
    private fun fresh(welcomed: Boolean = true) { runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", if (welcomed) "1" else null) } }; InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = false; app.companion.cards.value = emptyList() }; a = ActivityScenario.launch(Main::class.java); r.waitForIdle() }
    @After fun close() { if (::a.isInitialized) a.close() }
    /** The first error, before a half-drawn screen brings the whole test down and hides it. */ private fun <T> see(f: () -> T): T = try { f() } catch (e: Throwable) { android.util.Log.e("Journey", "first error", e); throw e }
    private fun shot(n: String) { see { r.waitForIdle() }; Thread.sleep(500); val b = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return; val d = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }; File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun wait(t: String, part: Boolean = false, ms: Long = 15_000) = see { r.waitUntil(ms) { r.onAllNodesWithText(t, substring = part).fetchSemanticsNodes().isNotEmpty() } }
    private fun touch(t: String) = see { wait(t); val n = r.onAllNodesWithText(t).filterToOne(hasClickAction() or hasAnyAncestor(hasClickAction())); runCatching { n.performScrollTo() }; n.performClick(); r.waitForIdle() }
    private fun icon(d: String) = see { r.waitUntil(15_000) { r.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty() }; val n = r.onAllNodesWithContentDescription(d).onFirst(); runCatching { n.performScrollTo() }; n.rest().performClick(); r.waitForIdle() }
    private fun meals() = runBlocking { app.store.list(0, 99_999, "meal").map { it.body as Meal } }
    private fun tell(s: String) { icon("Tell what you ate"); wait("What did you eat?"); r.onNode(hasSetTextAction()).performTextInput(s); icon("Send") }

    @Test fun a_welcome() { fresh(false); wait("Begin"); shot("01-welcome"); touch("Begin"); r.onNode(hasSetTextAction()).performTextInput("Meena"); shot("02-name"); touch("Next"); touch("Vegetarian"); shot("03-diet"); touch("Next"); shot("04-ready"); touch("Start with a bare leaf"); wait("What was the first thing you ate?"); shot("05-empty-today"); r.waitUntil(5000) { app.store.profile.value.name == "Meena" }; assertEquals(Diet.VEG, app.store.profile.value.diet) }

    @Test fun b_tellAndLog() { fresh(); tell("3 idli and 1 cup sambar for breakfast"); wait("Log it"); shot("10-proposal"); assertEquals("nothing may be saved before the yes", 0, meals().size); touch("Log it"); r.waitUntil(10_000) { meals().size == 1 }; val m = meals()[0]; assertEquals(MealType.BREAKFAST, m.type); assertEquals(listOf("idli", "sambar"), m.items.map { it.foodId }); assertEquals(3.0, m.items[0].amount, .001); shot("11-logged"); icon("Back"); shot("12-today") }

    @Test fun c_searchChangeUndo() { fresh(); icon("Tell what you ate"); touch("Search"); r.onNode(hasSetTextAction()).performTextInput("masala dosa"); wait("Masala dosa", true); shot("20-search"); r.onAllNodesWithText("Masala dosa", substring = true).filterToOne(hasSetTextAction().not()).performClick(); wait("Add to meal"); shot("21-food"); touch("Add to meal"); wait("Is this right?"); shot("22-confirm"); touch("Lunch"); touch("Log it"); wait("Undo"); r.waitUntil(8000) { meals().size == 1 }; assertEquals(MealType.LUNCH, meals()[0].type); shot("23-leaf"); touch("Undo"); r.waitUntil(8000) { meals().isEmpty() } }

    @Test fun d_filledDay() { fresh(); seed(); r.waitForIdle(); wait("Meals"); shot("30-today-full"); touch("Diary"); shot("31-diary"); icon("Trends"); shot("32-trends"); touch("Month"); wait("from 21 logged days", true); shot("33-trends-month"); icon("Back"); icon("Calendar"); shot("34-calendar"); touch("Kitchen"); shot("35-kitchen"); touch("Cook"); touch("+ Rice, white, raw".let { t -> r.onAllNodes(hasText("+ ", substring = true)).fetchSemanticsNodes().first().config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text }); shot("36-ideas"); touch("You"); shot("37-you"); touch("kcal a day"); shot("38-goals"); icon("Back"); touch("AI and voice"); shot("39-downloads") }

    @Test fun e_everyPageOpens() { fresh(); seed(); for ((p, q) in listOf("Profile" to "Profile", "kcal a day" to "Goals", "Weight" to "Weight", "What I know" to "Memory", "AI and voice" to "AI and voice", "Keep a copy" to "Backup", "Reminders" to "Reminders", "Settings" to "Settings", "Privacy" to "Privacy", "About" to "About")) { touch("You"); touch(p); shot("40-" + q.lowercase().replace(' ', '-')); icon("Back") }; touch("You"); touch("Settings"); touch("Choose a voice"); wait("Grace"); shot("40-voices"); touch("Tamil, man"); r.waitUntil(8000) { app.store.prefs.value.tamilVoice == "male" }; assertEquals("female", app.store.prefs.value.englishVoice); icon("Back"); icon("Back"); touch("Today"); touch("Water"); shot("41-water"); touch("500 ml"); r.waitUntil(8000) { runBlocking { app.store.list(today(), today(), "water") }.sumOf { (it.body as Water).ml } == 1250 }; touch("Kitchen"); touch("Plan"); shot("42-plan"); icon("Back"); touch("Shop"); shot("43-shopping"); icon("Back"); touch("Tell a recipe"); shot("44-recipe") }

    @Test fun f_tamil() { fresh(); InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = true }; runBlocking { app.store.put(Prefs(tamil = true), PREFS) }; seed(); wait("உணவுகள்"); shot("50-tamil-today"); touch("நீங்கள்"); shot("51-tamil-you"); icon("சாப்பிட்டதைச் சொல்லுங்கள்"); r.onNode(hasSetTextAction()).performTextInput("2 தோசை ஒரு கப் சாம்பார்"); icon("அனுப்பு"); wait("பதிவு செய்"); shot("52-tamil-proposal") }

    @Test fun g_backupFile() = runBlocking { fresh(); seed(); val all = app.store.everything(true); val o = java.io.ByteArrayOutputStream(); Backup.write(o, "correct horse", all, emptyList(), 1, 1000); app.store.clear(); assertEquals(0, meals().size); val x = Backup.read(o.toByteArray().inputStream(), "correct horse"); app.store.bring(x.records); assertEquals(all.map { it.id }.toSet(), app.store.everything(true).map { it.id }.toSet()) }

    @Test fun h_questions() { fresh(); seed(); tell("how much protein did I have today"); wait("Protein so far", true); shot("60-question"); r.onNode(hasSetTextAction()).performTextInput("I walked 30 minutes"); Thread.sleep(1500); shot("60-typing"); wait("Protein so far", true); icon("Send"); wait("Yes"); wait("Kitchen", ms = 8000); touch("Yes"); r.waitUntil(8000) { runBlocking { app.store.list(today(), today(), "activity").any { (it.body as Activity).minutes == 30 } } } }

    @Test fun i_severalThingsInOneSentence() { fresh(); tell("2 idlis and a glass of water"); r.waitUntil(15_000) { app.companion.cards.value.size == 2 }; shot("61-two-cards"); r.onNode(hasSetTextAction()).performTextInput("yes"); icon("Send"); r.waitUntil(10_000) { meals().size == 1 && runBlocking { app.store.list(today(), today(), "water") }.size == 1 } }

    /** Whoever says "I have a backup" must get the old profile back, not the empty one of this phone. */
    @Test fun j_aReturningPersonKeepsTheirProfile() { fresh(); seed(); val all = runBlocking { app.store.everything(true) }; close(); fresh(false); touch("I have a backup file"); wait("Make a backup file", ms = 20_000); assertTrue("nothing new is written that could win", runBlocking { app.store.everything(true) }.isEmpty()); runBlocking { app.store.bring(all) }; r.waitUntil(8000) { app.store.profile.value.name == "Meena" } }

    @Test fun k_aDamagedDiaryIsNeverDeleted() = runBlocking { val f = app.getDatabasePath("damaged.db"); f.parentFile!!.mkdirs(); val junk = ByteArray(8192) { (it * 31 % 251).toByte() }; f.writeBytes(junk); val s = tellyum.app.data.Store(app, app.scope, "damaged.db"); assertFalse(s.open()); assertTrue(s.broken.value); assertArrayEquals(junk, f.readBytes()); s.setAside(); assertFalse(f.exists()); assertTrue(f.parentFile!!.listFiles()!!.any { it.name.endsWith("damaged.db") && it.name.startsWith("old-") }) }

    @Test fun m_aFullPhoneLosesNoMeal() { fresh(); tell("2 idlis"); wait("Log it"); runBlocking { withContext(Dispatchers.IO) { app.store.limit(1); fun fill(f: (Int) -> Unit) = try { repeat(5000, f); fail("never full") } catch (_: android.database.sqlite.SQLiteFullException) {}
        // Both tables have to be full: a half-empty page of the diary's own table would still take the meal.
        fill { app.store.dao.set(tellyum.app.data.Kv("fill-$it", "x".repeat(60))) }; fill { app.store.dao.put(tellyum.app.data.Row("fill-$it", "none", 0, false, 0, 0, false, "x".repeat(60))) } } }
        try { touch("Log it"); wait("This could not be saved", true); shot("63-full"); assertEquals(0, meals().size); assertEquals("the meal waits", 1, app.companion.cards.value.size) } finally { runBlocking { withContext(Dispatchers.IO) { app.store.limit(null) } } }
        touch("Log it"); r.waitUntil(10_000) { meals().size == 1 } }

    /** An engine that takes the app down twice is left alone until somebody asks for it. */
    @Test fun n_theFuseBlows() { val f = File(app.cacheDir, "fuse").apply { delete() }; val x = tellyum.runtime.Fuse(f); assertEquals(7, x.watch { 7 }); assertFalse(f.exists()); f.writeText("1"); x.watch { assertEquals("2", f.readText()) }; f.writeText("2"); try { x.watch { fail("must rest") }; fail() } catch (e: tellyum.runtime.AssistantError) { assertEquals(tellyum.runtime.Trouble.RESTING, e.why) }; x.reset(); assertEquals(1, x.watch { 1 }) }

    @Test fun l_correctionsAreLearnt() { fresh(); tell("2 dosa"); touch("Change"); touch("This is something else"); r.onNode(hasSetTextAction()).performTextInput("ragi dosa"); wait("Ragi dosa", true); r.onAllNodesWithText("Ragi dosa", substring = true).filterToOne(hasSetTextAction().not()).performClick(); wait("Is this right?"); shot("62-corrected"); touch("Log it"); r.waitUntil(8000) { meals().size == 1 }; assertEquals("ragi_dosa", meals()[0].items.single().foodId); r.waitUntil(8000) { app.store.memories.value.any { it.second.kind == MemoryKind.CORRECTION } } }

    /** A meal that is already in the diary can be put right, by its button and by touching the dish, and it stays the same one meal. */
    @Test fun q_aLoggedMealIsCorrected() { fresh(); tell("2 dosa"); touch("Log it"); r.waitUntil(8000) { meals().size == 1 }; val before = meals()[0]; val id = runBlocking { app.store.list(0, 99_999, "meal") }.single().id; r.waitForIdle(); InstrumentationRegistry.getInstrumentation().runOnMainSync { app.companion.cards.value = emptyList() }
        a.close(); a = ActivityScenario.launch(Main::class.java); r.waitForIdle(); see { r.waitUntil(15_000) { r.onAllNodesWithText("dosa", substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty() } }; val n = r.onAllNodesWithText("dosa", substring = true, ignoreCase = true).filter(hasClickAction() or hasAnyAncestor(hasClickAction())).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); wait("Correct this meal"); shot("65-logged-meal"); touch("Correct this meal"); wait("Change the meal"); touch("This is something else"); r.onNode(hasSetTextAction()).performTextInput("ragi dosa"); wait("Ragi dosa", true); r.onAllNodesWithText("Ragi dosa", substring = true).filterToOne(hasSetTextAction().not()).performClick(); wait("Change the meal"); shot("66-meal-corrected"); touch("Save")
        r.waitUntil(8000) { meals().singleOrNull()?.items?.singleOrNull()?.foodId == "ragi_dosa" }; assertEquals(before.day, meals()[0].day); assertEquals(id, runBlocking { app.store.list(0, 99_999, "meal") }.single().id) }

    @Test fun o_anUnknownWordIsAskedAndLearnt() { fresh(); tell("I ate glorpal"); wait("What is “glorpal”?"); shot("63-unknown"); assertEquals(0, meals().size); touch("Look in the list"); r.onNode(hasSetTextAction()).performTextClearance(); r.onNode(hasSetTextAction()).performTextInput("ragi dosa"); wait("Ragi dosa", true); r.onAllNodesWithText("Ragi dosa", substring = true).filterToOne(hasSetTextAction().not()).performClick(); wait("Is this right?"); shot("64-unknown-solved"); touch("Log it"); r.waitUntil(8000) { meals().size == 1 }; assertEquals("ragi_dosa", meals()[0].items.single().foodId)
        see { try { r.waitUntil(8000) { app.foods.value.exact("glorpal")?.id == "ragi_dosa" } } catch (e: Throwable) { android.util.Log.e("Journey", "names: ${app.store.memories.value.map { it.second.kind to it.second.text }}, list: ${app.foods.value.exact("glorpal")?.id}"); throw e } }; tell("2 glorpal"); wait("Log it"); shot("65-known-now"); touch("Log it"); r.waitUntil(8000) { meals().size == 2 }; assertEquals(2.0, meals().maxBy { it.time }.items.single().amount, .001) }

    private fun seed() = runBlocking { val f = app.foods.value; val p = Parser(f); val t = today(); fun item(id: String, n: Double, u: String) = p.make(f[id]!!, n, u, 1.0)!!.item();
        val at = System.currentTimeMillis(); app.store.put(Profile("Meena", 1992, 160.0, targetKg = 60.0, sex = Sex.FEMALE), PROFILE); app.store.put(Target(t - 40, 1900, 60, 260, 60, 28, 2200), "target:0")
        val l = ArrayList<Pair<String, Body>>(); for (d in 0..20) { val z = at - d * 86_400_000L; l += newId() to Meal(t - d, z, MealType.BREAKFAST, listOf(item("idli", 3.0, "piece"), item("sambar", 1.0, "katori"), item("coconut_chutney", 2.0, "tbsp"), item("filter_coffee", 1.0, "tumbler"))); if (d % 5 != 4) l += newId() to Meal(t - d, z, MealType.LUNCH, listOf(item("rice_cooked", 1.0, "cup"), item("rasam", 1.0, "katori"), item("beans_poriyal", 1.0, "katori"), item("curd", 1.0, "katori"))); if (d > 0) l += newId() to Meal(t - d, z, MealType.DINNER, listOf(item(if (d % 2 == 0) "chapati" else "dosa", 2.0, "piece"))); l += newId() to Water(t - d, z, 750); if (d % 3 == 0) l += newId() to Weight(t - d, z, 64.0 + d * .04) }; l += newId() to Activity(t, at, "walk", 25, kcal = 70); app.store.putAll(l); withTimeout(10_000) { app.store.profile.first { it.name == "Meena" } }; Unit }
}
