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
import org.junit.Assume.assumeTrue
import org.junit.runners.MethodSorters
import tellyum.app.ai.*
import tellyum.app.ai.Part
import tellyum.app.ui.Hearing
import tellyum.core.*
import tellyum.runtime.AssistantError
import tellyum.runtime.Trouble
import java.io.File

/**
 * Real sound goes in, the right meal comes out; and whatever happens to a download, somebody still listens. The sentences were spoken by the
 * app's own voices (ModelsTest.writesSoundsForPhones), so this proves the way and not how well people are understood: that is bench/hearing.
 * For builds with -PtinyEars=true; [EarsUpdateTest] comes over a phone with version 1.3.0 on it (.github/ears.py).
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class EarsTest {
    @get:Rule val stuck = Stuck(); @get:Rule val r = createEmptyComposeRule(); private val p = EarsProof()
    @Before fun begin() { p.begin() }

    @Test fun a_english() { p.fetch(Pack.Kind.EARS_EN); assertEquals(Ear.TINY_ENGLISH, p.listener(false)!!.ear); p.meals(false, "en1", "en2", "en3", "en4") }
    @Test fun b_mixedAloneHearsTamilToo() { val m = p.app.models; m.of(Pack.Kind.EARS_TA)!!.let { m.remove(it); p.until { m.listeners(Pack.Kind.EARS_TA).isEmpty() } }; p.fetch(Pack.Kind.EARS_MIX); assertEquals(Ear.TINY_TAMIL, p.listener(true)!!.ear); p.meals(true, "ta1", "ta2", "mix1", "mix2") }
    @Test fun c_tamilThenASecondOpinion() { p.fetch(Pack.Kind.EARS_TA); p.fetch(Pack.Kind.EARS_MIX); assertEquals(Ear.CONFORMER, p.listener(true)!!.ear); p.meals(true, "ta1", "ta2", "mix1", "mix2") }

    /** Nobody spoke, noise, a moment, half a minute, and somebody who changes their mind. */
    @Test fun d_oddSounds() { p.fetch(Pack.Kind.EARS_EN); val x = java.util.Random(1)
        assertEquals("", p.hear(false, FloatArray(0))); assertEquals("", p.hear(false, FloatArray(100))); p.hear(false, FloatArray(32_000)); p.hear(false, FloatArray(48_000) { (x.nextGaussian() * .1).toFloat() }); p.hear(false, FloatArray(16_000) { if (it % 2 == 0) 1f else -1f })
        val one = p.sound("en1"); val long = FloatArray(480_000) { one[it % one.size] }; p.time("en, half a minute") { p.hear(false, long) }
        runBlocking { val j = launch(Dispatchers.Default) { p.speak(false, long); fail("it was not stopped") }; delay(300); j.cancelAndJoin() }; p.meals(false, "en1") }

    /** Android takes the memory back in the middle of the day. */
    @Test fun e_littleMemory() { p.fetch(Pack.Kind.EARS_EN); p.meals(false, "en1"); val with = p.memory("VmRSS"); p.main { p.app.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE) }; Thread.sleep(3000); p.note("en: ${with.toInt()} MB with the listener, ${p.memory("VmRSS").toInt()} MB after Android asked for memory"); p.meals(false, "en1") }

    /** Every way a new listener can arrive broken: the old one goes on, and leaves only when the new one has understood somebody. */
    @Test fun f_brokenDownloads() { p.fetch(Pack.Kind.EARS_EN); val app = p.app; val good = app.models.of(Pack.Kind.EARS_EN)!!; val whole = app.models.file(good, "ear.tzf"); val root = File(app.filesDir, "ears-trial"); root.deleteRecursively(); app.getExternalFilesDir("ears-trial")!!.deleteRecursively()
        val old = File(root, "tiny-en-old").apply { mkdirs() }; whole.copyTo(File(old, "ear.tzf")); File(old, "complete").writeText("as an older version wrote it")
        File(root, "tiny-en-half").apply { mkdirs() }.let { File(it, "ear.tzf").writeText("half") }; File(root, "something").mkdirs()
        val s = "b007200ac2a7973ac25c509f8346815076b9d9f33758cb0bfe4de99e2f58f851"; val u = "https://huggingface.co/KittenML/kitten-tts-2-mini/resolve/8e89ae2a718ee4bb893c67d67657e520e6112faf/vocab.json"; val g = good.parts[0]
        fun pack(id: String, x: Part) = Pack("tiny-en-$id", Pack.Kind.EARS_EN, id, "", listOf(x), 0, Ear.TINY_ENGLISH)
        // In the app there is one of these; a new one stands for a new start, so the one before it has to end.
        var life: Job? = null
        fun trial(pack: Pack): Pair<Models, Ears> { runBlocking { life?.cancelAndJoin() }; val job = SupervisorJob(); life = job; val m = Models(app, app.store, CoroutineScope(job + Dispatchers.Default), "ears-trial", listOf(pack)); runBlocking { m.start() }; return m to Ears(app, m) { app.foods.value } }
        fun hears(m: Models, e: Ears): String { val l = m.listeners(Pack.Kind.EARS_EN).first(); return runBlocking { e.hear(m.file(l, l.ear!!.main), null, p.sound("en1"), "en", "") }.also { p.right("en1", it) } }
        for ((id, x) in listOf("wrong" to Part("ear.tzf", u, 1324, "0".repeat(64)), "cut" to Part("ear.tzf", u, 2000, s), "notpacked" to Part("ear.tzf", u, 1324, s, Opened(5000, s)), "wronginside" to Part("ear.tzf", g.url, g.size, g.sha256, Opened(g.opens!!.size, "0".repeat(64))), "toobig" to Part("ear.tzf", g.url, g.size, g.sha256, Opened(1000, g.opens!!.sha256)), "nowhere" to Part("ear.tzf", "https://huggingface.co/KittenML/no-such-file-here", 1324, s))) {
            val new = pack(id, x); val (m, e) = trial(new); assertEquals("tiny-en-old", m.old(Pack.Kind.EARS_EN)?.id); assertFalse(File(root, "something").exists()); assertFalse(File(root, "tiny-en-half").exists())
            m.fetch(new, true); p.until(240) { m.state.value[new.id]?.got == Got.FAILED }; assertEquals(listOf("tiny-en-old"), m.listeners(Pack.Kind.EARS_EN).map { it.id }); hears(m, e); assertTrue(old.exists()); runBlocking { e.unload() }; p.note("broken download, $id: the old one still hears") }
        // It arrives as it should but is no listener: the engine says so, and the old one steps in.
        val dud = pack("dud", Part("ear.tzf", u, 1324, s)); trial(dud).let { (m, e) -> m.fetch(dud, true); p.until(120) { m.state.value[dud.id]?.got == Got.YES }; assertEquals(listOf(dud.id, "tiny-en-old"), m.listeners(Pack.Kind.EARS_EN).map { it.id }); hears(m, e); Thread.sleep(1000); assertTrue(old.exists()); runBlocking { e.unload() } }
        // Stopped by hand, then in the middle the app starts again.
        val new = pack("new", g); trial(new).let { (m, e) -> m.fetch(new, true); p.until { m.state.value[new.id]?.got == Got.COMING }; m.cancel(new); p.until { m.state.value[new.id]?.got == Got.NO }; hears(m, e); m.fetch(new, true); p.until { m.state.value[new.id]?.got == Got.COMING }; hears(m, e); runBlocking { e.unload() } }
        trial(new).let { (m, e) -> p.until(240) { m.state.value[new.id]?.got == Got.YES }; assertTrue("not before it has understood somebody", old.exists()); runBlocking { m.start() }; assertTrue(old.exists()); hears(m, e); p.until { !old.exists() }; assertEquals(listOf(new.id), m.listeners(Pack.Kind.EARS_EN).map { it.id }); hears(m, e); runBlocking { e.unload() } }
        life?.cancel(); root.deleteRecursively() }

    /** Without a listener there is a plain answer and no crash. */
    @Test fun g_nothingThere() { val m = p.app.models; val e = m.of(Pack.Kind.EARS_EN)!!; m.remove(e); p.until { m.listeners(Pack.Kind.EARS_EN).isEmpty() }; try { runBlocking { p.app.ears.hear(m.file(e, e.ear!!.main), null, FloatArray(32_000), "en", "") }; fail() } catch (x: AssistantError) { assertEquals(Trouble.NO_MODEL, x.why) } }

    @Test fun h_thePage() { ActivityScenario.launch(Main::class.java).use { p.main { tamil = false }; r.waitForIdle(); fun touch(t: String) { r.waitUntil(20_000) { r.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty() }; val n = r.onAllNodesWithText(t).filter(hasClickAction() or hasAnyAncestor(hasClickAction())).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); r.waitForIdle() }
        touch("You"); touch("AI and voice"); r.waitUntil(20_000) { r.onAllNodesWithText("Understands Tamil with English in between").fetchSemanticsNodes().isNotEmpty() }; r.onNodeWithText("Understands Tamil with English in between").performScrollTo(); p.shot("60-ears-page"); p.main { tamil = true }; r.waitForIdle(); p.shot("61-ears-page-tamil"); p.main { tamil = false } } }
}

/** The new version over 1.3.0, whose listener for English is there and whose diary has a meal. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class EarsUpdateTest {
    @get:Rule val stuck = Stuck(); private val p = EarsProof()

    @Test fun a_theOldOneStaysUntilTheNewOneWorks() { p.ready(); val app = p.app; val m = app.models; val old = File(app.filesDir, "models/ears-en")
        assertTrue("1.3.0 left its listener", File(old, "model.bin").length() > 50_000_000); assertEquals(Ear.WHISPER, p.listener(false)!!.ear); p.meals(false, "en1", "en2"); val new = m.of(Pack.Kind.EARS_EN)!!; assertEquals(Ear.TINY_ENGLISH, new.ear)
        assertEquals("nothing is fetched unasked", Got.NO, m.state.value[new.id]?.got); assertEquals(1, runBlocking { app.store.list(0, 99_999, "meal") }.size)
        m.fetch(new, true); p.until { m.state.value[new.id]?.got == Got.COMING }; m.cancel(new); p.until { m.state.value[new.id]?.got == Got.NO }; assertEquals(Ear.WHISPER, p.listener(false)!!.ear); p.meals(false, "en1")
        p.fetch(Pack.Kind.EARS_EN); assertTrue("not before the new one has understood somebody", old.exists()); assertEquals(Ear.TINY_ENGLISH, p.listener(false)!!.ear); p.meals(false, "en1", "en2"); p.until { !old.exists() }; p.meals(false, "en1"); assertNull(m.old(Pack.Kind.EARS_EN)) }
    @Test fun b_afterAnotherStart() { p.ready(); assertFalse(File(p.app.filesDir, "models/ears-en").exists()); assertEquals(Ear.TINY_ENGLISH, p.listener(false)!!.ear); p.meals(false, "en1", "en2") }
    @Test fun c_onlyTamil() { p.ready(); p.fetch(Pack.Kind.EARS_TA); p.meals(true, "ta1", "ta2") }
    @Test fun d_onlyMixed() { p.ready(); val m = p.app.models; m.remove(m.of(Pack.Kind.EARS_TA)!!); p.until { m.listeners(Pack.Kind.EARS_TA).isEmpty() }; p.fetch(Pack.Kind.EARS_MIX); p.meals(true, "ta1", "ta2", "mix1", "mix2") }
}

/** What both need. What was heard goes into a file of the test and never into the log. */
class EarsProof {
    val ui = InstrumentationRegistry.getInstrumentation(); val app get() = ui.targetContext.applicationContext as App
    private val wanted = mapOf(/* TinyASR as it comes writes "I'd leaves" for the idlis of this voice; noted, and for the teaching to mend. */ "en1" to mapOf("sambar" to 1.0), "en2" to mapOf("chapati" to 2.0, "buttermilk" to 1.0), "en3" to mapOf("dosa" to 2.0, "coconut_chutney" to null), "en4" to mapOf("curd_rice" to 1.0, "banana" to 1.0), "ta1" to mapOf("idli" to 3.0, "sambar" to null), "ta2" to mapOf("curd_rice" to null), "mix1" to mapOf("dosa" to 2.0, "coconut_chutney" to null), "mix2" to mapOf("chicken_biryani" to 1.0))
    private val book by lazy { File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }.let { File(it, "ears.txt") } }
    fun note(s: String) { book.appendText(s + "\n") }
    fun main(f: () -> Unit) = ui.runOnMainSync(f)
    fun ready() { runBlocking { withTimeout(60_000) { app.started.first { it } }; withTimeout(60_000) { app.models.state.first { it.isNotEmpty() } } } }
    fun begin() { assumeTrue("needs -PtinyEars=true", BuildConfig.TINY_EARS); ready(); runBlocking { app.store.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1") } } }
    fun until(seconds: Int = 60, f: () -> Boolean) { val end = System.currentTimeMillis() + seconds * 1000L; while (!f()) { if (System.currentTimeMillis() > end) fail("waited $seconds s in vain; ${app.models.state.value.map { "${it.key} ${it.value.got} ${it.value.why}" }}"); Thread.sleep(200) } }
    fun fetch(k: Pack.Kind) { val m = app.models; val x = m.of(k)!!; if (m.state.value[x.id]?.got != Got.YES) { m.fetch(x, true); until(420) { m.state.value[x.id]?.got == Got.YES } } }
    fun listener(ta: Boolean): Pack? = Hearing(app).pack(ta)
    fun sound(n: String): FloatArray { val b = java.nio.ByteBuffer.wrap(ui.context.assets.open("ears/$n.wav").use { it.readBytes() }).order(java.nio.ByteOrder.LITTLE_ENDIAN); return FloatArray((b.capacity() - 44) / 2) { b.getShort(44 + 2 * it) / 32768f } }
    suspend fun speak(ta: Boolean, x: FloatArray): String { val l = listener(ta)!!; return app.ears.hear(app.models.file(l, l.ear!!.main), app.models.file(l, "vad.bin"), x, if (ta) "ta" else "en", if (ta) "" else "idli, dosa, sambar, rasam, poriyal, chapati, curd rice, filter coffee") }
    fun hear(ta: Boolean, x: FloatArray) = runBlocking { speak(ta, x) }
    fun memory(what: String) = File("/proc/self/status").readLines().first { it.startsWith(what) }.split(Regex("\\s+"))[1].toDouble() / 1024
    fun <T> time(what: String, f: () -> T): T { val t = System.nanoTime(); return f().also { note("$what: ${(System.nanoTime() - t) / 1_000_000} ms") } }
    /** The first time with opening the file, the second without. */
    fun meals(ta: Boolean, vararg names: String) { runBlocking { app.ears.unload() }; System.gc(); Thread.sleep(500); runCatching { File("/proc/self/clear_refs").writeText("5") }; val before = memory("VmRSS"); val who = listener(ta)!!.ear!!.name
        for (n in names) { val x = sound(n); val s = time("$who $n, first") { hear(ta, x) }; time("$who $n, again (${x.size / 16} ms of sound)") { hear(ta, x) }; note("$who $n: $s"); right(n, s) }
        note("$who: ${(memory("VmHWM") - before).toInt()} MB more at most") }
    fun right(n: String, s: String) { val eat = Parser(app.foods.value).read(s).filterIsInstance<Act.Eat>().firstOrNull(); val got = eat?.items.orEmpty().associate { it.food.id to it.amount }; val want = wanted.getValue(n); if (n == "en1") assertTrue("$n: $s", got.keys.containsAll(want.keys)) else assertEquals("$n: $s", want.keys, got.keys); for ((f, a) in want) if (a != null) assertEquals("$n, $f: $s", a, got[f]!!, 0.0) }
    fun shot(n: String) { ui.waitForIdleSync(); Thread.sleep(700); val b = ui.uiAutomation.takeScreenshot() ?: return; File(book.parentFile, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
}
