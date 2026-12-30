package tellyum.core

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** How sure the app is of an amount. SAID: the person's own. GUESS: "a handful". OPEN: must be asked. TASTE and FRY follow the size of the pot. */
@Serializable enum class How { SAID, GUESS, OPEN, TASTE, FRY; val guessed get() = this != SAID }
@Serializable data class Put(val item: MealItem, val how: How = How.SAID, /** What the word could mean as well: the id of a food, offered in one touch. */ val other: String? = null, /** The word as it was said, when it was taken for a name it only resembles. */ val heard: String? = null)
/** A word nobody knows, with the amount that was said for it. */
@Serializable data class Odd(val word: String, val amount: Double? = null, val unit: String? = null, val size: String? = null, /** A finished dish with this id. It is known, but does it go into a pot? */ val dish: String? = null)
@Serializable enum class What { START, ODD, AMOUNT, MORE, SERVES, NAME, DOUBT, SAVE, CHANGE }
/** The one thing the app asks next. [about]: the id of an item, or a word. */
@Serializable data class Want(val what: What, val about: String = "")
/** A recipe on its way: what was understood so far. */
@Serializable data class Told(val name: String = "", val pot: List<Put> = emptyList(), val serves: Double? = null, val cooked: Double? = null, val steps: List<String> = emptyList(), val odd: List<Odd> = emptyList(), /** Nothing else goes in. */ val done: Boolean = false, /** Unusual amounts the person confirmed. */ val fine: Set<String> = emptySet(), val want: Want = Want(What.START), /** Touched in the last turn. */ val last: List<String> = emptyList(), /** Taken out, so that it can be put back. */ val gone: List<Put> = emptyList()) {
    val items get() = pot.map { it.item }
    val grams get() = pot.filter { it.how != How.OPEN }.sumOf { it.item.grams }
}
/** What a turn changed, for the reply. */
sealed interface Did {
    data class Added(val put: Put) : Did
    data class Changed(val put: Put, val before: MealItem) : Did
    data class Removed(val item: MealItem) : Did
    data class Absent(val food: Food) : Did
    /** [items] empty: everything. */ data class Scaled(val by: Double, val items: List<MealItem>) : Did
    data class Named(val name: String) : Did
    data class Serves(val n: Double, val guessed: Boolean = false) : Did
    data class Cooked(val grams: Double) : Did
    data class Step(val text: String) : Did
    /** A question in between. [food] null: the whole pot. [n] null: how much of it is in the pot. */ data class Fact(val food: Food?, val n: Nutrient?) : Did
    data class Lost(val text: String) : Did
    data object Undo : Did
    data object Clear : Did
    data object Save : Did
}
class Grasped(val told: Told, val did: List<Did>)

/** Understands a recipe told in everyday words, over several turns, without any model. It never adds what nobody said. */
class RecipeTeller(private val foods: Foods, private val glassMl: Int = 250) {
    /** Only things one cooks with, so that "rice" is the raw one. */
    val raw = foods.forCooking()
    fun food(id: String?): Food? = foods[id] ?: raw[id]

    private sealed interface T
    private class N(val v: Double, val about: Boolean = false) : T
    private class U(val u: String) : T
    private class Z(val s: String) : T
    private class V(val kind: String) : T
    private class F(val f: Food, val sure: Double, val word: String = "", val two: Two? = null, /** "Cooked dal": the weight holds water. */ val soft: Boolean = false) : T
    private class W(val w: String) : T
    private data object Cut : T
    private data object Each : T
    /** An amount as it was said. */
    private class Q(var n: Double? = null, var unit: String? = null, var size: String? = null, var vague: String? = null, var about: Boolean = false, /** "200 onions" are counted, "200 onion" may be grams. */ var many: Boolean = false) { val full get() = n != null || unit != null || size != null }
    private class Piece(val from: Int, val to: Int, val raw: String, val colon: Boolean, val sentence: Int) { var w: List<String> = emptyList(); var step = false }

    // ---------- one turn
    fun tell(now: Told, text: String): Grasped {
        val said = Numerals.digits(text.trim().take(6000)); if (said.isBlank()) return Grasped(now, emptyList())
        val words = Words.split(said).filter { it != "," && it != "?" }; val k = words.joinToString(" "); val ask = now.want.what
        if (k in UNDO) return Grasped(now, listOf(Did.Undo)); if (k in CLEAR) return Grasped(Told(), listOf(Did.Clear))
        val yes = words.isNotEmpty() && words.any { it in YES } && words.all { it in YES || it in POLITE }; val no = !yes && words.isNotEmpty() && words.any { it in NO } && words.all { it in NO || it in POLITE }; val done = k in DONE || now.want.what == What.MORE && no
        if (done && ask != What.SAVE) return finish(now, now.copy(done = now.pot.isNotEmpty() || now.odd.isNotEmpty()), emptyList())
        // "Sambar is a finished dish. Does it go into this pot?"
        now.odd.firstOrNull()?.takeIf { ask == What.ODD && it.dish != null }?.let { o -> if (words.size <= 6 && words.any { it in YES } && words.none { it in NO }) return solve(now, o.word, food(o.dish)!!); if (no || k in SKIP) return finish(now, now.copy(odd = now.odd - o, fine = now.fine + o.dish!!), emptyList()) }
        if (yes && ask == What.SAVE) return Grasped(now.copy(last = emptyList()), listOf(Did.Save))
        if (no && ask == What.SAVE) return Grasped(now.copy(want = Want(What.CHANGE), last = emptyList()), emptyList())
        if (ask == What.DOUBT && yes) return finish(now, now.copy(fine = now.fine + now.want.about), emptyList())
        if (ask == What.DOUBT && no) return Grasped(now.copy(want = Want(What.AMOUNT, now.want.about), last = emptyList()), emptyList())
        if (no && ask == What.ODD || k in SKIP && ask == What.ODD) return finish(now, now.copy(odd = now.odd.drop(1)), emptyList())
        if (k in SKIP || k in DUNNO) usual(now)?.let { return it }
        if (yes || no || done) return Grasped(now.copy(last = emptyList()), emptyList())
        if (ask == What.NAME) named(now, said, words)?.let { return it }
        return Run(now, said).go()
    }
    /** "I do not know": the app takes the usual and says so. */
    private fun usual(now: Told): Grasped? = when (now.want.what) {
        What.AMOUNT -> now.pot.firstOrNull { it.item.id == now.want.about }?.let { p -> food(p.item.foodId)?.let { f -> val x = p.copy(item = common(f).item.copy(id = p.item.id), how = How.GUESS); finish(now, now.swap(x), listOf(Did.Added(x))) } }
        What.SERVES -> { val n = maxOf(1.0, (now.grams / 300).roundToInt().toDouble()); finish(now, now.copy(serves = n), listOf(Did.Serves(n, true))) }
        What.NAME -> { val i = now.items.filter { it.foodId != "water" }.maxByOrNull { it.grams } ?: now.items.first(); val s = i.name.substringBefore(',').substringBefore(" ("); finish(now, now.copy(name = s), listOf(Did.Named(s))) }
        else -> null }
    private fun named(now: Told, said: String, w: List<String>): Grasped? {
        val t = tokens(w, false); if (w.any { it in REMOVE || it in CHANGE } || w.any { Words.number(it) != null && it !in setOf("a", "one") } && t.any { it is F } && t.any { it is U || it is N }) return null
        val x = (lead(w, false) ?: w).filter { it !in POLITE || it == "my" }.ifEmpty { return null }; val s = pretty(said, x); return if (s.length > 80) null else finish(now, now.copy(name = s), listOf(Did.Named(s)))
    }
    private fun Told.swap(p: Put) = copy(pot = pot.map { if (it.item.id == p.item.id) p else it })
    private fun finish(before: Told, t: Told, did: List<Did>): Grasped {
        val old = before.items.associateBy { it.id }; val x = settle(t); val touched = x.items.filter { old[it.id] == null || old[it.id]!!.amount != it.amount || old[it.id]!!.unit != it.unit || old[it.id]!!.foodId != it.foodId }.map { it.id }
        val now = did.map { d -> if (d is Did.Added) x.pot.firstOrNull { it.item.id == d.put.item.id }?.let { Did.Added(it) } ?: d else d }
        return Grasped(x.copy(want = next(x), last = touched), now)
    }

    /** What is still missing, one thing at a time. */
    fun next(t: Told): Want = when {
        t.odd.isNotEmpty() -> Want(What.ODD, t.odd[0].word)
        t.pot.isEmpty() -> Want(What.START)
        t.pot.any { it.how == How.OPEN } -> Want(What.AMOUNT, t.pot.first { it.how == How.OPEN }.item.id)
        !t.done && (t.serves == null || t.name.isBlank()) -> Want(What.MORE)
        t.serves == null -> Want(What.SERVES)
        t.name.isBlank() -> Want(What.NAME)
        else -> doubt(t)?.let { Want(What.DOUBT, it.item.id) } ?: Want(What.SAVE)
    }
    /** An amount that would spoil most pots. Worth a question, never a refusal. */
    private fun doubt(t: Told): Put? { val all = t.grams; return t.pot.firstOrNull { p -> val most = STRONG[p.item.foodId]; most != null && p.how == How.SAID && p.item.id !in t.fine && p.item.grams >= 4 && p.item.grams > all * most } }

    /** Salt "to taste" and oil "for frying" grow with the pot until somebody names an amount. */
    private fun settle(t: Told): Told { if (t.pot.none { it.how == How.TASTE || it.how == How.FRY }) return t; val solid = t.pot.filter { it.how != How.TASTE && it.how != How.FRY && it.how != How.OPEN }; val all = solid.sumOf { it.item.grams }; val dry = solid.filter { it.item.foodId != "water" }.sumOf { it.item.grams }
        return t.copy(pot = t.pot.map { p -> val tsp = food(p.item.foodId)?.gramsOf("tsp"); if (tsp == null) p else if (p.how == How.TASTE) { val n = maxOf(.25, Math.round(all * .008 / tsp * 4) / 4.0); p.copy(item = p.item.copy(amount = n, unit = "tsp", grams = n * tsp)) } else if (p.how == How.FRY) { val n = maxOf(1.0, Math.round(dry * .08 / (tsp * 3)).toDouble()); p.copy(item = p.item.copy(amount = n, unit = "tbsp", grams = n * tsp * 3)) } else p }) }

    // ---------- what fingers do
    /** The other meaning of the word, with the amount that was said. */
    fun turn(t: Told, id: String): Grasped { val p = t.pot.firstOrNull { it.item.id == id } ?: return Grasped(t, emptyList()); val f = food(p.other) ?: return Grasped(t, emptyList()); val x = turned(p, f, null); return finish(t, t.swap(x), listOf(Did.Changed(x, p.item))) }
    private fun turned(p: Put, f: Food, q: Q?): Put { val n = if (q == null && p.how == How.OPEN) bare(f) else weigh(f, q ?: Q(p.item.amount, p.item.unit), 1.0) ?: bare(f); return n.copy(item = n.item.copy(id = p.item.id), other = p.item.foodId, how = if (q == null && p.how.guessed && n.how == How.SAID) How.GUESS else n.how) }
    fun touch(t: Told, i: MealItem) = finish(t, t.copy(pot = t.pot.map { if (it.item.id == i.id) Put(i.copy(sure = null), other = it.other) else it }, fine = t.fine + i.id), emptyList()).told
    fun drop(t: Told, id: String) = finish(t, t.copy(pot = t.pot.filter { it.item.id != id }, gone = (t.gone + t.pot.filter { it.item.id == id }).takeLast(12)), emptyList()).told
    fun add(t: Told, i: MealItem) = finish(t, t.copy(pot = t.pot + Put(i.copy(sure = null))), emptyList()).told
    fun forget(t: Told, word: String) = finish(t, t.copy(odd = t.odd.filter { it.word != word }), emptyList()).told
    /** The person showed what a word means. */
    fun solve(t: Told, word: String, f: Food): Grasped { val o = t.odd.firstOrNull { it.word == word } ?: return Grasped(t, emptyList()); val p = if (o.amount == null && o.unit == null && o.size == null) bare(f) else weigh(f, Q(o.amount, o.unit, o.size), 1.0) ?: bare(f); return finish(t, t.copy(pot = t.pot + p, odd = t.odd - o), listOf(Did.Added(p))) }
    fun with(t: Told, name: String = t.name, serves: Double? = t.serves, cooked: Double? = t.cooked, steps: List<String> = t.steps) = finish(t, t.copy(name = name, serves = serves, cooked = cooked, steps = steps), emptyList()).told
    /** Foods an unknown word may stand for. */
    fun maybe(word: String, limit: Int = 4) = raw.maybe(word, limit)

    fun recipe(t: Told) = Recipe(t.name.trim(), t.serves ?: 1.0, t.pot.map { it.item.copy(sure = if (it.how.guessed) .5 else null) }, t.cooked, t.steps.joinToString("\n"), look(t))
    /** A picture that fits the name, or what is in the pot. */
    fun look(t: Told): String { val w = Words.split(t.name); for (k in w.indices) foods.exact(w.drop(k).joinToString(" "))?.let { return it.look }; val big = t.items.filter { it.foodId != "water" }.maxByOrNull { it.grams } ?: return "plate"; val f = food(big.foodId); return when { f == null -> "plate"; f.id.startsWith("rice") -> "colourrice"; f.cat == "legume" -> "sambar"; f.cat == "vegetable" -> "poriyal"; f.cat == "dairy" -> "payasam"; f.cat == "meat" || f.cat == "fish" -> "curry_brown"; else -> "curry_red" } }

    // ---------- the text
    private inner class Run(val before: Told, val text: String) {
        var t = before; val did = ArrayList<Did>(); var fix = false; /** Touched in this text, newest last. */ val mine = ArrayList<String>(); val ask = before.want

        fun go(): Grasped {
            val l = pieces(text); for (p in l) { p.w = untimed(Words.split(prep(p.raw)).filter { it != "?" }); p.step = p.w.any(::verb) && lead(p.w, true) == null }
            // "Heat oil, add mustard, fry": the middle belongs to the steps too.
            for (i in l.indices) if (!l[i].step && l[i].w.any { it in PUTTING } && listOf(i - 1, i + 1).any { j -> l.getOrNull(j)?.let { it.step && it.sentence == l[i].sentence } == true }) l[i].step = true
            var i = 0; while (i < l.size) { val p = l[i]
                if (p.step) { var j = i; while (j + 1 < l.size && l[j + 1].step && l[j + 1].sentence == p.sentence) j++; val s = text.substring(p.from, l[j].to).trim(' ', ',', '\n'); for (x in i..j) mentioned(l[x].w); t = t.copy(steps = t.steps + s.replaceFirstChar { it.uppercase() }); did += Did.Step(s); i = j + 1; continue }
                piece(p, l.drop(i + 1).isNotEmpty()); i++ }
            return finish(before, t, did)
        }
        private fun same(f: Food): Put? = t.pot.lastOrNull { it.item.foodId == f.id }
        /** Also under a wider name: "the oil", "the chicken". Never a thing that only shares a word, like coconut and coconut milk. */
        private fun inPot(f: Food): Put? = same(f) ?: t.pot.filter { val o = food(it.item.foodId); o != null && (f.id == "sunflower_oil" && o.cat == "oil" && o.id !in setOf("ghee", "butter") || kin(f.id) == kin(o.id) && f.cat == o.cat) }.singleOrNull()
        /** A word with two meanings: what is in the pot already, else what fits the amount and the rest of the pot. */
        private fun mean(x: F, q: Q?, use: Boolean = false): F { val two = x.two ?: return x; val here = two.all.filter { id -> t.pot.any { it.item.foodId == id } }; val id = here.singleOrNull()?.takeIf { use || fix || q == null || t.pot.first { p -> p.item.foodId == it }.item.id !in mine } ?: two.pick(q?.unit ?: if (q?.vague != null) "pinch" else null, q?.n, t.items.mapNotNull { it.foodId }.toSet()).firstOrNull { raw[it] != null } ?: return x; return F(raw[id] ?: return x, x.sure, x.word, two, x.soft) }
        private fun marked(p: Put, x: F) = p.copy(other = x.two?.all?.firstOrNull { it != p.item.foodId && raw[it] != null } ?: if (x.sure < 1) raw.maybe(x.word, 3).firstOrNull { it.id != p.item.foodId }?.id else null, heard = x.word.takeIf { x.sure < 1 })
        private fun set(p: Put) { val old = t.pot.firstOrNull { it.item.id == p.item.id }; if (old == null) { t = t.copy(pot = t.pot + p); did += Did.Added(p) } else { t = t.swap(p); val a = did.indexOfFirst { it is Did.Added && it.put.item.id == p.item.id }; if (a >= 0) did[a] = Did.Added(p) else if (old.how == How.OPEN) did += Did.Added(p) else if (old.item != p.item) { did.removeAll { it is Did.Changed && it.put.item.id == p.item.id }; did += Did.Changed(p, old.item) } }; mine -= p.item.id; mine += p.item.id }

        /** Ingredients inside a cooking step: new ones are taken, known ones stay as they are. */
        private fun mentioned(w: List<String>) { for (c in chunks(tokens(w, false))) for ((f0, q) in pairs(c).first) { val f = mean(f0, q); val old = inPot(f.f); if (old != null) { if (old.how == How.OPEN && q != null) weigh(f.f, q, f.sure)?.let { set(it.copy(item = it.item.copy(id = old.item.id))) }; continue }; if (f.f.recipe != null && raw[f.f.id] == null || q == null && f.f.id == "water") continue; val p = (if (q == null) bare(f.f) else weigh(f.f, q, f.sure)) ?: continue; set(marked(dry(p, f), f)) } }

        private fun piece(p: Piece, more: Boolean) {
            var w = p.w.filter { it != "," }; if (w.isEmpty()) return; val k = w.joinToString(" ")
            if (k in DONE) { t = t.copy(done = true); return }
            if (w.all { it in NO || it in FIXING || it in POLITE } && w.any { it in NO || it in FIXING } && !(ask.what == What.SERVES && "me" in w)) { fix = true; return }
            if (w.all { it in YES || it in POLITE }) return
            if (w.any { it in FIXING } || w[0] in NO && w.any { Words.number(it) != null || it in RATHER }) fix = true
            weighed(w)?.let { t = t.copy(cooked = it); did += Did.Cooked(it); return }
            served(w)?.let { (n, rest) -> t = t.copy(serves = n); did += Did.Serves(n); w = rest; weighed(w)?.let { g -> t = t.copy(cooked = g); did += Did.Cooked(g); return }; if (w.all { it in FILL || it in POLITE || it in YES }) return }
            if (named(p, w)) return
            if (asked(w) || scaled(w) || swapped(w) || removed(w) || back(w)) return
            put(w, p)
        }

        private fun weighed(w: List<String>): Double? { if (w.none { it in WEIGHS || it in COOKED }) return null; val x = tokens(w, false); if (x.any { it is F }) return null; val q = amounts(x).singleOrNull() ?: return null; val g = when (q.unit) { "g" -> q.n; "kg" -> (q.n ?: 1.0) * 1000; else -> null } ?: return null; return g.takeIf { it in 20.0..50_000.0 } }
        private fun served(w: List<String>): Pair<Double, List<String>>? {
            for (i in w.indices) { val n = Words.number(w[i])?.takeIf { it in .5..100.0 } ?: continue; val next = w.getOrNull(i + 1); val far = w.getOrNull(i + 2)
                if (next in PEOPLE && (next != "per" || i + 2 == w.size || far !in EVERY_UNIT)) { var a = i; while (a > 0 && w[a - 1] in FEEDING) a--; return n to w.subList(0, a) + w.drop(i + 2) }
                if (next == "of" && far == "us") return n to w.subList(0, i) + w.drop(i + 3)
                if (i > 0 && (w[i - 1] in FEEDS || w[i - 1] in ABOUT && w.getOrNull(i - 2) in FEEDS) && next !in EVERY_UNIT) { var a = i; while (a > 0 && (w[a - 1] in FEEDING || w[a - 1] in FEEDS)) a--; return n to w.subList(0, a) + w.drop(i + 1) }
                if (i > 0 && w[i - 1] == "for" && i == w.lastIndex || i > 1 && w[i - 1] == "of" && w[i - 2] == "family") { var a = i; while (a > 0 && w[a - 1] in FEEDING) a--; return n to w.subList(0, a) + w.drop(i + 1) } }
            if (ask.what == What.SERVES && mine.isEmpty()) { val x = tokens(w, false); if (x.none { it is F || it is U }) x.filterIsInstance<N>().lastOrNull()?.let { return it.v.coerceIn(.5, 100.0) to emptyList() }; if (w.any { it == "me" || it == "myself" || it == "enakku" || it == "எனக்கு" } && w.none { it in REMOVE }) return 1.0 to emptyList() }
            return null
        }
        private fun named(p: Piece, w: List<String>): Boolean {
            val x = lead(w, true) ?: if (w.any { Words.number(it) != null || it in REMOVE || it in FIXING }) null else if (p.colon && w.size <= 6) w else if (t.name.isBlank() && t.pot.isEmpty() && dish(w)) w else null
            val y = x?.filter { it !in POLITE || it == "my" }?.dropWhile { it in ARTICLE }?.takeIf { it.isNotEmpty() && it.size <= 7 } ?: return false
            if (p.colon && y.all { it in setOf("ingredients", "recipe", "பொருட்கள்", "method", "steps") }) return true
            val s = pretty(p.raw, y); t = t.copy(name = s); did += Did.Named(s); return true
        }

        /** A question about food in the middle of the recipe. It is answered, and the talk goes on where it was. */
        private fun asked(w: List<String>): Boolean {
            if (w.none { it in ASKING } || w.any { Words.number(it) != null || it in REMOVE }) return false; val word = w.firstOrNull { it in Words.PROTEINISH }; val x = tokens(w.filter { it != word }, false).filterIsInstance<F>().lastOrNull()?.let { mean(it, null, true).f }
            if (word != null) { val own = find(listOf(word)); if (x == null && own != null && inPot(own) != null) did += Did.Fact(own, null) else if (x != null || t.pot.isNotEmpty()) did += Did.Fact(x, Words.PROTEINISH.getValue(word)) else return false; return true }
            if (x == null || inPot(x) == null) return false; did += Did.Fact(x, null); return true
        }
        /** "Put the onions back". */
        private fun back(w: List<String>): Boolean {
            if (w.none { it in BACK } || t.gone.isEmpty()) return false; val x = tokens(w, false); if (amounts(x).any { it.full }) return false; val f = x.filterIsInstance<F>(); if (f.isEmpty() && x.any { it is W && it.w !in BACK }) return false
            val l = if (f.isEmpty()) listOf(t.gone.last()) else f.mapNotNull { y -> t.gone.lastOrNull { it.item.foodId == y.f.id || it.item.foodId in y.two?.all.orEmpty() } }.filter { g -> same(food(g.item.foodId) ?: return@filter false) == null }; if (l.isEmpty()) return false
            l.forEach { g -> t = t.copy(gone = t.gone - g); set(g.copy(how = if (g.how == How.SAID) How.GUESS else g.how)) }; return true
        }

        private fun scaled(w: List<String>): Boolean {
            val by = w.firstNotNullOfOrNull { FACTOR[it] } ?: return false; val rest = w.filter { it !in FACTOR }; val x = tokens(rest, false); if (x.any { it is U }) return false
            val f = x.filterIsInstance<F>().mapNotNull { inPot(mean(it, null, true).f) }; val all = w.any { it in ALL }; val make = w.any { it in MAKING } || w.any { it in setOf("double", "halve", "triple") }
            if (x.any { it is F }) { if (f.isEmpty() || !make && !fix) return false; f.forEach { scale(it, by) }; did += Did.Scaled(by, f.map { it.item }); return true }
            if (!all && !make && w.size > 2 || t.pot.isEmpty()) return false
            val one = if (all) null else t.pot.singleOrNull { it.item.id in (mine.takeLast(1).ifEmpty { before.last }) }?.takeIf { t.pot.size > 1 && w.any { x -> x == "it" || x == "that" || x == "adha" || x == "adhai" || x == "அதை" } }
            if (one != null) { scale(one, by); did += Did.Scaled(by, listOf(one.item)) } else { t.pot.filter { it.how != How.OPEN }.forEach { scale(it, by) }; t = t.copy(cooked = t.cooked?.times(by)); did += Did.Scaled(by, emptyList()) }
            return true
        }
        private fun scale(p: Put, by: Double) { val i = p.item; t = t.swap(p.copy(item = i.copy(amount = i.amount * by, grams = i.grams * by), how = if (p.how == How.TASTE || p.how == How.FRY) How.GUESS else p.how)) }

        /** "ghee instead of oil", "replace oil with ghee", "oil badhila ghee". */
        private fun swapped(w: List<String>): Boolean {
            val i = w.indexOfFirst { it == "instead" || it in INSTEAD }; val x = w.indexOfFirst { it in setOf("replace", "swap", "change") }; if (i < 0 && x < 0) return false
            fun first(l: List<String>) = chunks(tokens(l, false)).flatMap { pairs(it).first }.firstOrNull { it.first.f.id.isNotEmpty() }
            val a: Pair<F, Q?>?; val b: Pair<F, Q?>?
            if (i >= 0 && w[i] == "instead") { val r = w.drop(i + 1).dropWhile { it == "of" }; val cut = r.indexOfFirst { it in setOf("use", "add", "put", "take") }; val l = first(w.take(i)); a = first(if (cut > 0) r.take(cut) else r); b = l ?: if (cut > 0) first(r.drop(cut)) else chunks(tokens(r, false)).flatMap { pairs(it).first }.getOrNull(1) }
            else if (i >= 0) { a = first(w.take(i)); b = first(w.drop(i + 1)) }
            else { val c = w.withIndex().indexOfFirst { (j, s) -> j > x && s in setOf("with", "by", "to", "for") }; if (c < 0) return false; a = first(w.subList(x + 1, c)); b = first(w.drop(c + 1)) }
            val old = a?.let { inPot(mean(it.first, null, true).f) } ?: return false; if (b == null) return false; val y = mean(b.first, b.second ?: Q(old.item.amount, old.item.unit)); val f = y.f
            val new = b.second?.let { weigh(f, it, 1.0) } ?: weigh(f, Q(old.item.amount, old.item.unit), 1.0)?.takeIf { old.how != How.OPEN } ?: bare(f)
            t = t.copy(pot = t.pot.map { if (it === old) marked(new, y) else it }, gone = (t.gone + old).takeLast(12)); did += Did.Removed(old.item); did += Did.Added(new); mine += new.item.id; return true
        }
        private fun removed(w: List<String>): Boolean {
            val hard = w.any { it in REMOVE }; val x = tokens(w, false); val f = x.filterIsInstance<F>(); /* "No ghee" takes it out, "no, it is moong dal" puts something right. */ val soft = (w[0] == "no" && w.none { it in RATHER } && f.none { y -> t.pot.any { it.other == y.f.id } } || w.any { it in Words.WITHOUT }) && f.isNotEmpty() && amounts(x).none { it.full }
            if (!hard && !soft) return false
            if (f.isEmpty()) { if (w.none { it in STRONG_REMOVE }) return false; /* A name nobody knows must never cost another thing its place. */ x.filterIsInstance<W>().map { it.w }.filter { it !in IT }.let { if (it.isNotEmpty()) { did += Did.Lost(it.joinToString(" ")); return true } }; val i = t.pot.lastOrNull { it.item.id in (mine.takeLast(1).ifEmpty { before.last.takeLast(1) }) } ?: return false; t = t.copy(pot = t.pot - i, gone = (t.gone + i).takeLast(12)); did += Did.Removed(i.item); return true }
            for (y0 in f) { val y = mean(y0, null, true); val i = inPot(y.f); if (i == null) did += Did.Absent(y.f) else { t = t.copy(pot = t.pot - i, gone = (t.gone + i).takeLast(12)); did += Did.Removed(i.item) } }; return true
        }

        /** "Half a spoon each of": the amount goes on to the next names of the sentence. */ private var share: Pair<Int, Q>? = null
        private fun put(w: List<String>, p: Piece) {
            val plus = w.any { it in PLUS }; val x = tokens(w, true); val all = amounts(x); if (x.any { it is Each }) share = all.firstOrNull { it.full }?.let { p.sentence to it }; val each = x.any { it is Each } || all.isEmpty() && share?.first == p.sentence; val shared = if (each) share?.second else null; val chunks = chunks(x); var any = false
            for (c in chunks) { val (pairs, left, odd) = pairs(c)
                for ((f0, q0) in pairs) { any = true; val f = mean(f0, q0); if (q0 != null) q0.many = f.word.endsWith("s")
                    // The same thing, or its wider name in a later turn. Two things of one sentence stay two.
                    val old = same(f.f) ?: inPot(f.f)?.takeIf { q0 == null || fix || it.item.id !in mine }
                    if (old == null && f.f.recipe != null && f.f.conf != "yours" && raw[f.f.id] == null && f.f.id !in t.fine) { if (t.odd.none { it.dish == f.f.id }) t = t.copy(odd = t.odd + Odd(f.word, q0?.n, q0?.unit, q0?.size, f.f.id)); continue }
                    if (old == null && fix) { val p = t.pot.lastOrNull { it.other == f.f.id }; if (p != null) { set(turned(p, f.f, q0)); continue } }
                    val q = (q0 ?: shared)?.takeUnless { it.vague == "little" && !it.full && old != null && w.any { x -> x in LESS || x in MORE } }
                    if (q == null) { if (old == null) set(marked(bare(f.f), f)) else { val by = if (w.any { it in LESS }) .75 else if (w.any { it in MORE }) 1.25 else null; if (by != null && old.how != How.OPEN) set(Put(old.item.copy(amount = old.item.amount * by, grams = old.item.grams * by), How.GUESS)) else if (old.item.id !in mine) mine += old.item.id }; continue }
                    val n = dry(weigh(f.f, q, f.sure) ?: bare(f.f), f)
                    if (old == null) set(marked(n, f)) else if (old.how != How.OPEN && n.how != How.OPEN && (plus || old.item.id in mine && !fix)) set(join(old, n)) else set(n.copy(item = n.item.copy(id = old.item.id), other = old.other)) }
                if (pairs.isEmpty()) { val q = left.firstOrNull { it.full } ?: left.firstOrNull()
                    if (odd.isNotEmpty() && (q != null || each && shared != null || (odd.size <= 3 && (ask.what in setOf(What.START, What.MORE) || w.any { it in PUTTING || it in JOINING })))) { val z = q ?: shared; any = true; val o = Odd(odd.take(3).joinToString(" "), z?.n, z?.unit, z?.size); if (t.odd.none { it.word == o.word }) t = t.copy(odd = t.odd + o) }
                    else if (q != null && loose(q)) any = true } }
            if (!any && w.any { it !in FILL && it !in POLITE && it !in FIXING && it !in PUTTING }) did += Did.Lost(p.raw.trim())
        }
        /** An amount alone: the answer to a question, or it belongs to what was named last. */
        private fun loose(q: Q): Boolean {
            val id = mine.lastOrNull()?.takeIf { m -> fix || t.pot.first { it.item.id == m }.how == How.OPEN } ?: ask.about.takeIf { mine.isEmpty() && ask.what == What.AMOUNT } ?: before.last.singleOrNull()?.takeIf { mine.isEmpty() && fix } ?: return false
            val old = t.pot.firstOrNull { it.item.id == id } ?: return false; val f = food(old.item.foodId) ?: return false
            if (q.unit == null && q.size == null && q.n != null && old.how != How.OPEN) q.unit = old.item.unit
            val n = weigh(f, q, 1.0) ?: return false; set(n.copy(item = n.item.copy(id = id))); return true
        }
        private fun join(a: Put, b: Put): Put { val how = if (a.how.guessed || b.how.guessed) How.GUESS else How.SAID; return if (a.item.unit == b.item.unit) Put(a.item.copy(amount = a.item.amount + b.item.amount, grams = a.item.grams + b.item.grams), how) else { val g = a.item.grams + b.item.grams; val r = if (g < 20) Math.round(g * 10) / 10.0 else Math.round(g).toDouble(); Put(a.item.copy(amount = r, unit = "g", grams = r), how) } }
    }

    // ---------- words
    /** Where one thing ends and the next begins. The places in the text are kept, so that steps stay word for word. */
    private fun pieces(s: String): List<Piece> { val out = ArrayList<Piece>(); var from = 0; var n = 0; for (m in PARTS.findAll(s).map { it.range to it.value }.toList() + (s.length until s.length to ".")) { val (r, v) = m; if (r.first > from) { val x = s.substring(from, r.first); if (x.isNotBlank()) out += Piece(from, r.first, x, v.trim().startsWith(":"), n) }; if (v.any { it in ".!?\n" } || v.isEmpty()) n++; from = maxOf(from, if (v.trim().all { it.isLetter() || it.isWhitespace() || it in '\u0b80'..'\u0bff' }) r.first + v.length else r.last + 1) }; return out }
    private fun prep(s: String): String { var x = " " + s.lowercase() + " "; for ((r, y) in PREP) x = r.replace(x, y); return x }
    /** Minutes, whistles and flames are no amounts. */
    private fun untimed(w: List<String>): List<String> { val out = ArrayList<String>(); for (x in w) { if (x in TIME) { while (out.isNotEmpty() && (Words.number(out.last()) != null || out.last() in setOf("to", "or", "a", "for", "about", "another"))) out.removeAt(out.lastIndex) } else out += x }; return out }
    private fun verb(x: String) = x in COOK || COOK_TA.any { x.startsWith(it) }
    private fun dish(w: List<String>): Boolean { for (k in w.indices) { val s = w.drop(k).joinToString(" "); if (raw.exact(s) != null) return false; val f = foods.exact(s) ?: continue; return !f.isIngredient() && f.recipe != null }; return false }
    /** The words after "call it", "I want to make" or before "seiya poren". [strict]: some of these only count before the name of a dish. */
    private fun lead(w: List<String>, strict: Boolean): List<String>? {
        fun at(l: List<String>): Int { for (i in 0..w.size - l.size) if (w.subList(i, i + l.size) == l) return i + l.size; return -1 }
        fun clean(x: List<String>): List<String> { return x.dropWhile { it in ARTICLE } }
        for (l in CALLED) { val i = at(l); if (i in 1 until w.size) { val x = clean(w.drop(i)); if (x.isNotEmpty() && x.none { Words.number(it) != null }) return x } }
        for (l in THIS) { val i = at(l); if (i in 1 until w.size) { val x = clean(w.drop(i)).takeWhile { it !in setOf("recipe", "like", "today", "now") }; if (x.isNotEmpty() && x.none { Words.number(it) != null } && (!strict || dish(x))) return x } }
        val i = w.indexOfFirst { it in MAKE_TA }; if (i > 0) { val x = clean(w.take(i)).filter { it !in setOf("idhu", "ithu", "இது", "naan", "நான்", "innaiku", "இன்னைக்கு") }; if (x.isNotEmpty() && x.none { Words.number(it) != null } && (!strict || dish(x))) return x }
        return null
    }
    /** The person's own spelling of these words. */
    private fun pretty(raw: String, x: List<String>): String { val s = x.toMutableList(); val out = raw.split(Regex("\\s+")).filter { r -> val y = Words.split(r).filter { it != "," && it != "?" }; if (y.isNotEmpty() && y.all { it in s }) { y.forEach { s.remove(it) }; true } else false }.joinToString(" ") { it.trim(',', '.', '!', '?', ':', ';', '"', '“', '”') }; return out.ifBlank { x.joinToString(" ") }.take(80).replaceFirstChar { it.uppercase() } }

    private fun find(w: List<String>): Food? { val s = w.joinToString(" "); return raw.exact(s) ?: solid(s) ?: foods.exact(s) }
    /** Names without their gaps, the way they sound: "moongdal", "coco nut oil", "murunga kai". One sound of two things finds neither. */
    private val solids: Map<String, Food> by lazy { val m = HashMap<String, Food?>(); fun put(n: String, f: Food) { val k = bone(n); if (k.length >= 4) { if (k in m && m[k]?.id != f.id) m[k] = null else m[k] = f } }; for (f in raw.all) (listOf(f.en, f.ta) + f.alias).forEach { put(it, f) }; for (f in raw.all) for ((n, k) in f.said) if (k == 0) m[bone(n)] = f; for ((id, l) in HEARD) raw[id]?.let { f -> l.split(';').forEach { m[bone(it)] = f } }; val out = HashMap<String, Food>(); for ((k, f) in m) if (f != null) out[k] = f; out }
    private fun bone(s: String) = Foods.sound(Foods.norm(s)).replace(" ", "").let { twice.replace(it, "$1") }
    private val twice = Regex("([a-z])\\1+")
    private fun solid(s: String): Food? { val k = Foods.norm(s); if (k in Common.WORDS) return null; return (listOf(k) + Words.stems(k)).firstNotNullOfOrNull { solids[bone(it)] } }
    /** Several words that are one letter away from a name: "pacha molaga", "garam masal". Only when they mean nothing by themselves. */
    private fun almost(w: List<String>): Food? { if (w.any { it.length < 3 || it[0] !in 'a'..'z' || it in Words.STOP || it in PUTTING || it in REMOVE || it in POLITE || it in NO || it in ASKING || it in Common.WORDS || verb(it) } || w.count { raw.exact(it) == null && it !in FILL } == 0) return null; val k = bone(w.joinToString(" ")); if (k.length < 8) return null
        var hit: Food? = null; for ((n, f) in solids) if (n[0] == k[0] && kotlin.math.abs(n.length - k.length) < 2 && Foods.distance(n, k, 1) <= 1) { if (hit != null && hit.id != f.id) return null; hit = f }; return hit }
    /** "thakkaliya eduthudu", "vengayatha": the thing something is done to, in English letters. */
    private fun bend(x: String): Food? { if (x.length < 6 || x in Common.WORDS || x[0] !in 'a'..'z') return null; for ((a, b) in listOf("athai" to "am", "atha" to "am", "yai" to "", "ya" to "", "ai" to "", "a" to "")) if (x.endsWith(a) && x.length - a.length >= 4) find(listOf(x.removeSuffix(a) + b))?.let { return it }; return null }
    private fun tokens(w: List<String>, guess: Boolean): List<T> {
        val out = ArrayList<T>(); var i = 0; val garlic = w.any { raw.exact(it)?.id == "garlic" }
        outer@ while (i < w.size) { val x = w[i]
            if (x == "," || x == "+" || x == "&" || x in JOINING) {
                // "one and a half", "a cup and a half"
                if (x == "and" || x == "&") { val j = if (w.getOrNull(i + 1) == "a") i + 2 else i + 1; val h = w.getOrNull(j)?.let(Words::number); val a = out.indexOfLast { it is N }; if (h != null && h < 1 && a >= 0 && a >= out.size - 2 && (out.last() is N || out.last() is U) && w.getOrNull(j + 1).let { it == null || out.last() is N || find(listOf(it)) != null || it == "of" }) { out[a] = N((out[a] as N).v + h); i = j + 1; continue } }
                out += Cut; i++; continue }
            for (n in minOf(raw.longest, w.size - i) downTo 2) { val s = w.subList(i, i + n); if (s.any { it == "," || it == "+" || it == "&" || it in JOINING || Words.number(it) != null || it.startsWith("x") && it in VAGUE }) continue; if (s.first() in EVERY_UNIT && s.first() !in SIZES && out.lastOrNull() !is U) continue; if (garlic && (s.first() in PAL || s.last() in PAL)) continue; val j = s.joinToString(" "); val f = raw.exact(j) ?: solid(j); if (f != null) { out += F(f, 1.0, j, two(j)); i += n; continue@outer }; almost(s)?.let { out += F(it, .8, j); i += n; continue@outer }; /* "Boiled moong dal" is no boiled moong and a dal. */ if (s.first() in SOFT && (n..minOf(raw.longest, w.size - i - 1)).any { m -> raw.exact(w.subList(i + 1, i + 1 + m).joinToString(" ")) != null }) continue; foods.exact(j)?.let { out += F(it, 1.0, j); i += n; continue@outer } }
            // "a teaspoon of sombu": the spice, though a sombu is also a vessel
            if (out.lastOrNull() is U && (x in UNITS || x in Words.UNITS)) raw.exact(x)?.let { out += F(it, 1.0, x); i++; continue@outer }
            VAGUE[x]?.let { out += V(it); i++; continue@outer }
            if (x in EACH) { out += Each; i++; continue }
            if (x in PAL) { if (garlic) { out += U("clove"); i++; continue } }
            if (x == "a" || x == "an") { val y = w.getOrNull(i + 1); if (y != null && Words.number(y) == null && y !in VAGUE) out += N(1.0); i++; continue }
            val n = Words.number(x) ?: FACTOR[x]?.takeIf { it < 1 }
            if (n != null) { val a = out.lastOrNull(); val y = w.getOrNull(i + 1); val z = w.getOrNull(i + 2)
                if (n == 1.0 && y != null && !(x[0].isDigit() && ('/' in y || y.any { it in "½¼¾" })) && Words.number(y).let { it != null && it < 1 }) { i++; continue } // "one half", "oru arai"
                if (a is N && n < 1 && a.v >= 1) { out[out.lastIndex] = N(a.v + n); i++; continue }
                if (a is N && n == 100.0 && a.v < 10) { out[out.lastIndex] = N(a.v * 100); i++; continue }
                if (n == 3.0 && y in setOf("quarter", "quarters")) { out += N(.75); i += 2; continue }
                val far = z?.let(Words::number); if ((y == "or" || y == "to") && far != null && far > n) { out += N(far, true); i += 3; continue }
                // "rendu moonu thakkali": two or three
                if (a is N && n == a.v + 1 && !x[0].isDigit() && out.getOrNull(out.size - 2) !is F) { out[out.lastIndex] = N(n, true); i++; continue }
                out += N(n); i++; if (w.getOrNull(i) == "a") i++; continue }
            SIZES[x]?.let { out += Z(it); i++; continue@outer }
            (UNITS[x] ?: Words.UNITS[x])?.let { out += U(it); i++; continue@outer }
            if (x in FILL || x in POLITE || x in PUTTING || x in FIXING || x in PLUS || x in REMOVE || x in LESS || x in MORE || x in NO || verb(x)) { i++; continue }
            find(listOf(x))?.let { out += F(it, 1.0, x, two(x)); i++; continue@outer }
            bend(x)?.let { out += F(it, 1.0, x); i++; continue@outer }
            if (guess && x !in Common.WORDS && x.length > if (x[0] in '஀'..'௿') 7 else 5) raw.near(x)?.let { out += F(it, .6, x); i++; continue@outer }
            if (x !in Common.WORDS && x.length > 2 && x !in COOKED && x !in Words.STOP) out += W(x); i++ }
        // "Cooked dal" that the list does not have as such: the raw one, by its dry weight.
        for (k in out.indices) { val f = out[k]; if (f is F && f.f.state == "raw" && (f.f.cat == "legume" || f.f.cat == "grain") && w.any { it in SOFT } && w.indexOfFirst { it in SOFT }.let { a -> f.word.substringBefore(' ') == w.getOrNull(a + 1) }) out[k] = F(f.f, f.sure, f.word, f.two, true) }
        return out
    }
    private fun chunks(t: List<T>): List<List<T>> { val out = ArrayList<MutableList<T>>().apply { add(ArrayList()) }; for (x in t) if (x is Cut) out += ArrayList<T>() else out.last() += x; return out.filter { it.isNotEmpty() } }
    private fun amounts(t: List<T>): List<Q> = elements(t).filterIsInstance<Q>()
    /** Numbers, sizes and units that stand together become one amount. */
    private fun elements(t: List<T>): List<Any> { val out = ArrayList<Any>(); var q: Q? = null
        for (x in t) { fun open(): Q { val n = Q(); out += n; q = n; return n }
            when (x) { is N -> { val c = q?.takeIf { it.n == null && it.vague == null } ?: open(); c.n = x.v; c.about = x.about }; is U -> { val c = q?.takeIf { it.unit == null && it.vague == null } ?: open(); c.unit = x.u }; is Z -> { val c = q?.takeIf { it.size == null && it.vague == null } ?: open(); c.size = x.s }; is V -> { open().vague = x.kind; q = null }; is F -> { out += x; q = null }; is W -> out += x; else -> {} } }
        return out }
    /** Who belongs to which amount: people say "2 onions" and "onions 2", also in one breath. */
    private fun pairs(t: List<T>): Triple<List<Pair<F, Q?>>, List<Q>, List<String>> {
        val all = elements(t); val e = all.filter { it is F || it is Q }; val odd = all.filterIsInstance<W>().map { it.w }; if (e.none { it is F }) return Triple(emptyList(), e.filterIsInstance<Q>(), odd)
        val first = e.first() is Q; val best = DoubleArray(e.size + 2); val take = BooleanArray(e.size)
        for (i in e.indices.reversed()) { best[i] = best[i + 1]; val a = e[i]; val b = e.getOrNull(i + 1) ?: continue; if ((a is F) == (b is F)) continue; val q = (if (a is Q) a else b) as Q; val f = (if (a is F) a else b) as F
            var s = if (q.full) 10.0 else 9.0; if ((a is Q) == first) s += .5; if (q.vague == "fry" && f.f.cat != "oil") s = .1
            // "salt 2 onions": nobody counts salt
            if (a is F && q.n != null && q.unit == null && q.size == null && small(a.f) && a.f.gramsOf("piece") == null && e.getOrNull(i + 2) is F) s = 1.0
            if (s + best[i + 2] > best[i]) { best[i] = s + best[i + 2]; take[i] = true } }
        val out = ArrayList<Pair<F, Q?>>(); val left = ArrayList<Q>(); var i = 0
        while (i < e.size) { val a = e[i]; if (take[i]) { val b = e[i + 1]; out += if (a is F) a to b as Q else (b as F) to a as Q; i += 2 } else { if (a is F) out += a to null else left += a as Q; i++ } }
        return Triple(out, left, odd)
    }

    // ---------- weights
    private fun small(f: Food) = f.id in AROMA || f.cat == "condiment" && f.id !in COUNTS && (f.gramsOf(f.def.name) ?: 1.0) * f.def.value <= 10
    private fun put(f: Food, n: Double, u: String, g: Double, how: How, sure: Double) = Put(MealItem(foodId = f.id, name = f.en, ta = f.ta, amount = n, unit = u, grams = g, per100 = f.n, source = f.src, conf = f.conf, look = f.look, sure = if (sure < 1) sure else null), how)
    private fun common(f: Food): Put { val g = f.gramsOf(f.def.name)?.times(f.def.value) ?: f.def.value; return put(f, f.def.value, f.def.name, g, How.GUESS, 1.0) }
    /** Named without an amount: spices are guessed, everything that counts is asked. */
    private fun bare(f: Food): Put = if (f.id == "salt") common(f).copy(how = How.TASTE) else if (small(f)) common(f) else common(f).copy(how = How.OPEN)
    private fun vague(f: Food, kind: String): Put { val tsp = f.gramsOf("tsp"); return when (kind) {
        "taste" -> if (f.id == "salt") common(f).copy(how = How.TASTE) else if (f.id == "water") bare(f) else common(f)
        "fry" -> if (f.cat == "oil" && tsp != null) common(f).copy(how = How.FRY) else bare(f)
        "temper" -> if (f.cat == "oil" && tsp != null) put(f, 1.0, "tbsp", tsp * 3, How.GUESS, 1.0) else bare(f).let { if (it.how == How.OPEN) common(f) else it }
        "lemon" -> put(f, 25.0, "g", 25.0, How.GUESS, 1.0); "nelli" -> put(f, 10.0, "g", 10.0, How.GUESS, 1.0)
        else -> if (f.id == "tamarind") put(f, 10.0, "g", 10.0, How.GUESS, 1.0) else if (f.cat == "oil" && tsp != null) put(f, 1.0, "tsp", tsp, How.GUESS, 1.0) else if (f.id == "water") put(f, .5, "cup", 100.0, How.GUESS, 1.0) else if (f.cat == "condiment" && tsp != null) put(f, .25, "tsp", tsp / 4, How.GUESS, 1.0) else if (f.gramsOf("tbsp") != null) put(f, 1.0, "tbsp", f.gramsOf("tbsp")!!, How.GUESS, 1.0) else common(f).let { it.copy(item = it.item.copy(amount = it.item.amount / 2, grams = it.item.grams / 2)) } } }

    /** An amount in kitchen words becomes grams. What the list does not know is worked out from its cup or spoon, and marked. */
    private fun weigh(f: Food, q: Q, sure: Double): Put? {
        q.vague?.let { return vague(f, it) }; if (q.unit in setOf("small", "medium", "large")) { q.size = q.unit; q.unit = null }; val n = q.n ?: 1.0; if (n <= 0) return null; var how = if (q.about || q.n == null) How.GUESS else How.SAID
        val ml = f.gramsOf("cup")?.div(Nutrition.CUP_ML) ?: f.gramsOf("tbsp")?.div(15) ?: f.gramsOf("tsp")?.div(5) ?: if (f.cat == "drink" || f.cat == "dairy") 1.0 else null
        val s = when (q.size) { "small" -> .7; "large" -> 1.35; else -> 1.0 }; fun vol(x: Double, sureOf: Boolean): Double { if (!sureOf || ml == null) how = How.GUESS; return x * (ml ?: .7) }
        var unit = q.unit ?: ""
        val one: Double = when (q.unit) {
            "g" -> 1.0; "kg" -> 1000.0; "oz" -> { unit = "g"; return put(f, Math.round(n * 28.35).toDouble(), "g", n * 28.35, how, sure) }; "lb" -> return put(f, Math.round(n * 453.6).toDouble(), "g", n * 453.6, how, sure)
            "ml" -> vol(1.0, true); "l" -> vol(1000.0, true)
            "tsp", "tbsp", "cup" -> { if (q.size != null) how = How.GUESS; if (q.unit == "cup" && f.id == "tamarind") { how = How.GUESS; 15.0 } else (f.gramsOf(q.unit!!) ?: vol(when (q.unit) { "tsp" -> 5.0; "tbsp" -> 15.0; else -> 200.0 }, true)) * if (q.unit == "cup") s else 1.0 }
            "glass" -> { if (q.size != null) how = How.GUESS; if (f.id == "tamarind") { how = How.GUESS; 15.0 } else vol(glassMl * s, true) }
            "tumbler" -> { if (q.size != null) how = How.GUESS; vol(150 * s, true) }
            "ladle" -> { how = How.GUESS; f.gramsOf("ladle") ?: vol(60 * s, false) }; "katori" -> { how = How.GUESS; f.gramsOf("katori") ?: vol(125 * s, false) }; "bowl" -> { how = How.GUESS; f.gramsOf("bowl") ?: vol(200 * s, false) }; "plate" -> { how = How.GUESS; f.gramsOf("plate") ?: vol(250 * s, false) }
            "pinch" -> { how = How.GUESS; f.gramsOf("pinch") ?: (f.gramsOf("tsp") ?: 3.0) / 8 }
            "handful" -> { how = How.GUESS; (f.gramsOf("handful") ?: 30.0) * s }
            "leaf" -> f.gramsOf("leaf") ?: .2; "clove" -> 3.0
            "stick" -> f.gramsOf("stick") ?: f.gramsOf("piece") ?: 2.0.also { how = How.GUESS }
            "inch" -> { how = How.GUESS; if (f.id == "cinnamon") 1.5 else 6.0 }
            "sprig" -> { how = How.GUESS; f.gramsOf("sprig") ?: 2.0 }
            "bunch" -> { how = How.GUESS; BUNCH[f.id] ?: 150.0 }
            "packet" -> return bare(f).copy(how = How.OPEN)
            "slice" -> f.gramsOf("slice") ?: f.gramsOf("piece") ?: 15.0.also { how = How.GUESS }
            "piece" -> { if (q.size != null) how = How.GUESS; (f.gramsOf("piece") ?: f.gramsOf("slice") ?: 10.0.also { how = How.GUESS }) * s }
            else -> {
                if (q.size == null && f.id == "curry_leaves" && n >= 4) { unit = "leaf"; f.gramsOf("leaf") ?: .2 }
                else if (q.size == null && n >= 30 && !(q.many && (f.gramsOf("piece") ?: f.gramsOf("medium") ?: 0.0) >= 20)) { unit = "g"; how = How.GUESS; 1.0 }
                else if (q.size != null && f.gramsOf(q.size!!) != null) { unit = q.size!!; f.gramsOf(unit)!! }
                else if (WHOLE[f.id] != null) { val g = WHOLE.getValue(f.id) * n * s; return put(f, Math.round(g).toDouble(), "g", g, How.GUESS, sure) }
                else if (f.id == "garlic") { unit = "clove"; 3.0 } else if (f.id == "drumstick") { unit = "large"; f.gramsOf("large") ?: 120.0 } else if (f.gramsOf("leaf") != null && f.gramsOf("sprig") == null) { unit = "leaf"; f.gramsOf("leaf")!! }
                else if (f.gramsOf("piece") != null) { unit = "piece"; if (q.size != null) how = How.GUESS; f.gramsOf("piece")!! * s } else if (f.gramsOf("medium") != null) { unit = "medium"; f.gramsOf("medium")!! }
                else { unit = f.def.name; how = How.GUESS; if (unit == "g") { unit = "cup"; vol(200.0, false) } else f.gramsOf(unit) ?: return null } } }
        val g = one * n; return if (g > if (q.many) 50_000 else 20_000) null else put(f, n, unit, g, how, sure)
    }

    /** A kitchen word that stands for one thing or another. [pick] says which is likelier with this unit, this count and this pot. */
    private class Two(val all: List<String>, val pick: (String?, Double?, Set<String>) -> List<String>)
    private fun two(w: String): Two? = TWO[w] ?: TWO[w.removeSuffix("es")] ?: TWO[w.removeSuffix("s")] ?: raw.choices(w).takeIf { it.size > 1 && far(it[0], it[1]) }?.map { it.id }?.let { l -> Two(l) { _, _, _ -> l } }
    /** Worth offering only when the choice changes the count. */
    private fun far(a: Food, b: Food): Boolean { val x = a.n[0] ?: return true; val y = b.n[0] ?: return true; return maxOf(x, y) > 1.5 * minOf(x, y) + 10 }
    /** A raw thing said by its cooked weight. About a third of that is dry; the app says that it guessed. */
    private fun dry(p: Put, x: F): Put { if (!x.soft || p.how == How.OPEN) return p; val g = Math.round(p.item.grams * .37).toDouble(); return p.copy(item = p.item.copy(amount = g, unit = "g", grams = g), how = How.GUESS) }
    private companion object {
        val RATHER = setOf("it", "is", "s", "i", "mean", "meant", "that")
        val SOFT = setOf("cooked", "boiled", "vegavacha", "vegavaitha", "vegavecha", "வேகவைத்த", "வேகவச்ச", "வேகவெச்ச")
        /** What speech and hurried fingers make of some names. */
        val HEARD = listOf("curry_leaves" to "karivepilai;கறிவேப்பில;கருவேப்பில", "asafoetida" to "kaayam;hing powder;பெருங்காயத்தூள்", "toor_dal_raw" to "sambar dal;தொவரம் பருப்பு", "urad_dal_raw" to "uluthu;uluthamparuppu;உளுத்தம்பருப்பு;உளுந்து பருப்பு;ulundham paruppu;ulundhu paruppu", "chana_dal_raw" to "bengal gram dal;கடலை பருப்பு", "moong_dal_raw" to "பாசிப்பருப்பு;பாசி பருப்பு", "chilli_powder" to "மிளகாய் தூள்;மிளகாய்த்தூள்;மிளகாத்தூள்;மிளகா தூள்;milaga thool;milaga podi", "coriander_seed" to "மல்லித்தூள்;மல்லி தூள்;மல்லி பொடி", "turmeric" to "மஞ்சத்தூள்;மஞ்சள்தூள்;manja;manja thool;மஞ்ச தூள்", "cumin" to "ஜீரகம்", "pepper" to "மிளகுத்தூள்;மிளகு தூள்", "coriander_leaves" to "fresh coriander;கொத்தமல்லித்தழை", "gingelly_oil" to "nalla yennai;நல்லெண்ணை", "ladies_finger" to "ladies finger;lady finger;lady fingers", "green_chilli" to "pachamilagai;பச்சமிளகாய்;பச்ச மிளகாய்;பச்சைமிளகா;பச்ச மிளகா", "tomato" to "தக்காளிப்பழம்", "onion" to "pyaz;pyaaz", "potato" to "உருளை;urulai", "broken_wheat" to "wheat rava;samba ravai", "cashew" to "cashewnuts;முந்திரிப்பருப்பு;mundhiri paruppu", "tea_powder" to "thool tea;theyilai thool;டீ தூள்", "bay_leaf" to "biryani leaves;biriyani leaves", "star_anise" to "anasipoo;அன்னாசி பூ", "nutmeg" to "jadhikai", "mace" to "jaathipathiri", "ginger_garlic_paste" to "garlic ginger paste")
        val SPOON = setOf("tsp", "tbsp", "pinch"); val PIECE = setOf(null, "piece", "small", "medium", "large")
        val HOT = setOf("green_chilli", "dry_chilli", "chilli_powder", "turmeric", "mustard_seed", "curry_leaves", "toor_dal_raw", "tamarind", "asafoetida", "salt")
        private fun kinds(words: String, vararg ids: String, pick: (String?, Double?, Set<String>) -> List<String> = { _, _, _ -> ids.toList() }) = Two(ids.toList(), pick).let { t -> words.split(';').map { it to t } }
        val TWO: Map<String, Two> = listOf(
            kinds("coriander;malli;மல்லி", "coriander_leaves", "coriander_seed") { u, _, _ -> if (u in SPOON) listOf("coriander_seed") else listOf("coriander_leaves") },
            kinds("methi;vendhaya", "fenugreek_seed", "fenugreek_leaves", "kasuri_methi") { u, _, _ -> if (u in setOf("cup", "handful", "bunch", "sprig")) listOf("fenugreek_leaves", "kasuri_methi") else listOf("fenugreek_seed") },
            kinds("mango", "mango", "raw_mango") { _, _, pot -> if (pot.any { it in HOT }) listOf("raw_mango") else listOf("mango") },
            kinds("banana", "banana", "raw_banana") { _, _, pot -> if (pot.any { it in HOT - "salt" }) listOf("raw_banana") else listOf("banana") },
            kinds("chilli;chilly;chili;milagai;milaga;molaga;மிளகாய்;மிளகா", "green_chilli", "dry_chilli", "chilli_powder") { u, _, _ -> if (u in SPOON) listOf("chilli_powder") else listOf("green_chilli") },
            kinds("pepper", "pepper", "capsicum") { u, n, _ -> if (u in PIECE && n != null) listOf("capsicum") else listOf("pepper") },
            kinds("chana;channa", "chickpeas_raw", "chana_dal_raw"), kinds("corn flour;cornflour", "corn_flour", "cornmeal"), kinds("urad;ulundhu;ulundu;உளுந்து;black gram", "urad_dal_raw", "black_urad"),
            kinds("dal;dhal;daal;paruppu;parupu;பருப்பு", "toor_dal_raw", "moong_dal_raw"), kinds("flour;maavu;மாவு", "maida", "wheat_flour")).flatten().toMap()
        val WIDER = setOf("raw", "lean", "boiled", "leg", "breast", "wing", "parboiled", "brown", "toned", "skim", "buffalo", "country", "lowfat", "unsalted")
        fun kin(id: String) = id.split('_').filter { it !in WIDER && !(it == "white" && id.startsWith("rice")) }
        val ASKING = setOf("how", "what", "which", "evlo", "evvalavu", "evalavu", "enna", "எவ்வளவு", "எவ்ளோ", "என்ன"); val BACK = setOf("back", "again", "thirumba", "marubadiyum", "marupadiyum", "திரும்ப", "மறுபடியும்")
        fun s(x: String) = x.split(' ').toSet()
        fun m(vararg p: Pair<String, String>) = p.flatMap { (v, k) -> k.split(' ').map { it to v } }.toMap()
        val UNITS = m("pinch" to "pinch pinches சிட்டிகை சிட்டிக sittigai sitikai chittigai chitikai sittika chitika sitika", "handful" to "handfuls pidi பிடி கைப்பிடி kaipidi kaippidi", "leaf" to "leaf leaves இலை இலைகள் ilai elai elaigal ilaigal", "stick" to "stick sticks குச்சி kuchi kuchchi", "inch" to "inch inches இன்ச் அங்குலம் inchi", "sprig" to "sprig sprigs strand strands கொத்து kothu இணுக்கு inukku inuku", "bunch" to "bunch bunches bundle kattu கட்டு", "packet" to "packet packets pack packs pocket paaket pakket பாக்கெட் tin tins can cans box", "piece" to "nos thundu thundugal துண்டுகள் number", "oz" to "oz ounce ounces", "lb" to "lb lbs pound pounds", "tsp" to "tsp spoonu ஸ்பூனு karandy", "cup" to "kopai கோப்பை aazhakku ஆழாக்கு", "slice" to "slice slices", "l" to "litter")
        val EVERY_UNIT = UNITS.keys + Words.UNITS.keys
        val SIZES = m("small" to "small tiny little-sized chinna சின்ன சிறிய siriya", "medium" to "medium normal நடுத்தர naduthara", "large" to "large big huge பெரிய periya")
        val VAGUE = m("little" to "some little bit splash dash drizzle touch few konjam konjama konjoondu koncham கொஞ்சம் கொஞ்சமா சிறிது siridhu sirithu", "taste" to "xtaste", "fry" to "xfry", "temper" to "xtemper", "lemon" to "xlemon", "nelli" to "xnelli")
        val PAL = s("clove cloves pal pallu பல் பல்லு பற்கள்"); val EACH = s("each thala தலா"); val JOINING = s("and with plus also kooda கூட மற்றும் as-well")
        /** Named before anything else is read, because they are several words. */
        val PREP = listOf("(?:take|leave) out(?! of)|take away|get rid of" to " remove ", "table ?spoon(?:s|fuls?)?|(?:big|large|periya|பெரிய) (?:spoons?|ஸ்பூன்)|டேபிள் ?ஸ்பூன்|மேசைக் ?கரண்டி|மேஜைக் ?கரண்டி|mesai ?karandi" to " tbsp ", "tea ?spoon(?:s|fuls?)?|(?:small|chinna|சின்ன) (?:spoons?|ஸ்பூன்)|டீ ?ஸ்பூன்|தேக் ?கரண்டி|the?e?k ?karandi" to " tsp ", "(?:to|for|as per|according to) (?:your |my |the )?taste|as (?:needed|required|necessary)|(?<=\\s)(?:thevai|theva|thevay)(?:yaana|yana|kku|ku|kketha|ketha|kana|kaana)?(?: ?(?:alavu|alavuku|alavukku|alavuna))?|ruchi(?:kku|ku)(?: ?(?:yetra|etha|ketha|yethapadi))?|தேவையான ?(?:அளவு)?|தேவைக்கு(?: ?ஏற்ப)?|தேவைக்கேற்ப|ருசிக்கு(?: ?ஏற்ப)?|சுவைக்கு(?: ?ஏற்ப)?" to " xtaste ",
            "(?:for|to) (?:deep |shallow )?fry(?:ing)?|(?<=\\s)pori(?:kka|ka|kkura|kira|ppatharku|kkaradhukku)|பொரிக்(?:க|கிற|கிறதுக்கு)|பொரிப்பதற்கு" to " xfry ", "(?:for|to) (?:temper(?:ing)?|season(?:ing)?|garnish(?:ing)?)|(?<=\\s)thaa?l(?:i|ikka|ika)(?: ?(?:kka|ppukku))?(?=\\s)|தாளிக்க|தாளிப்புக்கு|அலங்கரிக்க" to " xtemper ",
            "(?:(?:a|an|one|oru|ஒரு) )?(?:(?:small|big|chinna|சின்ன) )?(?:lemon|lime|elumichai|elumicham ?pazham|எலுமிச்சை|எலுமிச்சம் ?பழ(?:ம்|)?)[ -]?(?:sized?|alavu|அளவு)(?: ball)?(?: of)?" to " xlemon ", "(?:(?:a|an|one|oru|ஒரு) )?(?:(?:small|chinna|சின்ன) )?(?:gooseberry|amla|nelli ?kk?ai|nellikai|நெல்லிக்காய்|நெல்லிக்கா)[ -]?(?:sized?|alavu|அளவு)(?: ball)?(?: of)?" to " xnelli ", "(\\d)\\s*[-–]\\s*(\\d)" to "$1 to $2").map { Regex(it.first) to it.second }
        const val VERBS = "add|put|remove|use|make|fry|boil|cook|saute|sauté|grind|mix|stir|roast|steam|simmer|let|keep|leave|pour|heat|serve|garnish|temper|take|change|pressure"
        val PARTS = Regex("(?i)[;!?\\n:]+|,(?!\\d{3}(?!\\d))|\\.(?!\\d)[. ]*|…|(?<=\\s)and (?=(?:then |i )?(?:$VERBS)\\b)|(?<=\\s)(?:and then|then|but|after that|aprom|apram|appuram|apparam|அப்புறம்|அப்பறம்|பின்னர்|aana|aanaa|ஆனா|ஆனால்)(?=\\s)")
        val COOK = s("fry boil cook simmer saute sauté grind soak temper roast steam mix stir knead heat bake grill marinate garnish chop cut peel wash crush blend whisk cover rest drain season pressure sprinkle toss mash strain until till squeeze ferment")
        val COOK_TA = listOf("vathak", "vadhak", "vadak", "வதக்", "vega", "வேக", "kothi", "kodhi", "கொதி", "thaalich", "thalich", "thaalith", "தாளிச்ச", "தாளித்த", "araich", "araith", "araikk", "அரைச்ச", "அரைத்த", "அரைக்க", "porich", "பொரிச்ச", "பொரித்த", "varuth", "varukk", "வறுத்து", "வறுக்க", "kalandh", "kalanth", "kalakk", "kalakk", "கலந்த", "கலக்க", "ooravai", "oora", "ஊறவை", "ஊறவெ", "ஊறவச்ச", "kilari", "kilara", "கிளறி", "கிளற", "kindi", "கிண்டி", "இறக்க", "irakk", "visil")
        val TIME = s("minute minutes min mins hour hours hr hrs second seconds whistle whistles visil விசில் நிமிடம் நிமிஷம் நிமிடங்கள் nimisham nimidam மணிநேரம் maninerum manineram times degrees degree overnight days day")
        val PUTTING = s("add put pour take use need drop throw podu pottu podanum poda podunga போடு போட்டு போடணும் போடுங்க serthu serkanum serka serunga சேர்த்து சேர்க்கணும் சேர்க்க சேர் oothu oothi oothanum oothunga ஊத்து ஊத்தி ஊத்தணும் ஊற்றி ஊற்று eduthu edunga edukanum எடுத்து எடுங்க venum vendum வேணும் வேண்டும்")
        val FILL = Words.STOP - s("eat food hot cold") + s("chopped sliced diced grated minced crushed cubed finely roughly thinly nicely well fresh dried dry ground powder powdered paste seeds seed whole cut peeled washed soaked roasted cleaned raw good quality of the into pot pan kadai cooker vessel first next now it that this we you your our its will would should can like want need please ok okay so um uh er ah hmm eh basically maybe probably about around roughly take taken use used using goes go there is are be ball sized size juice heaped level heap leaf-shaped i m am ll re d then there these those same idhu ithu adhu athu idhula ithula adhula naan nan nanga enga oru-oru appo ippo podhum pothum podhu saapidalam sapidalam saapida sapida saapiduvom சாப்பிடலாம் சாப்பிட varum la le ku kku ah aa um nalla nallaa podiya podi-podi narukkina narukkiya narukki vettina arinja araitha aracha thuruviya thool thul podi vizhudhu இது அது இதுல அதுல நான் நாங்க நல்லா நல்ல பொடியா நறுக்கிய நறுக்கின வெட்டின அரைத்த அரைச்ச துருவிய தூள் பொடி விழுது போதும் வரும் அளவு alavu ingredients ingredient recipe பொருட்கள் porutkal which has contains got get goes go in boiled fried steamed mashed grilled teaspoonful full-full half-boiled boneless skinless pieces-of thaan dhaan only just the")
        val POLITE = s("please pls thanks thank you bro da pa sir it that is s this the i think to me my all right now can go ahead so then hey ok okay ah um uh well pannu pannunga pannidu பண்ணு பண்ணுங்க adhu idhu அது இது"); val ARTICLE = s("a an the some my our oru ஒரு called as it is that")
        val YES = s("yes yeah yep yup ok okay sure correct right perfect good great save aama aamaa ama aam seri sari super ஆமா ஆம் ஆமாம் சரி சேமி ரைட் சூப்பர் semi confirm yess") ; val NO = s("no nope nah not wrong wait illa illai illaa இல்ல இல்லை இல்லே thappu தப்பு")
        val FIXING = s("sorry actually mean meant correction change make instead should mistake wrong mathu maathu maththu மாத்து மாற்று மாத்துங்க thappu தப்பு only just mattum மட்டும் oops set update")
        val CHANGE = s("change instead mathu maathu மாத்து add"); val PLUS = s("more another extra additional innum innoru innonnu இன்னும் இன்னொரு கூடுதலா"); val LESS = s("less reduce lesser fewer kammi kammiya kuraichu குறைவா கம்மி கம்மியா குறை"); val MORE = s("more increase extra adhigam jaasthi jasthi அதிகம் ஜாஸ்தி அதிகமா")
        val STRONG_REMOVE = s("remove delete drop forget neeku neekku neekidu நீக்கு நீக்கிடு eduthudu eduthuru எடுத்துடு எடுத்துரு cancel"); val REMOVE = STRONG_REMOVE + s("skip omit exclude vendam vendaam venam venaam venda வேண்டாம் வேணாம் illama illaama illamal இல்லாம இல்லாமல் podala podalai போடல போடலை without")
        val FACTOR: Map<String, Double> = mapOf("double" to 2.0, "twice" to 2.0, "doubled" to 2.0, "irattippu" to 2.0, "rettippu" to 2.0, "இரட்டிப்பு" to 2.0, "ரெட்டிப்பு" to 2.0, "இரட்டிப்பா" to 2.0, "triple" to 3.0, "half" to .5, "halve" to .5, "halved" to .5, "paathi" to .5, "paathiya" to .5, "pathi" to .5, "paadhi" to .5, "paadhiya" to .5, "padhi" to .5, "பாதி" to .5, "பாதியா" to .5, "பாதியாக" to .5)
        val ALL = s("everything all whole recipe ellam ellaam ellame ellaame ellathaiyum ellathayum எல்லாம் எல்லாமே எல்லாத்தையும் total"); val MAKING = s("make cut reduce change do set pannu pannunga aakku aaku podu பண்ணு பண்ணுங்க ஆக்கு போடு மாத்து mathu"); val INSTEAD = s("badhila badhilaa bathila pathila badhil badhulaa badhula பதிலா பதிலாக பதில்")
        val PEOPLE = s("people persons person serving servings portion portions members member adults guests heads peruku perukku peru per pera nabar nabargal aalukku aaluku peoples பேருக்கு பேர் பேரு நபர் நபர்களுக்கு நபருக்கு ஆளுக்கு பேருக்கான பரிமாறல்"); val FEEDS = s("serves serve feeds feed servings serving"); val ABOUT = s("about around roughly nearly maybe"); val FEEDING = ABOUT + s("for it this that is enough makes make gives give yields good of a serves serve feeds feed will would can idhu ithu இது to")
        val WEIGHS = s("weigh weighs weighed weight weighing yield yields எடை edai weightu"); val COOKED = s("cooked cooking samaicha samaitha samachu samaichu சமைத்த சமைச்ச சமைச்சு motham mothama மொத்தம் மொத்தமா vandhuchu varum வந்துச்சு வரும் finally final comes finished end ready done afterwards after")
        val CALLED = listOf("call it", "call this", "called", "name is", "named", "name it", "name this", "save it as", "save as", "peyar", "peru", "பெயர்", "பேரு", "பேர்", "title is").map { it.split(' ') }
        val THIS = listOf("recipe for", "recipe of", "recipe is", "how i make", "how to make", "how we make", "want to make", "want to cook", "going to make", "going to cook", "i am making", "i m making", "i make", "i made", "we make", "making", "lets make", "let us make", "make", "this is", "it is", "it s", "it", "cooking", "is").map { it.split(' ') }
        val MAKE_TA = s("seiya seyya seiyya seiyalam seiyanum seiven seimurai seymurai panna pannalam pannanum panren pannuven recipe செய்ய செய்யலாம் செய்முறை செய்யணும் செய்யப் பண்ண பண்றேன் பண்ணலாம் ரெசிபி")
        val DONE = setOf("done", "that all", "that it", "that everything", "no that all", "that s all", "that is all", "thats all", "that s it", "that is it", "thats it", "nothing else", "nothing more", "no more", "no that s all", "no that is all", "no thats all", "finished", "all done", "i am done", "i m done", "that s everything", "that is everything", "no nothing else", "avlo dhan", "avlodhan", "avlo than", "avlothan", "avalavu dhan", "avvalavu dhan", "avvalavuthan", "avlo thaan", "podhum", "pothum", "mudinchuchu", "mudinjiduchu", "vera onnum illa", "vera edhuvum illa", "illa avlo dhan", "அவ்ளோதான்", "அவ்ளோ தான்", "அவ்வளவுதான்", "அவ்வளவு தான்", "போதும்", "முடிஞ்சது", "முடிஞ்சுது", "வேற ஒண்ணும் இல்ல", "வேற எதுவும் இல்ல", "வேறு எதுவும் இல்லை", "இல்ல அவ்ளோதான்")
        val UNDO = setOf("undo", "undo that", "undo it", "go back", "take that back", "back"); val CLEAR = setOf("start over", "start again", "clear everything", "clear all", "clear it", "begin again", "delete everything", "remove everything", "muthalirundhu", "முதலிருந்து", "எல்லாத்தையும் நீக்கு")
        val SKIP = setOf("skip", "skip it", "leave it", "forget it", "never mind", "nevermind", "vidu", "vitudu", "vittudu", "விடு", "விட்டுடு"); val DUNNO = setOf("i don t know", "i do not know", "do not know", "don t know", "dont know", "i dont know", "not sure", "i am not sure", "no idea", "the usual", "usual", "as usual", "you guess", "guess", "theriyala", "theriyadhu", "theriyathu", "தெரியல", "தெரியலை", "தெரியாது", "தெரியவில்லை", "vazhakkam pola", "வழக்கம் போல", "வழக்கம்போல")
        val IT = s("adha adhai adhaiyum adhaya atha athai idha idhai அதை இதை last one"); val AROMA = s("ginger garlic green_chilli coriander_leaves mint_leaves curry_leaves"); val COUNTS = s("sugar jaggery honey tamarind ketchup maple_syrup fruit_syrup condensed_milk choco_spread caramel_sauce chocolate_syrup")
        val WHOLE = mapOf("coconut" to 300.0, "cabbage" to 800.0, "cauliflower" to 550.0, "bottle_gourd" to 700.0, "snake_gourd" to 400.0, "ash_gourd" to 1500.0, "pumpkin" to 2000.0, "broccoli" to 400.0, "yam" to 1000.0, "chicken_lean_raw" to 1000.0, "chicken_raw" to 1200.0, "pineapple" to 900.0, "papaya" to 900.0, "lettuce" to 300.0)
        val BUNCH = mapOf("coriander_leaves" to 50.0, "mint_leaves" to 50.0, "curry_leaves" to 15.0, "spring_onion" to 100.0, "spinach" to 200.0, "amaranth_leaves" to 250.0, "drumstick_leaves" to 100.0, "fenugreek_leaves" to 100.0)
        /** The share of the pot above which an amount is worth a second question. */
        val STRONG = mapOf("salt" to .03, "turmeric" to .01, "chilli_powder" to .035, "pepper" to .025, "asafoetida" to .005, "cloves" to .008, "cardamom" to .015, "baking_soda" to .01, "cinnamon" to .02, "garam_masala" to .03, "mustard_seed" to .03, "fenugreek_seed" to .015)
    }
}
