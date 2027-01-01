package tellyum.app

import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsProperties
import android.content.ContentValues
import android.content.Intent
import android.graphics.*
import android.provider.MediaStore
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import tellyum.app.ai.*
import tellyum.core.*
import java.io.File

/** The whole way of a photo: the recogniser is downloaded and checked, a picture is shared to the app, the app names it and asks, a yes logs it, and it is learnt. The pictures are this app's own drawings, so this proves the way and not how well real photos are recognised. */
class PhotoTest {
    @get:Rule val stuck = Stuck(); @get:Rule val r = createEmptyComposeRule(); private val ui = InstrumentationRegistry.getInstrumentation(); private val app get() = ui.targetContext.applicationContext as App; private lateinit var a: ActivityScenario<Main>
    @After fun close() { if (::a.isInitialized) a.close() }
    private fun shot(n: String) { r.waitForIdle(); Thread.sleep(500); val b = ui.uiAutomation.takeScreenshot() ?: return; val d = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }; File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun wait(t: String, part: Boolean = false, ms: Long = 30_000) = try { r.waitUntil(ms) { r.onAllNodesWithText(t, substring = part).fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { missing(t); throw e }
    /** What stood there instead: a picture, and the words with their places. */
    private fun missing(t: String) { runCatching { shot("missing") }; runCatching { r.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().forEach { n -> val x = n.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.EditableText)?.text ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(); if (x != null) android.util.Log.e("Journey", "missing '$t', there: ${x.take(60)} ${n.boundsInRoot}") } } }
    private fun touch(t: String) { wait(t); val n = r.onAllNodesWithText(t).filter(hasClickAction() or hasAnyAncestor(hasClickAction())).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); r.waitForIdle() }
    private fun drawn(dish: String): Bitmap { val b = Bitmap.createBitmap(900, 700, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.FILTER_BITMAP_FLAG); fun art(n: String) = app.assets.open("dishes/$n.webp").use { BitmapFactory.decodeStream(it) };
        c.drawBitmap(art("table"), null, Rect(0, 0, 900, 700), p); c.drawBitmap(art(dish), null, Rect(150, 50, 750, 650), p); return b }

    @Test fun fromThePhotoToTheDiary() {
        runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1") } }; ui.runOnMainSync { tamil = false }
        val pack = app.models.of(Pack.Kind.EYES)!!; app.models.fetch(pack, true); runBlocking { withTimeout(240_000) { app.models.state.first { it[pack.id]?.got == Got.YES } } }
        val seen = runBlocking { app.sight.look(drawn("idli")) }; val t = System.nanoTime(); runBlocking { app.sight.look(drawn("idli")) }; android.util.Log.i("Photo", "looked in ${(System.nanoTime() - t) / 1_000_000} ms"); assertEquals(768, seen.picture.size); val six = seen.dishes.take(Seen.SHOWN).map { it.first.id }; assertTrue("$six", "idli" in six)
        val u = app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, "meal.jpg"); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg") })!!; app.contentResolver.openOutputStream(u)!!.use { drawn("idli").compress(Bitmap.CompressFormat.JPEG, 90, it) }
        share(u); wait("Is this right?", ms = 90_000); shot("80-photo-confirm"); assertEquals(0, runBlocking { app.store.list(0, 99_999, "meal") }.size)
        if (seen.dishes[0].first.id != "idli") { touch("Idli"); shot("81-photo-swapped") }; touch("Log it"); r.waitUntil(10_000) { runBlocking { app.store.list(0, 99_999, "meal") }.size == 1 }
        val m = runBlocking { app.store.list(0, 99_999, "meal") }.single().body as Meal; assertEquals(Origin.PHOTO, m.origin); assertEquals("idli", m.items.single().foodId); assertNotNull(app.photos.file(m.photo!!).takeIf { it.exists() })
        // What was learnt makes the same picture surer.
        val again = runBlocking { app.sight.look(drawn("idli")) }.dishes.first { it.first.id == "idli" }.second; assertTrue("$again", again > seen.dishes.first { it.first.id == "idli" }.second); app.contentResolver.delete(u, null, null) }

    private fun share(u: android.net.Uri) { a = ActivityScenario.launch(Intent(app, Main::class.java).setAction(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, u)) }

    /** Several foods on one picture become several items, each named by itself. */
    @Test fun aWholePlate() {
        runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1") } }; ui.runOnMainSync { tamil = false }
        val pack = app.models.of(Pack.Kind.EYES)!!; if (!app.models.has(pack.kind)) app.models.fetch(pack, true); runBlocking { withTimeout(420_000) { app.models.state.first { it[pack.id]?.got == Got.YES } } }
        val b = Bitmap.createBitmap(900, 700, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.FILTER_BITMAP_FLAG); fun art(n: String) = app.assets.open("dishes/$n.webp").use { BitmapFactory.decodeStream(it) }
        c.drawBitmap(art("table"), null, Rect(0, 0, 900, 700), p); c.drawBitmap(art("idli"), null, Rect(20, 180, 460, 620), p); c.drawBitmap(art("sambar"), null, Rect(470, 20, 800, 350), p); c.drawBitmap(art("vada"), null, Rect(480, 330, 860, 690), p)
        val t = System.nanoTime(); val l = runBlocking { app.plates.look(b) }!!; android.util.Log.i("Photo", "plate in ${(System.nanoTime() - t) / 1_000_000} ms: ${l.items.map { "${it.name} ${it.amount} ${it.unit}" }} unknown ${l.unknown}")
        assertTrue("${l.items.map { it.name }}", l.items.size + l.unknown.size >= 2); assertEquals("each only once", l.items.size, l.items.map { it.foodId }.toSet().size) }

    private fun reader() { runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1") } }; ui.runOnMainSync { tamil = false }
        val pack = app.models.of(Pack.Kind.EYES)!!; if (!app.models.has(pack.kind)) app.models.fetch(pack, true); runBlocking { withTimeout(420_000) { app.models.state.first { it[pack.id]?.got == Got.YES } } } }

    /** The second look is fetched, answers for every name it is given, leaves nothing out, and its absence changes nothing. */
    @Test fun theSecondLook() { reader(); val b = drawn("idli"); val d = listOf("idli", "puttu", "samosa", "jalebi").map { app.foods.value[it]!! to .25 }; val p = app.models.of(Pack.Kind.CLOSER)!!; app.models.remove(p); runBlocking { withTimeout(20_000) { app.models.state.first { it[p.id]?.got == Got.NO } }; assertNull(app.closer.look(b, d)) }
        app.models.fetch(p, true); runBlocking { withTimeout(420_000) { app.models.state.first { it[p.id]?.got == Got.YES } } }; val t = System.nanoTime(); val r = runBlocking { app.closer.look(b, d) }!!; android.util.Log.i("Photo", "second look in ${(System.nanoTime() - t) / 1_000_000} ms: ${r.map { "${it.first.id} ${it.second}" }}")
        assertEquals(d.map { it.first.id }.toSet(), r.map { it.first.id }.toSet()); assertEquals(1.0, r.sumOf { it.second }, .001); assertTrue("it has an opinion", r[0].second > .3); val again = runBlocking { app.closer.look(b, d) }!!; assertEquals("the same answer twice", r[0].first.id, again[0].first.id); assertEquals(r[0].second, again[0].second, .02)
        val n = runBlocking { app.plates.look(b) }; assertNotNull(n); app.models.remove(p); runBlocking { app.closer.unload(); withTimeout(20_000) { app.models.state.first { it[p.id]?.got == Got.NO } } } }

    /** Odd pictures: nothing on them, very small, very long, almost black. None may end in an error or an invented meal. */
    @Test fun oddPictures() { reader(); fun plain(w: Int, h: Int, k: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(k) }
        for ((n, b) in listOf("white" to plain(800, 600, Color.WHITE), "black" to plain(800, 600, Color.BLACK), "one dot" to plain(1, 1, Color.GRAY), "a strip" to plain(2000, 12, Color.GRAY))) { val l = runBlocking { app.plates.look(b) }; android.util.Log.i("Photo", "$n: ${l?.items?.map { it.name }}"); assertTrue("$n: ${l?.items?.map { it.name }}", l == null || l.items.all { (it.sure ?: 1.0) < .7 }) }
        val dark = drawn("idli").let { b -> val o = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); Canvas(o).drawBitmap(b, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(.25f, .25f, .25f, 1f) }) }); o }; runBlocking { app.plates.look(dark) } }

    /** The big reader of an older version leaves the phone by itself, and nothing else does. */
    @Test fun theOldReaderIsCleanedAway() { runBlocking { withTimeout(30_000) { app.started.first { it } } }; val root = app.models.file(app.models.of(Pack.Kind.EYES)!!, "x").parentFile!!.parentFile!!; val old = File(root, "plate").apply { mkdirs() }; File(old, "text.gguf").writeText("old"); val kept = File(root, "qwen").apply { mkdirs() }
        runBlocking { app.models.start() }; assertFalse(old.exists()); assertTrue(kept.exists()) }
}
