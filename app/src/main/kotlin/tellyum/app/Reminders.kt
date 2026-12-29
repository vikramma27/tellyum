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
    fun name(k: String) = when (k) { "breakfast" -> mealName(MealType.BREAKFAST); "lunch" -> mealName(MealType.LUNCH); "dinner" -> mealName(MealType.DINNER); "water" -> tr("Water", "தண்ணீர்"); else -> tr("Weight, Sunday morning", "எடை, ஞாயிறு காலை") }
    fun words(k: String) = when (k) { "breakfast" -> tr("How was breakfast?", "காலை உணவு எப்படி இருந்தது?") to tr("Tell me in one sentence.", "ஒரே வாக்கியத்தில் சொல்லுங்கள்."); "lunch" -> tr("Lunch time", "மதிய உணவு நேரம்") to tr("Two idlis or a full meal, it takes ten seconds to note.", "பத்து நொடியில் பதிவு செய்யலாம்."); "dinner" -> tr("Dinner done?", "இரவு உணவு முடிந்ததா?") to tr("Add it and see your whole day.", "சேர்த்து முழு நாளையும் பாருங்கள்."); "water" -> tr("A glass of water?", "ஒரு கிளாஸ் தண்ணீர்?") to tr("A good moment for one.", "இப்போது நல்ல நேரம்."); else -> tr("Weigh in, if you like", "விருப்பமிருந்தால் எடை பாருங்கள்") to tr("Once a week is plenty.", "வாரம் ஒரு முறை போதும்.") }
    /** When it is due next. [days] is a bit for each weekday, Monday first. */
    fun next(r: Reminder, now: ZonedDateTime): ZonedDateTime? { for (d in 0..7) { val t = now.toLocalDate().plusDays(d.toLong()).atTime(r.minute / 60, r.minute % 60).atZone(now.zone); if (t.isAfter(now) && r.days shr (t.dayOfWeek.value - 1) and 1 == 1) return t }; return null }
    private fun intent(c: Context, k: String) = PendingIntent.getBroadcast(c, k.hashCode(), Intent(c, Alarm::class.java).setAction(k), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun plan(c: Context, l: List<Reminder>) { val am = c.getSystemService(AlarmManager::class.java); for ((k, _) in kinds) { val r = l.firstOrNull { it.kind == k && it.on }; val t = r?.let { next(it, ZonedDateTime.now()) }; if (t == null) am.cancel(intent(c, k)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.toInstant().toEpochMilli(), intent(c, k)) } }
    fun show(c: Context, k: String) { val nm = c.getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("reminders", tr("Reminders", "நினைவூட்டல்கள்"), NotificationManager.IMPORTANCE_DEFAULT)); val (a, b) = words(k); if (!nm.areNotificationsEnabled()) return
        nm.notify(k.hashCode(), Notification.Builder(c, "reminders").setSmallIcon(R.drawable.icon_mono).setContentTitle(a).setContentText(b).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(PendingIntent.getActivity(c, 1, Intent(c, Main::class.java).putExtra("tell", k), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()) }
}
private fun BroadcastReceiver.work(c: Context, f: suspend (App) -> Unit) { val p = goAsync(); val a = c.applicationContext as App; a.scope.launch { try { withTimeoutOrNull(9000) { a.started.first { it }; f(a) } } finally { p.finish() } } }
class Alarm : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { val k = i.action ?: return; work(c) { a -> val l = a.store.prefs.value.reminders; val day = today()
    // Already written down: stay quiet.
    val m = when (k) { "breakfast" -> MealType.BREAKFAST; "lunch" -> MealType.LUNCH; "dinner" -> MealType.DINNER; else -> null }; val done = m != null && a.store.list(day, day, "meal").any { (it.body as Meal).type == m }
    if (!done && l.any { it.kind == k && it.on }) Reminders.show(c, k); Reminders.plan(c, l) } } }
class Boot : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { work(c) { a -> Reminders.plan(c, a.store.prefs.value.reminders) } } }
