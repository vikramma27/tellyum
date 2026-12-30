package tellyum.core

/** What a sentence asks for. The app shows it and does nothing by itself. */
sealed interface Act {
    data class Eat(val items: List<Found>, val meal: MealType?, val daysAgo: Int, /** Words nobody understood. */ val rest: List<String>) : Act
    data class Drink(val ml: Int, val daysAgo: Int) : Act
    data class Move(val kind: String, val minutes: Int?, val km: Double?, val daysAgo: Int) : Act
    data class Weigh(val kg: Double) : Act
    /** How much of something so far; [left]: how much is still open. */
    data class Ask(val nutrient: Nutrient?, val span: Span, val left: Boolean) : Act
    data class AskFood(val item: Found, val nutrient: Nutrient?) : Act
    data class Again(val meal: MealType?, val daysAgo: Int) : Act
    data class OpenMeal(val meal: MealType?) : Act
    data class Like(val food: Food, val likes: Boolean) : Act
    data object Yes : Act
    data object No : Act
    /** Not for written rules: a question or a talk for the model. */
    data class Open(val text: String) : Act
}
enum class Span { TODAY, YESTERDAY, WEEK, MONTH }
/** A food with an amount. [guessed]: nobody gave an amount, the usual one was taken. */
data class Found(val food: Food, val amount: Double, val unit: String, val grams: Double, val guessed: Boolean, val sure: Double) {
    fun item() = MealItem(foodId = food.id, name = food.en, ta = food.ta, amount = amount, unit = unit, grams = grams, per100 = food.n, source = food.src, conf = food.conf, look = food.look, sure = sure)
}

/** Understands ordinary sentences about food without any model, in well under a millisecond. */
class Parser(private val foods: Foods, /** A person's usual amount of a food, once approved. */ private val usual: (String) -> Portion? = { null }, private val glassMl: Int = 250, /** A bare number for the weight means pounds. */ private val pounds: Boolean = false) {
    private sealed interface T; private class Num(val v: Double, /** "2 or 3": near enough, not exact. */ val rough: Boolean = false) : T; private class Uni(val u: String, /** Cut from a whole one: two pieces of an egg are one egg. */ val cut: Boolean = false) : T; private class Fo(val f: Food, val sure: Double) : T; private data object Sep : T; private class Wo(val w: String) : T; private data object Aqua : T

    private fun ago(w: List<String>) = when { w.any { it in Words.BEFORE_YESTERDAY } || w.windowed(3).any { it == listOf("day", "before", "yesterday") } -> 2; w.any { it in Words.YESTERDAY } -> 1; else -> 0 }
    /** How many days ago the sentence speaks of, whatever else is in it. */
    fun daysAgo(text: String) = ago(Words.split(text.take(600)))

    fun read(text: String): List<Act> { return understand(pauses(Numerals.digits(Amounts.tidy(text)))) }

    /** Heard speech has no commas. Tamil ends a thought with its verb, and "today" or "I" begins the next one. */
    private fun pauses(text: String): String {
        if (text.any { it in ",.?!;" } || text.none { it in '\u0b80'..'\u0bff' }) return text
        val w = text.trim().split(Regex("\\s+")); val out = StringBuilder(w[0])
        for (i in 1 until w.size) { val a = w[i - 1]; val ends = a !in EATEN && THOUGHT.any { a.length > it.length + 1 && a.endsWith(it) } || a in EATEN && w.drop(i).any { it in EATEN }
            out.append(if (ends || i > 1 && w[i] in OPENS && w.drop(i + 1).any { foods.exact(it) != null || Words.number(it) != null }) ", " else " ").append(w[i]) }
        return out.toString()
    }

    private fun understand(text: String): List<Act> {
        // "Biryani? No way, I had koozh": only what follows the question counts.
        val q = text.lastIndexOf('?'); if (q > 0 && Words.split(text.substring(q + 1).take(600)).any { it in EATEN }) return read(text.substring(q + 1))
        val clean = Foods.norm(text); if (clean in Words.YES) return listOf(Act.Yes); if (clean in Words.NO) return listOf(Act.No)
        val w = Words.split(text.take(600)); if (w.isEmpty()) return listOf(Act.Open(text)); val set = w.toSet()
        val ago = ago(w); val meal = mealOf(w); val asks = "?" in set || w[0] in Words.ASK || asking(text)
        val nutrient = w.firstNotNullOfOrNull { Words.PROTEINISH[it] }

        if (!asks && w.any { it in Words.REPEAT } && (ago == 1 || meal != null || "last" in set) && tokens(w).none { it is Fo }) return listOf(Act.Again(meal, if (ago == 0 && set.none { it in Words.TODAY }) 1 else ago))
        if (w.none { it in EATEN || it == "drank" } && CLAUSE.split(text.take(600)).count { x -> tokens(Words.split(x)).any { it is Fo } } < 2) likes(w)?.let { return listOf(it) }
        if (!asks && w.any { it in Words.WEIGH }) { val i = w.indexOfFirst { Words.number(it)?.let { n -> n in 20.0..700.0 } == true }; if (i >= 0) { val n = Words.number(w[i])!!; val u = w.getOrNull(i + 1); val lb = u in setOf("lb", "lbs", "pound", "pounds") || pounds && u !in setOf("kg", "kgs", "kilo", "kilos", "kilogram", "kilograms", "கிலோ"); val kg = if (lb) n * 0.45359237 else n; if (kg in 20.0..350.0) return listOf(Act.Weigh(kg)) } }

        val t = tokens(w); val found = t.filterIsInstance<Fo>().filter { !(it.f.id == "sugar" && nutrient == Nutrient.SUGAR) && !(it.f.id == "salt" && nutrient == Nutrient.SODIUM) }
        if (asks) {
            val span = when { "week" in set || "weekly" in set || "வாரம்" in set || "vaaram" in set -> Span.WEEK; "month" in set || "monthly" in set || "மாதம்" in set || "maadham" in set -> Span.MONTH; ago == 1 -> Span.YESTERDAY; else -> Span.TODAY }
            // "Why is fibre good for me?" and "what should I eat for more protein?" want an answer, not a total.
            val wonder = w.any { it in WONDER } && w.none { it in MINE } || nutrient != null && "how" !in set && (w.any { it in IDEAS && it != "should" } || "should" in set && "eat" in set)
            val idea = wonder || w.any { it in IDEAS } && nutrient == null
            if (found.isNotEmpty() && nutrient != null && !wonder) return found(t).take(1).map { Act.AskFood(it, nutrient) }
            if (found.isEmpty() && !idea && (nutrient != null || "summary" in set || "eaten" in set)) return listOf(Act.Ask(nutrient, span, set.any { it in LEFT }))
            return listOf(Act.Open(text))
        }
        if ("summary" in set || "report" in set) return listOf(Act.Ask(null, when { "month" in set || "monthly" in set -> Span.MONTH; "week" in set || "weekly" in set -> Span.WEEK; ago == 1 -> Span.YESTERDAY; else -> Span.TODAY }, false))
        // "I did not eat the vada" must never become an entry.
        val e = eaten(text); if (e.isEmpty()) return listOf(Act.Open(text)); val u = if (e == w) t else tokens(e)

        val out = ArrayList<Act>()
        move(w, ago)?.let { out += it }
        val items = found(if (out.isEmpty()) u else u.filterNot { it is Num && u.getOrNull(u.indexOf(it) + 1).let { n -> n is Wo && (n.w in Words.MINUTES || n.w in Words.HOURS || n.w in Words.KM) } })
        water(u)?.let { out += Act.Drink(it, ago) }
        if (items.isNotEmpty()) out += Act.Eat(items, meal, ago, u.filterIsInstance<Wo>().map { it.w }.filter { it !in Words.STOP && it !in Words.MOVES && it !in Words.MINUTES && it !in Words.HOURS && it !in Words.KM && it !in Words.TODAY && it !in Words.YESTERDAY && it !in Words.BEFORE_YESTERDAY && !(ago == 2 && it == "day") && it !in Words.MEALS && it !in Words.WITHOUT && it !in Words.JOIN && it !in Common.WORDS && it.length > 1 })
        if (out.isEmpty() && (("log" in set || "add" in set) && meal != null)) return listOf(Act.OpenMeal(meal))
        return out.ifEmpty { listOf(Act.Open(text)) }
    }

    /** "I ate glorpal": something was eaten and no word of it is known. The names to ask about, or null when it was not about food. */
    fun strange(text: String): Act.Eat? {
        val s = Amounts.tidy(text); val w = Words.split(s.take(600)); if ("?" in w || w.isEmpty() || w[0] in Words.ASK || asking(s)) return null
        val e = eaten(s); val t = tokens(e); if (t.any { it is Fo || it is Aqua }) return null; val meal = mealOf(w)
        // "I had a headache" is no meal, "I had a bowl of ..." is one.
        if (e.none { it in EATEN && it !in setOf("had", "have", "took") } && (t.none { it is Uni } && meal == null || e.none { it in EATEN } && t.none { it is Uni })) return null
        val names = ArrayList<ArrayList<String>>().apply { add(ArrayList()) }
        for (x in t) if (x is Wo && x.w !in Words.JOIN) { if (x.w.length > 1 && x.w !in EATEN && x.w !in Words.STOP && x.w !in Words.MEALS && x.w !in Words.TODAY && x.w !in Words.YESTERDAY && x.w !in Words.BEFORE_YESTERDAY && x.w !in Words.WITHOUT) names.last() += x.w } else if (names.last().isNotEmpty()) names += ArrayList<String>()
        val l = names.filter { it.size in 1..4 }.map { it.joinToString(" ") }.distinct().take(5); return if (l.isEmpty()) null else Act.Eat(emptyList(), meal, ago(w), l)
    }

    private fun mealOf(w: List<String>): MealType? { val i = w.indexOfFirst { it in Words.MEALS }; if (i < 0) return null; val m = Words.MEALS.getValue(w[i]); return if (w[i] == "morning" && w.getOrNull(i + 1)?.startsWith("snack") == true) MealType.MORNING_SNACK else m }

    private fun likes(w: List<String>): Act.Like? {
        val s = w.joinToString(" "); val no = HATE.any { it in " $s " }; val yes = !no && LOVE.any { it in " $s " }; if (!no && !yes) return null
        return tokens(w).filterIsInstance<Fo>().firstOrNull()?.let { Act.Like(it.f, yes) }
    }

    /** "enna life idhu" at the end of a report is a sigh, not a question about food. */
    private fun asking(text: String): Boolean { val l = CLAUSE.split(ELSE.replace(text.take(600), " ")).map { Words.split(it) }.filter { it.isNotEmpty() }; val q = l.filter { c -> c.withIndex().any { (i, x) -> x in ASKING && c.getOrNull(i + 1) !in KAMMI } }; if (q.isEmpty()) return false; return l.size == q.size || q.any { c -> c.any { it in Words.PROTEINISH } } || (l - q.toSet()).none { c -> tokens(c).any { it is Fo } } }

    /** The words about what this person really ate: without what was refused, given away, or eaten by somebody else. */
    private fun eaten(text: String): List<String> {
        val out = ArrayList<List<String>>(); var gone = false; var but = false; var kept = false
        var from = 0; val s = NO_FOOD.replace(DID_NOT.replace(VENAM_NU.replace(text.take(600), "$1, "), "$1, "), " "); val whole = Words.split(s); val ate = whole.any { it in EATEN }
        // Where the sentence sets my food against somebody else's, theirs is not mine, whatever they did with it.
        val mine = CLAUSE.split(s).any { x -> val c = Words.split(x); c.any { it in ME } && tokens(c).any { it is Fo } }
        val now = CLAUSE.split(s).any { x -> val c = Words.split(x); c.any { it in Words.TODAY } && tokens(c).any { it is Fo } }
        val cuts = CLAUSE.findAll(s).map { it.range to it.value }.toList() + (s.length until s.length to ".")
        for ((r, mark) in cuts) { val c = Words.split(s.substring(from, r.first)); from = r.last + 1
            if (c.isNotEmpty()) { val left = refused(c) || only(c, ate) || now && c.any { it in Words.YESTERDAY } || kept && c[0] == "the" && "was" in c && c.none { it in EATEN } || mine && c.none { it in ME || it == "my" && c.indexOf(it) > 2 } && c.take(3).any { it in OTHERS } || ASKED.any { it in c } && CAME.any { it in Words.split(s.substring(from.coerceAtMost(s.length))) }
                // "I did not have idli, dosa or vada": the list goes on, and so does the "not".
                val on = gone && c.none { it in EATEN || it in ONLY || it in CAME || it in GOT || it in Words.TODAY || it in setOf("i", "me", "naan", "நான்", "எனக்கு", "enaku", "enakku") || Words.number(it) != null }
                val pre = kept; kept = !left && !on; if (kept) out += c
                // "I bought a samosa but did not eat it": that takes back what was just said.
                else if (left && (but || pre && ("it" in c || "said" in c)) && out.isNotEmpty() && tokens(c).none { it is Fo } && (c.any { it in REFUSED || it in TAKEN_BACK || it == "threw" || it == "said" || REFUSED_TA.any { x -> it.startsWith(x) } } || c.windowed(2).any { (a, b) -> a == "not" && b in setOf("eat", "have", "take", "touch", "get", "drink") })) out.removeAt(out.lastIndex)
                gone = (refused(c) || on) && mark.trim() == "," && (on || tokens(c).any { it is Fo }) }
            else if (mark.trim() != ",") gone = false
            but = mark.trim().lowercase() in setOf("but", "aana", "aanaa", "ஆனா", "ஆனால்") || but && c.isEmpty() }
        // "I did not like the upma, but ate it": one thing disliked and nothing else named.
        val l = out.flatten(); if (ate && tokens(l).none { it is Fo } && l.any { it in EATEN } && CLAUSE.split(s).count { x -> val c = Words.split(x); val say = c.joinToString(" ", " ", " "); tokens(c).any { it is Fo } && (HATE.any { it in say } || c.any { it.startsWith("பிடிக்கல") }) } == 1) return whole.filter { !it.startsWith("பிடிக்க") }
        return out.reduceOrNull { a, b -> a + "," + b }.orEmpty()
    }
    /** Bought, cooked for others, planned: near food, but not eaten. */
    private fun only(c: List<String>, ate: Boolean): Boolean {
        if (c.any { it in TOMORROW }) return true; val me = c.any { it in EATEN }; if (me) return false
        val i = c.indexOf("for"); if (i > 0 && GAVE_ME.none { it in c.joinToString(" ", " ", " ") } && c.drop(i + 1).take(3).any { it in OTHERS || it == "family" }) return true
        if (c.any { it in BOUGHT } && c.any { it in STORE }) return true
        return !ate && c.any { it in SOON } }
    private fun refused(c: List<String>): Boolean {
        val say = c.joinToString(" ", " ", " "); if (HATE.any { it in say } || SPOILT.any { it in say } || " said no " in say) return true
        if (c.last() in ILLA || c.size > 1 && c[c.size - 2] in ILLA && c.last() in setOf("pa", "da", "bro", "ma", "di")) return true
        if (c[0] == "no" && c.size > 1 && tokens(c.drop(1)).firstOrNull().let { it is Fo && !spice(it.f) }) return true
        if (c.any { it in Words.NOT || it in TAKEN_BACK || it in REFUSED && !(it.startsWith("g") && GAVE_ME.any { g -> g in say }) || REFUSED_TA.any { x -> it.startsWith(x) } } || GOING.any { it in c.joinToString(" ", " ", " ") }) return true
        // "My son had the noodles", but not "my son and I had" and not "my mother made".
        val i = c.indexOfFirst { it in OTHERS }; return (c.any { THEY.matches(it) } || i >= 0 && c.drop(i + 1).take(3).any { it in HAD }) && c.none { it == "i" || it == "we" || it == "me" || it == "naan" || it == "நான்" }
    }

    private fun spice(f: Food) = f.id in SEASONING || f.cat == "fat" || f.cat == "oil" || f.id.endsWith("_oil") || f.id in setOf("ghee", "butter", "milk", "jaggery")
    private fun tokens(w: List<String>): List<T> {
        val out = ArrayList<T>(); var i = 0; var plain = false
        outer@ while (i < w.size) {
            val x = w[i]
            if (x == "," || x == "+" || x == "&" || x in Words.JOIN) {
                // "two and a half": a number, not two foods
                val a = out.lastOrNull(); if (x == "and" && a is Num) { val j = if (w.getOrNull(i + 1) == "a") i + 2 else i + 1; val h = w.getOrNull(j)?.let { Words.number(it) }; if (h != null && (h < 1 && !named(w, j) || a.v >= 100 && a.v % 100 == 0.0 && h < 100)) { out[out.lastIndex] = Num(a.v + h); i = j + 1; continue } }
                out += Sep; i++; continue
            }
            if (x == "?" || x in ASKING) { i++; continue }
            // "2 or 3 idlis", "2 to 3": the higher one, and not as a certainty.
            if (x == "or" || x == "to") { val a = out.lastOrNull(); val b = w.getOrNull(i + 1)?.let { Words.number(it) }; if (a is Num && b != null && b > a.v && b <= a.v * 4) { out[out.lastIndex] = Num(b, true); i += 2; continue } }
            if (x == "can" && w.getOrNull(i + 1) == "of") { out += Uni("can"); i += 2; continue }
            // "mutton biryani illa chicken biryani"
            if (x in ILLA && out.lastOrNull() is Fo && w.getOrNull(i + 1)?.let { Words.number(it) } == null) { out.removeAt(out.lastIndex); i++; continue }
            // "no oil", "less sugar"
            if (x in LESS && w.getOrNull(i + 1)?.let { foods.exact(it) }?.let { spice(it) } == true) { if (w[i + 1] in SWEET) plain = true; i += 2; continue }
            // "the bread", not "I": "naan rendu"
            if (x == "naan" && (w.getOrNull(i - 1)?.let { Words.number(it) } != null || w.getOrNull(i + 1)?.let { Words.number(it) } != null && w.getOrNull(i + 2).let { it == null || it == "," || it in EATEN })) { out += Fo(foods["naan"] ?: continue, .9); i++; continue }
            if (x in Words.WITHOUT) { i++; if (w.getOrNull(i) in SWEET) plain = true; for (n in minOf(foods.longest, w.size - i) downTo 1) if (foods.exact(w.subList(i, i + n).joinToString(" ")) != null) { i += n; continue@outer }; continue }
            // Tamil puts it behind: "sugar illama coffee"
            for (n in minOf(foods.longest, w.size - i) downTo 1) {
                val words = w.subList(i, i + n); if (words.any { it == "," || it == "?" || it == "+" }) continue
                if (n == 1 && (x in Words.WATER || Words.stems(x).any { it in Words.WATER })) { out += Aqua; i++; continue@outer }
                if (n == 1 && (Words.number(x) != null || unit(x) != null || x in Words.STOP || x in Words.MEALS)) break
                val name = words.joinToString(" "); val known = foods.exact(name); val f = known ?: (if (n > 1 && words.none { Words.number(it) != null && it != "65" || it in Words.UNITS || it in Words.MEALS || it in Words.JOIN }) foods.made(name) else null) ?: continue
                if (f.id == "water") { out += Aqua; i += n; continue@outer }
                val next = w.getOrNull(i + n); if (next in Words.WITHOUT && next != "without" && next != "except" || next in KAMMI && spice(f)) { if (words.any { it in SWEET }) plain = true; i += n + 1; continue@outer }
                // "4 idli sambar": four idlis and sambar, not four plates of both.
                val pair = PAIRS[f.id]; if (pair != null && words.none { it == "set" || it == "plate" || it == "செட்" }) { pair.mapNotNull { foods[it] }.forEach { out += Fo(it, 0.9) }; i += n; continue@outer }
                out += Fo(f, if (known != null) 0.95 else 0.75); i += n; continue@outer
            }
            // "4 idlis, no wait, two": the later number counts.
            if (x in NO_WAIT && out.any { it is Num }) { var j = i + 1; while (j < w.size && (w[j] in NO_WAIT || w[j] in setOf(",", "wait", "it", "was", "make", "only", "just", "i", "had", "mean", "think"))) j++
                val v = w.getOrNull(j)?.let { Words.number(it) }; val then = w.getOrNull(j + 1); if (v != null && (out.last() is Num || then == null || then == "," || then in Words.STOP || then in Words.JOIN || then in Words.UNITS)) { val k = out.indexOfLast { it is Num }; out[k] = Num(v); i = j + 1; continue } }
            val n = Words.number(x)
            if (n != null && (w.getOrNull(i + 1) in RUPEES || w.getOrNull(i - 1) in setOf("rs", "₹"))) { i += if (w.getOrNull(i + 1) in RUPEES) 2 else 1; continue }
            if (n == 1.0 && x in setOf("one", "ஒரு", "oru") && w.getOrNull(i + 1)?.let { Words.number(it) }.let { it != null && it < 1 }) { i++; continue }
            if (n == 3.0 && w.getOrNull(i + 1) in setOf("quarter", "quarters")) { out += Num(.75); i += 2; continue }
            // "oru aaru": six or so
            if (n == 1.0 && (x == "oru" || x == "ஒரு") && w.getOrNull(i + 1)?.let { Words.number(it) }.let { it != null && it >= 2 }) { i++; continue }
            // "at 9", "8 pm", "9 mani": a time, not an amount.
            if (n != null && (w.getOrNull(i + 1) in CLOCK || w.getOrNull(i - 1) in setOf("at", "till", "until", "by") && w.getOrNull(i + 1).let { it == null || it == "," })) { i += if (w.getOrNull(i + 1) in CLOCK) 2 else 1; continue }
            if (n != null) { val a = out.lastOrNull(); val next = w.getOrNull(i + 1)?.let { Words.number(it) }
                val word = w.getOrNull(i + 1)
                // "2 halves", "2 half pieces" are one; "2 half boils" are two.
                if (word in HALVES || next == .5 && w.getOrNull(i + 2) in PIECES) { out += Num(n / 2); i += if (word in HALVES) 2 else 3; if (w.getOrNull(i) in PIECES) i++; continue }
                if (word == "quarters") { out += Num(n / 4); i += 2; continue }
                if (next != null && next < 1 && n >= 1 && !named(w, i + 1)) { out += Num(n + next); i += 2; continue } // "2 1/2", "2 half"
                if (next == 12.0 && n < 12 && word in DOZEN || n == .5 && word == "a" && w.getOrNull(i + 2) in DOZEN) { out += Num(n * 12); i += if (word == "a") 3 else 2; continue }
                if (a is Num && a.v >= 100 && a.v % 100 == 0.0 && n < 100 && n >= 1 || a is Num && a.v in 20.0..90.0 && a.v % 10 == 0.0 && n in 1.0..9.0 && !x[0].isDigit()) { out[out.lastIndex] = Num(a.v + n); i++; continue }
                // "rendu moonu idli": two or three of them.
                if (a is Num && n == a.v + 1 && n <= 12 && !x[0].isDigit() && out.getOrNull(out.lastIndex - 1) !is Fo) { out[out.lastIndex] = Num(n, true); i++; continue }
                if (a is Num && n == 100.0 && a.v < 10) { out[out.lastIndex] = Num(a.v * 100); i++; continue }
                if (x.length > 0) { out += Num(n); i++; continue } }
            if (x == "no" && out.lastOrNull() is Num) { out += Uni("piece"); i++; continue }
            unit(x)?.let { out += Uni(it, x in CUT || it == "piece" && w.getOrNull(i + 1) == "of"); i++; continue@outer }
            if (x == "a" && w.getOrNull(i + 1) in SOME) { i += 2; continue }
            if (x == "a" || x == "an") { if (w.getOrNull(i + 1)?.let { Words.number(it) } == null) out += Num(1.0); i++; continue }
            if (x !in Words.STOP && x !in Words.MEALS && x !in Words.MOVES && x !in Words.MINUTES && x !in Words.HOURS && x !in Words.TODAY && x !in Words.YESTERDAY && x !in Words.ASK && x !in Words.PROTEINISH) {
                if (x in Common.WORDS) { out += Wo(x); i++; continue }
                // Not one of the well known foods: the big list, by the whole name only.
                for (n in minOf(5, w.size - i) downTo 1) { val l = w.subList(i, i + n); if (l.all { it == x || it != "," && it != "+" && it != "?" && it !in Words.STOP && it !in Words.JOIN && it !in Words.MEALS && unit(it) == null && Words.number(it) == null } && l.count { it !in Common.WORDS } * 2 >= n) foods.wide(l.joinToString(" "))?.let { out += Fo(it, if (n > 1) .8 else .7); i += n; continue@outer } }
                if (i + 1 < w.size && w[i + 1].let { it != "," && it !in Common.WORDS && it !in Words.STOP && it !in Words.JOIN && it !in Words.MEALS && Words.number(it) == null }) foods.near(x + " " + w[i + 1], 1)?.let { out += Fo(it, 0.7); i += 2; continue@outer }
                if (x.length > if (x[0] in '஀'..'௿') 7 else 5) foods.near(x)?.let { out += Fo(it, 0.7); i++; continue@outer }
            }
            out += Wo(x); i++
        }
        return if (plain) out.map { x -> if (x is Fo) foods[UNSWEET[x.f.id]]?.let { Fo(it, x.sure) } ?: x else x } else out
    }

    /** "தட்டை" is a snack, though it ends like a form of "தட்டு", the plate. */
    private fun unit(x: String) = Words.UNITS[x] ?: Words.unit(x)?.takeIf { foods.exact(x) == null }
    /** A name of two words or more begins here: "half boil" is a dish and no half. */
    private fun named(w: List<String>, i: Int) = (minOf(foods.longest, w.size - i) downTo 2).any { n -> val l = w.subList(i, i + n); "," !in l && foods.exact(l.joinToString(" ")) != null }

    /** Gives every food its amount. People write "3 idli" and "idli 3"; within each part of the sentence the first sign of a number tells which. */
    private fun found(t: List<T>): List<Found> {
        val out = ArrayList<Found>(); val parts = ArrayList<MutableList<T>>().apply { add(ArrayList()) }; for (x in t) if (x is Sep || x is Aqua) parts += ArrayList<T>() else parts.last() += x
        // The glass in "500 ml water" belongs to the water.
        var at = 0; val wet = t.mapIndexedNotNull { i, x -> if (x is Sep || x is Aqua) at++.takeIf { x is Aqua } else null }.toSet()
        fun plus(f0: Fo, own: List<T>, part: List<T>) { val soft = part.any { x -> x is Wo && BOILED.any { x.w.startsWith(it) } }; val f = (if (soft) foods[f0.f.id.removeSuffix("_raw") + "_boiled"] else null)?.let { Fo(it, f0.sure) } ?: COOKED[f0.f.id]?.let { foods[it] }?.let { Fo(it, minOf(f0.sure, .8)) } ?: f0; val a = own.filterIsInstance<Num>().firstOrNull(); val u = own.filterIsInstance<Uni>(); val egg = f.f.id in WHOLE_EGG && u.any { it.cut }; val size = u.firstOrNull { it.u in SIZES }?.u; val box = u.firstOrNull { it.u !in SIZES }?.u
            // "A big bowl", "2 small cups": the size belongs to the bowl.
            val n = make(f.f, a?.v?.let { if (egg) it / 2 else it }, box ?: size, f.sure, if (box != null && box !in WEIGHED && size != null) SIZES.getValue(size) else 1.0)?.let { if (egg || a?.rough == true) it.copy(guessed = true) else it } ?: return; val i = out.indexOfFirst { it.food.id == n.food.id }
            if (i < 0) out += n else if (out[i].guessed && !n.guessed) out[i] = n else if (!n.guessed && out[i].unit == n.unit) out[i] = out[i].copy(amount = out[i].amount + n.amount, grams = out[i].grams + n.grams) else if (!n.guessed) out += n }
        var last: Fo? = null
        for ((k, p) in parts.withIndex()) { val foodAt = p.indices.filter { p[it] is Fo }
            if (foodAt.isEmpty()) { // "kaju katli, 2 pieces", "bajji, just one"
                val f = last; if (f != null && k !in wet && p.any { it is Num } && p.count { it is Wo } <= 3 && out.lastOrNull()?.guessed == true) plus(f, p, p); if (k in wet) last = null; continue }
            val sign = p.indexOfFirst { it is Num || it is Uni }; val before = sign in 0 until foodAt[0]
            val own = foodAt.mapIndexed { j, i -> val l = p.subList(if (j == 0) 0 else foodAt[j - 1] + 1, i); val r = p.subList(i + 1, foodAt.getOrElse(j + 1) { p.size })
                (if (!before) r else if (l.none { it is Num } && j == foodAt.lastIndex) l + r else l).toMutableList() }
            // "tea 2 spoon sugar": the spoons are for the sugar.
            if (!before) for (j in 0 until foodAt.lastIndex) if (own[j + 1].isEmpty()) { val u = own[j].filterIsInstance<Uni>().firstOrNull()?.u ?: continue; val x = (p[foodAt[j]] as Fo).f; val y = (p[foodAt[j + 1]] as Fo).f; if (x.gramsOf(u) == null && y.gramsOf(u) != null) { own[j + 1] += own[j]; own[j].clear() } }
            // "sambar 2 idli": two idlis, because nobody counts sambar.
            if (!before) for (j in 0 until foodAt.lastIndex) if (own[j].none { it is Uni } && own[j].any { it is Num } && own[j + 1].none { it is Num }) { val x = (p[foodAt[j]] as Fo).f; val y = (p[foodAt[j + 1]] as Fo).f; if (x.def.name != "piece" && y.def.name == "piece") { own[j + 1] += own[j].filterIsInstance<Num>(); own[j].removeAll { it is Num } } }
            foodAt.forEachIndexed { j, i -> plus(p[i] as Fo, own[j], p) }; last = p[foodAt.last()] as Fo }
        // "Tea with 2 spoons of sugar": the list's tea has sugar in it already.
        if (out.any { it.food.id == "sugar" && !it.guessed }) for (i in out.indices) foods[UNSWEET[out[i].food.id]]?.let { out[i] = out[i].copy(food = it) }
        // "Full meals: rice, sambar, rasam": the parts are what was eaten.
        if (out.size > 2) out.removeAll { it.guessed && it.food.id == "veg_meals" }
        // "sugar konjam kammi", "a pinch of salt": a seasoning without an amount is part of the dish.
        return if (out.any { it.food.id !in SEASONING }) out.filterNot { it.guessed && it.food.id in SEASONING } else out
    }

    /** [times]: how much more or less than usual the cup or plate holds. */
    fun make(f: Food, n: Double?, unit: String?, sure: Double, times: Double = 1.0): Found? {
        val habit = usual(f.id)
        if (n == null && unit == null) { for (p in listOfNotNull(habit, f.def)) Nutrition.grams(f, p.value, p.name)?.let { return Found(f, p.value, p.name, it, true, sure) }; return Found(f, 100.0, "g", 100.0, true, sure) }
        val a = (n ?: 1.0) * times; val each = if (f.def.name != "g" && f.def.name != "ml") f.def.name else f.units.firstOrNull()?.name ?: "g"
        // One portion is what the list calls usual.
        if (unit == "serving" && f.gramsOf(unit) == null) { val g = Nutrition.grams(f, a * f.def.value, f.def.name) ?: return null; return Found(f, a * f.def.value, f.def.name, g, false, sure) }
        // "200 rice" means grams, not two hundred cups. But 40 grapes are 40 grapes.
        // "2 pakoda", "6 grapes": things small enough to count are counted, though the usual portion is a cup.
        val one = f.gramsOf("piece"); val small = one != null && one <= 30 && n != null && n >= 2 && n % 1 == 0.0
        val u = if (unit == null && n != null && n >= 30 && (n > 100 || (one ?: 99.0) > 8 || f.def.name != "piece" && !small)) "g" else unit ?: if (small) "piece" else each
        Nutrition.grams(f, a, u)?.let { return Found(f, a, u, it, false, sure) }
        // "2 big samosas" of a food with one size only.
        SIZES[u]?.let { x -> Nutrition.grams(f, a * x, each)?.let { return Found(f, a * x, each, it, false, sure) } }
        Amounts.pack(f, u)?.let { x -> Nutrition.grams(f, a * x, "g")?.let { return Found(f, it, "g", it, true, minOf(sure, 0.5)) } }
        // This unit says nothing about this food ("a slice of sambar"): take the usual portion and say so.
        val g = Nutrition.grams(f, a * f.def.value, f.def.name) ?: return null; return Found(f, a * f.def.value, f.def.name, g, true, minOf(sure, 0.5))
    }

    private fun water(t: List<T>): Int? {
        var sum = 0.0; var any = false
        t.forEachIndexed { i, x -> if (x is Aqua) { any = true
            val l = t.subList(0, i).takeLastWhile { it !is Fo && it !is Aqua && it !is Sep }; val r = t.drop(i + 1).takeWhile { it !is Fo && it !is Aqua && it !is Sep }; val side = if (l.any { it is Num || it is Uni }) l else r
            val n = side.filterIsInstance<Num>().firstOrNull()?.v; val all = side.filterIsInstance<Uni>().map { it.u }; val box = all.firstOrNull { it !in SIZES }; val u = box ?: all.firstOrNull(); val size = if (box in WEIGHED) 1.0 else SIZES[all.firstOrNull { it in SIZES }] ?: 1.0
            sum += size * when (u) { "ml", "g" -> n ?: 0.0; "l", "kg" -> (n ?: 1.0) * 1000; "cup" -> (n ?: 1.0) * 200; "tumbler" -> (n ?: 1.0) * 200; "bottle" -> (n ?: 1.0) * 1000; "bowl" -> (n ?: 1.0) * 400; "tbsp" -> (n ?: 1.0) * 15; "tsp" -> (n ?: 1.0) * 5; null -> if (n != null && n >= 50) n else (n ?: 1.0) * glassMl; else -> (n ?: 1.0) * glassMl } } }
        return sum.toInt().takeIf { any && it in 1..10000 }
    }

    private fun move(w: List<String>, ago: Int): Act.Move? {
        val kind = w.firstNotNullOfOrNull { Words.MOVES[it] } ?: return null; var min: Double? = null; var km: Double? = null
        w.forEachIndexed { i, x -> val n = w.getOrNull(i - 1)?.let { Words.number(it) }
            when (x) { in Words.MINUTES -> if (n != null) min = (min ?: 0.0) + n; in Words.HOURS -> { val h = n ?: if (w.getOrNull(i - 1) in setOf("an", "a")) (if (w.getOrNull(i - 2)?.let { Words.number(it) } == 0.5) 0.5 else 1.0) else null; if (h != null) min = (min ?: 0.0) + h * 60 }; in Words.KM -> km = n } }
        if (min == null && km == null && "for" !in w && w.size > 6) return null
        return Act.Move(kind, min?.toInt()?.takeIf { it in 1..1440 }, km?.takeIf { it > 0 && it < 400 }, ago)
    }

    internal companion object {
        /** A small cup holds less, a big one more. */ val SIZES = mapOf("small" to .75, "medium" to 1.0, "large" to 1.4); private val WEIGHED = setOf("g", "kg", "ml", "l")
        /** "A few almonds": nobody knows how many. */ private val SOME = setOf("few", "little", "bit", "lot", "some")
        private val HALVES = setOf("halves", "halfs", "halve"); private val PIECES = setOf("piece", "pieces", "pcs", "pc"); private val DOZEN = setOf("dozen", "dozens", "டஜன்"); private val CUT = setOf("துண்டு", "துண்டுகள்", "thundu", "tundu"); private val WHOLE_EGG = setOf("egg_raw", "egg_boiled", "egg_white", "egg_white_boiled", "egg_yolk", "egg_yolk_boiled", "egg_duck", "egg_soft_boiled")
        /** Endings of a finished thought: "பிடிக்கல", "சுட்டாங்க", "நினைத்தேன்". */ private val THOUGHT = listOf("க்கல", "க்கலை", "க்காது", "டல", "டலை", "த்தேன்", "ட்டேன்", "ச்சேன்", "ன்னேன்", "னேன்", "ட்டோம்", "த்தோம்", "னோம்", "ட்டாங்க", "ச்சாங்க", "த்தாங்க", "னாங்க", "ட்டான்", "ட்டாள்", "துச்சு", "ந்தது")
        private val OPENS = setOf("இன்னைக்கு", "இன்னிக்கு", "இன்று", "நேத்து", "நேற்று", "நாளைக்கு", "நான்", "எனக்கு", "ஆனா", "ஆனால்")

        /** Where one thing somebody did ends and the next begins. */
        val CLAUSE = Regex("(?i)[,;!\\n]+|\\.(?!\\d)[. ]*|…|\\s(?:and|while)\\s+(?=(?:i |we |my \\w+ |he |she |they |then |just |only )*(?:ate|had|took|finished|drank|gave|left|threw|made|cooked|bought|shared|skipped|kept|got|did)\\b)|\\s+(?=(?:நான்|எனக்கு|enakku|enaku|i (?:had|ate|took|drank|only|just|did))(?![\\p{L}\\p{M}]))|(?<![\\p{L}\\p{M}])(but|instead|then|so|aana|aanaa|ஆனா|ஆனால்)(?![\\p{L}\\p{M}])")
        val SEASONING = setOf("salt", "sugar", "ginger", "garlic", "pepper", "turmeric", "cumin", "chilli_powder", "coriander_leaves", "mint_leaves", "lemon", "green_chilli", "cinnamon", "cardamom", "mustard_seed", "sambar_powder", "garam_masala", "egg_raw", "tamarind")
        val VENAM_NU = Regex("(?i)(v[ae]+n(?:d|dh)?aa?m|வேண்டாம்|வேணாம்)\\s*-?(?:nn?u|ன்னு|னு)(?![\\p{L}\\p{M}])")
        /** Food words that speak of something else: a street, a festival, a blood test. */
        val NO_FOOD = Regex("(?i)(?<![\\p{L}])(?:my|all|these|those|delete|show|log|any|your|regular|small|big|between|skip|skipping|the|of|our|other) meals|couch potato|traffic jam|apple (?:phone|watch|store|laptop)|(?:orange|ஆரஞ்சு) (?:colou?r|கலர்|நிற\\S*)|instead of [\\p{L}\\p{M}]+|piece of cake|cake ?walk|spill the beans|(?<![\\p{L}\\p{M}])(?:sugar|சுகர்|சர்க்கரை) (?:levels?|test|patient|went|is high|check|நோய்|அளவு|நோயாளி)|pongal (?:festival|leave|holidays?|bonus|vacation|wishes|celebration)|பொங்கல் (?:பண்டிகை|லீவு|வாழ்த்து\\S*)|(?:dosai?|idl[iy]|தோசை|இட்லி) ?(?:batter|maavu|mavu|மாவு)|[\\p{L}\\p{M}]+ (?:restaurant|cafe|bhavan|nagar|street|theru|தெரு\\S*|நகர்|பவன்)(?![\\p{L}\\p{M}])|(?<![\\p{L}\\p{M}])(?:tea|milk|juice|coffee|paal|டீ|பால்|ஜூஸ்|காபி) ?(?:shop|stall|kadai(?:la)?|கடை\\S*)(?![\\p{L}\\p{M}])")
        val DID_NOT = Regex("(?i)(?<![\\p{L}\\p{M}])(குடிக்கல|சாப்பிடல|சாப்டல|குடிக்கவில்லை|சாப்பிடவில்லை|kudikk?ala|saapp?idala|sapdala)\\s+(?=\\p{L})")
        val ELSE = Regex("(?i)(?:vera|vere|வேற|வேறு) (?:enna|என்ன)"); val ILLA = setOf("illa", "illai", "இல்ல", "இல்லை"); val GAVE_ME = listOf(" gave me ", " gave us ", " given me ", " they gave ", " he gave ", " she gave ")
        val SPOILT = listOf(" kettu ", " spoilt ", " spoiled ", " கெட்டு ", " burnt so ", " theenjadhu ")
        val ME = setOf("i", "me", "naan", "nan", "நான்", "எனக்கு", "enaku", "enakku", "myself"); val TOMORROW = setOf("tomorrow", "naalaikku", "nalaiku", "nalaikku", "naalaiku", "நாளைக்கு", "நாளை"); val SOON = setOf("poren", "poran", "porom", "போறேன்", "போறோம்", "will", "need", "remind", "vaanganum", "வாங்கணும்", "வாங்கனும்", "fasting", "viradham", "விரதம்", "planning")
        val BOUGHT = setOf("bought", "buy", "purchased", "vaanginen", "vanginen", "vaangitu", "vaangittu", "vaangi", "வாங்கினேன்", "வாங்கிட்டு", "வாங்கி", "peeled"); val STORE = setOf("kilo", "kg", "கிலோ", "market", "shop", "week", "month", "stock", "kadai", "kadaila", "கடை", "கடையில", "கடைல", "மார்க்கெட்", "மார்க்கெட்ல", "santhai", "சந்தை", "supermarket", "groceries")
        val ASKED = setOf("கேட்டேன்", "ketten", "keten", "asked", "ordered"); val CAME = setOf("வந்துச்சு", "வந்தது", "vandhuchu", "vanthuchu", "came", "brought", "instead")
        val GOT = setOf("was", "made", "got", "took", "ordered", "cooked"); val LESS = setOf("no", "less", "low", "zero", "minus"); val KAMMI = setOf("kammi", "kammiya", "கம்மி", "கம்மியா", "கம்மியாக", "குறைவா", "illa", "இல்ல"); val SWEET = setOf("sugar", "sakkarai", "sakkara", "chakkarai", "sarkarai", "சர்க்கரை", "சக்கரை", "சீனி", "seeni", "jeeni")
        val RUPEES = setOf("rs", "rupees", "rupee", "ரூபா", "ரூபாய்", "rooba", "ruba", "roobai", "rubai", "rubaiku", "rubaikku", "roobaikku", "ரூபாய்க்கு", "ரூபாக்கு", "/-"); val UNSWEET = mapOf("tea" to "tea_no_sugar", "filter_coffee" to "coffee_no_sugar")
        val THEY = Regex("(?:சாப்பிட்டா|சாப்டா|குடிச்சா|குடித்தா)(?:ன்|ள்|ர்|ங்க|ர்கள்)|(?:saa?pp?i?tt?aa?|kudi(?:ch|th)aa?)(?:n|l|r|nga|ng)")
        val EATEN = setOf("ate", "had", "took", "eat", "have", "drank", "finished", "saapten", "sapten", "saptein", "saaptaen", "sapitten", "saapitten", "kudichen", "சாப்பிட்டேன்", "சாப்டேன்", "குடித்தேன்", "குடிச்சேன்", "சாப்பிட்டோம்", "சாப்பிட்டுட்டேன்", "எடுத்துக்கொண்டேன்", "எடுத்துக்கிட்டேன்", "போட்டுக்கிட்டேன்", "குடிச்சோம்", "குடித்தோம்", "குடிச்சுட்டேன்", "அருந்தினேன்", "உண்டேன்"); val ONLY = setOf("only", "just", "mattum", "மட்டும்", "dhan", "dhaan", "தான்")
        val HAD = setOf("had", "ate", "took", "drank", "has", "eats", "wanted", "finished", "got", "saptan", "saptaan", "sapta", "saptanga", "saapitaanga", "சாப்பிட்டான்", "சாப்பிட்டாள்", "சாப்பிட்டார்", "சாப்பிட்டாங்க"); val OTHERS = setOf("son", "daughter", "kid", "kids", "child", "children", "baby", "husband", "wife", "mom", "mother", "amma", "dad", "father", "appa", "brother", "sister", "friend", "friends", "thambi", "thangachi", "anna", "akka", "grandmother", "grandma", "paati", "thatha", "he", "she", "they", "avan", "ava", "avanga", "colleague", "neighbour", "guest", "guests", "driver", "boss", "grandson", "granddaughter", "nephew", "niece", "uncle", "aunt", "aunty", "roommate", "maid", "teacher", "cousin", "patient", "boy", "girl", "dog", "cat", "paappa", "pappa", "paiyan", "ponnu", "magan", "magal", "manaivi", "kanavar", "maama", "mama", "athai", "chithi", "machan", "பேரன்", "பேத்தி", "மகன்", "மகள்", "மனைவி", "கணவர்", "குழந்தை", "பாப்பா", "தாத்தா", "பாட்டி", "மாமா", "அத்தை", "சித்தி", "நண்பன்", "பசங்க", "டிரைவர்", "மருமகள்", "மருமகன்", "அவன்", "அவள்", "அவர்", "தம்பி", "அம்மா", "அப்பா", "தங்கச்சி", "அண்ணன்", "அக்கா", "பையன்", "பொண்ணு")
        val REFUSED = setOf("vendam", "vendaam", "venam", "venaam", "venda", "varala", "kidaikala", "kidaikkala", "kedaikala", "refused", "removed", "gave", "given", "avanuku", "avaluku", "avangaluku", "avanukku", "avalukku", "koduthuten", "koduthutten", "koduthen", "kuduthen", "kuduthuten", "oottinen", "ootinen", "skipping", "avoided", "returned", "kudikala", "kudikkala", "kudikale", "saapidale", "saapdala", "sapdale", "vechuten", "threw"); val REFUSED_TA = listOf("வேண்டாம்", "வேணாம்", "கிடைக்கல", "வரல", "கொடுத்து", "கொடுத்தேன்", "குடுத்து", "குடுத்தேன்", "ஊட்டி", "ஊட்டின", "அவனுக்கு", "அவளுக்கு", "சாப்பிடல", "சாப்பிடவில்லை", "சாப்டல", "குடிக்கல", "குடிக்கவில்லை", "எடுக்கல", "தவிர்த்")
        val TAKEN_BACK = setOf("saapidala", "sapdala", "sapidala", "skipped", "skip", "vitten", "vittuten", "விட்டுட்டேன்", "விட்டேன்", "maaten", "maatten", "maten", "மாட்டேன்", "சாப்பிடல", "சாப்பிடவில்லை", "சாப்பிடலை")
        val PAIRS = mapOf("adai_avial" to listOf("adai", "avial"), "idiyappam_paal" to listOf("idiyappam", "coconut_milk_drink"), "appam_paal" to listOf("appam", "coconut_milk_drink"), "puttu_kadala" to listOf("puttu", "kadala_curry"), "chapati_kurma" to listOf("chapati", "veg_kurma"), "poori_masala_set" to listOf("poori", "potato_masala"), "parotta_salna_set" to listOf("parotta", "salna"), "idli_sambar_chutney" to listOf("idli", "sambar", "coconut_chutney"))
        val BOILED = listOf("boiled", "steamed", "vega", "avicha", "avitha", "வேகவை", "வேகவச்", "வேக", "அவிச்ச", "அவித்த")
        /** Nobody eats these raw: who says "egg" or "chicken" means a dish. */
        val COOKED = mapOf("egg_raw" to "egg_boiled", "egg_country" to "egg_boiled", "chickpeas_raw" to "chickpeas_boiled", "black_rice_raw" to "rice_brown_cooked", "samba_rice_raw" to "rice_cooked", "proso_millet" to "millet_cooked", "koorka" to "potato_boiled", "cod_raw" to "fish_fry", "egg_white" to "egg_white_boiled", "egg_yolk" to "egg_yolk_boiled", "rice_white_raw" to "rice_cooked", "rice_parboiled_raw" to "rice_cooked", "chicken_raw" to "chicken_curry", "chicken_lean_raw" to "chicken_curry", "mutton_raw" to "mutton_kuzhambu", "lamb_raw" to "mutton_kuzhambu", "beef_raw" to "beef_cooked", "prawn_raw" to "prawn_masala", "crab_raw" to "crab_masala", "fish_vanjaram_raw" to "fish_fry", "fish_sardine_raw" to "fish_fry", "semiya_raw" to "semiya_upma", "oats_raw" to "oats_porridge", "millet_raw" to "millet_cooked", "rajma_raw" to "rajma_masala", "potato" to "potato_boiled") +
            // the dish, then the raw things that mean it at the table
            "ponnanganni_poriyal:ponnanganni_raw;keerai_poriyal:malabar_spinach sukkan_keerai mustard_leaves radish_leaves mudakathan_leaves thoothuvalai_leaves karisalankanni_leaves mookirattai_leaves vathanarayana_leaves bathua water_spinach cowpea_leaves chickpea_leaves sweet_potato_leaves red_amaranth turnip_greens beet_greens fiddlehead;fish_fry:fish_catla_raw hilsa_raw kaala_meen_raw milkfish_raw silver_belly_raw vaalai_raw thirukkai_raw sheela_raw black_pomfret_raw grouper_raw emperor_raw mullet_raw navarai_raw cobia_raw mural_raw sole_raw kili_meen_raw kizhanga_raw eel_raw bombil_raw basa_raw river_catfish_raw climbing_perch_raw kera_raw skipjack_raw sailfish_raw salmon_raw karimeen_raw;rice_brown_cooked:matta_rice_raw red_rice_raw bamboo_rice rice_brown_raw;mappillai_samba_rice:mappillai_samba_raw;kavuni_arisi:black_kavuni_raw;rice_cooked:broken_rice gobindobhog_rice kaima_rice sticky_rice_raw jasmine_rice;millet_cooked:thinai_raw samai_raw varagu_raw kuthiraivali_raw korale_raw;ragi_kali:ragi_raw;chickpeas_boiled:white_chickpeas_raw green_chickpeas;moong_boiled:green_gram_raw;rajma_masala:pinto_beans_raw;ayala_fry:fish_ayala_raw;parai_fry:trevally_raw;viral_fry:murrel_raw;kendai_kuzhambu:fish_kendai_raw;ayira_meen_kuzhambu:ayira_raw;squid_fry:octopus_raw cuttlefish_raw;crab_masala:mud_crab_raw;dry_prawn_thokku:dried_prawns;nethili_karuvadu_thokku:nethili_karuvadu_raw;karuvadu_fry:bombil_dry shark_dry seer_dry;thalaikari:goat_head;attukal_paya:goat_trotters;ratha_poriyal:goat_blood_raw;mutton_chops:goat_ribs;mutton_keema:mutton_mince_raw;chicken_keema:chicken_mince_raw;vallarai_thogayal:vallarai_leaves;pirandai_thogayal:pirandai_raw;agathi_keerai_poriyal:agathi_leaves;manathakkali_keerai:manathakkali_leaves;manathakkali_vathal:manathakkali_vathal_raw;sundakkai_vathal:sundakkai_vathal_raw;seppa_ilai_kootu:taro_leaves_raw;karunaikizhangu_masiyal:karunai_kizhangu;panang_kizhangu:panang_kizhangu_raw;vadam:sago_vadam_raw;rice_vadam:rice_vadam_raw".split(';').flatMap { l -> l.substringAfter(':').split(' ').map { it to l.substringBefore(':') } }
        val GOING = listOf(" was going to ", " am going to ", " going to have ", " going to eat ", " planned to ", " i wanted ", " planning to ", " wanted to ", " will have ", " will eat ", " plan to ", " plate of his ", " to stop ", " to avoid ", " stopped eating ", " stopped drinking ", " to the dog ")
        val NO_WAIT = setOf("no", "actually", "sorry", "illa", "illai", "இல்ல", "இல்லை", "oops", "wait"); val CLOCK = setOf("mani", "manikku", "maniku", "மணி", "மணிக்கு", "pm", "am", "oclock", "o'clock")
        val ASKING = setOf("எந்த", "எது", "evlo", "evvalavu", "எவ்வளவு", "எவ்ளோ", "என்ன", "enna", "suggest"); val LEFT = setOf("left", "remaining", "remain", "still", "balance", "மீதி", "meethi", "baaki", "பாக்கி"); val WONDER = setOf("why", "good", "bad", "healthy", "unhealthy", "health", "benefit", "benefits", "important", "mean", "means", "rich", "source", "sources", "foods", "best", "reduce", "increase", "lower", "without", "ஏன்", "yen", "எதற்கு", "எதுக்கு", "edhukku", "நல்லது", "nalladhu", "nallatha", "நல்லதா", "கெட்டது", "நன்மை", "நன்மைகள்", "முக்கியம்", "குறைக்க", "அதிகரிக்க")
        val MINE = setOf("i", "my", "today", "yesterday", "week", "month", "far", "இன்று", "இன்னைக்கு", "innaiku", "inniku", "நேற்று", "nethu", "நான்", "naan", "என்")
        val IDEAS = setOf("should", "suggest", "cook", "make", "recipe", "idea", "ideas", "samaikka")
        val HATE = listOf(" do not like ", " dont like ", " don t like ", " hate ", " dislike ", " pidikkathu ", " pidikadhu ", " பிடிக்காது ", " பிடிக்காதுன்னு ", " பிடிக்கல ", " பிடிக்கலை ", " pidikala ", " pidikkala ", " pudikala ", " pudikadhu ", " pudikathu ", " pudikkadhu ", " allergic to "); val LOVE = listOf(" i like ", " i love ", " pidikkum ", " பிடிக்கும் ", " my favourite ", " my favorite ")
    }
}
