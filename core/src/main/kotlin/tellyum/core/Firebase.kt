package tellyum.core

import kotlinx.serialization.json.*
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Base64

/** A refusal from the online side. [code] is Google's short name for it, such as EMAIL_EXISTS. */
class Refused(val status: Int, val code: String) : IOException("$status $code")

/** Addresses of one Firebase project. The key only names the project; the rules of the database protect the data. */
class Cloud(val project: String, val apiKey: String, private val authHost: String? = null, private val dbHost: String? = null) {
    val auth = if (authHost != null) "http://$authHost/identitytoolkit.googleapis.com/v1" else "https://identitytoolkit.googleapis.com/v1"
    val token = if (authHost != null) "http://$authHost/securetoken.googleapis.com/v1/token" else "https://securetoken.googleapis.com/v1/token"
    val db = (if (dbHost != null) "http://$dbHost" else "https://firestore.googleapis.com") + "/v1/projects/$project/databases/(default)/documents"
    val root = "projects/$project/databases/(default)/documents"

    fun call(method: String, url: String, body: String? = null, bearer: String? = null, form: Boolean = false): JsonElement {
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            c.requestMethod = method; c.connectTimeout = 15_000; c.readTimeout = 30_000; c.instanceFollowRedirects = false; c.useCaches = false; if (bearer != null) c.setRequestProperty("Authorization", "Bearer $bearer")
            if (body != null) { val b = body.toByteArray(); c.doOutput = true; c.setRequestProperty("Content-Type", if (form) "application/x-www-form-urlencoded" else "application/json"); c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) } }
            val s = c.responseCode; val t = (if (s in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            val j = if (t.isBlank()) JsonObject(emptyMap()) else runCatching { json.parseToJsonElement(t) }.getOrElse { if (s in 200..299) throw IOException("unreadable answer") else JsonObject(emptyMap()) }
            if (s !in 200..299) { val e = ((j as? JsonArray)?.firstOrNull() ?: j).let { (it as? JsonObject)?.get("error") as? JsonObject }; val m = e?.get("message")?.jsonPrimitive?.content.orEmpty(); throw Refused(s, if (url.startsWith(db)) e?.get("status")?.jsonPrimitive?.content ?: "$s" else m.substringBefore(' ').ifEmpty { "$s" }) }
            return j
        } finally { c.disconnect() }
    }
}

class Session(val uid: String, val email: String, val refresh: String, @Volatile var id: String, @Volatile var until: Long, @Volatile var verified: Boolean)

class Accounts(private val cloud: Cloud, private val now: () -> Long = System::currentTimeMillis) {
    private fun post(path: String, body: JsonObject) = cloud.call("POST", "${cloud.auth}/accounts:$path?key=${cloud.apiKey}", body.toString()).jsonObject
    private fun s(o: JsonObject, k: String) = o[k]?.jsonPrimitive?.contentOrNull
    private fun made(o: JsonObject, email: String, verified: Boolean) = Session(s(o, "localId")!!, email, s(o, "refreshToken")!!, s(o, "idToken")!!, now() + (s(o, "expiresIn")?.toLongOrNull() ?: 3600) * 1000 - 120_000, verified)

    fun signUp(email: String, password: String): Session = made(post("signUp", buildJsonObject { put("email", email); put("password", password); put("returnSecureToken", true) }), email, false)
    fun signIn(email: String, password: String): Session { val x = made(post("signInWithPassword", buildJsonObject { put("email", email); put("password", password); put("returnSecureToken", true) }), email, false); x.verified = isVerified(x); return x }
    fun sendVerification(x: Session) { post("sendOobCode", buildJsonObject { put("requestType", "VERIFY_EMAIL"); put("idToken", token(x)) }) }
    fun sendReset(email: String) { post("sendOobCode", buildJsonObject { put("requestType", "PASSWORD_RESET"); put("email", email) }) }
    fun isVerified(x: Session) = post("lookup", buildJsonObject { put("idToken", x.id) })["users"]!!.jsonArray[0].jsonObject["emailVerified"]?.jsonPrimitive?.booleanOrNull == true
    /** After somebody opened the link in the mail. The pass has to be renewed too, because the database looks at it. */
    fun checkVerified(x: Session): Boolean { token(x); if (!x.verified && isVerified(x)) { x.verified = true; renew(x) }; return x.verified }
    /** Ends every other session of this account. */
    fun changePassword(x: Session, password: String): Session = made(post("update", buildJsonObject { put("idToken", token(x)); put("password", password); put("returnSecureToken", true) }), x.email, x.verified)
    fun delete(x: Session) { post("delete", buildJsonObject { put("idToken", token(x)) }) }

    @Synchronized fun token(x: Session): String { if (now() >= x.until) renew(x); return x.id }
    @Synchronized fun renew(x: Session) { val o = cloud.call("POST", "${cloud.token}?key=${cloud.apiKey}", "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(x.refresh, "UTF-8"), form = true).jsonObject; x.id = s(o, "id_token")!!; x.until = now() + (s(o, "expires_in")?.toLongOrNull() ?: 3600) * 1000 - 120_000 }
    companion object { /** The session is over for good, not just out of reach. */ fun ended(e: Refused) = e.code in setOf("TOKEN_EXPIRED", "USER_DISABLED", "USER_NOT_FOUND", "INVALID_REFRESH_TOKEN", "INVALID_ID_TOKEN", "CREDENTIAL_TOO_OLD_LOGIN_AGAIN") }
}

class Device(val id: String, /** Sealed, so that the server cannot read it. */ val name: String, val seen: Long, val out: Boolean)

/** users/{uid}/r: records. users/{uid}/k/ring: the wrapped keys. users/{uid}/d: devices. */
class Firestore(private val cloud: Cloud, private val accounts: Accounts, private val x: Session) : Remote {
    private val home = "users/${x.uid}"
    private fun call(m: String, path: String, body: String? = null): JsonElement = try { cloud.call(m, cloud.db + path, body, accounts.token(x)) } catch (e: Refused) { if (e.status != 401) throw e; accounts.renew(x); cloud.call(m, cloud.db + path, body, x.id) }
    private fun f(o: JsonObject, k: String, t: String) = o["fields"]?.jsonObject?.get(k)?.jsonObject?.get(t)?.jsonPrimitive?.contentOrNull
    private fun bytes(b: ByteArray) = buildJsonObject { put("bytesValue", Base64.getEncoder().encodeToString(b)) }
    private fun str(s: String) = buildJsonObject { put("stringValue", s) }
    private fun long(n: Long) = buildJsonObject { put("integerValue", n.toString()) }
    private fun sealed(d: JsonObject): Sealed? { return Sealed(d["name"]!!.jsonPrimitive.content.substringAfterLast('/'), f(d, "v", "integerValue")?.toLongOrNull() ?: return null, f(d, "k", "stringValue") ?: return null, runCatching { Base64.getDecoder().decode(f(d, "c", "bytesValue")!!) }.getOrNull() ?: return null, f(d, "t", "timestampValue") ?: return null) }

    /** The mark is the server's time of the last record. Each call starts a little earlier, since writes can become visible out of order. */
    override fun since(mark: String?, limit: Int): Pair<List<Sealed>, String?> {
        val (time, last) = mark?.split('|')?.let { it[0] to it.getOrNull(1).orEmpty() } ?: ("1970-01-01T00:00:00Z" to "")
        val q = buildJsonObject { putJsonObject("structuredQuery") {
            putJsonArray("from") { addJsonObject { put("collectionId", "r") } }; put("limit", limit)
            putJsonArray("orderBy") { addJsonObject { putJsonObject("field") { put("fieldPath", "t") }; put("direction", "ASCENDING") }; addJsonObject { putJsonObject("field") { put("fieldPath", "__name__") }; put("direction", "ASCENDING") } }
            putJsonObject("startAt") { putJsonArray("values") { addJsonObject { put("timestampValue", time) }; if (last.isNotEmpty()) addJsonObject { put("referenceValue", "${cloud.root}/$home/r/$last") } }; put("before", last.isEmpty()) }
        } }
        val l = call("POST", "/$home:runQuery", q.toString()).jsonArray.mapNotNull { it.jsonObject["document"]?.jsonObject }.mapNotNull { sealed(it) }
        val end = l.lastOrNull() ?: return l to mark?.let { it.substringBefore('|') }
        // While pages are full, go on exactly behind the last one. At the end, step back two minutes for the next time.
        return l to if (l.size >= limit) "${end.time}|${end.id}" else java.time.Instant.parse(end.time).minusSeconds(120).toString()
    }
    private fun write(path: String, fields: JsonObject, must: JsonObject?, time: Boolean = true) = buildJsonObject { putJsonArray("writes") { addJsonObject { putJsonObject("update") { put("name", "${cloud.root}/$path"); put("fields", fields) }; if (must != null) put("currentDocument", must); if (time) putJsonArray("updateTransforms") { addJsonObject { put("fieldPath", "t"); put("setToServerValue", "REQUEST_TIME") } } } } }
    /** The database's own rules demand that a version grows by exactly one, so two phones can never both succeed. */
    override fun put(id: String, expected: Long, key: String, data: ByteArray): Boolean {
        val must = buildJsonObject { put("exists", expected > 0) }
        return try { call("POST", ":commit", write("$home/r/$id", buildJsonObject { put("v", long(expected + 1)); put("k", str(key)); put("c", bytes(data)) }, must).toString()); true }
        catch (e: Refused) { when { e.status == 409 || e.code in setOf("ALREADY_EXISTS", "FAILED_PRECONDITION", "ABORTED", "NOT_FOUND") -> false; e.status == 403 -> { val g = get(id); if ((g?.version ?: 0) != expected) false else throw e }; else -> throw e } }
    }
    override fun get(id: String): Sealed? = try { sealed(call("GET", "/$home/r/$id").jsonObject) } catch (e: Refused) { if (e.status == 404) null else throw e }

    fun ring(): ByteArray? = ringAt()?.first
    /** The wrapped keys and the moment they were written. */
    fun ringAt(): Pair<ByteArray, String>? = try { val o = call("GET", "/$home/k/ring").jsonObject; f(o, "w", "bytesValue")?.let { Base64.getDecoder().decode(it) to o["updateTime"]!!.jsonPrimitive.content } } catch (e: Refused) { if (e.status == 404) null else throw e }
    /** [at] null: only if there is none yet. Otherwise only if nobody has written since then. So phones cannot overwrite each other's keys. */
    fun putRing(w: ByteArray, at: String?): Boolean = try { call("POST", ":commit", write("$home/k/ring", buildJsonObject { put("w", bytes(w)) }, buildJsonObject { if (at == null) put("exists", false) else put("updateTime", at) }).toString()); true } catch (e: Refused) { if (e.status == 409 || e.code in setOf("ALREADY_EXISTS", "FAILED_PRECONDITION", "ABORTED")) false else throw e }

    /** This phone has the keys and joins, or joins again. */
    fun join(id: String, name: String) { call("POST", ":commit", write("$home/d/$id", buildJsonObject { put("n", str(name)); put("x", buildJsonObject { put("booleanValue", false) }) }, null).toString()) }
    /** Only a sign of life. It never undoes a sign-out that came from another phone, and never brings back a removed account. */
    fun hello(id: String, name: String) { val w = write("$home/d/$id", buildJsonObject { put("n", str(name)) }, buildJsonObject { put("exists", true) }); val one = JsonObject(w["writes"]!!.jsonArray[0].jsonObject + ("updateMask" to buildJsonObject { putJsonArray("fieldPaths") { add("n") } })); call("POST", ":commit", buildJsonObject { putJsonArray("writes") { add(one) } }.toString()) }
    fun devices(): List<Device> = (call("GET", "/$home/d?pageSize=50").jsonObject["documents"]?.jsonArray ?: JsonArray(emptyList())).map { it.jsonObject }.map { Device(it["name"]!!.jsonPrimitive.content.substringAfterLast('/'), f(it, "n", "stringValue").orEmpty(), f(it, "t", "timestampValue")?.let { t -> java.time.Instant.parse(t).toEpochMilli() } ?: 0, f(it, "x", "booleanValue") == "true") }
    fun signOut(d: Device) { call("POST", ":commit", write("$home/d/${d.id}", buildJsonObject { put("n", str(d.name)); put("x", buildJsonObject { put("booleanValue", true) }) }, null).toString()) }
    fun forget(id: String) { call("DELETE", "/$home/d/$id") }
    /** Everything of this person online. Can be called again after an interruption. */
    fun wipe(progress: (Int) -> Unit = {}) {
        var n = 0; fun all(c: String) { while (true) {
            val l = call("GET", "/$home/$c?pageSize=200&mask.fieldPaths=v").jsonObject["documents"]?.jsonArray?.map { it.jsonObject["name"]!!.jsonPrimitive.content } ?: break; if (l.isEmpty()) break
            call("POST", ":commit", buildJsonObject { putJsonArray("writes") { l.forEach { addJsonObject { put("delete", it) } } } }.toString()); n += l.size; progress(n) } }
        all("r"); all("d")
        // Last, so that an interrupted deletion can still be continued. The rules only open this one place, not the list around it.
        call("DELETE", "/$home/k/ring")
        // Without the ring the rules let no phone write any more; whatever slipped in before is removed now.
        all("r"); all("d")
    }
}
