package tellyum.app.data

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import tellyum.app.App
import tellyum.app.BuildConfig
import tellyum.core.*
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals small secrets with a key that never leaves the phone's security chip. */
object Safe {
    private const val NAME = "tellyum"
    private fun key(): SecretKey { val s = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }; (s.getKey(NAME, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()) }.generateKey() }
    fun close(s: String): String { val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key()); return Base64.encodeToString(c.iv + c.doFinal(s.toByteArray()), Base64.NO_WRAP) }
    fun open(s: String): String? = runCatching { val b = Base64.decode(s, Base64.NO_WRAP); val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12)); String(c.doFinal(b, 12, b.size - 12)) }.getOrNull()
}

enum class Link { /** No account service in this build. */ NONE, OUT, UNVERIFIED, /** Signed in, but the words are needed. */ LOCKED, /** Signed in, sync not set up yet. */ NEW, ON }
enum class SyncState { REST, BUSY, OFFLINE, FAILED, /** This phone was signed out from another one. */ REMOVED, SESSION_OVER, /** Another phone made new words; they are needed here, too. */ NEW_WORDS }
private class Halt : Exception()
@Serializable private class Kept(val uid: String, val email: String, val refresh: String, val verified: Boolean)

/** Account, keys and sync. Without an account the whole app works all the same. */
class Online(private val app: Context, private val store: Store, private val scope: CoroutineScope) {
    val possible = BuildConfig.CLOUD_PROJECT.isNotEmpty()
    private val cloud = if (!possible) null else if (BuildConfig.CLOUD_PROJECT.startsWith("demo-")) Cloud(BuildConfig.CLOUD_PROJECT, "demo", "10.0.2.2:9099", "10.0.2.2:8080") else Cloud(BuildConfig.CLOUD_PROJECT, BuildConfig.CLOUD_KEY)
    private val accounts by lazy { Accounts(cloud!!) }
    private val one = Mutex(); /** A sync that runs shall stop at the next record. */ @Volatile private var halt = false; @Volatile private var session: Session? = null; @Volatile private var ring: Ring? = null
    val link = MutableStateFlow(if (possible) Link.OUT else Link.NONE); val state = MutableStateFlow(SyncState.REST); val email = MutableStateFlow(""); val last = MutableStateFlow(0L); val damaged = MutableStateFlow(0); val progress = MutableStateFlow(0 to 0)
    val waiting: Flow<Int> = store.prefs.flatMapLatest { store.dao.waitingCount(it.chatsInBackup) }

    private suspend fun <T> io(f: () -> T): T = withContext(Dispatchers.IO) { f() }
    private fun fs() = Firestore(cloud!!, accounts, session!!)
    suspend fun start() = io {
        if (!possible) return@io
        store.get("session")?.let(Safe::open)?.let { runCatching { json.decodeFromString(Kept.serializer(), it) }.getOrNull() }?.let { session = Session(it.uid, it.email, it.refresh, "", 0, it.verified); email.value = it.email }
        store.get("ring")?.let(Safe::open)?.let { ring = runCatching { json.decodeFromString(Ring.serializer(), it) }.getOrNull() }
        last.value = store.get("synced")?.toLongOrNull() ?: 0; link.value = where(null)
    }
    private fun where(online: Boolean?) = when { session == null -> Link.OUT; !session!!.verified -> Link.UNVERIFIED; ring != null && store.get("ringOld") == "1" -> Link.LOCKED; ring != null -> Link.ON; online ?: (store.get("ringOnline") == "1") -> Link.LOCKED; else -> Link.NEW }
    private fun keep(s: Session) { session = s; email.value = s.email; store.set("session", Safe.close(json.encodeToString(Kept.serializer(), Kept(s.uid, s.email, s.refresh, s.verified)))) }

    /** True: this phone holds records of another account. The person has to say what shall happen with them. */
    suspend fun foreign(): Boolean = io { val u = store.get("uid"); u != null && u != session?.uid && store.dao.everything().isNotEmpty() }
    suspend fun signUp(mail: String, password: String) { io { keep(accounts.signUp(mail.trim(), password)); accounts.sendVerification(session!!); link.value = Link.UNVERIFIED }; state.value = SyncState.REST }
    suspend fun signIn(mail: String, password: String) { io { keep(accounts.signIn(mail.trim(), password)); if (session!!.verified) look() else link.value = Link.UNVERIFIED }; state.value = SyncState.REST }
    suspend fun mailAgain() = io { accounts.sendVerification(session!!) }
    suspend fun reset(mail: String) = io { accounts.sendReset(mail.trim()) }
    suspend fun checkMail(): Boolean = io { val v = accounts.checkVerified(session!!); if (v) { keep(session!!); look() }; v }
    private fun look() { val r = fs().ring(); store.set("ringOnline", if (r != null) "1" else "0"); link.value = where(r != null) }

    private fun sum(b: ByteArray) = Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(b), Base64.NO_WRAP)
    /** [wrapped] is what lies online; if that changes one day, another phone made new words. */
    private fun enter(r: Ring, wrapped: ByteArray) { store.set("ringSum", sum(wrapped)); val u = session!!.uid; if (store.get("uid") != u) store.startOver(); ring = r; store.set("ring", Safe.close(json.encodeToString(Ring.serializer(), r))); store.set("uid", u); store.set("ringOnline", "1"); store.set("ringOld", null); fs().join(store.device, label()); link.value = Link.ON }
    private fun label() = seal(Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL)
    private fun seal(s: String): String { val (k, c) = Seal.record(ring!!, session!!.uid, Record("device", Grocery(s), 0, 0, ""), 1); return k + ":" + java.util.Base64.getEncoder().encodeToString(c) }
    private fun unseal(s: String): String? = runCatching { (Seal.open(ring!!, session!!.uid, "device", 1, s.substringBefore(':'), java.util.Base64.getDecoder().decode(s.substringAfter(':'))).body as Grocery).name }.getOrNull()

    /** First phone of an account. False: another phone was faster and its words are needed. */
    suspend fun begin(words: List<String>): Boolean = io { val r = Ring.make(); val w = Seal.wrap(r, words, session!!.uid); if (!fs().putRing(w, null)) { look(); false } else { enter(r, w); true } }.also { if (it) soon() }
    /** New phone. False: not the right words. */
    suspend fun unlock(words: String): Boolean = io { val w = fs().ring() ?: throw Broken("no keys"); val r = Seal.unwrap(w, words, session!!.uid) ?: return@io false; enter(r, w); state.value = SyncState.REST; true }.also { if (it) soon() }
    /** New words, and a new key for everything from now on. False: another phone did the same meanwhile, and its words are needed here first. */
    suspend fun newWords(words: List<String>): Boolean { sync(); return one.withLock { io { val now = fs().ringAt(); if (now != null && sum(now.first) != store.get("ringSum")) { others(); return@io false }; val r = ring!!.rotated(); val w = Seal.wrap(r, words, session!!.uid); if (!fs().putRing(w, now?.second)) { others(); return@io false }; enter(r, w); true } } }
    private fun others() { state.value = SyncState.NEW_WORDS; link.value = Link.LOCKED; store.set("ringOld", "1") }
    /** The session ended, for example after a new password. The keys on this phone stay good. */
    suspend fun again(password: String) { io { val s = accounts.signIn(session!!.email, password); if (s.uid == session!!.uid) keep(s) else { ring = null; store.set("ring", null); keep(s); look() } }; state.value = SyncState.REST; soon() }

    suspend fun devices(): List<Triple<String, String, Device>> = io { fs().devices().map { Triple(it.id, unseal(it.name) ?: "?", it) }.sortedByDescending { it.third.seen } }
    val me get() = store.device
    /** Signs another phone out. Its key stays valid for old records, so the words and the password should be changed as well; the page says so. */
    suspend fun remove(d: Device) = io { fs().signOut(d) }
    suspend fun changePassword(old: String, new: String) = io { val v = accounts.signIn(session!!.email, old); keep(accounts.changePassword(v, new)) }
    suspend fun signOut(forget: Boolean) { halt = true; try { one.withLock { out(forget) } } finally { halt = false } }
    private suspend fun out(forget: Boolean) { runCatching { withTimeout(8000) { runInterruptible(Dispatchers.IO) { fs().forget(store.device) } } }; io { session = null; ring = null; listOf("session", "ring", "ringOnline", "ringSum", "ringOld", "synced").forEach { store.set(it, null) }; if (!forget) Unit else store.set("uid", null) }; if (forget) store.clear(); email.value = ""; last.value = 0; state.value = SyncState.REST; link.value = Link.OUT }
    /** The online records, the keys and the account itself. The diary on this phone stays unless the person clears it. */
    suspend fun deleteAccount(password: String) { halt = true; try { one.withLock { io { val v = accounts.signIn(session!!.email, password); keep(v); if (v.verified) fs().wipe(); accounts.delete(v); store.set("uid", null); store.startOver() }; out(false) } } finally { halt = false } }

    suspend fun sync(): Boolean = one.withLock { if (link.value != Link.ON) return@withLock true; state.value = SyncState.BUSY; progress.value = 0 to 0
        val s = try { io { val f = fs(); // Signed out from another phone, or the whole account was deleted there.
            if (f.devices().none { it.id == store.device && !it.out }) return@io SyncState.REMOVED
            fun run(newest: Boolean) = Sync(store, f, session!!.uid, ring!!, newest = newest).run { progress.value = it.got to it.sent
                if (halt) throw Halt() }
            // A key that is missing here: either another phone made new words, or the record is damaged for everybody.
            val o = try { run(false) } catch (e: UnknownKey) { if (f.ring()?.let(::sum) != store.get("ringSum")) return@io SyncState.NEW_WORDS; run(true) }; damaged.value = o.damaged.size; f.hello(store.device, label()); val t = System.currentTimeMillis(); store.set("synced", "$t"); last.value = t; SyncState.REST } }
        catch (e: Halt) { SyncState.REST } catch (e: Refused) { if (Accounts.ended(e)) SyncState.SESSION_OVER else SyncState.FAILED } catch (e: java.io.IOException) { SyncState.OFFLINE } catch (e: CancellationException) { state.value = SyncState.REST; throw e } catch (e: Exception) { SyncState.FAILED }
        if (s == SyncState.REMOVED) { io { ring = null; session = null; listOf("session", "ring", "ringOnline", "ringSum", "ringOld").forEach { store.set(it, null) } }; link.value = Link.OUT }
        if (s == SyncState.NEW_WORDS) io { others() }
        state.value = s; s == SyncState.REST }
    fun now() { scope.launch { sync() } }
    /** Some seconds after the last change, and again by Android whenever there is a connection. */
    @OptIn(FlowPreview::class) fun follow() { scope.launch { store.changed.debounce(4000).collect { if (link.value == Link.ON && !sync()) soon() } } }
    fun soon() { WorkManager.getInstance(app).enqueueUniqueWork("sync", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<SyncWork>().setConstraints(Constraints(NetworkType.CONNECTED)).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
        WorkManager.getInstance(app).enqueueUniquePeriodicWork("sync-daily", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<SyncWork>(12, TimeUnit.HOURS).setConstraints(Constraints(NetworkType.CONNECTED)).build()) }
}
class SyncWork(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) { override suspend fun doWork(): Result { val a = applicationContext as App; a.started.first { it }; return if (a.online.sync()) Result.success() else if (a.online.state.value in setOf(SyncState.REMOVED, SyncState.SESSION_OVER, SyncState.NEW_WORDS)) Result.failure() else Result.retry() } }
