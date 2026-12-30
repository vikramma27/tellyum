package tellyum.core

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/** A place, and on which days somebody was there by night or during working hours. */
@Serializable data class Spot(val lat: Double, val lon: Double, val nights: List<Int> = emptyList(), val days: List<Int> = emptyList(), /** The person said so; the app never moves it. */ val told: Boolean = false)
/** Came to or left home or work. */
@Serializable data class Move(val day: Int, val minute: Int, val home: Boolean, val came: Boolean)
/** What the person typed for a weekday. Null: does not leave for work on that day. */
@Serializable data class Hand(val home: Int? = null, val work: Int? = null)

/** What this phone knows about the ways of its owner. Never part of the records, so it is neither synced nor in a backup. */
@Serializable data class Track(
    val on: Boolean = false, val home: Spot? = null, val work: Spot? = null, /** Places that may turn out to be one of the two. */ val others: List<Spot> = emptyList(), val moves: List<Move> = emptyList(),
    /** home, work or away. */ val at: String? = null, val seen: Long = 0, /** Weekday, 1 is Monday. */ val hand: Map<Int, Hand> = emptyMap(), /** Places the person said are neither. */ val not: List<Spot> = emptyList(),
)

/** Learns from rare looks where home and work are and when somebody usually goes. Nothing is said before there are enough days. */
object Rhythm {
    private const val NEAR = 200.0; private const val ROUGH = 3000.0; private const val GAP = 60 * 60_000L; const val WEEKS = 8
    fun metres(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double { val dLon = Math.floorMod(((bLon - aLon + 180) * 1e7).toLong(), 3_600_000_000L) / 1e7 - 180; return hypot((bLat - aLat) * 111_320, dLon * 111_320 * cos(Math.toRadians((aLat + bLat) / 2))) }
    private fun Spot.far(lat: Double, lon: Double) = metres(this.lat, this.lon, lat, lon)

    /** One look at where the phone is. [accuracy] in metres. */
    fun feed(t: Track, lat: Double, lon: Double, accuracy: Double, now: ZonedDateTime): Track {
        if (!lat.isFinite() || !lon.isFinite() || !accuracy.isFinite() || accuracy > ROUGH || abs(lat) > 90 || abs(lon) > 180) return t
        val day = now.toLocalDate().toEpochDay().toInt(); val m = now.hour * 60 + now.minute; val ms = now.toInstant().toEpochMilli(); val r = maxOf(NEAR, accuracy)
        val h = t.home?.far(lat, lon) ?: 1e9; val w = t.work?.far(lat, lon) ?: 1e9
        // A rough look that could mean both places says nothing.
        if (h <= r && w <= r && maxOf(h, w) < 2 * minOf(h, w).coerceAtLeast(50.0)) return t
        val at = if (h <= r && h <= w) "home" else if (w <= r) "work" else "away"
        // Close to the edge a look can jump out and in again: stay until it is clear.
        if (at == "away" && (t.at == "home" && h < r + NEAR || t.at == "work" && w < r + NEAR)) return t.copy(seen = ms)
        val moves = ArrayList(t.moves.filter { it.day > day - 7 * WEEKS && it.day <= day })
        if (t.at != null && t.at != at && ms - t.seen in 0..GAP) { val mid = Math.floorMod(m - ((ms - t.seen) / 120_000).toInt(), 1440); val d = if (mid > m) day - 1 else day; if (t.at != "away") moves += Move(d, mid, t.at == "home", false); if (at != "away") moves += Move(d, mid, at == "home", true) }
        return settle(t.copy(at = at, seen = ms, moves = moves, others = if (at == "away") learn(t, lat, lon, r, day, now) else t.others))
    }

    private fun learn(t: Track, lat: Double, lon: Double, r: Double, day: Int, now: ZonedDateTime): List<Spot> {
        val night = now.hour >= 22 || now.hour < 6; val busy = now.hour in 10..15 && now.dayOfWeek.value <= 5; if (!night && !busy || r > 1000 || t.not.any { it.far(lat, lon) < r }) return t.others
        val i = t.others.indices.minByOrNull { t.others[it].far(lat, lon) }?.takeIf { t.others[it].far(lat, lon) <= r + NEAR }; val old = i?.let { t.others[it] } ?: Spot(lat, lon); val n = (old.nights.size + old.days.size + 1).coerceAtMost(20)
        val x = old.copy(lat = old.lat + (lat - old.lat) / n, lon = old.lon + (lon - old.lon) / n, nights = if (night) (old.nights + day).distinct().takeLast(10) else old.nights, days = if (busy) (old.days + day).distinct().takeLast(10) else old.days)
        // Only what was seen lately, and only a handful.
        return (t.others.filterIndexed { k, _ -> k != i }.filter { (it.nights + it.days).maxOrNull()?.let { d -> d > day - 21 } == true } + x).takeLast(6)
    }
    /** Three nights make a home, four working days a place of work. */
    private fun settle(t: Track): Track { var x = t
        if (x.home == null) x.others.filter { it.nights.size >= 3 }.maxByOrNull { it.nights.size }?.let { s -> x = x.copy(home = s, others = x.others - s, at = "home") }
        if (x.work == null) x.others.filter { it.days.size >= 4 && it.nights.size < 2 }.maxByOrNull { it.days.size }?.let { s -> x = x.copy(work = s, others = x.others - s, at = "work") }
        return x }

    /** "I am at home now." */
    fun mark(t: Track, home: Boolean, lat: Double, lon: Double, now: ZonedDateTime): Track { val s = Spot(lat, lon, told = true); val x = t.copy(others = t.others.filter { it.far(lat, lon) > 2 * NEAR }, not = t.not.filter { it.far(lat, lon) > 2 * NEAR }, at = if (home) "home" else "work", seen = now.toInstant().toEpochMilli())
        return if (home) x.copy(home = s, work = x.work?.takeIf { it.far(lat, lon) > 50 }) else x.copy(work = s, home = x.home?.takeIf { it.far(lat, lon) > 50 }) }
    /** "This is not my home." */
    fun drop(t: Track, home: Boolean): Track { val s = (if (home) t.home else t.work) ?: return t; return t.copy(home = if (home) null else t.home, work = if (home) t.work else null, moves = t.moves.filter { it.home != home }, not = if (s.told) t.not else (t.not + s).takeLast(10), at = null) }

    /** When somebody set off on a day: the last time out of the door before work, or the last time out of work. */
    private fun left(t: Track, day: Int, home: Boolean): Int? { val l = t.moves.filter { it.day == day }.sortedBy { it.minute }
        if (!home) return l.lastOrNull { !it.home && !it.came }?.minute
        val there = l.firstOrNull { !it.home && it.came }?.minute ?: return null; return l.lastOrNull { it.home && !it.came && it.minute <= there }?.minute }

    private fun middle(l: List<Int>): Int? { val s = l.sorted(); val m = s[s.size / 2]; return if (s.map { abs(it - m) }.sorted()[s.size / 2] <= 40) m / 5 * 5 else null }
    /** What was learnt for a weekday (1 is Monday), null until there are enough days that agree. */
    fun learnt(t: Track, weekday: Int, home: Boolean, today: Int): Int? {
        fun wd(d: Int) = LocalDate.ofEpochDay(d.toLong()).dayOfWeek.value
        val all = t.moves.map { it.day }.distinct().filter { it < today && it > today - 7 * WEEKS }.sorted().mapNotNull { d -> left(t, d, home)?.let { d to it } }
        val own = all.filter { wd(it.first) == weekday }.takeLast(3); if (own.size >= 3) middle(own.map { it.second })?.let { return it }
        if (weekday > 5) return null
        // A new habit counts after a week and a half; what was before is then forgotten.
        val work = all.filter { wd(it.first) <= 5 }.takeLast(8); return if (work.size >= 5) middle(work.map { it.second }) else null
    }
    /** What the person typed counts more than what was learnt. */
    fun usual(t: Track, day: Int, home: Boolean, today: Int): Int? { val w = LocalDate.ofEpochDay(day.toLong()).dayOfWeek.value; val h = t.hand[w]; return if (h != null) (if (home) h.home else h.work) else if (t.on) learnt(t, w, home, today) else null }

    fun ways(t: Track, now: ZonedDateTime): Ways { val today = now.toLocalDate().toEpochDay().toInt(); val m = t.moves.filter { it.day == today }.sortedBy { it.minute }; val out = m.lastOrNull()
        val follows = t.on && t.work != null && now.toInstant().toEpochMilli() - t.seen in 0..3 * 3_600_000L; val there = t.at == "work" || m.any { !it.home && it.came }
        return Ways({ usual(t, it, true, today) }, { usual(t, it, false, today) }, gone = follows && (there || t.at != "home" && out != null && out.home && !out.came && usual(t, today, true, today)?.let { abs(it - out.minute) <= 45 } == true), leftWork = if (t.on && t.at != "work") left(t, today, false)?.takeIf { x -> usual(t, today, false, today)?.let { x >= it - 180 } ?: (x >= 900) } else null, atWork = if (follows) there else null) }
}

/** "I leave the office at 5 pm", "I am at home today". */
sealed interface WayWish {
    data class Go(val home: Boolean, val minute: Int, /** Weekdays, Monday first. */ val days: Int) : WayWish
    /** Does not go out to work today. */ data object Off : WayWish
    companion object {
        private val off = Regex("\\b(not going to|no) (the )?(office|work)\\b.*\\btoday\\b|\\btoday\\b.*\\b(not going to|no) (the )?(office|work)\\b|\\bon leave today\\b|\\btoday (i am|i'm|im) on leave\\b|\\b(work|working) from home today\\b|\\btoday\\b.*\\bwork(ing)? from home\\b|(இன்று|இன்னைக்கு|இன்னிக்கு).*(ஆபீஸ் போகல|ஆபீஸ் இல்ல|வேலைக்கு போகல|லீவு|லீவ்)|(innaiku|inniku).*(office (pogala|pola|illa)|leave)")
        private val go = Regex("\\b(leave|start|set off|kelambuven|kilambuven|kelamburen|kilamburen)\\b|கிளம்பு"); private val time = Regex("(\\d{1,2})(?:[:.](\\d\\d))?\\s*(am|pm|மணி|mani)?")
        fun of(text: String): WayWish? { val s = text.lowercase().replace("’", "'").replace(Regex("(?<=\\b[ap])\\.m\\b\\.?"), "m").trim(); if (off.containsMatchIn(s)) return Off; if ('?' in s || !go.containsMatchIn(s) || Regex("^(when|what|do|did|should|can|is|how)\\b").containsMatchIn(s)) return null
            val office = Regex("\\b(office|work|job)\\b|ஆபீஸ|அலுவலக|வேலை").containsMatchIn(s); val house = Regex("\\b(home|house|veedu|veetla|veetula)\\b|வீட").containsMatchIn(s); if (!office && !house) return null
            // "leave for work" is the way out of the house, "leave work" the way back.
            val home = Regex("\\b(for|to) (the |my )?(office|work|job)\\b|(ஆபீஸுக்கு|ஆபீஸ்க்கு|வேலைக்கு|officeku|office ku)").containsMatchIn(s) || house && !Regex("\\b(for|to) (my )?home\\b|வீட்டுக்கு|veetuku").containsMatchIn(s) && !Regex("(office|work) ?(la )?(irundhu|irunthu)|(ஆபீஸ்|வேலை)\\S* ?(இருந்து|லிருந்து)").containsMatchIn(s)
            if (!home && !office) return null; val t = time.findAll(s).firstOrNull { it.groupValues[1].toInt() in 0..23 } ?: return null; val h = t.groupValues[1].toInt(); val min = t.groupValues[2].toIntOrNull() ?: 0; if (min > 59) return null
            val x = when { t.groupValues[3] == "am" -> h % 12; t.groupValues[3] == "pm" -> h % 12 + 12; h > 12 -> h; home -> if (h < 4) h + 12 else h; else -> if (h in 1..11) h + 12 else h }
            val names = listOf("monday|திங்கள்", "tuesday|செவ்வாய்", "wednesday|புதன்", "thursday|வியாழன்", "friday|வெள்ளி", "saturday|சனி", "sunday|ஞாயிறு"); val d = names.foldIndexed(0) { i, a, n -> if (Regex(n).containsMatchIn(s)) a or (1 shl i) else a }; return Go(home, x * 60 + min, if (d == 0) 31 else d) }
    }
}
/** A typed time for some weekdays; what was typed for the other way stays. */
fun Track.say(home: Boolean, minute: Int, days: Int, today: Int): Track = copy(hand = hand + (1..7).filter { days shr (it - 1) and 1 == 1 }.associateWith { d -> val old = hand[d] ?: Hand(Rhythm.learnt(this, d, true, today), Rhythm.learnt(this, d, false, today)); if (home) old.copy(home = minute) else old.copy(work = minute) })
