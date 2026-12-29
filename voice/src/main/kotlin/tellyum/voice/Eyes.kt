package tellyum.voice

import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import kotlin.math.max
import kotlin.math.sqrt

/** A picture as a list of numbers; pictures of the same dish have similar ones. Not for two threads at once. */
class Eyes(model: File, threads: Int) : AutoCloseable {
    private val graph = Graph(model, threads)

    /** [views]: the same picture in several cuts, each [SIDE] x [SIDE] colours (0xRRGGBB), row by row. Null when [stop] ended it. */
    fun see(views: List<IntArray>, stop: () -> Boolean = { false }): FloatArray? {
        var sum: FloatArray? = null
        for (view in views) {
            require(view.size == SIDE * SIDE) { "wrong size" }
            val input = FloatArray(3 * view.size)
            for ((i, c) in view.withIndex()) {
                input[i] = (c shr 16 and 255) / 127.5f - 1
                input[view.size + i] = (c shr 8 and 255) / 127.5f - 1
                input[2 * view.size + i] = (c and 255) / 127.5f - 1
            }
            val one = graph.run(mapOf("pixel_values" to Graph.Floats(input, 1, 3, SIDE.toLong(), SIDE.toLong())), stop) { unit(it.pooled()) } ?: return null
            sum = sum?.also { s -> for (i in s.indices) s[i] += one[i] } ?: one
        }
        return sum?.let(::unit)
    }

    override fun close() { graph.close() }

    companion object {
        const val SIDE = 224

        fun unit(v: FloatArray): FloatArray {
            var sum = 0.0
            for (x in v) sum += x.toDouble() * x
            val by = max(1e-9, sqrt(sum)).toFloat()
            return FloatArray(v.size) { v[it] / by }
        }
    }
}

/** What the numbers of a picture mean: learnt from photos for common dishes, from the names for all others. */
class Menu(input: InputStream) {
    /** One dish: what the numbers must look like, and from which value on it is likely. */
    private class Dish(val id: String, val weights: FloatArray, val base: Float)
    private val dishes: List<Dish>

    init {
        DataInputStream(input.buffered()).use { s ->
            require(s.readInt() == MAGIC) { "not a menu" }
            val size = s.readInt()
            dishes = List(s.readInt()) {
                val id = s.readUTF()
                val base = s.readFloat()
                val scale = s.readFloat()
                val row = ByteArray(size).also(s::readFully)
                Dish(id, FloatArray(size) { row[it] * scale }, base)
            }
        }
    }

    /** All dishes, likeliest first, with a share of 1. [usual]: how much likelier a dish is for this person (0 = as for anyone). */
    fun read(picture: FloatArray, usual: (String) -> Double = { 0.0 }): List<Pair<String, Double>> {
        val scores = DoubleArray(dishes.size) { k ->
            val d = dishes[k]
            var sum = d.base.toDouble()
            for (i in picture.indices) sum += picture[i] * d.weights[i]
            sum + usual(d.id)
        }
        val most = scores.maxOrNull() ?: return emptyList()
        var all = 0.0
        for (i in scores.indices) { scores[i] = kotlin.math.exp(scores[i] - most); all += scores[i] }
        return dishes.indices.sortedByDescending { scores[it] }.map { dishes[it].id to scores[it] / all }
    }

    private companion object {
        const val MAGIC = 0x4d454e55
    }
}
