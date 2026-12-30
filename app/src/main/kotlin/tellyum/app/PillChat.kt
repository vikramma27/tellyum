package tellyum.app

import kotlinx.coroutines.flow.first
import tellyum.core.*
import java.time.ZonedDateTime

/** Medicines in the conversation. Answers from what is written down, and never what to take. */
class PillChat(private val a: App) {
    private var waiting: Pair<Long, List<Pill>>? = null
    private fun line(p: Pill) = p.name + (if (p.dose.isEmpty()) "" else ", ${p.dose}") + ": " + pillWhen(p).replaceFirstChar { it.lowercase() }

    suspend fun answer(text: String, origin: Origin): String? { val own = a.store.pills.value; val t = today(); val old = waiting?.takeIf { System.currentTimeMillis() - it.first < 5 * 60_000 }?.second; waiting = null
        if (old != null && a.companion.cards.value.isEmpty()) {
            if (old.all { it.times.isNotEmpty() }) when (a.companion.parser().read(text).firstOrNull()) { Act.Yes -> { savePills(a, old.map { newId() to it }); return tr("Done. I will remind you, and you can tick it off under Medicines.", "சேர்த்துவிட்டேன். நேரத்தில் நினைவூட்டுவேன்.") + if (a.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) "" else " " + tr("Android still has to allow notifications: open You, Reminders.", "அறிவிப்புகளுக்கு அனுமதி தேவை: நீங்கள், நினைவூட்டல்கள்.") }; Act.No -> return tr("All right, nothing was added.", "சரி, எதுவும் சேர்க்கவில்லை."); else -> {} }
            else { val x = PillTalk.pills(old[0].name + " " + text, t)?.pills?.singleOrNull(); if (x != null && x.times.isNotEmpty() && x.name.equals(old[0].name, true)) return offer(listOf(old[0].copy(times = x.times, days = if (x.days != 127) x.days else old[0].days))) } }
        return when (val w = PillTalk.read(text, own, t)) { null -> null
            PillWish.Doctor -> tr("That is a question for your doctor or pharmacist; I only remind and keep the ticks. The leaflet also says what to do about a missed tablet.", "இதை மருத்துவரிடம் அல்லது மருந்தாளரிடம் கேளுங்கள். நான் நினைவூட்டிக் குறிக்க மட்டுமே முடியும்.")
            is PillWish.Add -> if (w.odd) tr("I can only count by weekdays so far. Please open Medicines and pick the days.", "இப்போதைக்கு வார நாட்களால் மட்டுமே நினைவூட்ட முடியும். மருந்துகள் பக்கத்தில் நாட்களைத் தேர்ந்தெடுக்கவும்.") else offer(w.pills)
            is PillWish.Show -> { val l = duesOn(a, t + w.daysAhead); if (own.isEmpty()) tr("You have not told me about any medicine yet. Say it like “BP tablet after breakfast”.", "இன்னும் எந்த மருந்தும் சொல்லவில்லை. “BP மாத்திரை காலை உணவுக்குப் பின்” என்று சொல்லுங்கள்.") else if (l.isEmpty()) tr("${dayName(t + w.daysAhead)}: no medicine.", "${dayName(t + w.daysAhead)}: மருந்து இல்லை.") else "${dayName(t + w.daysAhead)}:\n" + l.map { (d, m) -> "${tellyum.app.ui.clockOf(m)}, ${d.pill.name}" + (state(d)?.let { ", $it" } ?: "") }.joinToString("\n") }
            is PillWish.Ask -> { val d = t - w.daysAgo; val l = pick(w.ids, w.meal, d); if (own.isEmpty()) return tr("You have not told me about any medicine yet, so I cannot know.", "இன்னும் எந்த மருந்தும் சொல்லவில்லை, அதனால் தெரியாது."); if (l.isEmpty()) tr("${dayName(d)}: nothing was due.", "${dayName(d)}: எதுவும் இல்லை.") else "${dayName(d)}: " + l.map { (x, _) -> "${x.pill.name}, " + (state(x) ?: tr("no tick, so I do not know", "குறிக்கவில்லை, அதனால் தெரியாது")) }.joinToString("; ") + "." }
            is PillWish.Tell -> tell(w, own, t) } }

    private fun offer(l: List<Pill>): String { waiting = System.currentTimeMillis() to l; l.firstOrNull { it.times.isEmpty() }?.let { p -> waiting = System.currentTimeMillis() to listOf(p); return tr("When do you take ${p.name}? For example “after breakfast” or “at 9 pm”.", "${p.name} எப்போது? உதாரணம்: “காலை உணவுக்குப் பின்”, “இரவு 9 மணிக்கு”.") }; return l.joinToString("\n", transform = ::line) + "\n" + tr("Shall I add it and remind you?", "சேர்த்து நினைவூட்டட்டுமா?") }
    private suspend fun state(d: Due): String? { val x = Nudges.answer(a.store.list(d.day, d.day, "dose").map { it.body as Dose }, d.id, d.day, d.time.key) ?: return null; return if (x.taken) tr("taken", "எடுத்தது") else tr("missed", "விட்டுப்போனது") }
    private suspend fun pick(ids: List<String>, meal: MealType?, day: Int) = duesOn(a, day).filter { (d, _) -> (ids.isEmpty() || d.id in ids) && (meal == null || d.time.meal == meal) }

    private suspend fun tell(w: PillWish.Tell, own: List<Pair<String, Pill>>, t: Int): String? { if (w.rest.isNotEmpty() && w.ids.isEmpty() && a.foods.value.let { f -> w.rest.split(' ').any { f.exact(it) != null } }) return null
        if (own.isEmpty()) return tr("I have no medicine written down yet. Say for example “BP tablet after breakfast”, and I will remind you and keep the ticks.", "இன்னும் மருந்து எதுவும் எழுதவில்லை. “BP மாத்திரை காலை உணவுக்குப் பின்” என்று சொல்லுங்கள்.")
        if (w.rest.isNotEmpty() && w.ids.isEmpty()) return tr("I do not have “${w.rest}” among your medicines, so nothing was noted. You can add it under Medicines.", "“${w.rest}” உங்கள் மருந்துகளில் இல்லை; எதுவும் குறிக்கவில்லை.")
        val day = t - w.daysAgo; val now = java.time.LocalTime.now().let { it.hour * 60 + it.minute }; val open = pick(w.ids, w.meal, day).filter { (d, _) -> state(d).let { it == null || it != if (w.taken) tr("taken", "எடுத்தது") else tr("missed", "விட்டுப்போனது") } }
        if (open.isEmpty()) return if (pick(w.ids, w.meal, day).isEmpty()) tr("Nothing like that was due then, so nothing was noted.", "அப்படி எதுவும் அப்போது இல்லை; எதுவும் குறிக்கவில்லை.") else tr("That is noted already.", "ஏற்கனவே குறித்துள்ளேன்.")
        // "I took my tablet" means the one of this moment, not the one of tonight.
        val l = if (w.meal != null) open else { val due = open.filter { (_, m) -> day < t || m <= now + 90 }.ifEmpty { if (w.ids.isNotEmpty()) open.take(1) else emptyList() }; val last = due.maxOfOrNull { it.second }; if (day < t && due.map { it.second }.distinct().size > 1) return tr("Which one? ", "எது? ") + due.joinToString("; ") { (d, _) -> "${d.pill.name}, ${NudgeWords.time(d.time).lowercase()}" } + "."; due.filter { it.second >= last!! - 45 } }
        if (l.isEmpty()) return tr("Nothing is due yet, so nothing was noted.", "இன்னும் நேரம் ஆகவில்லை; எதுவும் குறிக்கவில்லை."); for ((d, _) in l) Reminders.dose(a, d.id, day, d.time.key, w.taken); val names = l.joinToString(", ") { it.first.pill.name }; val on = if (day == t) "" else dayName(day) + ": "
        return on + if (w.taken) tr("$names, taken. Noted.", "$names எடுத்தது குறிக்கப்பட்டது.") else tr("Noted that $names was missed. That happens. What to do about it, your doctor or the leaflet can tell.", "$names விட்டுப்போனது குறிக்கப்பட்டது. பரவாயில்லை. என்ன செய்வது என்று மருத்துவர் சொல்வார்.") }
}

/** "After breakfast, 9:00 pm · Mon, Fri". */
fun pillWhen(p: Pill): String = (if (p.times.isEmpty()) tr("no time yet", "நேரம் இல்லை") else p.times.joinToString(", ") { NudgeWords.time(it).let { s -> if (it == p.times[0]) s else s.replaceFirstChar { c -> c.lowercase() } } }) + when (p.days) { 0 -> /* Not chosen yet. */ ""; 127 -> tr(", every day", ", தினமும்"); 31 -> tr(", Monday to Friday", ", திங்கள் முதல் வெள்ளி"); else -> ", " + (0..6).filter { p.days shr it and 1 == 1 }.joinToString(", ") { Reminders.dayOf(1 shl it, true) } }
/** The medicines of a day with the minute they are due. */
suspend fun duesOn(a: App, day: Int): List<Pair<Due, Int>> { val s = a.store; val plans = s.list(day, day, "plan").map { it.id to it.body as Plan }; val menu = DayMenu.of(day, s.diets.value, plans, s.fates.value.map { it.second }); val r = s.prefs.value.reminders; return Nudges.day(s.pills.value, day, menu, r).map { it to Nudges.minute(it.time, menu, r) } }
/** Saves medicines. What was already past today is not announced any more. */
suspend fun savePills(a: App, l: List<Pair<String, Pill>>) { val t = today(); val ms = System.currentTimeMillis(); val now = java.time.LocalTime.now().let { it.hour * 60 + it.minute }; val r = a.store.prefs.value.reminders; val menu = DayMenu.of(t, a.store.diets.value, a.store.list(t, t, "plan").map { it.id to it.body as Plan }, a.store.fates.value.map { it.second }); val own = a.store.pills.value.toMap(); val (past, ahead) = Nudges.day(l, t, menu, r).partition { Nudges.minute(it.time, menu, r) <= now }
    // Only the name or the dose was put right: it stays announced, and is asked about as before.
    val new = past.filter { d -> own[d.id]?.let { p -> Nudges.runs(p, t) && p.times.any { it.key == d.time.key } } != true }; val moved = ahead.filter { d -> own[d.id]?.times?.any { it.key == d.time.key && it.minute != d.time.minute } == true }
    Reminders.change(a) { it.hush(new, ms) }; a.store.putAll(l); Reminders.forget(a, moved.map { it.key }.toSet()); kotlinx.coroutines.withTimeoutOrNull(3000) { a.store.pills.first { p -> l.all { (id, x) -> p.any { it.first == id && it.second == x } } } } }

suspend fun wayAnswer(a: App, text: String): String? = when (val w = WayWish.of(text)) { null -> null
    WayWish.Off -> { Reminders.change(a) { it.copy(off = today()) }; Reminders.look(a); tr("All right, I will not count on you leaving for work today.", "சரி, இன்று வேலைக்குக் கிளம்புவதாக எண்ண மாட்டேன்.") }
    is WayWish.Go -> { Places.change(a) { it.say(w.home, w.minute, w.days, today()) }; Reminders.look(a); val c = tellyum.app.ui.clockOf(w.minute); val d = if (w.days == 31) tr("Monday to Friday", "திங்கள் முதல் வெள்ளி") else (0..6).filter { w.days shr it and 1 == 1 }.joinToString(", ") { Reminders.dayOf(1 shl it) }
        if (w.home) tr("Noted: you leave home at $c, $d. I will speak up shortly before. You can change it under Home and work.", "குறித்தேன்: $d, $c மணிக்கு வீட்டிலிருந்து கிளம்புவீர்கள். சற்று முன் நினைவூட்டுவேன்.") else tr("Noted: you leave work at $c, $d. Half an hour before, I will tell you what tomorrow needs. You can change it under Home and work.", "குறித்தேன்: $d, $c மணிக்கு வேலையிலிருந்து கிளம்புவீர்கள். அரை மணி முன் நாளைய தேவைகளைச் சொல்வேன்.") } }
