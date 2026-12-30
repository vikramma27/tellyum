package tellyum.app.ai

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import tellyum.app.*
import tellyum.app.ui.*
import tellyum.core.*
import java.time.format.DateTimeFormatter

/** Takes back what was just done. */
typealias Undo = suspend () -> Unit
/** The planned meal that the next thing told, searched or photographed is for. */
class Filling(val tag: String, val day: Int, val type: MealType, val words: String)
/** What somebody wants to eat on a day, while they put it together. [planned]: instead of this meal; null: on top. */
data class Wish(val day: Int, val planned: Planned?, val type: MealType, val items: List<MealItem>)

fun kcalWords(t: Total) = (if (t.atLeast(Nutrient.KCAL)) tr("at least ", "குறைந்தது ") else tr("about ", "சுமார் ")) + num(t[Nutrient.KCAL]) + " kcal"
fun dishes(l: List<MealItem>) = l.joinToString { portion(it.amount, it.unit) + " " + it.title() }
fun Planned.words(foods: Foods) = own?.second?.items?.let(::dishes) ?: meal?.text.orEmpty()
/** "Thursday, 8 January": always with the date, so that nobody has to guess which Thursday. */
fun dated(d: Int): String { val s = date(d).format(DateTimeFormatter.ofPattern(if (date(d).year == date(today()).year) "EEEE, d MMMM" else "EEEE, d MMMM yyyy", locale)); return if (d == today() || d == today() - 1) "${dayName(d)}, $s" else s }
private fun stretch(a: Int, b: Int) = if (a == b) dated(a) else { val f = DateTimeFormatter.ofPattern("EEE d MMM", locale); date(a).format(f) + " – " + date(b).format(f) }
/** The difference in words. Nothing is good or bad here, it is only more or less. */
fun gapWords(g: Gap, n: Nutrient): String { fun x(v: Double): String { return num(v, if (n == Nutrient.KCAL || v >= 10) 0 else 1) + " " + n.unit }
    return when (g) { Gap.Same -> tr("the same", "ஒரே அளவு"); is Gap.More -> if (g.atLeast) tr("at least ${x(g.by)} more", "குறைந்தது ${x(g.by)} அதிகம்") else tr("${x(g.by)} more", "${x(g.by)} அதிகம்"); is Gap.Less -> if (g.atLeast) tr("at least ${x(g.by)} less", "குறைந்தது ${x(g.by)} குறைவு") else tr("${x(g.by)} less", "${x(g.by)} குறைவு"); Gap.Unknown -> tr("cannot be told", "சொல்ல முடியாது") } }

/** Everything the person can do with a planned meal. The diet plan itself is never written to. */
class Bending(private val app: App) {
    private val store get() = app.store; private val foods get() = app.foods.value
    /** Something is being put together for a day; stays while food is searched on another page. */ var wish by mutableStateOf<Wish?>(null)
    /** A meal on its way to another day. */ var moving by mutableStateOf<Pair<Int, Planned>?>(null)

    fun option(day: Int) = app.dietOption.let { if (it.first == day) it.second else 0 }
    suspend fun plans(): List<Pair<String, Plan>> = store.all<Plan>("plan").first()
    private suspend fun fates() = store.all<PlanFate>("fate").first().map { it.second }
    suspend fun menu(day: Int) = DayMenu.of(day, store.diets.value, plans(), fates(), option(day))
    suspend fun days(from: Int, to: Int): List<DayRecall> { val p = plans(); val f = fates(); val m = store.list(from, to, "meal").map { it.id to it.body as Meal }; val d = store.diets.value; val o = (from..to).associateWith { option(it) }; return withContext(Dispatchers.Default) { (from..to).map { Recall.day(it, DayMenu.of(it, d, p, f, o.getValue(it)), m, foods) } } }

    /** Writes, and gives back the way to undo it. */
    suspend fun write(l: List<Write>): Undo { val old = l.map { it.first to store.one(it.first)?.body }; apply(l); return { apply(old) } }
    private suspend fun apply(l: List<Write>) { for ((id, b) in l) if (b == null && store.one(id) != null) store.delete(id); val new = l.mapNotNull { (id, b) -> b?.let { id to it } }; if (new.isNotEmpty()) store.putAll(new) }
    private fun now() = System.currentTimeMillis()
    suspend fun skip(p: Planned, day: Int) = write(Bend.skip(p, day, now()))
    suspend fun clear(p: Planned, day: Int) = write(Bend.clear(p, day, plans(), now()))
    suspend fun move(p: Planned, day: Int, to: Int, slot: Slot) = write(Bend.move(p, day, to, slot, plans(), now()))
    suspend fun want(w: Wish) = write(listOf(w.planned?.let { Bend.want(it, w.day, w.items) } ?: (newId() to Plan(w.day, w.type, w.items))))
    /** The person's own choice goes, the diet plan's meal is back. */
    suspend fun drop(p: Planned) = write(listOfNotNull(p.own?.let { it.first to null }))
    /** This meal was eaten for that planned one, or for none of them. */
    suspend fun tie(id: String, tag: String): Undo { val m = store.one(id)?.body as? Meal ?: return {}; val p = menu(m.day).firstOrNull { it.tag == tag }
        // What was known of the planned meal changes too ("skipped", "my choice"), and comes back with it.
        val old = (setOfNotNull(id, p?.own?.first) + p?.let { Bend.ids(it, m.day) }.orEmpty()).map { it to store.one(it)?.body }; write(listOf(id to m.copy(plan = tag))); saved(id, m.copy(plan = tag)); return { apply(old) } }
    /** What was written for a planned meal goes from the diary. */
    suspend fun uneat(s: Side) = write(s.meals.map { it.first to null } + (if (s.p.fate?.fate == Fate.CHANGED) Bend.ids(s.p, s.day).map { it to null } else emptyList()) + listOfNotNull(s.p.own?.takeIf { it.second.eaten }?.let { (k, o) -> k to o.copy(eaten = false) }))

    /** After every meal: finds the planned meal it belongs to, writes that down, and says how the two compare. */
    suspend fun saved(id: String, m: Meal): String? { val f = foods; val r = days(m.day, m.day).single(); val ask = r.ask.firstOrNull { it.first.first == id }?.second
        if (ask != null) { val p = ask.singleOrNull(); if (p != null && app.companion.accepting) app.companion.cards.value += Card.Do(tr("Was this the planned ${slotName(p.slot).lowercase()}?", "இது திட்டமிட்ட ${slotName(p.slot)} தானா?"), { tie(id, Recall.ALONE) }) { tie(id, p.tag); tr("All right, it counts for ${slotName(p.slot).lowercase()}.", "சரி, ${slotName(p.slot)} எனக் கணக்கிடுகிறேன்.") }
            return if (p != null) tr("Was this the planned ${slotName(p.slot).lowercase()} (${p.words(f)})?", "இது திட்டமிட்ட ${slotName(p.slot)} தானா (${p.words(f)})?") else tr("Which planned meal was this? You can say it on the first page.", "இது எந்தத் திட்ட உணவு? முதல் பக்கத்தில் சொல்லலாம்.") }
        val s = r.sides.firstOrNull { x -> x.meals.any { it.first == id } } ?: return null; val w = ArrayList<Write>(); if (m.plan != s.p.tag) w += id to m.copy(plan = s.p.tag)
        if (s.went == Went.CHANGED || s.went == Went.PARTLY) { if (s.p.fate?.fate != Fate.CHANGED) w += Bend.changed(s.p, m.day, now()) } else if (s.p.fate != null && s.p.fate?.fate != Fate.MOVED) w += Bend.ids(s.p, m.day).map { it to null }
        s.p.own?.let { (k, o) -> if (!o.eaten) w += k to o.copy(eaten = true) }; if (w.isNotEmpty()) write(w)
        if (!s.deviates || s.meals.size > 1) return null; val g = Gap.of(s.plan.total, s.ate, Nutrient.KCAL); return tr("The plan had ${s.p.words(f)}. ", "திட்டத்தில்: ${s.p.words(f)}. ") + when (g) { Gap.Unknown -> tr("How far apart they are cannot be told from the amounts.", "அளவுகளிலிருந்து வித்தியாசத்தைச் சொல்ல முடியாது."); Gap.Same -> tr("Both have about the same energy.", "இரண்டிலும் ஏறக்குறைய ஒரே ஆற்றல்."); else -> tr("This is ${gapWords(g, Nutrient.KCAL)}.", "இது ${gapWords(g, Nutrient.KCAL)}.") } }

    // ---------- talking
    /** Null: not about past days or changes to the plan. */
    suspend fun talk(text: String, origin: Origin): String? { val w = WeekTalk(today()).read(text) ?: return bent(text); val f = foods; return when (w) {
        is WeekWish.Eaten -> eaten(w)
        is WeekWish.Last -> { val t = today(); val l = store.list(0, t, "meal").map { it.body as Meal }.sortedByDescending { it.time }; val m = l.firstOrNull { x -> x.items.any { Recall.means(w.food, it, f) } }; if (m == null) tr("“${w.food}” is not in your diary so far.", "“${w.food}” இதுவரை குறிப்பேட்டில் இல்லை.") else { val i = m.items.filter { Recall.means(w.food, it, f) }; val ago = t - m.day; tr("${dated(m.day)}, for ${mealName(m.type).lowercase()}: ${dishes(i)}." + if (ago > 1) " That was $ago days ago." else "", "${dated(m.day)}, ${mealName(m.type)}: ${dishes(i)}." + if (ago > 1) " $ago நாட்களுக்கு முன்." else "") } }
        is WeekWish.Count -> { val l = meals(w.from, w.to); val hit = l.flatMap { m -> m.items.filter { Recall.means(w.food, it, f) }.map { m.day to it } }; val on = l.map { it.day }.distinct().size; val span = stretch(w.from, w.to); if (on == 0) none(w.from, w.to) else if (hit.isEmpty()) tr("$span: no “${w.food}” is written down, on ${many(on, "logged day")}.", "$span: “${w.food}” பதிவாகவில்லை ($on நாட்கள் பதிவு).") else { val d = hit.map { it.first }.distinct().size; val s = Recall.sums(hit.map { it.second }).joinToString { portion(it.amount, it.unit) + " " + it.item.title() }; tr("$span: $s, on ${many(d, "day")}.", "$span: $s, $d நாட்களில்.") } }
        is WeekWish.Kept -> { val d = past(w.from, w.to); val k = Recall.kept(d); val span = stretch(w.from, w.to); if (k.planned == 0) noPlan() else tr("$span: ${many(k.planned, "planned meal")} so far. ", "$span: இதுவரை ${k.planned} திட்ட உணவுகள். ") + listOfNotNull(k.asPlanned.on { tr("$it as planned", "$it திட்டப்படி") }, k.partly.on { tr("$it a little different", "$it சிறிது மாற்றத்துடன்") }, k.changed.on { tr("$it something else", "$it வேறு உணவு") }, k.skipped.on { tr("$it skipped", "$it தவிர்த்தது") }, k.moved.on { tr("$it moved", "$it நகர்த்தியது") }, k.open.on { tr("$it with nothing written", "$it பற்றி எதுவும் பதிவாகவில்லை") }).joinToString() + "." }
        is WeekWish.Left -> { val s = past(w.from, w.to).flatMap { it.sides }; val span = stretch(w.from, w.to); fun line(x: Side): String { return "${date(x.day).format(DateTimeFormatter.ofPattern("EEEE", locale))}, ${slotName(x.p.slot).lowercase()} (${x.p.words(f)})" }
            val skip = s.filter { it.went == Went.SKIPPED }; val moved = s.filter { it.went == Went.MOVED }; val open = s.count { it.went == Went.OPEN }; if (s.isEmpty()) noPlan() else "$span: " + (listOfNotNull(if (skip.isEmpty()) tr("No planned meal is marked as skipped.", "தவிர்த்ததாக எதுவும் குறிக்கப்படவில்லை.") else tr("Skipped: ", "தவிர்த்தவை: ") + skip.joinToString("; ", transform = ::line) + ".", if (moved.isEmpty()) null else tr("Moved: ", "நகர்த்தியவை: ") + moved.joinToString("; ") { x -> line(x) + (x.p.fate?.to?.let { " → " + dated(it) } ?: "") } + ".", if (open == 0) null else tr("Nothing is written about ${many(open, "other planned meal")}.", "மற்ற $open திட்ட உணவுகள் பற்றி எதுவும் பதிவாகவில்லை."))).joinToString(" ") }
        is WeekWish.Compare -> { val d = Recall.duel(past(w.from, w.to)); val span = stretch(w.from, w.to); if (!d.any) tr("$span: there is no planned meal with something written about it, so there is nothing to compare yet.", "$span: ஒப்பிட இன்னும் எதுவும் இல்லை.") else "$span: " + tr("${many(d.sides.size, "planned meal")} compared. Plan ${value(d.plan, Nutrient.KCAL)}, plate ${value(d.ate, Nutrient.KCAL)}. ", "${d.sides.size} உணவுகள். திட்டம் ${value(d.plan, Nutrient.KCAL)}, தட்டு ${value(d.ate, Nutrient.KCAL)}. ") + FIVE.joinToString("; ") { nutrientName(it) + ": " + gapWords(Gap.of(d.plan, d.ate, it), it) } + "." }
        is WeekWish.Say -> said(w.day, w.slot)
        is WeekWish.Skip -> { val d = days(w.day, w.day).single(); val l = d.sides.filter { it.p.open && (w.slot == null || it.p.slot == w.slot) }; val free = l.filter { it.went == Went.OPEN }; val name = w.slot?.let { slotName(it).lowercase() } ?: tr("the planned meals", "திட்ட உணவுகள்"); if (l.isEmpty()) tr("Nothing is planned there on ${dated(w.day).mid()}, so there is nothing to skip.", "${dated(w.day)}: அங்கே திட்டம் எதுவும் இல்லை.") else if (free.isEmpty()) tr("Something is already written for $name on ${dated(w.day).mid()}. Remove that first if it is not right.", "${dated(w.day)}, $name: ஏற்கனவே பதிவாகியுள்ளது.") else { val food = free.joinToString("; ") { it.p.words(f) }; confirm(if (w.day < today()) tr("${dated(w.day)}: mark $name as skipped ($food)?", "${dated(w.day)}: $name தவிர்த்ததாகக் குறிக்கவா ($food)?") else tr("${dated(w.day)}: skip $name ($food)?", "${dated(w.day)}: $name தவிர்க்கவா ($food)?")) { write(free.flatMap { Bend.skip(it.p, w.day, now()) }); tr("Done. You can bring it back on the week page.", "சரி. வாரப் பக்கத்தில் திரும்பக் கொண்டுவரலாம்.") } } }
        is WeekWish.Move -> moved(w)
        is WeekWish.Want -> { val slot = w.slot; val (i, odd) = read(w.text); if (i.isEmpty()) unknown(odd.ifEmpty { listOf(w.text) }) else if (slot == null) tr("For which meal? Please say it once more with the meal, like “${w.text} for lunch”.", "எந்த வேளைக்கு? “மதியத்துக்கு ${w.text}” என்பது போல மீண்டும் சொல்லுங்கள்.") else { val l = w.days.map { d -> val p = menu(d).firstOrNull { it.open && it.slot == slot }; Wish(d, p, slot.meal, i.map { it.copy(id = newId()) }) }; val old = l.firstNotNullOfOrNull { it.planned?.meal?.text }
            confirm(w.days.joinToString("; ") { dated(it) } + ", ${slotName(slot).lowercase()}: ${dishes(i)}, ${kcalWords(Nutrition.of(i))}" + (if (old != null) tr(", instead of $old", ", $old பதிலாக") else "") + "." + (if (odd.isEmpty()) "" else " " + unknown(odd)) + tr(" Shall I plan it?", " திட்டமிடட்டுமா?")) { l.forEach { want(it) }; tr("Planned. On the day I ask whether it was this or the diet plan's meal.", "திட்டமிட்டாயிற்று. அன்று எதைச் சாப்பிட்டீர்கள் என்று கேட்பேன்.") } } }
        is WeekWish.Aim -> aim(w)
        is WeekWish.Had -> { val a = app.companion.parser().read(w.text).filterIsInstance<Act.Eat>().firstOrNull() ?: return null; val d = Draft(a.items.map(app.companion::item), w.slot?.meal ?: a.meal ?: MealType.OTHER, w.day, origin, a.rest); app.companion.cards.value = listOf(Card.MealCard(d)); app.companion.propose(d) } } }

    private fun Int.on(f: (Int) -> String) = if (this > 0) f(this) else null
    private fun noPlan() = tr("There is no diet plan and no meal of your own planned for that time.", "அந்த நாட்களுக்குத் திட்டம் எதுவும் இல்லை.")
    private fun none(a: Int, b: Int) = tr("Nothing is written down for ${stretch(a, b)}.", "${stretch(a, b)}: எதுவும் பதிவாகவில்லை.")
    private fun unknown(l: List<String>) = tr("I do not know ${l.joinToString { "“$it”" }} yet.", "${l.joinToString { "“$it”" }} எனக்குத் தெரியவில்லை.")
    private fun confirm(text: String, f: suspend () -> String): String { app.companion.cards.value = listOf(Card.Do(text, null, f)); return text }
    suspend fun read(text: String): Pair<List<MealItem>, List<String>> { val a = withContext(Dispatchers.Default) { app.companion.parser().read(text) }.filterIsInstance<Act.Eat>(); return a.flatMap { it.items }.map(app.companion::item) to a.flatMap { it.rest } }
    private suspend fun meals(a: Int, b: Int) = store.list(a, b, "meal").map { it.body as Meal }.sortedBy { it.time }
    /** Days up to now: what is planned for later today has not been missed. */
    private suspend fun past(a: Int, b: Int): List<DayRecall> { val t = today(); val m = java.time.LocalTime.now().let { it.hour * 60 + it.minute }; return days(a, minOf(b, t)).map { d -> if (d.day < t) d else DayRecall(d.day, d.sides.filter { it.went != Went.OPEN || it.p.start < m - 60 }, d.extras, d.ask) } }

    private suspend fun eaten(w: WeekWish.Eaten): String { val n = w.nutrient
        suspend fun one(d: Int): String { val l = meals(d, d).filter { w.meal == null || it.type == w.meal }; val at = dated(d) + (w.meal?.let { ", " + mealName(it).lowercase() } ?: ""); if (l.isEmpty()) return tr("$at: nothing is written down.", "$at: எதுவும் பதிவாகவில்லை."); val t = Nutrition.of(l.flatMap { it.items }); if (n != null) return "$at: ${nutrientName(n).lowercase()} ${value(t, n)}."
            return "$at: " + (if (w.meal != null) dishes(l.flatMap { it.items }) else l.sortedBy { it.type }.joinToString("; ") { mealName(it.type) + ": " + dishes(it.items) }) + ". " + tr("In all ${value(t, Nutrient.KCAL)}.", "மொத்தம் ${value(t, Nutrient.KCAL)}.") }
        val also = w.also; if (w.from == w.to) return one(w.from) + if (also != null) "\n" + tr("Or did you mean the week before? ", "அதற்கு முந்தைய வாரமா? ") + one(also) else ""
        val l = meals(w.from, w.to).filter { w.meal == null || it.type == w.meal }; if (l.isEmpty()) return none(w.from, w.to); val by = l.groupBy { it.day }.toSortedMap(); if (by.size <= 7) return by.entries.joinToString("\n") { (d, x) -> dated(d) + ": " + dishes(x.flatMap { it.items }) + ", " + value(Nutrition.of(x.flatMap { it.items }), Nutrient.KCAL) }
        return tr("${stretch(w.from, w.to)}, ${many(by.size, "logged day")}. Most often: ", "${stretch(w.from, w.to)}, ${by.size} நாட்கள். அடிக்கடி: ") + Recall.sums(l.flatMap { it.items }).take(8).joinToString { "${it.item.title()} ×${it.times}" } + "." }

    private fun line(p: Planned, f: Foods): String { val own = p.own?.second; return "${slotName(p.slot)}, ${clockOf(p.start)}: " + when (p.fate?.fate) { Fate.SKIPPED -> tr("skipped (${p.words(f)})", "தவிர்த்தது (${p.words(f)})"); Fate.MOVED -> tr("moved to ${dated(p.fate?.to ?: today()).mid()} (${p.words(f)})", "${dated(p.fate?.to ?: today())} நகர்த்தியது (${p.words(f)})"); else -> if (own == null) p.words(f) else if (p.meal == null) tr("you planned ${dishes(own.items)}", "உங்கள் திட்டம்: ${dishes(own.items)}") else tr("you planned ${dishes(own.items)}; the diet plan has ${p.meal?.text}", "உங்கள் திட்டம்: ${dishes(own.items)}; உணவுத் திட்டம்: ${p.meal?.text}") } }
    private suspend fun said(day: Int, slot: Slot?): String { val l = menu(day).filter { slot == null || it.slot == slot }; return if (l.isEmpty()) tr("Nothing is planned there on ${dated(day).mid()}.", "${dated(day)}: திட்டம் எதுவும் இல்லை.") else dated(day) + "\n" + l.joinToString("\n") { line(it, foods) } }
    /** Questions about today's and tomorrow's plan go on as they were, unless the person changed something for that day. */
    private suspend fun bent(text: String): String? { val w = PlanWish.of(text) ?: return null; val f = foods; val t = today(); fun List<Planned>.changed() = any { it.own != null || it.from != null || !it.open }
        if (w is PlanWish.Say) { val d = t + w.ahead; val l = menu(d); if (!l.changed()) return null; if (w.slot != null) return said(d, w.slot); val m = java.time.LocalTime.now().let { it.hour * 60 + it.minute }; val next = if (w.ahead > 0) null else days(d, d).single().sides.firstOrNull { it.went == Went.OPEN && it.p.start + 75 >= m }; return next?.let { line(it.p, f) } ?: said(d, null) }
        if (w is PlanWish.Ate) { val l = days(t, t).single().sides.filter { it.went == Went.OPEN }; if (!menu(t).changed()) return null; val m = java.time.LocalTime.now().let { it.hour * 60 + it.minute }; val s = l.firstOrNull { it.p.slot == w.slot } ?: l.lastOrNull { w.slot == null && it.p.start <= m + 60 } ?: return null; val (i, u) = DayMenu.items(s.p, f); if (i.isEmpty()) return null; val d = Draft(i.map { it.copy(id = newId()) }, s.p.slot.meal, t, Origin.PLAN, u, plan = s.p.tag); app.companion.cards.value = listOf(Card.MealCard(d)); return app.companion.propose(d) }
        return null }

    private suspend fun moved(w: WeekWish.Move): String { val f = foods; if (w.to < today()) return tr("${dated(w.to)} is over. I can only move a meal to a day that is still to come.", "${dated(w.to)} முடிந்துவிட்டது. வரும் நாளுக்கு மட்டுமே நகர்த்த முடியும்."); val all = days(w.from, w.from).single().sides.filter { it.p.open }; val l = all.filter { w.slot == null || it.p.slot == w.slot }; val free = l.filter { it.went == Went.OPEN }
        if (l.isEmpty()) return tr("Nothing is planned there on ${dated(w.from).mid()}.", "${dated(w.from)}: அங்கே திட்டம் எதுவும் இல்லை."); if (free.isEmpty()) return tr("That meal is already eaten.", "அது ஏற்கனவே சாப்பிட்டது."); if (w.slot == null && free.size > 1) return tr("Which meal of ${dated(w.from).mid()}? Say for example “move lunch to ${date(w.to).format(DateTimeFormatter.ofPattern("EEEE", locale))}”.", "${dated(w.from)}: எந்த வேளை? உதாரணம்: “மதிய உணவை மாற்று”.")
        val p = free[0].p; val slot = w.toSlot ?: p.slot; val there = menu(w.to).filter { it.open && it.slot == slot && it.tag != p.tag }; return confirm(tr("Move ${slotName(p.slot).lowercase()} (${p.words(f)}) from ${dated(w.from).mid()} to ${dated(w.to).mid()}, ${slotName(slot).lowercase()}?", "${dated(w.from)}, ${slotName(p.slot)} (${p.words(f)}) → ${dated(w.to)}, ${slotName(slot)}. நகர்த்தவா?") + if (there.isEmpty()) "" else tr(" That day also has ${there.joinToString { it.words(f) }}.", " அன்று ஏற்கனவே: ${there.joinToString { it.words(f) }}.")) { move(p, w.from, w.to, slot); tr("Moved to ${dated(w.to).mid()}.", "${dated(w.to)} நகர்த்தியாயிற்று.") } }

    /** "8 eggs this week": counts what the days hold already and spreads the rest. */
    private suspend fun aim(w: WeekWish.Aim): String { val f = foods; val (l, odd) = read(w.text); val i = l.firstOrNull() ?: return unknown(odd.ifEmpty { listOf(w.text) }); val food = f[i.foodId]; val d = days(w.from, w.to); val step = if (i.unit == "g" || i.unit == "ml") 100.0 else 1.0; val each = i.grams / i.amount.coerceAtLeast(.01)
        // Counted by weight, so that eggs in an omelette order of pieces and grams of rice can be added up.
        val have = d.associate { r -> r.day to Recall.ahead(r, f).first.filter { Recall.same(it, i) }.sumOf { it.grams } / each / step }; val sum = have.values.sum() * step; val add = Recall.spread(have, i.amount / step).mapValues { it.value * step }; val name = i.title(); val span = stretch(w.from, w.to)
        if (add.isEmpty()) return tr("$span: the plan already holds ${portion(sum, i.unit)} $name. Nothing needs adding.", "$span: ஏற்கனவே ${portion(sum, i.unit)} $name உள்ளது."); val short = DateTimeFormatter.ofPattern("EEEE", locale)
        return confirm(tr("$span: ${if (sum < .01) "nothing of it is planned yet" else "${portion(sum, i.unit)} $name so far"}. I would add ", "$span: இப்போது ${portion(sum, i.unit)} $name. சேர்ப்பது: ") + add.entries.joinToString { (k, v) -> date(k).format(short) + " " + portion(v, i.unit) } + tr(", at breakfast. Shall I plan it?", ", காலை உணவில். திட்டமிடட்டுமா?")) { store.putAll(add.map { (k, v) -> val x = (if (food != null) app.companion.parser().make(food, v, i.unit, 1.0)?.item() else null) ?: i.copy(amount = v, grams = v * each); newId() to Plan(k, MealType.BREAKFAST, listOf(x.copy(id = newId(), sure = null))) }); tr("Planned. The week page shows them all.", "திட்டமிட்டாயிற்று. வாரப் பக்கத்தில் பார்க்கலாம்.") } }
}
val FIVE = listOf(Nutrient.KCAL, Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT, Nutrient.FIBRE)
