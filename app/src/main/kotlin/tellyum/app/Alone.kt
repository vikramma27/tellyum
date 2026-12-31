package tellyum.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One after the other, and never on the clock of a page. What a page starts goes on only while that page is being drawn;
 * holding a lock there would leave everybody else waiting, and reminders silent, when the page stops at the wrong moment.
 */
suspend fun <T> Mutex.alone(work: suspend () -> T): T = withContext(Dispatchers.Main.immediate) { withLock { work() } }
