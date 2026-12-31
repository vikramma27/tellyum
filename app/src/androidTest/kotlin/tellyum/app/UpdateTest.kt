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
import tellyum.app.Updater.*
import tellyum.core.*
import java.io.File

/** The pages about new versions, and the copy of the diary. That the app really replaces itself is shown by selfupdate.py. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UpdateTest {
    @get:Rule val stuck = Stuck(); @get:Rule val r = createEmptyComposeRule(); private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App; private lateinit var a: ActivityScenario<Main>; private val u get() = app.updates
    private val next = Release(BuildConfig.VERSION_CODE + 1, "9.9.0", 61_922_962, "a".repeat(64), "https://127.0.0.1:1/x.apk", 28, mapOf("en" to listOf("The leaf fills faster.", "Two hundred more dishes from the Kongu kitchen, with their usual portions."), "ta" to listOf("இலை வேகமாக நிரம்பும்.", "கொங்கு சமையலின் இருநூறு உணவுகள், வழக்கமான அளவுகளுடன்.")))
    private fun fresh(ta: Boolean = false) { runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1") }; if (ta) app.store.put(Prefs(tamil = true), PREFS) }; main { tamil = ta; u.later.value = 0; u.fresh.value = false; u.state.value = State() }; a = ActivityScenario.launch(Main::class.java); r.waitForIdle() }
    private fun main(f: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(f)
    @After fun close() { main { u.state.value = State(); u.fresh.value = false; u.later.value = 0; u.set(Will()) }; if (::a.isInitialized) a.close() }
    private fun shot(n: String) { r.waitForIdle(); Thread.sleep(500); val b = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return; val d = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }; File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun wait(t: String, part: Boolean = false) = r.waitUntil(15_000) { r.onAllNodesWithText(t, substring = part).fetchSemanticsNodes().isNotEmpty() }
    private fun touch(t: String) { wait(t); val n = r.onAllNodesWithText(t).filterToOne(hasClickAction() or hasAnyAncestor(hasClickAction())); runCatching { n.performScrollTo() }; n.performClick(); r.waitForIdle() }
    private fun state(s: Step, share: Float = 0f, why: String = "") = main { u.state.value = State(s, next, share, why) }

    @Test fun a_everyStepHasItsWords() { fresh(); state(Step.NEW); touch("See it"); wait("Version 9.9.0 is here"); shot("95-update-new"); state(Step.WAITING, .2f); wait("Waiting for the network"); state(Step.COMING, .55f); wait("55 %"); shot("95-update-coming"); state(Step.CHECKING, 1f); wait("Checking the file"); state(Step.READY); wait("Version 9.9.0 is loaded"); shot("95-update-ready"); state(Step.INSTALLING, 1f); wait("Installing"); main { u.looked.value = System.currentTimeMillis(); u.state.value = State(Step.REST, next.copy(code = BuildConfig.VERSION_CODE)) }; wait("You have the newest version"); shot("95-update-rest"); r.onNodeWithText("Install this version again").performScrollTo(); shot("95-update-choices") }
    @Test fun b_tamil() { fresh(true); state(Step.NEW); wait("பதிப்பு 9.9.0 வந்துள்ளது"); shot("95-update-tamil-card"); touch("பார்"); wait("இப்போது புதுப்பி"); shot("95-update-tamil"); state(Step.READY); shot("95-update-tamil-ready"); r.onNodeWithText("மொபைல் டேட்டாவிலும்").performScrollTo(); shot("95-update-tamil-choices") }
    @Test fun c_theCardCanWait() { fresh(); state(Step.NEW); touch("Later"); r.waitUntil(5000) { r.onAllNodesWithText("See it").fetchSemanticsNodes().isEmpty() }; main { u.fresh.value = true }; wait("Tellyum is now", true); shot("95-update-news"); touch("Good"); r.waitUntil(5000) { !u.fresh.value } }
    @Test fun d_noAnswerIsSaid() { fresh(); touch("You"); touch("About"); touch("Updates"); touch("Look now"); wait("I could not look just now", true); assertEquals(Step.REST, u.state.value.step) }
    @Test fun e_choicesAreKept() { fresh(); touch("You"); touch("Settings"); touch("Updates"); touch("Install by itself"); r.waitUntil(5000) { u.will.value.self }; assertTrue(app.getSharedPreferences("updates", 0).getBoolean("self", false)); touch("Look for new versions"); r.waitUntil(5000) { !u.will.value.look }; assertFalse("without looking nothing can install itself", u.will.value.self) }
    @Test fun f_theCopyOfTheDiary() = runBlocking<Unit> { val db = "copied.db"; app.databaseList().filter { db in it }.forEach { app.getDatabasePath(it).delete() }
        fun open() = tellyum.app.data.Store(app, app.scope, db)
        val s = open(); assertTrue(s.open()); assertNull(s.copied()); s.put(Water(1, 1, 250), "w1"); withContext(Dispatchers.IO) { s.keepCopy() }; assertNotNull(s.copied()); s.put(Water(1, 2, 500), "w2")
        withContext(Dispatchers.IO) { assertTrue(s.bringCopyBack()) }; val b = open(); assertTrue(b.open()); assertNotNull(b.one("w1")); assertNull("written after the copy", b.one("w2")); assertTrue("the other file stays", app.databaseList().any { it.startsWith("old-") && it.endsWith(db) })
        withContext(Dispatchers.IO) { b.keepCopy(); b.dropCopy(); assertNotNull("a new copy stays a week", b.copied()); b.dropCopy(-1); assertNull(b.copied()); b.keepCopy() }; b.clear(); assertNull("deleting everything means everything", b.copied()); b.setAside(); app.databaseList().filter { db in it }.forEach { app.getDatabasePath(it).delete() } }
}
