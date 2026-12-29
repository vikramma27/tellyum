package tellyum.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtException
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.sqrt

/** One ONNX graph on the processor. */
internal class Graph(file: File, threads: Int) : AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment()
    private val session: OrtSession = OrtSession.SessionOptions().use { options ->
        options.setIntraOpNumThreads(threads)
        options.setInterOpNumThreads(1)
        // Without the arena the big English model needs a fifth of the memory between sentences and is about as fast.
        options.setCPUArenaAllocator(false)
        options.setMemoryPatternOptimization(false)
        environment.createSession(file.path, options)
    }

    /** Runs the graph and hands its outputs to [read]; null when [stop] ended it early. */
    fun <T> run(inputs: Map<String, Any>, stop: () -> Boolean, read: (OrtSession.Result) -> T): T? {
        val tensors = LinkedHashMap<String, OnnxTensor>()
        val done = CountDownLatch(1)
        try {
            for ((name, value) in inputs) tensors[name] = tensor(value)
            OrtSession.RunOptions().use { options ->
                val stopped = AtomicBoolean(false)
                val watcher = Thread({
                    while (!done.await(WATCH_MS, TimeUnit.MILLISECONDS)) {
                        if (stop()) {
                            stopped.set(true)
                            options.setTerminate(true)
                            break
                        }
                    }
                }, "voice-stop")
                watcher.isDaemon = true
                watcher.start()
                try {
                    return session.run(tensors, options).use { result -> if (stopped.get()) null else read(result) }
                } catch (e: OrtException) {
                    if (stopped.get()) return null
                    throw e
                } finally {
                    // The watcher must be gone before the options are closed.
                    done.countDown()
                    watcher.join()
                }
            }
        } finally {
            tensors.values.forEach { it.close() }
        }
    }

    private fun tensor(value: Any): OnnxTensor = when (value) {
        is Floats -> OnnxTensor.createTensor(environment, FloatBuffer.wrap(value.data), value.shape)
        is Longs -> OnnxTensor.createTensor(environment, LongBuffer.wrap(value.data), value.shape)
        else -> throw IllegalArgumentException("unknown input")
    }

    override fun close() { session.close() }

    /** An input; [shape] must fit [data] exactly. */
    class Floats(val data: FloatArray, vararg val shape: Long)
    class Longs(val data: LongArray, vararg val shape: Long)

    private companion object {
        const val WATCH_MS = 40L
    }
}

internal fun OrtSession.Result.floats(i: Int): FloatArray {
    val buffer = (get(i) as OnnxTensor).floatBuffer
    return FloatArray(buffer.remaining()).also { buffer.get(it) }
}

internal fun OrtSession.Result.longs(i: Int): LongArray {
    val buffer = (get(i) as OnnxTensor).longBuffer
    return LongArray(buffer.remaining()).also { buffer.get(it) }
}

internal object Sound {
    private const val LOUDNESS = 0.1
    private const val PEAK = 0.95f
    private const val MOST = 8.0

    /** Every sentence about equally loud: the voices differ by a factor of five on their own. */
    fun level(audio: FloatArray): FloatArray {
        var peak = 0f
        for (x in audio) peak = maxOf(peak, abs(x))
        if (peak < 1e-4f) return audio
        // Only what is spoken counts, not the pauses.
        val floor = (peak * 0.05f).toDouble()
        var sum = 0.0
        var count = 0
        for (start in audio.indices step 480) {
            val end = minOf(start + 480, audio.size)
            var part = 0.0
            for (j in start until end) part += audio[j].toDouble() * audio[j]
            if (part > floor * floor * (end - start)) {
                sum += part
                count += end - start
            }
        }
        if (count == 0) return audio
        val gain = minOf(LOUDNESS / sqrt(sum / count), MOST, (PEAK / peak).toDouble()).toFloat()
        for (j in audio.indices) audio[j] = audio[j] * gain
        return audio
    }

    fun concat(parts: List<FloatArray>): FloatArray {
        val out = FloatArray(parts.sumOf { it.size })
        var at = 0
        for (p in parts) {
            p.copyInto(out, at)
            at += p.size
        }
        return out
    }
}
