package tellyum.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.location.*
import android.os.Build
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tellyum.core.*
import java.io.File
import java.time.ZonedDateTime
import kotlin.coroutines.resume

/**
 * Home and work, in a file of their own that no backup, no sync and no log ever sees. Only places that may be home or work, and times of coming and going, are kept,
 * never a trail. Off until somebody switches it on; typed times work without any of it.
 */
object Places {
    private const val EVERY = 20 * 60_000L; private val one = Mutex(); private val now = MutableStateFlow<Track?>(null)
    /** Null until it was read. */ val state: StateFlow<Track?> = now
    private fun file(c: Context) = android.util.AtomicFile(File(c.noBackupFilesDir, "places.json"))
    private fun read(c: Context) = runCatching { json.decodeFromString(Track.serializer(), file(c).readFully().decodeToString()) }.getOrDefault(Track())
    suspend fun track(c: Context): Track = now.value ?: one.withLock { now.value ?: withContext(Dispatchers.IO) { read(c) }.also { now.value = it } }
    suspend fun change(c: Context, f: (Track) -> Track): Track { track(c); return one.withLock { val old = now.value ?: Track(); val x = f(old); if (x != old) { withContext(Dispatchers.IO) { val a = file(c); val o = a.startWrite(); try { o.write(json.encodeToString(Track.serializer(), x).toByteArray()); a.finishWrite(o) } catch (e: java.io.IOException) { a.failWrite(o) } }; now.value = x }; x } }
    /** Nothing is left of it. */
    suspend fun wipe(c: Context) { one.withLock { withContext(Dispatchers.IO) { file(c).delete() }; now.value = Track() }; plan(c) }

    private fun has(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    fun allowed(c: Context) = has(c, Manifest.permission.ACCESS_COARSE_LOCATION) || has(c, Manifest.permission.ACCESS_FINE_LOCATION)
    fun precise(c: Context) = has(c, Manifest.permission.ACCESS_FINE_LOCATION)
    /** Also while the app is closed. Before Android 10 there was no difference. */
    fun always(c: Context) = allowed(c) && (Build.VERSION.SDK_INT < 29 || has(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION))
    fun located(c: Context) = LocationManagerCompat.isLocationEnabled(c.getSystemService(LocationManager::class.java))

    /** Where the phone is, roughly. First what Android knows already, which costs nothing; then one look by Wi-Fi and phone masts. Satellites only when somebody waits for it. */
    @SuppressLint("MissingPermission") suspend fun fix(c: Context, waiting: Boolean): Location? { if (!allowed(c)) return null; val lm = c.getSystemService(LocationManager::class.java); val on = runCatching { lm.getProviders(true) }.getOrDefault(emptyList()); val age = if (waiting) 2 * 60_000L else 10 * 60_000L
        fun fresh(l: Location) = (android.os.SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000 in 0..age
        on.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.filter { fresh(it) && it.hasAccuracy() && it.accuracy <= if (waiting) 300f else 1000f }.minByOrNull { it.accuracy }?.let { return it }
        suspend fun ask(p: String, ms: Long): Location? = withTimeoutOrNull(ms) { suspendCancellableCoroutine { k -> val stop = android.os.CancellationSignal(); k.invokeOnCancellation { stop.cancel() }; fun got(l: Location?) { if (k.isActive) k.resume(l) }
            try { if (Build.VERSION.SDK_INT >= 31) lm.getCurrentLocation(p, LocationRequest.Builder(0).setQuality(if (waiting) LocationRequest.QUALITY_BALANCED_POWER_ACCURACY else LocationRequest.QUALITY_LOW_POWER).setDurationMillis(ms).build(), stop, c.mainExecutor) { got(it) } else LocationManagerCompat.getCurrentLocation(lm, p, stop, c.mainExecutor) { got(it) } } catch (e: RuntimeException) { got(null) } } }
        val calm = listOfNotNull(LocationManager.NETWORK_PROVIDER, "fused".takeIf { Build.VERSION.SDK_INT >= 31 }).filter { it in on }
        for (p in calm) ask(p, if (waiting) 12_000 else 6000 / calm.size.toLong())?.let { return it }
        return if (waiting && LocationManager.GPS_PROVIDER in on && precise(c)) ask(LocationManager.GPS_PROVIDER, 25_000) else null }

    private fun alarm(c: Context) = PendingIntent.getBroadcast(c, 31, Intent(c, Alarm::class.java).setAction("where"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    /** The next look. The alarm never wakes the phone: it waits until something else does, and somebody on the move has a phone that is awake. */
    suspend fun plan(c: Context) { val am = c.getSystemService(AlarmManager::class.java); val t = track(c); if (!t.on || !always(c)) { am.cancel(alarm(c)); return }; val night = tellyum.app.hour().let { it >= 23 || it < 5 } && t.at == "home"; am.set(AlarmManager.RTC, System.currentTimeMillis() + if (night) 6 * EVERY else EVERY, alarm(c)) }
    suspend fun look(a: App) { val t = track(a); if (t.on && always(a) && located(a)) { val l = fix(a, false); if (l != null) { val x = change(a) { Rhythm.feed(it, l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy.toDouble() else 5000.0, ZonedDateTime.now()) }; if (x.at != t.at) Reminders.look(a) } }; plan(a) }
    /** "I am at home now." False: Android could not tell where this is. */
    suspend fun mark(a: App, home: Boolean): Boolean { val l = fix(a, true) ?: return false; if (!l.hasAccuracy() || l.accuracy > 3000) return false; change(a) { Rhythm.mark(it, home, l.latitude, l.longitude, ZonedDateTime.now()) }; return true }
}
