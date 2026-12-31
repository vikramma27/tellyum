package tellyum.app

import android.graphics.BitmapFactory
import kotlinx.coroutines.*
import tellyum.core.*
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Asks the public list Open Food Facts which packet a barcode belongs to. Only the number is sent, only when somebody asks for a packet, and what comes back is kept on the phone. */
class PacketList(private val app: App) {
    sealed interface Answer { class Here(val id: String, val food: OwnFood) : Answer; data object Unknown : Answer; data object NoNet : Answer }
    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 15_000; setRequestProperty("User-Agent", "Tellyum/${BuildConfig.VERSION_NAME} (Android)"); setRequestProperty("Accept-Encoding", "identity") }
    private fun load(url: String, most: Int): ByteArray? { val c = open(url); try { val k = c.responseCode; if (k == 404) return null; if (k != 200) throw IOException("$k"); val out = java.io.ByteArrayOutputStream(); c.inputStream.use { s -> val b = ByteArray(16_384); while (true) { val n = s.read(b); if (n < 0) break; out.write(b, 0, n); if (out.size() > most) throw IOException("too big") } }; return out.toByteArray() } finally { c.disconnect() } }

    /** Packets this phone knows already come first, and need no network. */
    fun known(code: String) = app.store.ownFoods.value.firstOrNull { Packets.same(it.second.barcode, code) }
    suspend fun find(code: String): Answer { known(code)?.let { return Answer.Here(it.first, it.second) }
        val f = try { withContext(Dispatchers.IO) { load("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=${Packets.FIELDS}", 2_000_000)?.let { Packets.read(it.decodeToString(), code) } } } catch (e: IOException) { return Answer.NoNet } ?: return Answer.Unknown
        val look = f.photo?.let { u -> try { withContext(Dispatchers.IO) { load(u, 4_000_000)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } } } catch (e: IOException) { null } }?.let { "photo:" + app.photos.keep(it) }
        val id = newId(); val own = OwnFood(Packets.food("own:$id", f, look), code, f.brand); app.store.put(own, id); return Answer.Here(id, own) }
}
