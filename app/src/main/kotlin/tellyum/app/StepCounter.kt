package tellyum.app

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.*
import android.content.pm.PackageManager
import android.hardware.*
import android.os.*
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.*
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import tellyum.app.ai.Card
import tellyum.core.*
import java.time.*
import java.util.concurrent.TimeUnit

/** What the step counter of a phone says. [count] since the phone started, [last]: when the last step was, on the clock since that start; 0 when it does not say. */
class Counted(val count: Long, val last: Long = 0)
/** The step counter of the phone. Tests put their own here, for a virtual phone has none. */
interface StepSource {
    val there: Boolean
    fun allowed(): Boolean
    /** The count now and at every further step, as long as somebody listens. */ fun counts(): Flow<Counted>
    /** The same for as long as the app lives, brought in bundles of up to ten minutes, so that it wakes nothing. */ fun hold(): Flow<Counted> = counts()
    fun up(): Long = SystemClock.elapsedRealtime()
    fun boot(): Int
    fun now(): Long = System.currentTimeMillis()
}

/** The chip counts by itself, also while the app is closed: this only asks it for the number. No location, no Google. */
class PhoneSteps(private val c: Context) : StepSource {
    private val all = c.getSystemService(SensorManager::class.java); private val chip: Sensor? by lazy { all?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) }
    override val there get() = chip != null
    /** Android 9 has no such permission. */
    override fun allowed() = Build.VERSION.SDK_INT < 29 || ContextCompat.checkSelfPermission(c, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    override fun boot() = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, 0)
    override fun counts() = hear(0)
    override fun hold() = hear(600_000_000)
    private fun hear(late: Int): Flow<Counted> = callbackFlow {
        val hears = object : SensorEventListener { override fun onSensorChanged(e: SensorEvent) { trySend(Counted(e.values[0].toLong(), e.timestamp / 1_000_000)) }
            override fun onAccuracyChanged(s: Sensor?, n: Int) = Unit }
        val on = chip?.let { s -> runCatching { all!!.registerListener(hears, s, SensorManager.SENSOR_DELAY_NORMAL, late, Handler(Looper.getMainLooper())) }.getOrDefault(false) } == true
        if (!on) close(); awaitClose { all?.unregisterListener(hears) } }.conflate()
}

/**
 * Looks at the step counter now and then: just after each quarter of an hour with an alarm that wakes no sleeping phone, when the app is opened or left, after a restart, and when the clock
 * or the place changes. While the app happens to live, it also stays registered with the chip, which reports in bundles. No service holds it alive. What lies between two looks is not lost, for the chip goes on counting. Taken over from this owner's messenger, where it is proven.
 */
class StepCounter(private val a: App, var source: StepSource = PhoneSteps(a)) {
    private val turn = Mutex(); private val store get() = a.store; private var kept = 0L
    /** What this phone counted, up to the last look. */ val state = MutableStateFlow(Counter())
    /** How many screens show the number: it follows every step while there is one. */ val watched = MutableStateFlow(0); private val again = MutableStateFlow(0); /** As it was when a screen opened: allowed again in Android's settings, the listening goes on. */ private val free = MutableStateFlow(false); /** Just turned on: the page asks for the body shape. */ var askShape = false
    val on get() = state.value.on
    /** Counts one person's steps on this phone; each phone has a record of its own. */ fun id(day: Int) = Walking.id(day, store.device)
    private fun day() = Instant.ofEpochMilli(source.now()).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay().toInt()

    suspend fun start() {
        state.value = withContext(Dispatchers.IO) { runCatching { store.get(KEY)?.let { json.decodeFromString(Counter.serializer(), it) } }.getOrNull() } ?: Counter()
        // All data were deleted: counting ends with them.
        a.scope.launch { store.watch(KEY).collect { if (it == null && on) turn.withLock { if (withContext(Dispatchers.IO) { store.get(KEY) } == null) { state.value = Counter(); quiet() } } } }
        a.scope.launch { ProcessLifecycleOwner.get().repeatOnLifecycle(Lifecycle.State.STARTED) { free.value = source.allowed(); try { combine(state.map { it.on }.distinctUntilChanged(), watched.map { it > 0 }.distinctUntilChanged(), again) { o, w, _ -> o to w }.collectLatest { (o, w) -> if (o && w) follow() else if (o) look() } } finally { a.scope.launch { look(true) } } } }
        // Android wants a listener to stay for as long as steps are to be counted; some chips rest without one.
        a.scope.launch { combine(state.map { it.on }.distinctUntilChanged(), again, free) { o, _, _ -> o }.collectLatest { if (it && source.there && source.allowed()) source.hold().collect(::hear) } }
        if (on) rings()
    }
    private suspend fun ask(): Counted? = if (!source.there || !source.allowed()) null else withTimeoutOrNull(3000) { source.counts().firstOrNull() }
    private fun Counted.look() = source.up().let { up -> StepLook(count, up, source.now(), source.boot(), ZoneId.systemDefault().id, last.takeIf { it in 1..up } ?: 0) }
    private fun text() = json.encodeToString(Counter.serializer(), state.value)
    /** Turned on or off by the person. */ private suspend fun keep() = withContext(Dispatchers.IO) { store.set(KEY, text()); kept = SystemClock.elapsedRealtime() }
    /** Counting goes on, unless all data were deleted at this very moment: then it ends, and not one step comes back. */
    private suspend fun goOn(c: Counter = state.value, l: List<Pair<String, Body>> = emptyList()) { state.value = c; if (store.goOn(KEY, text(), l)) kept = SystemClock.elapsedRealtime() else { state.value = Counter(); quiet() } }

    /** [save]: the diary gets it now and not within the hour. A phone that gives no number in the background loses nothing: the next look has it all. */
    suspend fun look(save: Boolean = false) = turn.withLock { if (on) { if (source.there && !source.allowed()) goOn(state.value.blind()) else ask()?.let { take(it); goOn() }; diary(save) } }
    /** What this phone wrote for today goes on, also when the clock was set back into a day that was over. */
    private suspend fun ready() { val t = day(); val c = state.value; if (t !in c.days) (store.one(id(t))?.body as? Steps)?.let(Hours::of)?.let { state.value = c.copy(days = c.days + (t to it)) } }
    private suspend fun take(x: Counted) { ready(); state.value = state.value.note(x.look()) }
    private suspend fun follow() { if (source.there && source.allowed()) source.counts().collect { hear(it); delay(2000) } }
    private suspend fun hear(x: Counted) = turn.withLock { if (on && source.allowed()) { take(x); if (SystemClock.elapsedRealtime() - kept > 60_000) { goOn(); diary(false) } } }

    /** The diary is written once an hour, when the app is left, and when a day is over, not at every step. */
    private suspend fun diary(now: Boolean) {
        val c = state.value; val t = day(); val at = source.now(); if (c.fresh.isEmpty() || !now && c.fresh.all { it == t } && at - c.wrote in 0 until 3_600_000) return
        val w = Walking.walker(store.profile.value, kg()); val new = c.fresh.filter { it in 0..t + 1 }.sorted().mapNotNull { d -> val h = c.days[d] ?: return@mapNotNull null; val r = Walking.record(d, h, goal(d), w, store.profile.value.moves); val old = store.one(id(d))?.body as? Steps
            // Never fewer than were already there: a clock that was set back begins no day anew. And a quiet hour is no news.
            if (old != null && (old.count > r.count || d == t && old.copy(hours = null) == r.copy(hours = null))) null else id(d) to r }
        goOn(c.written(t, at), new)
    }

    /** The person has turned it on, and Android allows it. What was walked before is not known; what this phone already counted today goes on. */
    suspend fun begin() { turn.withLock { ready(); state.value = state.value.blind().copy(on = true, look = ask()?.look()); keep() }; again.value++; rings() }
    suspend fun end() { look(true); turn.withLock { state.value = Counter(); keep() }; quiet() }
    private fun rings() { next(); WorkManager.getInstance(a).enqueueUniquePeriodicWork(KEY, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<StepWork>(3, TimeUnit.HOURS).build()) }
    private fun quiet() { a.getSystemService(AlarmManager::class.java).cancel(ring()); WorkManager.getInstance(a).cancelUniqueWork(KEY) }
    private fun ring() = PendingIntent.getBroadcast(a, 7, Intent(a, StepAlarm::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    /** The next look, just after the quarter of an hour, so that its steps are its own. The alarm waits until something else wakes the phone. */
    fun next() { val wait = QUARTER - System.currentTimeMillis() % QUARTER + 2000; runCatching { a.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + wait, ring()) } }

    // ---------- what the screens and the chat are told
    fun kg() = store.weights.value.lastOrNull()?.second?.kg
    private suspend fun steps(from: Int, to: Int) = store.list(from, to, "steps").map { it.body as Steps }
    /** The goal of a day, from the person or from the weeks before it. */
    suspend fun goal(day: Int) = Walking.goal(store.profile.value, date(day).year, day, Walking.days(steps(day - 40, day - 1)).values)
    /** The records of all phones, with the newest number of this one. */
    fun live(l: List<Steps>, day: Int, goal: Int, c: Counter = state.value): List<Steps> { val h = c.days[day] ?: return l; val r = Walking.record(day, h, goal, Walking.walker(store.profile.value, kg()), store.profile.value.moves); /* Of equal ones the first speaks: today as the body is now, an old day as it was written. */ return if (day == day()) listOf(r) + l else l + r }
    suspend fun foot(day: Int): OnFoot? = Walking.day(live(steps(day, day), day, goal(day)), store.list(day, day, "activity").map { it.body as Activity }, store.profile.value, kg())?.let { if (day == day()) it.copy(goal = goal(day)) else it }

    /** Answers questions about walking. Null: it was about something else. */
    suspend fun answer(text: String): String? {
        val q = StepWish.of(text) ?: return null; val t = today(); val from = t - q.from; val to = t - q.to; val one = from == to; /* A nought that nobody measured is no number to tell. */ val deaf = on && source.there && !source.allowed() && q.to == 0
        if (q.what == StepWish.What.TOLD) { if (on && source.there && source.allowed()) { look(); return tr("Your phone counts your steps by itself: ${num(foot(t)?.steps ?: 0)} so far today. So I add nothing twice.", "மொபைலே அடிகளை எண்ணுகிறது: இன்று இதுவரை ${num(foot(t)?.steps ?: 0)}. அதனால் இருமுறை சேர்க்க மாட்டேன்.") }
            val w = Walking.walker(store.profile.value, kg()); val n = q.told!!; val min = (n / Walking.EASY).toInt().coerceIn(1, 1440); val km = Math.round(Walking.metres(n, min * 60, w) / 10) / 100.0
            a.companion.cards.value = listOf(Card.MoveCard(Activity(to, System.currentTimeMillis(), "walk", min, km, kcal = if (w.guess) null else Walking.kcal(n, min * 60, w).toInt()))); return tr("${num(n)} steps, about $min minutes and ${num(km, 1)} km. Shall I log it as a walk?", "${num(n)} அடிகள், சுமார் $min நிமிடம், ${num(km, 1)} கி.மீ. நடையாகப் பதிவு செய்யட்டுமா?") }
        if (q.what == StepWish.What.GOAL) { val n = q.told; if (n != null) { store.put(store.profile.value.copy(stepGoal = n), PROFILE); return tr("Your step goal is ${num(n)} from now on.", "இனி உங்கள் இலக்கு ${num(n)} அடிகள்.") }; val g = goal(t); return tr("Your step goal is ${num(g)}", "உங்கள் இலக்கு ${num(g)} அடிகள்") + (foot(t)?.takeIf { it.counted && !(deaf && it.steps == 0) }?.let { tr(", and you have ${num(it.steps)} today.", ", இன்று ${num(it.steps)}.") } ?: ".") }
        look(); val feet = (from..to).mapNotNull { d -> foot(d)?.let { d to it } }
        if (feet.isEmpty() || deaf && feet.all { it.second.steps == 0 && it.second.kcal == 0 }) return if (!source.there) tr("This phone has no step counter. Tell me about a walk, like “I walked 30 minutes”.", "இந்த மொபைலில் அடி எண்ணி இல்லை. “30 நிமிடம் நடந்தேன்” என்று சொல்லுங்கள்.") else if (!on) tr("I am not counting your steps yet. You can turn it on under You, Steps.", "இன்னும் அடிகளை எண்ணவில்லை. நீங்கள் > அடிகள் பக்கத்தில் தொடங்கலாம்.") else if (!source.allowed()) tr("Android does not let me count your steps right now. You can allow it under You, Steps.", "அடிகளை எண்ண Android இப்போது அனுமதிக்கவில்லை. நீங்கள் > அடிகள் பக்கத்தில் அனுமதிக்கலாம்.") else tr("No steps are known for that time.", "அந்தக் காலத்துக்கு அடிகள் தெரியவில்லை.")
        val n = feet.sumOf { it.second.steps }; val kcal = feet.sumOf { it.second.kcal }; val km = feet.sumOf { it.second.km }; val span = if (one) dayName(to) else if (q.to > 0) tr("The week before", "அதற்கு முந்தைய வாரம்") else tr("The last ${q.from + 1} days", "கடந்த ${q.from + 1} நாட்கள்"); val counted = feet.any { it.second.counted }
        val a1 = if (one) "" else tr(", ${num(n / feet.size)} a day", ", ஒரு நாளுக்கு ${num(n / feet.size)}")
        val said = when (q.what) {
            StepWish.What.ENERGY -> tr("$span: walking took about ${num(kcal)} kcal beyond resting" + (if (counted) ", from ${num(n)} steps." else ", from the walks you logged.") + " An estimate.", "$span: நடந்ததில் ஓய்வை விடச் சுமார் ${num(kcal)} கலோரி" + (if (counted) " (${num(n)} அடிகள்)" else "") + ". இது தோராயம்.")
            StepWish.What.WAY -> tr("$span: about ${num(km, 1)} km on foot" + (if (counted) ", ${num(n)} steps." else "."), "$span: சுமார் ${num(km, 1)} கி.மீ நடை" + (if (counted) ", ${num(n)} அடிகள்." else "."))
            StepWish.What.BALANCE -> { val eaten = store.list(from, to, "meal").filter { r -> feet.any { it.first == r.body.day } }.sumOf { (it.body as Meal).total[Nutrient.KCAL] }; val x = store.targetOn(t)?.takeIf { one }?.let { it.kcal + feet[0].second.room - eaten }; tr("$span: ${num(eaten)} kcal eaten, about ${num(kcal)} walked off, leaves ${num(eaten - kcal)}." + (x?.let { if (it >= 0) " There is room for ${num(it)} more." else " That is ${num(-it)} over your goal." } ?: ""), "$span: சாப்பிட்டது ${num(eaten)} கலோரி, நடந்தது சுமார் ${num(kcal)}, மீதி ${num(eaten - kcal)}." + (x?.takeIf { it >= 0 }?.let { " இன்னும் ${num(it)} சாப்பிடலாம்." } ?: "")) }
            else -> if (!counted) tr("$span: no steps were counted, only the walks you logged, ${feet.sumOf { it.second.minutes }} minutes.", "$span: அடிகள் எண்ணப்படவில்லை; நீங்கள் பதிவு செய்த நடை ${feet.sumOf { it.second.minutes }} நிமிடம்.") else tr("$span: ${num(n)} steps$a1, about ${num(km, 1)} km.", "$span: ${num(n)} அடிகள்$a1, சுமார் ${num(km, 1)} கி.மீ.") + (if (one && q.to == 0) feet[0].second.goal?.let { g -> if (n >= g) tr(" Your goal of ${num(g)} is reached.", " இலக்கு ${num(g)} எட்டியாச்சு.") else tr(" ${num(g - n)} to your goal.", " இலக்குக்கு இன்னும் ${num(g - n)}.") } ?: "" else "") }
        return if (deaf) said + tr(" Android does not let me count right now, so newer steps are missing.", " இப்போது எண்ண Android அனுமதிக்கவில்லை; அதனால் புதிய அடிகள் இதில் இல்லை.") else said
    }
    private companion object { const val KEY = "steps"; const val QUARTER = 900_000L }
}

/** A quarter of an hour is over. */
class StepAlarm : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { val p = goAsync(); val a = c.applicationContext as App; a.scope.launch { try { withTimeoutOrNull(9000) { a.started.first { it }; if (a.steps.on) { a.steps.next(); a.steps.look() } } } finally { p.finish() } } } }
/** The second leg, for phones that throw alarms away. */
class StepWork(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) { override suspend fun doWork(): Result { val a = applicationContext as App; withTimeoutOrNull(20_000) { a.started.first { it }; if (a.steps.on) { a.steps.next(); a.steps.look() } }; return Result.success() } }
