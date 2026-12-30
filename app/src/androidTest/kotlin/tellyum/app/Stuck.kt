package tellyum.app

import org.junit.rules.ExternalResource
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A test that says nothing for two minutes: writes down where every thread of the app stands, once a minute, so that a hang leaves its reason behind. */
class Stuck : ExternalResource() {
    private var over = CountDownLatch(0)
    override fun before() { val mine = CountDownLatch(1); over = mine
        Thread { var wait = 120L; repeat(2) { if (mine.await(wait, TimeUnit.SECONDS)) return@Thread; wait = 40
            for ((t, s) in Thread.getAllStackTraces().toSortedMap(compareBy({ it.name != "main" }, { !it.name.startsWith("Instr") }, { it.name }, { it.id }))) if (s.isNotEmpty() && t !== Thread.currentThread()) android.util.Log.e("Journey", "stuck: ${t.name} ${t.state}\n" + s.take(24).joinToString("\n") { "    $it" }) } }.apply { isDaemon = true; name = "stuck" }.start() }
    override fun after() { over.countDown() }
}
