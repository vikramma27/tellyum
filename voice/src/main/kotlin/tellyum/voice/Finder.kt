package tellyum.voice

import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Says where on a picture there is food, one frame for each food. It does not know which food. Not for two threads at once. */
class Finder(model: File, threads: Int) : AutoCloseable {
    /** A frame in shares of the picture (0 to 1), and how sure it is that there is one food in it. */
    data class Spot(val left: Float, val top: Float, val right: Float, val bottom: Float, val sure: Float) {
        val area get() = max(0f, right - left) * max(0f, bottom - top)

        /** How much two frames cover the same place: 1 is the same frame. */
        fun same(o: Spot): Float {
            val both = max(0f, min(right, o.right) - max(left, o.left)) * max(0f, min(bottom, o.bottom) - max(top, o.top))
            val all = area + o.area - both
            return if (all <= 0f) 0f else both / all
        }
    }

    private val graph = Graph(model, threads)

    /**
     * [square]: the picture made to fit into [SIDE] x [SIDE] colours (0xRRGGBB) with grey around it, row by row;
     * [width] and [height]: how much of the square the picture itself fills, in the middle. Null when [stop] ended it.
     */
    fun find(square: IntArray, width: Int, height: Int, stop: () -> Boolean = { false }): List<Spot>? {
        require(square.size == SIDE * SIDE && width in 1..SIDE && height in 1..SIDE) { "wrong size" }
        val input = FloatArray(3 * square.size)
        for ((i, c) in square.withIndex()) {
            input[i] = (c shr 16 and 255) / 255f
            input[square.size + i] = (c shr 8 and 255) / 255f
            input[2 * square.size + i] = (c and 255) / 255f
        }
        return graph.run(mapOf("pixel_values" to Graph.Floats(input, 1, 3, SIDE.toLong(), SIDE.toLong())), stop) { read(it.floats(0), it.floats(1), width, height) }
    }

    override fun close() { graph.close() }

    companion object {
        const val SIDE = 640
        const val GREY = 0x727272
        const val SURE = 0.3f
        private const val SAME = 0.55f
        private const val MOST = 16

        /** [sure]: one number for each frame; [frames]: middle x, middle y, width and height of each, in shares of the square. */
        fun read(sure: FloatArray, frames: FloatArray, width: Int, height: Int): List<Spot> {
            val left = (SIDE - width) / 2
            val top = (SIDE - height) / 2
            val out = ArrayList<Spot>()
            for (i in sure.indices.sortedByDescending { sure[it] }) {
                if (!(sure[i] >= SURE) || out.size >= MOST) break
                val x = frames[4 * i] * SIDE - left
                val y = frames[4 * i + 1] * SIDE - top
                val w = frames[4 * i + 2] * SIDE
                val h = frames[4 * i + 3] * SIDE
                val spot = Spot(((x - w / 2) / width).coerceIn(0f, 1f), ((y - h / 2) / height).coerceIn(0f, 1f), ((x + w / 2) / width).coerceIn(0f, 1f), ((y + h / 2) / height).coerceIn(0f, 1f), sure[i])
                if (spot.area > 0.0005f && out.none { it.same(spot) > SAME }) out += spot
            }
            return out
        }
    }
}
