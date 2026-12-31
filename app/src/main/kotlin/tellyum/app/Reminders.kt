package tellyum.app

import android.app.*
import android.content.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import tellyum.app.ai.Draft
import tellyum.app.ui.clockOf
import tellyum.app.ui.slotName
import tellyum.core.*
import java.time.*

/** Speaks up at the right moment. [Nudges] decides what and when; here it is put into words, shown, and the next look is planned. */
object Reminders {
    val kinds = listOf("breakfast" to 8 * 60 + 30, "lunch" to 13 * 60 + 15, "dinner" to 20 * 60 + 30, "water" to 16 * 60, "weight" to 7 * 60)
    fun name(k: String) = when (k) { "breakfast" -> mealName(MealType.BREAKFAST); "lunch" -> mealName(MealType.LUNCH); "dinner" -> mealName(MealType.DINNER); "water" -> tr("Water", "தண்ணீர்"); "tomorrow" -> tr("Tomorrow's food", "நாளைய உணவு"); "night" -> tr("Quiet from", "அமைதி நேரம் தொடக்கம்"); "morning" -> tr("Until", "முடிவு"); else -> tr("Weight", "எடை") }
    /** Weekdays are bits, Monday first. */ const val WEDNESDAY = 4
    fun dayOf(days: Int, short: Boolean = false): String = DayOfWeek.of(Integer.numberOfTrailingZeros(days).coerceIn(0, 6) + 1).getDisplayName(if (short) java.time.format.TextStyle.SHORT else java.time.format.TextStyle.FULL, locale)

    private const val PLAIN = "reminders"; private const val PILLS = "medicines"; private const val ID = 7; private const val KEYS = "keys"; private const val LOG = "nudges"
    private val one = Mutex(); private val turn = Mutex(); /** When a message was answered last. */ private val done = HashMap<String, Long>(); /** Two touches closer than this are one. */ private const val TWICE = 900L; private const val WHAT = "what"

    // ---------- looking
    suspend fun log(a: App): NudgeLog = withContext(Dispatchers.IO) { a.store.get(LOG)?.let { runCatching { json.decodeFromString(NudgeLog.serializer(), it) }.getOrNull() } ?: NudgeLog() }
    private suspend fun keep(a: App, l: NudgeLog) = withContext(Dispatchers.IO) { a.store.set(LOG, json.encodeToString(NudgeLog.serializer(), l)) }
    suspend fun change(a: App, f: (NudgeLog) -> NudgeLog) = one.alone { keep(a, f(log(a))) }

    suspend fun world(a: App, now: ZonedDateTime, log: NudgeLog): World { val s = a.store; val t = now.toLocalDate().toEpochDay().toInt(); val plans = s.list(t - 1, t + 8, "plan").map { it.id to it.body as Plan }; val menus = HashMap<Int, List<Planned>>(); val water = s.list(t, t, "water").map { it.body as Water }
        return World(now, { d -> menus.getOrPut(d) { DayMenu.of(d, s.diets.value, plans, s.fates.value.map { it.second }) } }, s.pills.value, s.list(t - 15, t, "dose").map { it.body as Dose }, s.list(t - 1, t, "meal").map { it.body as Meal }, water.sumOf { it.ml }, s.targetOn(t)?.waterMl, water.maxOfOrNull { it.time }, s.list(t, t, "weight").isNotEmpty(), s.prefs.value.reminders, log, Rhythm.ways(Places.track(a), now)) }

    /** Says what is due, takes away what was answered, and plans the next look. Safe to call at any time. */
    suspend fun look(a: App, now: ZonedDateTime = ZonedDateTime.now()) = one.alone { val ms = now.toInstant().toEpochMilli(); val nm = a.getSystemService(NotificationManager::class.java)
        var log = log(a).sane(ms).let { if (it.last == null) it.copy(last = ms) else it }; val w = world(a, now, log)
        nm.activeNotifications.filter { it.id == ID }.forEach { n -> val k = n.notification.extras.getStringArray(KEYS)?.toList(); if (k != null) if (Nudges.settled(w, k)) nm.cancel(n.tag, ID) else if (k.any { it.startsWith("pill/") }) n.notification.extras.getString(WHAT)?.let { old -> val x = Nudges.renew(w, n.tag, k); if (x == null) nm.cancel(n.tag, ID) else if (what(x) != old) show(a, x, w, true) } }
        // What cannot be heard was not said: it waits until messages are allowed again.
        if (nm.areNotificationsEnabled()) for (n in Nudges.look(w).now) if (n.pills.isEmpty() || heard(a)) { show(a, n, w); log = log.said(n.keys, ms) }
        log = log.seen(ms); keep(a, log); wake(a, Nudges.look(world(a, now, log))) }

    /** The medicines of a message, to notice when it is out of date. */
    private fun what(n: Nudge) = n.pills.joinToString("\n") { "${it.key} ${it.pill.name} ${it.pill.dose}" }
    /** Messages are allowed, and those about medicines were not switched off one by one. */
    fun heard(c: Context): Boolean { val nm = c.getSystemService(NotificationManager::class.java); return nm.areNotificationsEnabled() && nm.getNotificationChannel(PILLS)?.importance != NotificationManager.IMPORTANCE_NONE }
    /** The phone was off: its messages are gone, the medicines are not. */
    suspend fun back(a: App, now: ZonedDateTime = ZonedDateTime.now()) { one.alone { keep(a, Nudges.restarted(world(a, now, log(a).sane(now.toInstant().toEpochMilli())))) }; look(a, now) }
    /** These come at another time than they were announced for. */
    suspend fun forget(a: App, keys: Set<String>) { if (keys.isEmpty()) return; change(a) { it.forget(keys) }; val nm = a.getSystemService(NotificationManager::class.java); nm.activeNotifications.filter { it.id == ID && it.notification.extras.getStringArray(KEYS)?.any { k -> Nudges.plain(k) in keys } == true }.forEach { nm.cancel(it.tag, ID) } }

    // ---------- waking up
    private fun alarm(c: Context, k: String) = PendingIntent.getBroadcast(c, k.hashCode(), Intent(c, Alarm::class.java).setAction(k), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun exact(c: Context) = Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    private fun wake(c: Context, n: Nudges.Answer) { val am = c.getSystemService(AlarmManager::class.java); val soon = System.currentTimeMillis() + 1000; val any = n.next?.toEpochMilli()?.coerceAtLeast(soon); val due = n.exact?.toEpochMilli()?.coerceAtLeast(soon)
        if (due == null) am.cancel(alarm(c, "due")) else try { if (exact(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, alarm(c, "due")) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, alarm(c, "due")) } catch (_: SecurityException) { /* Taken away this very moment. */ am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, alarm(c, "due")) }
        if (any == null || any == due) am.cancel(alarm(c, "look")) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, any, alarm(c, "look"))
        // Android drops exact alarms when their permission is taken away. This one stays, and does not wake the phone.
        if (due != null || any != null) am.set(AlarmManager.RTC, System.currentTimeMillis() + 6 * 3_600_000L, alarm(c, "guard")) else am.cancel(alarm(c, "guard")) }

    @OptIn(FlowPreview::class) fun start(a: App) { val s = a.store; a.scope.launch { a.started.first { it }; merge(s.prefs, s.diets, s.pills, s.fates, s.changed).debounce(600).collect { look(a) } } }
    /** Everything is deleted: nothing may speak up any more. */
    suspend fun wipe(a: App) = one.alone { withContext(Dispatchers.IO) { a.store.set(LOG, null) }; a.getSystemService(NotificationManager::class.java).cancelAll(); val am = a.getSystemService(AlarmManager::class.java); listOf("due", "look", "guard").forEach { am.cancel(alarm(a, it)) } }

    // ---------- showing
    fun named(l: List<Reminder>) = l.firstOrNull { it.kind == "names" }?.on != false
    private fun channel(c: Context, pills: Boolean) = (if (pills) PILLS else PLAIN).also { id -> val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(id, if (pills) tr("Medicines", "மருந்துகள்") else tr("Reminders", "நினைவூட்டல்கள்"), if (pills) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT).apply { lockscreenVisibility = Notification.VISIBILITY_PRIVATE }) }
    private fun open(c: Context, k: String) = PendingIntent.getActivity(c, k.hashCode(), Intent(c, Main::class.java).setAction("tellyum.tell.$k").putExtra("tell", k), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun act(c: Context, what: String, tag: String, keys: List<String>) = PendingIntent.getBroadcast(c, 0, Intent(c, Answered::class.java)./* Somebody is waiting: not behind the work of other apps. */ addFlags(Intent.FLAG_RECEIVER_FOREGROUND).setAction(what).setData(Uri.fromParts("nudge", tag, null)).putExtra("tag", tag).putExtra(KEYS, keys.toTypedArray()), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun button(c: Context, s: String, p: PendingIntent) = Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, R.drawable.icon_mono), s, p).build()
    private fun note(c: Context, pills: Boolean, title: String, text: String): Notification.Builder { val ch = channel(c, pills)
        fun plain(t: String, x: String) = Notification.Builder(c, ch).setSmallIcon(R.drawable.icon_mono).setContentTitle(t).setContentText(x).setAutoCancel(true).setOnlyAlertOnce(false)
        // What a locked phone shows to anybody: that there is something, not what.
        val public = plain(tr("A small reminder", "ஒரு சிறு நினைவூட்டல்"), tr("Unlock to see it", "பார்க்கத் திரையைத் திறக்கவும்")).build()
        return plain(title, text.lineSequence().first()).setStyle(Notification.BigTextStyle().bigText(text)).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(public) }

    private fun show(a: App, n: Nudge, w: World, /** Only put right, so without a sound. */ quiet: Boolean = false) { val foods = a.foods.value; val s = a.store; val pills = n.pills; val eat = n.eat; val tomorrow = n.parts.filterIsInstance<Part.Tomorrow>().firstOrNull()
        val have = s.grocery.value.filter { it.second.done }.mapNotNull { it.second.foodId }.toSet(); val buy = tomorrow?.let { x -> Nudges.stock(x.meals, foods, s.recipes.value.toMap(), have).map { g -> (if (tamil && g.ta.isNotEmpty()) g.ta else g.name).let { name -> Nudges.pieces(g, foods)?.let { k -> if (k == 1) tr("1 egg", "1 முட்டை") else tr("$k eggs", "$k முட்டை") } ?: name.substringBefore(',').substringBefore(" (").replaceFirstChar { it.lowercase() } } }.distinct() }.orEmpty()
        val (title, text) = NudgeWords.of(n, w, foods, buy, named(w.reminders)); val medicine = pills.isNotEmpty() || n.leave?.carry?.isNotEmpty() == true
        val page = when { pills.isNotEmpty() || n.leave != null -> "pills"; eat != null -> "diet"; tomorrow != null -> "tomorrow"; else -> (n.parts.first() as? Part.Note)?.kind ?: "tell" }; val b = note(a, medicine, title, text).setContentIntent(open(a, page)).setCategory(Notification.CATEGORY_REMINDER)
        val keys = pills.map { it.key }; val actions = ArrayList<Notification.Action>()
        if (pills.isNotEmpty()) { actions += button(a, if (pills.size > 1) tr("All taken", "எல்லாம் எடுத்தேன்") else tr("Taken", "எடுத்தேன்"), act(a, "taken", n.tag, keys)); actions += button(a, tr("Later", "பிறகு"), act(a, "later", n.tag, keys)); if (eat == null) actions += button(a, tr("Skip", "இன்று வேண்டாம்"), act(a, "skip", n.tag, keys)) }
        if (eat != null) { val (items, unknown) = DayMenu.items(eat.meal, foods); val sure = items.isNotEmpty() && unknown.isEmpty(); val key = "eat/${eat.day}/${eat.meal.mark}"
            // A dish the list does not know is logged by the person, not guessed by a button.
            actions += button(a, tr("Ate it", "சாப்பிட்டேன்"), if (sure) act(a, "ate", n.tag, listOf(key)) else open(a, "diet")); if (pills.isEmpty()) actions += button(a, tr("Something else", "வேறு"), open(a, "tell")) }
        n.leave?.let { if (pills.isEmpty()) { actions += button(a, tr("Not going today", "இன்று போகவில்லை"), act(a, "home", n.tag, n.keys)) } }
        b.setActions(*actions.take(3).toTypedArray()); b.addExtras(Bundle().apply { putStringArray(KEYS, n.keys.toTypedArray()); putString(WHAT, what(n)) }).setOnlyAlertOnce(quiet); a.getSystemService(NotificationManager::class.java).notify(n.tag, ID, b.build()) }

    /** In the place of the answered message, without a sound: what was noted, and a way back. */
    private fun confirm(a: App, tag: String, text: String, undo: List<String> = emptyList()) { val nm = a.getSystemService(NotificationManager::class.java); if (!nm.areNotificationsEnabled()) return; val b = note(a, false, text, tr("Touch to open Tellyum", "Tellyum-ஐத் திறக்கத் தொடவும்")).setContentIntent(open(a, "home")).setOnlyAlertOnce(true).setTimeoutAfter(20_000); if (undo.isNotEmpty()) b.setActions(button(a, tr("Undo", "திரும்பப் பெறு"), act(a, "undo", tag, undo))); nm.notify(tag, ID, b.build()) }

    // ---------- answers
    /** One answer for one medicine at one time; two phones write the same record. */
    fun doseId(pill: String, day: Int, at: String) = "dose:$pill:$day:${at.replace('/', '.')}"
    /** Null takes the answer back. */
    suspend fun dose(a: App, pill: String, day: Int, at: String, taken: Boolean?) { val id = doseId(pill, day, at); if (taken == null) a.store.delete(id) else a.store.put(Dose(day, System.currentTimeMillis(), pill, at, taken), id) }

    /** One answer after the other. After "Taken" the button "Undo" stands in the same place, so the second half of a double touch must not take the tick back. */
    suspend fun answered(a: App, what: String, tag: String, keys: List<String>) { if (turn.alone { (android.os.SystemClock.elapsedRealtime() - (done[tag] ?: -TWICE) >= TWICE).also { new -> if (new) { answer(a, what, tag, keys); done[tag] = android.os.SystemClock.elapsedRealtime() } } }) look(a) }

    private suspend fun answer(a: App, what: String, tag: String, keys: List<String>) { val now = System.currentTimeMillis(); val nm = a.getSystemService(NotificationManager::class.java); val pills = keys.filter { it.startsWith("pill/") }.map { it.split('/') }
        when (what) {
            "taken", "skip" -> { /* Removed while its message was still there. */ if (pills.none { x -> a.store.pills.value.any { it.first == x[1] } }) { nm.cancel(tag, ID); return }; for (x in pills) dose(a, x[1], x[2].toInt(), x.drop(3).joinToString("/"), what == "taken"); confirm(a, tag, if (what == "taken") tr("Noted, taken at ${clock(now)}", "குறித்தேன், ${clock(now)}") else tr("Noted, not today", "குறித்தேன், இன்று இல்லை"), keys) }
            "later" -> { val at = now + Nudges.LATER * 60_000L; change(a) { it.again(keys, at) }; confirm(a, tag, tr("I will ask again at ${clock(at)}", "${clock(at)} மணிக்கு மீண்டும் நினைவூட்டுவேன்")) }
            "home" -> { change(a) { it.copy(off = today()) }; confirm(a, tag, tr("All right, a day at home", "சரி, இன்று வீட்டில்")) }
            "ate" -> { val x = keys.single().split('/'); val day = x[1].toInt(); val id = x.drop(2).joinToString("/"); val w = world(a, ZonedDateTime.now(), NudgeLog()); val p = w.menu(day).firstOrNull { it.mark == id }; val done = p == null || !p.open || Nudges.eaten(p, w.meals.filter { it.day == day }); if (done) nm.cancel(tag, ID) else { val m = a.companion.save(Draft(DayMenu.items(p!!, a.foods.value).first, p.slot.meal, day, Origin.PLAN, plan = p.tag)); confirm(a, tag, tr("Logged: ${slotName(p.slot)}", "பதிவானது: ${slotName(p.slot)}"), listOf("meal/$m")) } }
            "undo" -> { for (x in pills) dose(a, x[1], x[2].toInt(), x.drop(3).joinToString("/"), null); keys.filter { it.startsWith("meal/") }.forEach { a.store.delete(it.removePrefix("meal/")) }; nm.cancel(tag, ID) } } }
}

/** The app's voice in a message: short, warm, never a reproach. */
object NudgeWords {
    /** "breakfast tablet", the way people call it. */
    fun of(t: PillTime) = t.minute?.takeIf { t.meal != MealType.OTHER || it != 1290 }?.let { clockOf(it) } ?: when (t.meal) { MealType.BREAKFAST -> tr("breakfast", "காலை"); MealType.LUNCH -> tr("lunch", "மதிய"); MealType.DINNER -> tr("dinner", "இரவு"); MealType.MORNING_SNACK -> tr("mid-morning", "முற்பகல்"); MealType.EVENING_SNACK -> tr("evening", "மாலை"); MealType.OTHER -> tr("bedtime", "உறங்கும் முன்") }
    fun time(t: PillTime) = t.minute?.let { clockOf(it) } ?: when (t.meal) { MealType.BREAKFAST -> if (t.before) tr("Before breakfast", "காலை உணவுக்கு முன்") else tr("After breakfast", "காலை உணவுக்குப் பின்"); MealType.LUNCH -> if (t.before) tr("Before lunch", "மதிய உணவுக்கு முன்") else tr("After lunch", "மதிய உணவுக்குப் பின்"); MealType.DINNER -> if (t.before) tr("Before dinner", "இரவு உணவுக்கு முன்") else tr("After dinner", "இரவு உணவுக்குப் பின்"); MealType.MORNING_SNACK -> tr("Mid-morning", "முற்பகல்"); MealType.EVENING_SNACK -> tr("In the evening", "மாலையில்"); MealType.OTHER -> tr("At bedtime", "உறங்கும் முன்") }
    private fun and(l: List<String>) = if (l.size < 2) l.joinToString("") else l.dropLast(1).joinToString(", ") + tr(" and ", ", ") + l.last()
    private fun word(l: List<Due>, names: Boolean): String { val s = of(l[0].time); val n = l.size > 1; val x = if (l.map { of(it.time) }.distinct().size > 1) tr("tablets", "மாத்திரைகள்") else tr("$s tablet" + if (n) "s" else "", "$s மாத்திரை" + if (n) "கள்" else ""); return if (names) "$x (${and(l.map { it.pill.name })})" else x }

    private fun missed(l: List<Due>): String? { val d = l.maxByOrNull { it.missed }?.takeIf { it.missed >= 2 } ?: return null; val s = of(d.time); val n = d.missed; val days = if (n == 2) tr("two", "இரண்டு") else num(n)
        return if (n >= 5) tr("There is no tick for your $s tablet for $days days now. If your doctor changed something, you can pause it in Tellyum. Otherwise, please make today the day.", "$days நாட்களாக $s மாத்திரை குறிக்கப்படவில்லை. மருத்துவர் மாற்றியிருந்தால் நிறுத்தி வைக்கலாம். இல்லையென்றால் இன்று மறக்காதீர்கள்.")
        else if (d.told) tr("You missed your $s tablet $days days in a row, so please don't forget it today. I am asking because I care.", "தொடர்ந்து $days நாட்கள் $s மாத்திரை விட்டுப்போனது. இன்று மறக்காதீர்கள். அக்கறையோடு கேட்கிறேன்.") else tr("I have no tick for your $s tablet from the last $days days. Please don't forget it today.", "கடந்த $days நாட்களாக $s மாத்திரை குறிக்கப்படவில்லை. இன்று மறக்காதீர்கள்.") }

    private fun take(p: Part.Take, day: Int, names: Boolean): Pair<String, String> { val l = p.pills; val what = and(l.map { it.pill.name + if (it.pill.dose.isEmpty()) "" else ", ${it.pill.dose}" }); val when0 = l.map { time(it.time) }.distinct().singleOrNull(); val m = missed(l)
        val title = if (p.again) tr("Did you take your ${word(l, false)}?", "${word(l, false)} எடுத்தீர்களா?") else if (names) (when0 ?: tr("Your tablets", "உங்கள் மாத்திரைகள்")) + ": " + and(l.map { it.pill.name }) else (when0 ?: tr("Now", "இப்போது")) + ": " + word(l, false)
        val line = m ?: if (p.again) tr("There is no tick yet. One touch, and it is off your mind.", "இன்னும் குறிக்கவில்லை. ஒரு தொடுதல் போதும்.") else listOf(tr("One touch when you have taken it.", "எடுத்ததும் ஒரு தொடுதல் போதும்."), tr("A small thing that looks after you.", "உங்களைக் காக்கும் ஒரு சின்ன விஷயம்."), tr("I keep the tick, you keep well.", "நான் குறித்துக்கொள்கிறேன், நீங்கள் நலமாக இருங்கள்."))[Math.floorMod(day, 3)]
        return title to (if (names && l.any { it.pill.dose.isNotEmpty() }) "$what. $line" else line) }

    fun meal(p: Planned): String = p.own?.second?.let { o -> o.name.ifEmpty { o.items.joinToString(", ") { "${portion(it.amount, it.unit)} ${it.title()}" } }.ifEmpty { o.note } } ?: p.meal?.text.orEmpty()

    private fun leave(x: Part.Leave, take: List<Due>, now: Int, names: Boolean): Pair<String, String> { val n = x.minute - now; val title = if (n > 1) tr("You are about to leave in $n minutes", "இன்னும் $n நிமிடத்தில் கிளம்புவீர்கள்") else tr("Before you go", "கிளம்பும் முன்"); val a = if (take.isEmpty()) null else missed(take) ?: tr("don't forget your ${word(take, names)}", "${word(take, names)} மறக்காதீர்கள்"); val b = if (x.carry.isEmpty()) null else tr("take the ${word(x.carry, names)} with you", "${word(x.carry, names)} எடுத்துச் செல்லுங்கள்")
        val food = if (x.food.isEmpty()) null else tr("Food for the way: ", "எடுத்துச் செல்லும் உணவு: ") + x.food.joinToString("; ") { "${slotName(it.slot)}, ${meal(it)}" }; val firm = a != null && take.any { it.missed >= 2 }
        val s = if (a != null && b != null) if (firm) "$a ${b.replaceFirstChar { it.uppercase() }}." else tr("$a, and $b.", "$a. $b.") else (a ?: b)?.let { it.trimEnd('.') + "." }; return title to listOfNotNull(s?.replaceFirstChar { it.uppercase() }, food).joinToString("\n") }

    private fun note(k: String) = when (k) { "breakfast" -> tr("How was breakfast?", "காலை உணவு எப்படி இருந்தது?") to tr("Tell me in one sentence.", "ஒரே வாக்கியத்தில் சொல்லுங்கள்."); "lunch" -> tr("Lunch time", "மதிய உணவு நேரம்") to tr("Two idlis or a full meal, it takes ten seconds to note.", "பத்து நொடியில் பதிவு செய்யலாம்."); "dinner" -> tr("Dinner done?", "இரவு உணவு முடிந்ததா?") to tr("Add it and see your whole day.", "சேர்த்து முழு நாளையும் பாருங்கள்."); "water" -> tr("A glass of water?", "ஒரு கிளாஸ் தண்ணீர்?") to tr("A good moment for one.", "இப்போது நல்ல நேரம்."); else -> tr("Weigh in, if you like", "விருப்பமிருந்தால் எடை பாருங்கள்") to tr("Once a week is plenty.", "வாரம் ஒரு முறை போதும்.") }

    /** Title and text of a message. [buy]: what tomorrow needs, in words. */
    fun of(n: Nudge, w: World, foods: Foods, buy: List<String>, names: Boolean = true): Pair<String, String> { val now = w.now.hour * 60 + w.now.minute
        val l = ArrayList<Pair<String, String>>(); n.leave?.let { l += leave(it, n.pills, now, names) }
        for (p in n.parts) when (p) { is Part.Leave -> {}; is Part.Take -> if (n.leave == null) l += take(p, w.today, names)
            is Part.Eat -> l += (slotName(p.meal.slot) + if (p.meal.own != null) tr(", as you planned", ", நீங்கள் திட்டமிட்டது") else tr(", from your plan", ", உங்கள் திட்டத்திலிருந்து")) to meal(p.meal).take(300)
            is Part.Tomorrow -> l += (if (p.out) tr("Before you head home: tomorrow's food", "வீட்டுக்குக் கிளம்பும் முன்: நாளைய உணவு") else tr("Tomorrow's food", "நாளைய உணவு")) to ((if (buy.isEmpty()) "" else tr("Have at home: ", "வீட்டில் இருக்கட்டும்: ") + and(buy) + ".\n") + p.meals.joinToString("\n") { "${slotName(it.slot)}: ${meal(it).take(160)}" })
            is Part.Note -> l += note(p.kind) }
        return l[0].first to (listOf(l[0].second) + l.drop(1).map { (a, b) -> "$a${if (a.last() in "?.!") " " else ": "}$b" }).filter { it.isNotBlank() }.joinToString("\n") }
}

/** Android gives a receiver ten seconds. When they are over it is told that we are done, but the work goes on: a tick that was touched is never dropped halfway. */
private fun BroadcastReceiver.work(c: Context, f: suspend (App) -> Unit) { val p = goAsync(); val a = c.applicationContext as App; val job = a.scope.launch { a.started.first { it }; f(a) }; a.scope.launch { try { withTimeoutOrNull(8000) { job.join() } } finally { p.finish() } } }
class Alarm : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { val k = i.action ?: return; work(c) { a -> if (k == "where") Places.look(a) else Reminders.look(a) } } }
/** A button of a message was touched. */
class Answered : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { val k = i.action ?: return; val tag = i.getStringExtra("tag") ?: return; val keys = i.getStringArrayExtra("keys")?.toList().orEmpty(); work(c) { a -> Reminders.answered(a, k, tag, keys) } } }
/** After a restart, an update, a new time zone, or when exact alarms were allowed: Android has forgotten the alarms. */
class Boot : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { /* Both take the messages away. */ val on = i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED; work(c) { a -> if (on) Reminders.back(a) else Reminders.look(a); Places.plan(a); a.steps.look() } } }
