package tellyum.app.ai

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.roundToInt

/** Pictures stay on the phone, small, and without the place and time the camera wrote into them. */
class Photos(private val c: Context) {
    private val dir get() = File(c.filesDir, "photos").apply { mkdirs() }
    fun camera(): Pair<File, Uri> { val d = File(c.cacheDir, "camera").apply { mkdirs() }; d.listFiles()?.forEach { it.delete() }; val f = File(d, "shot.jpg"); return f to FileProvider.getUriForFile(c, c.packageName + ".files", f) }
    /** Null: not a picture this phone can read. */
    suspend fun read(u: Uri, most: Int = 1024): Bitmap? = withContext(Dispatchers.IO) { runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, i, _ -> val s = i.size; val k = minOf(1f, most.toFloat() / maxOf(s.width, s.height)); d.setTargetSize((s.width * k).roundToInt().coerceAtLeast(1), (s.height * k).roundToInt().coerceAtLeast(1)); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE }.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() }
    /** When the photo was taken, by its own word, if that was in the last week. Only the time is read, never the place. */
    suspend fun taken(u: Uri): java.time.LocalDateTime? = withContext(Dispatchers.IO) { runCatching { c.contentResolver.openInputStream(u)?.use { android.media.ExifInterface(it).getAttribute(android.media.ExifInterface.TAG_DATETIME_ORIGINAL) }?.let { java.time.LocalDateTime.parse(it.trim(), java.time.format.DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")) }?.takeIf { val now = java.time.LocalDateTime.now(); it <= now.plusMinutes(5) && it > now.minusDays(7) } }.getOrNull() }
    suspend fun keep(b: Bitmap): String = withContext(Dispatchers.IO) { val n = tellyum.core.newId() + ".jpg"; File(dir, n).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 84, it) }; n }
    fun file(name: String) = File(dir, File(name).name)
    suspend fun load(name: String): Bitmap? = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(file(name).path) }.getOrNull() }
    fun all(): List<File> = dir.listFiles()?.toList().orEmpty();
        /** The camera's own file still knows the place, so it goes as soon as nobody needs it. */ fun dropShot() { File(c.cacheDir, "camera").deleteRecursively() }
    /** Removes pictures whose meal is gone for good. */ fun tidy(used: (String) -> Boolean) { val t = System.currentTimeMillis(); all().filter { t - it.lastModified() > 86_400_000 && !used(it.name) }.forEach { it.delete() }; File(c.cacheDir, "camera").listFiles()?.filter { t - it.lastModified() > 3_600_000 }?.forEach { it.delete() } }
    fun clear() { all().forEach { it.delete() }; dropShot() }
}
