package tellyum.app

import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import tellyum.app.ai.*
import java.io.File

/** Measures the photo reader of the app on real plates. The photos are not in the repository; the workflow of this branch brings them. */
class PlateSetTest {
    private val ui = InstrumentationRegistry.getInstrumentation(); private val app get() = ui.targetContext.applicationContext as App
    @Test fun everyPlate() {
        runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear() }; ui.runOnMainSync { tamil = false }
        val pack = app.models.of(Pack.Kind.EYES)!!; if (!app.models.has(pack.kind)) app.models.fetch(pack, true); runBlocking { withTimeout(420_000) { app.models.state.first { it[pack.id]?.got == Got.YES } } }
        val out = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }.let { File(it, "ours.tsv") }; out.delete(); val all = ui.context.assets.list("plates")!!.filter { it.endsWith(".jpg") }.sorted(); assertTrue("${all.size}", all.size > 40)
        for (f in all) { val b = ui.context.assets.open("plates/$f").use { BitmapFactory.decodeStream(it) }; val t = System.nanoTime(); val l = runBlocking { app.plates.look(b) }; val ms = (System.nanoTime() - t) / 1_000_000
            fun name(id: String) = app.foods.value[id]?.title() ?: id
            val listed = l?.items.orEmpty().joinToString("|") { "${it.name}~${it.amount}" }; val more = (l?.others?.values?.flatten().orEmpty().map { name(it) } + l?.also.orEmpty().map { it.name }).distinct().joinToString("|")
            out.appendText("${f.removeSuffix(".jpg")}\t$ms\t$listed\t$more\n"); ui.sendStatus(0, Bundle().apply { putString("plate", f) }) } }
}
