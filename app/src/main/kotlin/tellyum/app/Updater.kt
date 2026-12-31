package tellyum.app

import android.app.*
import android.content.*
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import tellyum.core.*
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Keeps the app new without a shop: looks at the published releases, loads a newer one, checks it, and hands it to Android.
 * It stands beside the diary and never needs it, so that a version that cannot open the diary can still be replaced.
 */
class Updater(private val a: App) {
    enum class Step { REST, LOOKING, NEW, WAITING, COMING, CHECKING, READY, INSTALLING }
    /** [why]: what went wrong last, in the person's words. */
    data class State(val step: Step = Step.REST, val release: Release? = null, val share: Float = 0f, val why: String = "")
    /** What the app may do without being asked. */
    data class Will(val look: Boolean = true, val self: Boolean = false, val mobile: Boolean = false)

    private val from = BuildConfig.UPDATE_FROM; /** Builds for tests have no updates. */ val there = from.isNotEmpty()
    private val sp = a.getSharedPreferences("updates", 0); private val dir by lazy { File(a.noBackupFilesDir, "update") }; private val me = BuildConfig.VERSION_CODE; private val one = Mutex(); private val installing = Mutex(); private val nm get() = a.getSystemService(NotificationManager::class.java)
    val state = MutableStateFlow(State()); val will = MutableStateFlow(Will(sp.getBoolean("look", true), sp.getBoolean("self", false), sp.getBoolean("mobile", false))); val looked = MutableStateFlow(sp.getLong("looked", 0)); /** The card about a new version rests until then. */ val later = MutableStateFlow(sp.getLong("later", 0)); /** This version is new here, and its news were not read yet. */ val fresh = MutableStateFlow(false)
    private var visible = false; /** Android's own question is on the screen. */ private var asking = false; /** The person said yes to this one. */ private var want get() = sp.getBoolean("want", false); set(v) { sp.edit().putBoolean("want", v).apply() }
    private fun file(r: Release) = File(dir, "${r.code}.apk"); private fun part(r: Release) = File(dir, "${r.code}-${r.sha256.take(12)}.part")
    private fun put(s: Step, r: Release? = state.value.release, share: Float = 0f, why: String = "") { state.value = State(s, r, share, why) }

    // ---------- coming up
    fun start() { val before = sp.getInt("version", 0); val replaced = runCatching { a.packageManager.getPackageInfo(a.packageName, 0).let { it.firstInstallTime != it.lastUpdateTime } }.getOrDefault(false)
        if (before != me) { val newer = if (before == 0) replaced else before < me; sp.edit().putInt("version", me).putBoolean("fresh", newer).apply() }; fresh.value = there && sp.getBoolean("fresh", false)
        val mine = runCatching { a.packageManager.getPackageInfo(a.packageName, 0).lastUpdateTime }.getOrDefault(0)
        if (sp.getBoolean("asked", false) && mine > sp.getLong("began", Long.MAX_VALUE)) { sp.edit().remove("asked").remove("want").apply(); a.scope.launch { /* The language is known then. */ withTimeoutOrNull(15_000) { a.started.first { it } }; if (!visible) tell(tr("Tellyum ${BuildConfig.VERSION_NAME} is ready", "Tellyum ${BuildConfig.VERSION_NAME} தயார்"), tr("Everything is where it was. Touch to open.", "எல்லாம் அப்படியே உள்ளது. திறக்கத் தொடவும்."), null) } }
        val r = sp.getString("release", null)?.let { Releases.read(it, from) }; val good = r != null && r.code > me
        a.scope.launch(Dispatchers.IO) { dir.listFiles()?.filter { !good || (it != file(r!!) && it != part(r)) }?.forEach { it.delete() } }
        if (good) put(if (file(r!!).exists()) Step.READY else Step.NEW, r) else state.value = State(release = r)
        if (!there) return
        plan(); ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver { override fun onStart(owner: LifecycleOwner) = shown(); override fun onStop(owner: LifecycleOwner) = hidden() }) }
    private fun plan() { val w = WorkManager.getInstance(a); if (will.value.look) w.enqueueUniquePeriodicWork("update-look", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<UpdateWork>(24, TimeUnit.HOURS).setInputData(workDataOf("what" to "look")).setConstraints(Constraints(NetworkType.CONNECTED)).build()) else w.cancelUniqueWork("update-look") }
    private fun shown() { visible = true; WorkManager.getInstance(a).cancelUniqueWork("update-in"); if (asking) { asking = false; /* No answer comes when the question was left with the home button. */ a.scope.launch { delay(20_000); if (state.value.step == Step.INSTALLING) put(Step.READY) } }
        if (want && state.value.step == Step.READY && may()) a.scope.launch { install() } else if (will.value.look && System.currentTimeMillis() - looked.value !in 0..12 * 3_600_000L) a.scope.launch { look() } }
    private fun hidden() { visible = false; if (will.value.self && state.value.step == Step.READY && quietly()) WorkManager.getInstance(a).enqueueUniqueWork("update-in", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<UpdateWork>().setInputData(workDataOf("what" to "in")).setInitialDelay(2, TimeUnit.MINUTES).build()) }
    fun set(w: Will) { val old = will.value; will.value = w; sp.edit().putBoolean("look", w.look).putBoolean("self", w.self).putBoolean("mobile", w.mobile).apply(); if (w.look != old.look) plan(); if (w.self && !old.self && state.value.step == Step.NEW) get(w.mobile, false) }
    fun lookNow() { a.scope.launch { look(true) } }
    /** The person wants the version that is loaded; the way may still lead through Android's settings. */ fun wish() { want = true }
    fun installNow() { want = true; a.scope.launch { install() } }
    fun rest() { later.value = System.currentTimeMillis() + 3 * 86_400_000L; sp.edit().putLong("later", later.value).apply() }
    fun read() { fresh.value = false; sp.edit().putBoolean("fresh", false).apply() }

    // ---------- looking
    /** True when the answer came. [aloud]: somebody waits for it and wants to know if it did not. */
    suspend fun look(aloud: Boolean = false): Boolean { if (!there || state.value.step !in setOf(Step.REST, Step.NEW, Step.READY)) return true; val old = state.value; put(Step.LOOKING)
        val r = try { withContext(Dispatchers.IO) { Releases.read(text(from + "latest/download/update.json"), from) } } catch (e: IOException) { null } catch (e: CancellationException) { state.value = old; throw e }
        if (r == null) { state.value = old.copy(why = if (aloud) tr("I could not look just now. Is there internet?", "இப்போது பார்க்க முடியவில்லை. இணையம் உள்ளதா?") else /* The daily look must not wipe what somebody is just reading. */ old.why); return false }
        looked.value = System.currentTimeMillis(); val same = old.release?.sha256 == r.sha256; sp.edit().putLong("looked", looked.value).putString("release", json.encodeToString(Release.serializer(), r)).apply { if (!same) remove("later") }.apply(); if (!same) later.value = 0
        when (Releases.fit(r, me, Build.VERSION.SDK_INT)) { Releases.Fit.NEW -> { if (!same) withContext(Dispatchers.IO) { dir.listFiles()?.forEach { it.delete() } }; val here = file(r).exists(); put(if (here) Step.READY else Step.NEW, r)
                if (will.value.self) { if (here) ready() else get(will.value.mobile, false) } else if (!visible && sp.getInt("told", 0) != r.code) { sp.edit().putInt("told", r.code).apply(); tell(tr("Tellyum ${r.name} is here", "Tellyum ${r.name} வந்துள்ளது"), r.news(tamil).firstOrNull() ?: tr("Touch to see it.", "பார்க்கத் தொடவும்."), "update") } }
            Releases.Fit.PHONE_TOO_OLD -> put(Step.REST, r, why = if (aloud) tr("Version ${r.name} needs a newer Android than this phone has. This version goes on working.", "பதிப்பு ${r.name}-க்குப் புதிய Android தேவை. இந்தப் பதிப்பு தொடர்ந்து வேலை செய்யும்.") else ""); else -> put(Step.REST, r) }
        return true }
    /** GitHub sees the address of the network, as any website does, and that somebody asked for Tellyum; nothing about the phone. */
    private fun connect(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000; useCaches = false; setRequestProperty("User-Agent", "Tellyum"); setRequestProperty("Accept-Encoding", "identity") }
    private fun text(url: String): String { val c = connect(url); try { if (c.responseCode != 200) throw IOException("${c.responseCode}"); return c.inputStream.use { s -> val o = java.io.ByteArrayOutputStream(); val b = ByteArray(8192); while (o.size() < 65_536) { val n = s.read(b); if (n < 0) break; o.write(b, 0, n) }; o.toString("UTF-8") } } finally { c.disconnect() } }

    // ---------- loading
    fun metered() = a.getSystemService(android.net.ConnectivityManager::class.java).isActiveNetworkMetered
    /** The running version again, over itself. */
    fun repair(mobile: Boolean) { state.value.release?.takeIf { it.code == me }?.let { get(mobile, true) } }
    fun get(mobile: Boolean, asked: Boolean) { if (state.value.release == null) return; if (asked) want = true; put(Step.WAITING)
        WorkManager.getInstance(a).enqueueUniqueWork("update-get", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<UpdateWork>().setInputData(workDataOf("what" to "get")).setConstraints(Constraints(if (mobile) NetworkType.CONNECTED else NetworkType.UNMETERED)).setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS).build()) }
    fun stop() { want = false; WorkManager.getInstance(a).cancelUniqueWork("update-get"); back() }
    private fun back(why: String = "") { val r = state.value.release; put(if (r != null && r.code > me) (if (file(r).exists()) Step.READY else Step.NEW) else Step.REST, r, why = why) }
    /** Null: try again soon. A broken line goes on where it stopped. */
    suspend fun load(attempt: Int): Boolean? = one.alone { val r = state.value.release; if (r == null || (r.code <= me && !want)) return@alone true
        if (file(r).exists()) { ready(); return@alone true }; val p = part(r)
        try { withContext(Dispatchers.IO) { dir.mkdirs(); if (dir.usableSpace < r.size * 3) throw Trouble(tr("There is no room for it. It needs about ${size(r.size * 3)} for a moment.", "இடம் போதவில்லை. சிறிது நேரத்துக்கு ${size(r.size * 3)} வேண்டும்."))
                if (p.length() < r.size) fetch(r, p); put(Step.CHECKING, r, 1f); if (sum(p) != r.sha256) { p.delete(); throw Trouble(tr("The file arrived damaged and was thrown away. Please try again.", "கோப்பு சேதமடைந்து வந்ததால் நீக்கப்பட்டது. மீண்டும் முயலவும்.")) }
                if (!ours(p, r)) { p.delete(); throw Trouble(tr("This file does not come from the makers of Tellyum, so it was thrown away.", "இந்தக் கோப்பு Tellyum உருவாக்கியவர்களுடையது அல்ல; நீக்கப்பட்டது.")) }; if (!p.renameTo(file(r))) throw Trouble(tr("The file could not be saved.", "கோப்பைச் சேமிக்க முடியவில்லை.")) }
            put(Step.READY, r); ready(); true
        } catch (e: Trouble) { want = false; back(e.message!!); false
        } catch (e: IOException) { if (attempt >= 20) { want = false; back(tr("The download broke off. Please try again.", "பதிவிறக்கம் நின்றுவிட்டது. மீண்டும் முயலவும்.")); false } else { put(Step.WAITING, r, share(p, r)); null } } }
    private class Trouble(m: String) : Exception(m)
    private fun share(p: File, r: Release) = (p.length().toFloat() / r.size).coerceIn(0f, 1f)
    private suspend fun fetch(r: Release, p: File) { val have = p.length(); put(Step.COMING, r, share(p, r)); val c = connect(r.url)
        try { if (have > 0) c.setRequestProperty("Range", "bytes=$have-"); val s = c.responseCode; if (s == 416) p.delete(); if (s != 200 && s != 206) throw IOException("$s"); val on = s == 206 && c.getHeaderField("Content-Range")?.startsWith("bytes $have-") == true; if (s == 206 && !on) { p.delete(); throw IOException("another part") }
            var n = if (on) have else 0L; var said = 0L; c.inputStream.use { i -> FileOutputStream(p, on).use { o -> val b = ByteArray(1 shl 16); while (true) { currentCoroutineContext().ensureActive(); val k = i.read(b); if (k < 0) break; o.write(b, 0, k); n += k; if (n > r.size) break; if (n - said > r.size / 100) { said = n; put(Step.COMING, r, n.toFloat() / r.size) } }; o.fd.sync() } }
            if (n > r.size) { p.delete(); throw Trouble(tr("The file arrived damaged and was thrown away. Please try again.", "கோப்பு சேதமடைந்து வந்ததால் நீக்கப்பட்டது. மீண்டும் முயலவும்.")) }; if (n < r.size) throw IOException("broke off") } finally { c.disconnect() } }
    private fun sum(f: File): String { val d = MessageDigest.getInstance("SHA-256"); f.inputStream().use { s -> val b = ByteArray(1 shl 18); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }; return d.digest().joinToString("") { "%02x".format(it) } }
    /** The same app, the version it says it is, and signed with the key this one is signed with. Android checks the key again. */
    @Suppress("DEPRECATION") private fun ours(f: File, r: Release): Boolean { val pm = a.packageManager; /* Up to Android 10 the signer of a file is only told to those who ask in the old way, too. */ val k = PackageManager.GET_SIGNING_CERTIFICATES or if (Build.VERSION.SDK_INT < 30) PackageManager.GET_SIGNATURES else 0; val x = pm.getPackageArchiveInfo(f.path, k) ?: return false
        fun keys(i: android.content.pm.PackageInfo) = (i.signingInfo?.apkContentsSigners?.takeIf { it.isNotEmpty() } ?: i.signatures)?.map { it.toCharsString() }?.toSet().orEmpty()
        val mine = keys(pm.getPackageInfo(a.packageName, k)); return x.packageName == a.packageName && x.longVersionCode == r.code.toLong() && mine.isNotEmpty() && keys(x) == mine }

    // ---------- installing
    /** Android lets this app install its own new versions. */ fun may() = a.packageManager.canRequestPackageInstalls()
    fun askAndroid(c: Context) { val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}")); runCatching { c.startActivity(i) }.recoverCatching { c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)) }.onFailure { put(state.value.step, why = tr("Android's settings could not be opened.", "Android அமைப்புகளைத் திறக்க முடியவில்லை.")) } }
    /** Without a question of Android's, which needs Android 12 and the permission. */ private fun quietly() = Build.VERSION.SDK_INT >= 31 && may()
    private suspend fun ready() { val r = state.value.release ?: return; if (want) { if (may() && (visible || quietly())) install() else if (!visible) tellReady(r) } else if (will.value.self && !visible) { if (quietly()) calm() else tellReady(r) } }
    private fun tellReady(r: Release) = tell(tr("Tellyum ${r.name} is loaded", "Tellyum ${r.name} பதிவிறக்கப்பட்டது"), tr("One touch installs it.", "ஒரு தொடுதலில் நிறுவலாம்."), "update")
    /** By itself only while nobody looks at the app and no medicine waits for an answer. False: later. */
    suspend fun calm(): Boolean { if (state.value.step != Step.READY || !will.value.self || !quietly()) return true; if (visible || nm.activeNotifications.any { it.notification.channelId == "medicines" }) return false; install(); return true }
    suspend fun install() = installing.alone { val r = state.value.release; if (r == null || state.value.step !in setOf(Step.READY, Step.CHECKING) || !may()) return@alone; val f = file(r); val asked = want; put(Step.INSTALLING, r, 1f)
        try { if (withContext(Dispatchers.IO) { !f.exists() || sum(f) != r.sha256 }) { f.delete(); back(tr("The file is not whole any more. Please load it again.", "கோப்பு முழுமையாக இல்லை. மீண்டும் பதிவிறக்கவும்.")); return@alone }
            // Steps still in hand are written down, and the diary is copied, before anything changes.
            if (a.started.value) { runCatching { a.steps.look(true) }; withContext(Dispatchers.IO) { runCatching { a.store.keepCopy() } } }
            sp.edit().putBoolean("asked", asked).putLong("began", System.currentTimeMillis()).commit(); want = false
            withContext(Dispatchers.IO) { val pi = a.packageManager.packageInstaller; pi.mySessions.forEach { runCatching { pi.abandonSession(it.sessionId) } }
                val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(a.packageName); setSize(f.length()); setInstallReason(PackageManager.INSTALL_REASON_USER); if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED) }
                val id = pi.createSession(p); pi.openSession(id).use { s -> s.openWrite("tellyum", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o, 1 shl 18) }; s.fsync(o) }
                    s.commit(PendingIntent.getBroadcast(a, id, Intent(a, Installed::class.java).setPackage(a.packageName), PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0).intentSender) } }
        } catch (e: IOException) { no(PackageInstaller.STATUS_FAILURE_STORAGE) } catch (e: SecurityException) { no(PackageInstaller.STATUS_FAILURE_BLOCKED) } catch (e: IllegalStateException) { no(PackageInstaller.STATUS_FAILURE) } }
    /** Android wants to ask itself. */
    fun ask(i: Intent) { if (visible) { asking = true; runCatching { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { asking = false; no(PackageInstaller.STATUS_FAILURE) } } else { state.value.release?.let(::tellReady); back() } }
    fun no(status: Int) { asking = false; sp.edit().remove("asked").apply(); if (status == PackageInstaller.STATUS_FAILURE_INVALID) state.value.release?.let { file(it).delete() }
        back(when (status) { PackageInstaller.STATUS_FAILURE_ABORTED -> ""; PackageInstaller.STATUS_FAILURE_STORAGE -> tr("There is no room left on the phone.", "மொபைலில் இடம் இல்லை."); PackageInstaller.STATUS_FAILURE_BLOCKED -> tr("This phone blocks apps from outside the Play Store. On a Samsung, look for “Auto Blocker” in the settings.", "Play Store அல்லாத செயலிகளை இந்த மொபைல் தடுக்கிறது. Samsung-இல் “Auto Blocker” அமைப்பைப் பாருங்கள்."); else -> tr("Android did not install it. Your version is unchanged. Please try again.", "Android இதை நிறுவவில்லை. உங்கள் பதிப்பு மாறவில்லை. மீண்டும் முயலவும்.") }) }

    private fun tell(title: String, text: String, page: String?) { nm.createNotificationChannel(NotificationChannel("updates", tr("New versions", "புதிய பதிப்புகள்"), NotificationManager.IMPORTANCE_LOW)); val i = Intent(a, Main::class.java).setAction("tellyum.update.$page"); if (page != null) i.putExtra("tell", page) else i.addCategory(Intent.CATEGORY_LAUNCHER)
        nm.notify(9, Notification.Builder(a, "updates").setSmallIcon(R.drawable.icon_mono).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(a, 9, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()) }
}

/** Android's answer to an installation. */
class Installed : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { val u = (c.applicationContext as App).updates; when (val s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) { PackageInstaller.STATUS_SUCCESS -> {}
    PackageInstaller.STATUS_PENDING_USER_ACTION -> androidx.core.content.IntentCompat.getParcelableExtra(i, Intent.EXTRA_INTENT, Intent::class.java)?.let(u::ask) ?: u.no(PackageInstaller.STATUS_FAILURE); else -> u.no(s) } } }

class UpdateWork(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) { override suspend fun doWork(): Result { val u = (applicationContext as App).updates; return when (inputData.getString("what")) { "look" -> if (u.look()) Result.success() else if (runAttemptCount < 3) Result.retry() else Result.success(); "in" -> if (withContext(Dispatchers.Main) { u.calm() }) Result.success() else Result.retry()
    else -> when (u.load(runAttemptCount)) { true -> Result.success(); false -> Result.failure(); null -> Result.retry() } } } }
