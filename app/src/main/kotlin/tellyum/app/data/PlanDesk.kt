package tellyum.app.data

import android.content.Context
import android.graphics.*
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.contentstream.PDFGraphicsStreamEngine
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.graphics.image.*
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.util.Matrix
import com.tom_roush.pdfbox.util.Vector
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import tellyum.core.*
import java.io.File

/** Passes everything a page paints on to [PageNotes]. The tests on the computer use the same notes with the computer's version of this library. */
private class PlanEye(p: PDPage) : PDFGraphicsStreamEngine(p) {
    val notes = p.cropBox.let { PageNotes(it.lowerLeftX.toDouble(), it.lowerLeftY.toDouble(), it.width.toDouble(), it.height.toDouble(), p.rotation) }; private var path = Path(); private var begun = false; private var rule: Path.FillType? = null
    private fun colour(): Int { val c = graphicsState.nonStrokingColor; return if (c.isPattern) -1 else runCatching { c.toRGB() and 0xFFFFFF }.getOrDefault(-1) }
    private fun clip() = graphicsState.currentClippingPath.bounds.let { doubleArrayOf(it.left.toDouble(), it.top.toDouble(), it.right.toDouble(), it.bottom.toDouble()) }
    private val solid get() = graphicsState.nonStrokeAlphaConstant > .95
    override fun showGlyph(m: Matrix, font: PDFont, code: Int, d: Vector) { val t = font.toUnicode(code) ?: return; notes.glyph(m.scaleX.toDouble(), m.shearY.toDouble(), m.shearX.toDouble(), m.scaleY.toDouble(), m.translateX.toDouble(), m.translateY.toDouble(), d.x.toDouble(), t, font.name ?: "", (font.fontDescriptor?.fontWeight ?: 0f).toDouble(), colour(), graphicsState.textState.renderingMode.let { it == RenderingMode.NEITHER || it == RenderingMode.NEITHER_CLIP }) }
    override fun appendRectangle(p0: PointF, p1: PointF, p2: PointF, p3: PointF) { moveTo(p0.x, p0.y); for (p in listOf(p1, p2, p3)) lineTo(p.x, p.y); closePath() }
    override fun moveTo(x: Float, y: Float) { begun = true; path.moveTo(x, y); notes.move(x.toDouble(), y.toDouble()) }
    override fun lineTo(x: Float, y: Float) { if (!begun) return moveTo(x, y); path.lineTo(x, y); notes.line(x.toDouble(), y.toDouble()) }
    override fun curveTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) { if (!begun) return moveTo(x3, y3); path.cubicTo(x1, y1, x2, y2, x3, y3); notes.curve(x3.toDouble(), y3.toDouble()) }
    override fun getCurrentPoint() = PointF(notes.x.toFloat(), notes.y.toFloat())
    override fun closePath() { if (begun) { path.close(); notes.close() } }
    override fun clip(windingRule: Path.FillType) { rule = windingRule }
    override fun endPath() { rule?.let { path.fillType = it; graphicsState.intersectClippingPath(path) }; rule = null; path = Path(); begun = false; notes.done() }
    override fun strokePath() { notes.stroke(); endPath() }
    override fun fillPath(windingRule: Path.FillType) { notes.fill(solid, colour(), clip()); endPath() }
    override fun fillAndStrokePath(windingRule: Path.FillType) = fillPath(windingRule)
    override fun shadingFill(shadingName: COSName) { val c = clip(); notes.area(c[0], c[1], c[2], c[3], c) }
    override fun drawImage(pdImage: PDImage) { if (pdImage.isStencil || pdImage is PDImageXObject && (pdImage.softMask != null || pdImage.mask != null) || !solid) return
        val m = graphicsState.currentTransformationMatrix; val l = listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f).map { (x, y) -> m.transformPoint(x, y) }; notes.area(l.minOf { it.x }.toDouble(), l.minOf { it.y }.toDouble(), l.maxOf { it.x }.toDouble(), l.maxOf { it.y }.toDouble(), clip()) }
}

/** Where a diet plan is read. The file never leaves the phone. */
class PlanDesk(private val c: Context, private val foods: StateFlow<Foods>, private val scope: CoroutineScope) {
    enum class Why { NOT_PDF, LOCKED, TOO_BIG, SCAN, NOTHING }
    sealed interface State { data object Idle : State; data class Busy(val page: Int, val of: Int) : State; class Done(val reading: Reading) : State; data class Failed(val why: Why) : State }
    val state = MutableStateFlow<State>(State.Idle); private var job: Job? = null
    private val inbox get() = File(c.cacheDir, "plan").apply { mkdirs() }; private val here get() = File(inbox, "in.pdf"); private val shelf get() = File(c.filesDir, "plans").apply { mkdirs() }

    fun take(u: Uri) { job?.cancel(); state.value = State.Busy(0, 0); job = scope.launch { state.value = try { withContext(Dispatchers.IO) { fetch(u) } ?: read() } catch (e: CancellationException) { throw e } catch (_: InvalidPasswordException) { State.Failed(Why.LOCKED) } catch (_: TooMuch) { State.Failed(Why.TOO_BIG) } catch (_: OutOfMemoryError) { State.Failed(Why.TOO_BIG) } catch (_: StackOverflowError) { State.Failed(Why.NOT_PDF) } catch (_: Exception) { State.Failed(Why.NOT_PDF) } } }
    /** Null: it is here. */
    private fun fetch(u: Uri): State? { here.delete(); var n = 0L; (c.contentResolver.openInputStream(u) ?: return State.Failed(Why.NOT_PDF)).use { i -> here.outputStream().use { o -> val b = ByteArray(65536); while (true) { val k = i.read(b); if (k < 0) break; n += k; if (n > MOST) return State.Failed(Why.TOO_BIG); o.write(b, 0, k) } } }
        val head = ByteArray(1024); val k = here.inputStream().use { it.read(head) }; return if (k > 4 && "%PDF" in String(head, 0, k, Charsets.ISO_8859_1)) null else State.Failed(Why.NOT_PDF) }
    private suspend fun read(): State = withContext(Dispatchers.Default) { PDFBoxResourceLoader.init(c)
        val sheets = ArrayList<Sheet>(); PDDocument.load(here, MemoryUsageSetting.setupTempFileOnly().setTempDir(inbox)).use { d -> val all = d.numberOfPages; if (all > PAGES) return@withContext State.Failed(Why.TOO_BIG); for (i in 0 until all) { ensureActive(); state.value = State.Busy(i + 1, all); val e = PlanEye(d.getPage(i)); e.processPage(d.getPage(i)); sheets += e.notes.sheet() } }
        ensureActive(); val r = PlanReader(foods.value).read(sheets, tellyum.app.today())
        when { r.doubts.any { it.kind == DoubtKind.NO_TEXT } -> State.Failed(Why.SCAN); r.plan.week.isEmpty() && r.plan.rules.size < 3 && r.plan.kcal == null -> State.Failed(Why.NOTHING); else -> State.Done(r) } }
    fun clean() { job?.cancel(); state.value = State.Idle; inbox.deleteRecursively() }
    /** Keeps the original beside the plan. */
    suspend fun keep(id: String): String? = withContext(Dispatchers.IO) { runCatching { val f = File(shelf, "$id.pdf"); here.copyTo(f, true); f.name }.getOrNull() }
    fun file(name: String?): File? = name?.let { File(shelf, File(it).name) }?.takeIf { it.isFile }
    /** Removes originals whose plan is gone for good. */ fun tidy(used: Set<String>) { val t = System.currentTimeMillis(); shelf.listFiles()?.filter { it.name !in used && t - it.lastModified() > 86_400_000 }?.forEach { it.delete() } }
    fun clear() { clean(); shelf.deleteRecursively() }
    private companion object { const val MOST = 40_000_000L; const val PAGES = 80 }
}
