package tellyum.core

import com.google.crypto.tink.subtle.AesGcmJce
import com.google.crypto.tink.subtle.Hkdf
import com.google.crypto.tink.subtle.Random
import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class Broken(m: String) : Exception(m)

/** Twelve words that carry 128 random bits and a checksum, after BIP-39. They are the only key to the online copy. */
object Phrase {
    val words: List<String> by lazy { Phrase::class.java.getResourceAsStream("/words.txt")!!.bufferedReader().readLines().filter { it.isNotBlank() } }
    fun make(): List<String> = of(Random.randBytes(16))
    fun of(entropy: ByteArray): List<String> {
        require(entropy.size == 16); val sum = MessageDigest.getInstance("SHA-256").digest(entropy)[0].toInt() and 0xff shr 4
        val bits = entropy.joinToString("") { (it.toInt() and 0xff).toString(2).padStart(8, '0') } + sum.toString(2).padStart(4, '0'); return bits.chunked(11).map { words[it.toInt(2)] }
    }
    fun clean(text: String) = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
    /** The first word that is not in the list, for a helpful message. */
    fun stranger(text: String) = clean(text).firstOrNull { it !in words }
    /** Null if a word is wrong, missing or in the wrong place. */
    fun entropy(text: String): ByteArray? {
        val l = clean(text); if (l.size != 12) return null; val at = l.map { words.binarySearch(it) }; if (at.any { it < 0 }) return null; val bits = at.joinToString("") { it.toString(2).padStart(11, '0') }
        val e = ByteArray(16) { bits.substring(it * 8, it * 8 + 8).toInt(2).toByte() }; return e.takeIf { of(e) == l }
    }
}

/** All keys that ever sealed something, the newest one last. New records are sealed with the newest. */
@Serializable class Ring(val keys: List<Key>) {
    @Serializable class Key(val id: String, val key: String)
    val newest get() = keys.last()
    operator fun get(id: String) = keys.firstOrNull { it.id == id }
    fun rotated() = Ring(keys + fresh())
    companion object { private fun fresh() = Key(Base64.getUrlEncoder().withoutPadding().encodeToString(Random.randBytes(6)), Base64.getEncoder().encodeToString(Random.randBytes(32)));
        fun make() = Ring(listOf(fresh())) }
}

/** Only calls of Google's Tink. The text that travels along with a seal ties it to one person, one record and one version. */
object Seal {
    private fun aes(key: ByteArray) = AesGcmJce(key)
    private fun b(s: String) = s.toByteArray(Charsets.UTF_8)
    private fun tie(uid: String, id: String, version: Long) = b("tellyum/record/1|$uid|$id|$version")

    fun record(ring: Ring, uid: String, r: Record, version: Long): Pair<String, ByteArray> { val k = ring.newest; return k.id to aes(Base64.getDecoder().decode(k.key)).encrypt(zip(b(json.encodeToString(Record.serializer(), r))), tie(uid, r.id, version)) }
    fun open(ring: Ring, uid: String, id: String, version: Long, keyId: String, sealed: ByteArray): Record {
        val k = ring[keyId] ?: throw Broken("unknown key"); val t = try { aes(Base64.getDecoder().decode(k.key)).decrypt(sealed, tie(uid, id, version)) } catch (e: java.security.GeneralSecurityException) { throw Broken("seal") }
        val r = try { json.decodeFromString(Record.serializer(), String(unzip(t), Charsets.UTF_8)) } catch (e: Exception) { throw Broken("contents") }; if (r.id != id) throw Broken("id"); return r
    }
    private fun wrapKey(entropy: ByteArray, uid: String) = Hkdf.computeHkdf("HMACSHA256", entropy, b("tellyum/$uid"), b("key ring/1"), 32)
    fun wrap(ring: Ring, words: List<String>, uid: String): ByteArray = aes(wrapKey(Phrase.entropy(words.joinToString(" "))!!, uid)).encrypt(b(json.encodeToString(Ring.serializer(), ring)), b("tellyum/ring/1|$uid"))
    /** Null: these are not the right words. */
    fun unwrap(wrapped: ByteArray, words: String, uid: String): Ring? { val e = Phrase.entropy(words) ?: return null; return try { json.decodeFromString(Ring.serializer(), String(aes(wrapKey(e, uid)).decrypt(wrapped, b("tellyum/ring/1|$uid")), Charsets.UTF_8)) } catch (x: java.security.GeneralSecurityException) { null } }

    // ---------- a backup in one file, with a password of its own
    private const val MAGIC = "TELLYUM1"; private const val ROUNDS = 600_000; const val PART = 1 shl 20
    private fun stretch(password: String, salt: ByteArray, rounds: Int): ByteArray { val s = PBEKeySpec(password.toCharArray(), salt, rounds, 256); try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(s).encoded } finally { s.clearPassword() } }

    /** Name and contents of everything in the file. Each part is sealed with its place and the total, so nothing can be cut off, swapped or added unnoticed. */
    fun writeFile(out: java.io.OutputStream, password: String, files: List<Pair<String, () -> ByteArray>>, rounds: Int = ROUNDS) {
        val salt = Random.randBytes(16); val key = aes(stretch(password, salt, rounds)); val d = java.io.DataOutputStream(out.buffered())
        d.writeBytes(MAGIC); d.writeInt(rounds); d.write(salt); d.writeInt(files.size)
        files.forEachIndexed { i, (name, get) -> val o = java.io.ByteArrayOutputStream(); java.io.DataOutputStream(o).run { writeUTF(name); write(get()) }; val c = key.encrypt(zip(o.toByteArray()), b("$MAGIC|$i|${files.size}")); d.writeInt(c.size); d.write(c) }; d.flush()
    }
    fun readFile(input: java.io.InputStream, password: String, each: (String, ByteArray) -> Unit) {
        val d = java.io.DataInputStream(input.buffered())
        try {
            val m = ByteArray(MAGIC.length); d.readFully(m); if (String(m, Charsets.US_ASCII) != MAGIC) throw Broken("not a backup"); val rounds = d.readInt(); if (rounds !in 1000..5_000_000) throw Broken("not a backup"); val salt = ByteArray(16); d.readFully(salt); val n = d.readInt(); if (n !in 1..200_000) throw Broken("not a backup")
            val key = aes(stretch(password, salt, rounds))
            repeat(n) { i -> val len = d.readInt(); if (len !in 28..24 * PART) throw Broken("damaged"); val c = ByteArray(len); d.readFully(c); val p = try { unzip(key.decrypt(c, b("$MAGIC|$i|$n"))) } catch (e: java.security.GeneralSecurityException) { throw Broken(if (i == 0) "password" else "damaged") }; val r = java.io.DataInputStream(p.inputStream()); each(r.readUTF(), r.readBytes()) }
        } catch (e: java.io.EOFException) { throw Broken("cut off") }
    }
    private fun zip(b: ByteArray) = java.io.ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    private fun unzip(b: ByteArray): ByteArray { val o = java.io.ByteArrayOutputStream(); GZIPInputStream(b.inputStream()).use { g -> val a = ByteArray(8192); while (true) { val n = g.read(a); if (n < 0) break; o.write(a, 0, n); if (o.size() > 32 * PART) throw Broken("too large") } }; return o.toByteArray() }
}
