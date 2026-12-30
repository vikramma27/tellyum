package tellyum.app

import android.app.*
import android.content.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import tellyum.core.*
import java.time.*

/** Friendly, optional, and never about failure. Android may deliver them a few minutes late, which saves battery and needs no special permission. */
object Reminders {
    val kinds = listOf("breakfast" to 8 * 60 + 30, "lunch" to 13 * 60 + 15, "dinner" to 20 * 60 + 30, "water" to 16 * 60, "weight" to 7 * 60)
    fun name(k: String) = when (k) { "breakfast" -> mealName(MealType.BREAKFAST); "lunch" -> mealName(MealType.LUNCH); "dinner" -> mealName(MealType.DINNER); "water" -> tr("Water", "தண்ணீர்"); else -> tr("Weight", "எடை") }
    /** Weekdays are bits, Monday first. */ const val WEDNESDAY = 4
    fun dayOf(days: Int, short: Boolean = false): String = DayOfWeek.of(Integer.numberOfTrailingZeros(days).coerceIn(0, 6) + 1).getDisplayName(if (short) java.time.format.TextStyle.SHORT else java.time.format.TextStyle.FULL, locale)
    fun words(k: String) = when (k) { "breakfast" -> tr("How was breakfast?", "காலை உணவு எப்படி இருந்தது?") to tr("Tell me in one sentence.", "ஒரே வாக்கியத்தில் சொல்லுங்கள்."); "lunch" -> tr("Lunch time", "மதிய உணவு நேரம்") to tr("Two idlis or a full meal, it takes ten seconds to note.", "பத்து நொடியில் பதிவு செய்யலாம்."); "dinner" -> tr("Dinner done?", "இரவு உணவு முடிந்ததா?") to tr("Add it and see your whole day.", "சேர்த்து முழு நாளையும் பாருங்கள்."); "water" -> tr("A glass of water?", "ஒரு கிளாஸ் தண்ணீர்?") to tr("A good moment for one.", "இப்போது நல்ல நேரம்."); else -> tr("Weigh in, if you like", "விருப்பமிருந்தால் எடை பாருங்கள்") to tr("Once a week is plenty.", "வாரம் ஒரு முறை போதும்.") }
    /** When it is due next. [days] is a bit for each weekday, Monday first. */
    fun next(r: Reminder, now: ZonedDateTime): ZonedDateTime? { for (d in 0..7) { val t = now.toLocalDate().plusDays(d.toLong()).atTime(r.minute / 60, r.minute % 60).atZone(now.zone); if (t.isAfter(now) && r.days shr (t.dayOfWeek.value - 1) and 1 == 1) return t }; return null }
    /** The next meal of the diet plan, whichever plan is in force on that day. */
    fun nextMeal(plans: List<Pair<String, DietPlan>>, now: ZonedDateTime): ZonedDateTime? { for (d in 0..7) { val day = now.toLocalDate().plusDays(d.toLong()); val e = day.toEpochDay().toInt(); val p = Plans.on(plans, e)?.second?.takeIf { it.to == null || e <= it.to!! } ?: continue; p.on(e).firstOrNull()?.meals.orEmpty().map { day.atTime(it.start / 60, it.start % 60).atZone(now.zone) }.filter { it.isAfter(now) }.minOrNull()?.let { return it } }; return null }
    private fun intent(c: Context, k: String) = PendingIntent.getBroadcast(c, k.hashCode(), Intent(c, Alarm::class.java).setAction(k), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun plan(c: Context, l: List<Reminder>, plans: List<Pair<String, DietPlan>>) { val am = c.getSystemService(AlarmManager::class.java); for (k in kinds.map { it.first } + "diet") { val r = l.firstOrNull { it.kind == k && it.on }; val t = r?.let { if (k == "diet") nextMeal(plans, ZonedDateTime.now()) else next(it, ZonedDateTime.now()) }; if (t == null) am.cancel(intent(c, k)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.toInstant().toEpochMilli(), intent(c, k)) } }
    fun show(c: Context, k: String, what: Pair<String, String> = words(k)) { val nm = c.getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("reminders", tr("Reminders", "நினைவூட்டல்கள்"), NotificationManager.IMPORTANCE_DEFAULT)); val (a, b) = what; if (!nm.areNotificationsEnabled()) return
        nm.notify(k.hashCode(), Notification.Builder(c, "reminders").setSmallIcon(R.drawable.icon_mono).setContentTitle(a).setContentText(b).setStyle(Notification.BigTextStyle().bigText(b)).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(PendingIntent.getActivity(c, 1, Intent(c, Main::class.java).putExtra("tell", k), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()) }
}
private fun BroadcastReceiver.work(c: Context, f: suspend (App) -> Unit) { val p = goAsync(); val a = c.applicationContext as App; a.scope.launch { try { withTimeoutOrNull(9000) { a.started.first { it }; f(a) } } finally { p.finish() } } }
class Alarm : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { val k = i.action ?: return; work(c) { a -> val l = a.store.prefs.value.reminders; val day = today(); val plans = a.store.diets.value
    if (k == "diet") { val now = LocalTime.now().let { it.hour * 60 + it.minute }; val (id, p) = Plans.on(plans, day) ?: (null to null)
        // Android may be late, but a breakfast is not announced at noon.
        val x = p?.takeIf { it.to == null || day <= it.to!! }?.on(day)?.firstOrNull()?.meals?.filter { it.start <= now && now - it.start < 60 }?.maxByOrNull { it.start }; if (x != null && l.any { it.kind == k && it.on } && x.slot !in Plans.done(id!!, a.store.list(day, day, "meal").map { it.body as Meal })) Reminders.show(c, k, tellyum.app.ui.slotName(x.slot) + tr(", from your plan", ", உங்கள் திட்டத்திலிருந்து") to x.text.take(300)); Reminders.plan(c, l, plans); return@work }
    // Already written down: stay quiet.
    val m = when (k) { "breakfast" -> MealType.BREAKFAST; "lunch" -> MealType.LUNCH; "dinner" -> MealType.DINNER; else -> null }; val done = m != null && a.store.list(day, day, "meal").any { (it.body as Meal).type == m }
    if (!done && l.any { it.kind == k && it.on }) Reminders.show(c, k); Reminders.plan(c, l, plans) } } }
class Boot : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { work(c) { a -> Reminders.plan(c, a.store.prefs.value.reminders, a.store.diets.value); a.steps.look() } } }
