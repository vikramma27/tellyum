package tellyum.core

import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine
import org.apache.pdfbox.cos.COSName
import org.apache.pdfbox.pdmodel.*
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.pdmodel.graphics.image.*
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode
import org.apache.pdfbox.util.*
import java.awt.geom.*

/** The same as the app's PlanEye, for the computer's version of the PDF library. */
class Eye(p: PDPage) : PDFGraphicsStreamEngine(p) {
    val notes = p.cropBox.let { PageNotes(it.lowerLeftX.toDouble(), it.lowerLeftY.toDouble(), it.width.toDouble(), it.height.toDouble(), p.rotation) }; private var path = GeneralPath(); private var rule = -1
    private fun colour(): Int { val c = graphicsState.nonStrokingColor; return if (c.isPattern) -1 else runCatching { c.toRGB() }.getOrDefault(-1) }
    private fun clip() = graphicsState.currentClippingPath.bounds2D.let { doubleArrayOf(it.minX, it.minY, it.maxX, it.maxY) }
    private val solid get() = graphicsState.nonStrokeAlphaConstant > .95
    override fun showGlyph(m: Matrix, font: PDFont, code: Int, d: Vector) { val t = font.toUnicode(code) ?: return; notes.glyph(m.scaleX.toDouble(), m.shearY.toDouble(), m.shearX.toDouble(), m.scaleY.toDouble(), m.translateX.toDouble(), m.translateY.toDouble(), d.x.toDouble(), t, font.name ?: "", (font.fontDescriptor?.fontWeight ?: 0f).toDouble(), colour(), graphicsState.textState.renderingMode.let { it == RenderingMode.NEITHER || it == RenderingMode.NEITHER_CLIP }) }
    override fun appendRectangle(a: Point2D, b: Point2D, c: Point2D, d: Point2D) { moveTo(a.x.toFloat(), a.y.toFloat()); for (p in listOf(b, c, d)) lineTo(p.x.toFloat(), p.y.toFloat()); closePath() }
    override fun moveTo(x: Float, y: Float) { path.moveTo(x, y); notes.move(x.toDouble(), y.toDouble()) }
    override fun lineTo(x: Float, y: Float) { if (path.currentPoint == null) return moveTo(x, y); path.lineTo(x, y); notes.line(x.toDouble(), y.toDouble()) }
    override fun curveTo(a: Float, b: Float, c: Float, d: Float, x: Float, y: Float) { if (path.currentPoint == null) return moveTo(x, y); path.curveTo(a, b, c, d, x, y); notes.curve(x.toDouble(), y.toDouble()) }
    override fun getCurrentPoint(): Point2D = Point2D.Double(notes.x, notes.y)
    override fun closePath() { if (path.currentPoint != null) { path.closePath(); notes.close() } }
    override fun clip(w: Int) { rule = w }
    override fun endPath() { if (rule != -1) { path.windingRule = rule; graphicsState.intersectClippingPath(path); rule = -1 }; path = GeneralPath(); notes.done() }
    override fun strokePath() { notes.stroke(); endPath() }
    override fun fillPath(w: Int) { notes.fill(solid, colour(), clip()); endPath() }
    override fun fillAndStrokePath(w: Int) = fillPath(w)
    override fun shadingFill(s: COSName) { val c = clip(); notes.area(c[0], c[1], c[2], c[3], c) }
    override fun drawImage(i: PDImage) { if (i.isStencil || i is PDImageXObject && (i.softMask != null || i.mask != null) || !solid) return; val b = GeneralPath(Rectangle2D.Double(0.0, 0.0, 1.0, 1.0)).createTransformedShape(graphicsState.currentTransformationMatrix.createAffineTransform()).bounds2D; notes.area(b.minX, b.minY, b.maxX, b.maxY, clip()) }
}
fun sheets(f: ByteArray): List<Sheet> = PDDocument.load(f).use { d -> d.pages.map { p -> Eye(p).run { processPage(p); notes.sheet() } } }
