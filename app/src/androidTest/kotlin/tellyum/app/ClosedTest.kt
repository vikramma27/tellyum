package tellyum.app

import android.app.NotificationManager
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import tellyum.core.*
import java.time.LocalTime

/** The app is not running at all. phone.sh does what lies between these: it closes the app, lets the phone sleep, restarts it and touches the real button. */
class ClosedTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App; private val nm = app.getSystemService(NotificationManager::class.java)
    private fun ready() = runBlocking { withTimeout(60_000) { app.started.first { it } } }
    private fun now() = LocalTime.now().let { it.hour * 60 + it.minute }
    private fun doses() = runBlocking { app.store.list(today() - 1, today(), "dose") }.map { it.body as Dose }

    @Test fun before() { ready(); runBlocking { app.store.clear(); Reminders.wipe(app); withContext(Dispatchers.IO) { app.store.set("welcomed", "1") }; app.store.put(Prefs(tamil = false, reminders = Nudges.usualOnes.map { it.copy(on = false) }), PREFS); savePills(app, listOf("x1" to Pill("BP tablet", "5 mg", listOf(PillTime(MealType.OTHER, minute = minOf(now() + 5, 1439))), from = today()))) } }
    @Test fun after() { ready(); val d = doses(); assertEquals("ticked while the app was closed", listOf("x1" to true), d.map { it.pill to it.taken }); assertTrue("before the app was opened again", System.currentTimeMillis() - d[0].time > 3000) }

    /** Messages and location were taken away in Android's settings. */
    @Test fun refused() { ready(); assertFalse(Reminders.heard(app)); assertFalse(Places.always(app)); runBlocking { app.store.putAll(listOf("x2" to Pill("Iron", times = listOf(PillTime(MealType.OTHER, minute = maxOf(0, now() - 2)))))); withTimeout(10_000) { app.store.pills.first { l -> l.any { it.first == "x2" } } }; Reminders.look(app); assertTrue("what nobody could hear was not said", Reminders.log(app).sent.keys.none { "x2" in it })
        Places.change(app) { Track(on = true, hand = mapOf(1 to Hand(540, 1020))) }; Places.look(app); assertNull(Places.fix(app, true)); assertEquals("typed times stay", 540, Rhythm.ways(Places.track(app), java.time.ZonedDateTime.now()).leaveHome(4)); Places.wipe(app)
        // The first page asks once whether it may speak up.
        app.store.put(Prefs(tamil = false), PREFS); val u = InstrumentationRegistry.getInstrumentation().uiAutomation; val a = ActivityScenario.launch(Main::class.java); val end = System.currentTimeMillis() + 20_000; while (u.rootInActiveWindow?.findAccessibilityNodeInfosByText("May I tap you on the shoulder?").isNullOrEmpty()) { assertTrue("the question is on the first page", System.currentTimeMillis() < end); Thread.sleep(300) }
        Thread.sleep(1500); u.takeScreenshot()?.let { b -> java.io.File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }.let { d -> java.io.File(d, "96-bell.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) } } }; a.close() } }
    @Test fun allowed() { ready(); ActivityScenario.launch(Main::class.java); assertTrue(Reminders.heard(app)); val end = System.currentTimeMillis() + 20_000; while (nm.activeNotifications.none { "Iron" in it.notification.extras.getCharSequence("android.title").toString() }) { assertTrue("said as soon as it can be heard", System.currentTimeMillis() < end); Thread.sleep(300) } }
}
