package tellyum.core

import java.text.Normalizer

/** What the words of a diet plan mean, whatever the page looks like. */
internal object PlanWords {
    // ---------- cleaning
    private val LIGATURES = mapOf('ﬁ' to "fi", 'ﬂ' to "fl", 'ﬀ' to "ff", 'ﬃ' to "ffi", 'ﬄ' to "ffl", '\u00A0' to " ", '\u2009' to " ", '\u202F' to " ", '’' to "'", '‘' to "'", '“' to "\"", '”' to "\"", '–' to "-", '—' to "-", '−' to "-", '‑' to "-", '×' to "x", '⁄' to "/")
    fun tidy(s: String): String { val b = StringBuilder(); for (c in Normalizer.normalize(s, Normalizer.Form.NFC)) { val l = LIGATURES[c]; if (l != null) b.append(l) else if (c.code >= 32 && c != '\uFFFD' && c.code !in 0xE000..0xF8FF && c.code !in 0x200B..0x200F && c != '\uFEFF') b.append(c) else b.append(' ') }; return b.toString() }
    val BULLET = Regex("^\\s*(?:[•▪●◦‣∙·■□▶►➤➢✓✔✅❌☑★☆*o§]|[-]|\\(?\\d{1,2}[.)])\\s+"); private val SIGNS = Regex("^[^\\p{L}\\p{N}(½¼¾]+"); private val GAPS = Regex("\\s+")
    fun flat(s: String) = s.replace(GAPS, " ").trim()
    private fun plain(s: String) = flat(s.lowercase().replace(SIGNS, "").replace("*", ""))

    // ---------- times
    private const val T = "(\\d{1,2})(?:[:.](\\d{2}))?\\s*(a\\.?\\s?m\\.?|p\\.?\\s?m\\.?|noon)?"
    private val SPAN = Regex("(?i)[(\\[]?\\s*(?:at|by|around|before|between|time)?\\s*:?\\s*$T(?:\\s*(?:-|to|and)\\s*$T)?\\s*(?:hrs|o'clock)?\\s*[)\\]]?"); private val ISTIME = Regex("(?i)\\d\\s*(?:a\\.?\\s?m|p\\.?\\s?m|noon)|\\d[:.]\\d{2}")
    class Times(val from: Int, val to: Int?)
    /** Times at the start of [s], and what follows them. [near]: when it probably is, for "6-7" without am or pm. */
    fun times(s: String, near: Int? = null): Pair<Times, String>? {
        val m = SPAN.matchAt(s.trimStart(), 0) ?: return null; val whole = m.value; val inside = whole.trim().startsWith("(") || whole.trim().startsWith("["); if (!ISTIME.containsMatchIn(whole) && !(inside && m.groupValues[4].isNotEmpty())) return null
        val g = m.groupValues; val a = minute(g[1], g[2], g[3]) ?: return null; val b = if (g[4].isEmpty()) null else minute(g[4], g[5], g[6]) ?: return null
        fun half(x: String) = x.lowercase().filter { it.isLetter() };
        val pa = half(g[3]).ifEmpty { half(g[6]).let { p -> if (p == "pm" && b != null && a % 720 > b % 720) "am" else p } }; var x = shift(a, pa); var y = b?.let { shift(it, half(g[6]).ifEmpty { pa }) }
        if (pa.isEmpty() && near != null) { if (kotlin.math.abs(x + 720 - near) < kotlin.math.abs(x - near) && x < 720) { x += 720; y = y?.let { if (it < 720) it + 720 else it } } }
        if (y != null && y < x && y + 720 in x..x + 300) y += 720; if (y != null && (y < x || y - x > 300)) y = null
        return Times(x, y) to s.trimStart().substring(m.range.last + 1).trimStart()
    }
    private fun minute(h: String, m: String, p: String): Int? { val a = h.toInt(); val b = m.ifEmpty { "0" }.toInt(); return if (a > 23 || b > 59 || a == 0 && p.isNotEmpty()) null else a * 60 + b }
    private fun shift(m: Int, half: String) = when (half) { "am" -> if (m >= 720 && m < 780) m - 720 else m; "pm" -> if (m < 720) m + 720 else m; "noon" -> m; else -> m }

    // ---------- names of meals and days
    class Label<out X>(val what: X, val times: Times?, /** What stands behind the name on the same line. */ val rest: String)
    private val MEALS: List<Pair<Slot, Regex>> = listOf(
        Slot.PRE_WORKOUT to "pre[- ]?(?:work ?out|gym|exercise)(?: snack| meal)?|before (?:work ?out|gym|exercise)", Slot.POST_WORKOUT to "post[- ]?(?:work ?out|gym|exercise)(?: snack| meal)?|after (?:work ?out|gym|exercise)",
        Slot.WAKING to "early[- ]?morning(?: drink| detox)?|(?:on |up ?on |after |once )?(?:waking|wake)(?: ?up)?|empty stomach|on rising|morning (?:drink|detox)|அதிகாலை|வெறும் வயிற்றில்",
        Slot.MID_MORNING to "mid[- ]?morning(?: snacks?)?|morning snacks?|mid[- ]?meal|brunch|pre[- ]?lunch|snacks? ?(?:1|i|am)|முற்பகல்|காலை சிற்றுண்டி",
        Slot.BREAKFAST to "break ?fast|morning meal|morning|b\\.?f|காலை உணவு|காலை", Slot.BEDTIME to "bed ?time(?: snacks?| drink)?|(?:before|at) (?:bed|sleep|sleeping|bedtime)|post[- ]?dinner|after dinner|late night|தூங்கும் முன்|படுக்கும் முன்",
        Slot.LUNCH to "lunch(?: time)?|mid ?day meal|noon meal|afternoon meal|afternoon|noon|மதிய உணவு|மதியம்", Slot.EVENING to "(?:mid[- ]?)?evening(?: tea| time)?(?: snacks?)?|mid[- ]?(?:afternoon|day)(?: snacks?)?|afternoon snacks?|tea[- ]?time|high tea|snacks?(?: time)?(?: ?(?:2|ii|pm))?|மாலை சிற்றுண்டி|மாலை",
        Slot.DINNER to "dinner(?: time)?|supper|night meal|night|இரவு உணவு|இரவு").map { (s, r) -> s to Regex("(?:$r)(?!\\p{L}|\\p{M})") }
    private val NEARLY = mapOf("breakfast" to Slot.BREAKFAST, "lunch" to Slot.LUNCH, "dinner" to Slot.DINNER, "snacks" to Slot.EVENING, "evening" to Slot.EVENING, "midmorning" to Slot.MID_MORNING)
    private val TAIL = Regex("^\\s*(?:[:=|]|-(?=\\s|\\p{L}|$)|\\.(?=\\s|$))+\\s*")
    /** Null when [s] merely contains the word, as in "breakfast is important". [ends]: the name must be all there is. */
    fun meal(s: String, ends: Boolean = false): Label<Slot>? {
        val p = plain(s); if (p.isEmpty()) return null
        var slot: Slot? = null; var n = 0; for ((k, r) in MEALS) r.matchAt(p, 0)?.let { if (it.value.length > n) { slot = k; n = it.value.length } }
        if (slot == null) { val w = p.takeWhile { it.isLetter() }; if (w.length >= 5) for ((k, v) in NEARLY) if (Foods.distance(w, k, 1) <= 1) { slot = v; n = w.length } }
        // "8:00 am Breakfast"
        if (slot == null) { val t = times(p) ?: return null; val m = meal(t.second, ends) ?: return null; return Label(m.what, t.first, tail(s, m.rest)) }
        val x = slot!!; var rest = p.substring(n).trimStart(); var t = times(rest, x.minute); if (t == null) { val r = rest.replace(TAIL, ""); t = times(r, x.minute) }; if (t != null) rest = t.second
        val cut = rest.replace(TAIL, ""); if (cut.isEmpty() || cut.all { !it.isLetterOrDigit() }) return Label(x, t?.first, ""); if (ends) return null
        return if (cut != rest || t != null || cut[0].isDigit() || cut[0] in "½¼¾") Label(x, t?.first, tail(s, cut)) else null
    }
    /** The end of [s] as it was written, capitals and all. */ private fun tail(s: String, low: String) = flat(s).let { if (it.length >= low.length) it.takeLast(low.length) else low }

    private val DAYS = listOf("monday" to "mon திங்கள்", "tuesday" to "tue tues செவ்வாய்", "wednesday" to "wed weds புதன்", "thursday" to "thu thur thurs வியாழன்", "friday" to "fri வெள்ளி", "saturday" to "sat சனி", "sunday" to "sun ஞாயிறு")
    val WEEK = DAYS.map { it.first }.toSet()
    private val JOIN = Regex("^[\\s,/&+]*(?:and\\b)?[\\s,/&+]*"); private val TO = Regex("^\\s*(?:-|to\\b)\\s*"); private val NTH = Regex("^(?:day|நாள்)[ -]*0?(\\d{1,2})(?!\\d)"); private val EVERY = Regex("^(?:every ?day|daily(?: plan| menu| diet)?|all days|தினமும்)(?!\\p{L})"); private val OPTION = Regex("^(?:option|menu|choice|plan|set)[ -]*(\\d|[a-e]|i{1,3})(?![\\p{L}\\d])"); private val SETS = listOf("weekdays" to 31, "weekday" to 31, "weekends" to 96, "weekend" to 96)
    /** [bits]: weekdays; [nth]: "Day 3"; [name]: "Option 2". */
    data class Days(val bits: Int, val nth: Int = 0, val name: String = "")
    private fun weekday(s: String): Pair<Int, Int>? { val w = s.takeWhile { it.isLetter() || it.category == CharCategory.NON_SPACING_MARK || it.category == CharCategory.COMBINING_SPACING_MARK }; if (w.isEmpty()) return null
        DAYS.forEachIndexed { i, (full, short) -> if (w == full || w == full + "s" || w in short.split(' ')) return i to w.length }
        if (w.length >= 6) DAYS.forEachIndexed { i, (full, _) -> if (Foods.distance(w, full, 1) <= 1) return i to w.length }; return null }
    fun day(s: String): Label<Days>? {
        val p = plain(s).removePrefix("on "); if (p.isEmpty()) return null; var rest: String; val d: Days
        NTH.find(p)?.let { m -> val r = p.substring(m.range.last + 1).replace(Regex("^\\s*[(\\-:]?\\s*(?=mon|tue|wed|thu|fri|sat|sun)"), ""); val w = weekday(r); d = if (w != null) Days(1 shl w.first) else Days(0, m.groupValues[1].toInt().takeIf { it in 1..60 } ?: return null); rest = if (w != null) r.substring(w.second).removePrefix(")") else p.substring(m.range.last + 1); return end(s, d, rest) }
        EVERY.find(p)?.let { return end(s, Days(127), p.substring(it.range.last + 1)) }; OPTION.find(p)?.let { return end(s, Days(127, name = flat(s).take(it.value.length + 2).trim(' ', ':', '-')), p.substring(it.range.last + 1)) }
        for ((k, v) in SETS) if (p.startsWith(k)) return end(s, Days(v), p.substring(k.length))
        val a = weekday(p) ?: return null; var bits = 1 shl a.first; rest = p.substring(a.second); var last = a.first
        while (true) { val t = TO.find(rest)?.let { m -> weekday(rest.substring(m.range.last + 1))?.let { m to it } }
            if (t != null) { var i = last; while (i != t.second.first) { i = (i + 1) % 7; bits = bits or (1 shl i) }; last = i; rest = rest.substring(t.first.range.last + 1 + t.second.second); continue }
            val m = JOIN.find(rest)!!; if (m.value.isBlank() && m.value.isEmpty()) break; val w = weekday(rest.substring(m.range.last + 1)) ?: break; bits = bits or (1 shl w.first); last = w.first; rest = rest.substring(m.range.last + 1 + w.second) }
        return end(s, Days(bits), rest)
    }
    private fun end(s: String, d: Days, rest: String): Label<Days>? { val r = rest.trim().removePrefix("'s").replace(Regex("^(?:menu|diet|plan|meal plan|diet plan|chart|diet chart)?\\s*(?:[(\\[][^)\\]]{0,30}[)\\]])?"), ""); val c = r.replace(TAIL, "").trim(); return if (c.isEmpty()) Label(d, null, "") else if (c != r.trim() && meal(c) != null) Label(d, null, tail(s, c)) else null }
    /** A heading whose letters lie on top of each other, as some programs write shadows: "TTUUESDAY". */
    fun mangledDay(s: String): Int? { val l = s.lowercase().filter { it in 'a'..'z' }; if (l.length !in 6..22) return null; fun squeeze(x: String) = x.fold("") { a, c -> if (a.isNotEmpty() && a.last() == c) a else a + c };
        val q = squeeze(l)
        return DAYS.indices.map { it to Foods.distance(q, squeeze(DAYS[it].first), 2) }.filter { it.second <= 2 }.sortedBy { it.second }.let { x -> if (x.isEmpty() || x.size > 1 && x[0].second == x[1].second) null else x[0].first } }

    // ---------- what is on the plate
    private val BRACKET = Regex("\\(([^)]*)\\)"); private val GLUED = Regex("(?i)(?<=\\d)\\s*(ml|gms|gm|kg|tsp|tbsp|nos|no|g)(?=and\\b|with\\b|or\\b)"); private val WORDNUM = Regex("(?<=\\p{L})(?=\\d)"); private val NUMWORD = Regex("(?<=[\\d½¼¾])(?=\\p{L})"); private val DASHNUM = Regex("(?<=[\\p{L}\\s)])-\\s*(?=[\\d½¼¾])"); private val KCAL = Regex("(?i)[(\\[]?\\s*\\b\\d{1,4}(?:\\.\\d+)?\\s*k?cals?\\b\\.?\\s*[)\\]]?"); private val PLUS = Regex("(?i)\\s*[+;\\n]\\s*|\\s*,\\s+|\\s+(?:with|and|along with|plus)\\s+|\\s+&\\s+"); private val OR = Regex("(?i)\\s*/\\s*(?![\\d]{1,2}(?:\\s|$)(?<=/\\s?\\d))|\\s+or\\s*(?=[^\\p{L}]|\\s)|\\s*\\bor\\s+")
    private val AMOUNT = Regex("(?i)(\\d+\\s+\\d/\\d|\\d+/\\d+|\\d+(?:[.,]\\d+)?\\s*[½¼¾]?|[½¼¾])(?:\\s*(?:-|to)\\s*(\\d+(?:\\.\\d+)?))?\\s*(${(Words.UNITS.keys.filter { k -> k.all { it in 'a'..'z' } } + listOf("no", "numbers", "medium size", "small size")).sortedByDescending { it.length }.joinToString("|")})?(?![\\p{L}\\d])\\.?")
    private val LOOSE = Regex("(?i)\\b(?:any|some|one of|a|an|the|fresh|soaked|aoaked|overnight|boiled|steamed|roasted|chopped|thin|thick|plain|low[- ]?fat|less oil|without sugar|no sugar|unsweetened|warm|small|medium|big|large|seasonal|mixed|home ?made|green leafy|your|choice of|glass of|cup of|bowl of|of|seasonal|raw|cooked|sauteed|grilled|size|pinch|few|quantity)\\b")
    private val SAME = mapOf("veggies" to "vegetables", "veggie" to "vegetables", "veg" to "vegetables", "vegetable" to "vegetables", "veg curry" to "vegetables", "veggies curry" to "vegetables", "vegetable curry" to "vegetables", "vegetables curry" to "vegetables", "gourds vegetables" to "vegetables", "sprouts" to "moong sprouts", "sprout" to "moong sprouts", "sprouts gravy" to "moong sprouts", "nuts" to "mixed nuts", "nut" to "mixed nuts", "fruits" to "fruit", "seeds" to "mixed seeds", "seed" to "mixed seeds", "red rice" to "rice brown cooked", "brown rice" to "rice brown cooked", "white rice" to "rice cooked", "rice" to "rice cooked", "millets rice" to "millet rice", "millet" to "millet rice", "chicken" to "chicken grilled", "fish" to "fish grilled", "eggs" to "egg boiled", "egg" to "egg boiled", "whole egg" to "egg boiled", "egg whites" to "egg white", "white egg" to "egg white", "egg white omlette" to "egg white", "egg white omelette" to "egg white", "egg white omelet" to "egg white", "dhal" to "paruppu", "dal" to "paruppu", "channa" to "chickpeas boiled", "chickpea" to "chickpeas boiled", "chana" to "chickpeas boiled", "millet roti" to "chapati", "millet chapathi" to "chapati", "roti" to "chapati", "chapathi" to "chapati", "chapati" to "chapati", "millet dosa" to "millet dosa", "millets dosa" to "millet dosa", "millet idli" to "millet idli", "millet idly" to "millet idli", "ragi adai" to "ragi adai", "ragi idiyappam" to "idiyappam", "ragi porridge" to "ragi koozh", "kitchadi" to "rava kichadi", "kichdi" to "rava kichadi", "detox" to "detox water", "vegetable chutney" to "tomato chutney", "vegetables chutney" to "tomato chutney", "veggies chutney" to "tomato chutney", "vegetables salad" to "veg salad", "veggies salad" to "veg salad", "vegetable salad" to "veg salad", "salad" to "veg salad", "fruits salad" to "fruit salad", "sundal" to "chana sundal", "curd" to "curd", "almond" to "almond", "soya chucks" to "soya chunks", "soy chunks" to "soya chunks", "soya" to "soya chunks", "tofu" to "tofu", "toffu" to "tofu", "greens" to "keerai poriyal", "leafy vegetable" to "keerai poriyal", "vegetables dal" to "sambar", "tea" to "tea", "kurma" to "veg kurma", "makkhana" to "makhana", "fox nuts" to "makhana", "foxnuts" to "makhana", "phool makhana" to "makhana", "rajma" to "rajma masala", "kanji" to "rice kanji", "red aval" to "aval upma", "poha" to "aval upma", "oats" to "oats porridge", "daliya" to "wheat rava upma", "dalia" to "wheat rava upma", "karamani" to "karamani sundal", "kuzh" to "ragi koozh", "koozh" to "ragi koozh", "kuzhu" to "ragi koozh", "kali" to "ragi kali", "fiah" to "fish grilled", "chicken gravy" to "chicken curry", "semiaya" to "semiya upma", "semiya" to "semiya upma", "soyabeans" to "soya chunks", "soaked nuts" to "mixed nuts", "green leafy vegetables" to "keerai poriyal", "leafy vegetables" to "keerai poriyal", "butter milk" to "buttermilk", "coffee" to "filter coffee", "gourd" to "vegetables", "gourds" to "vegetables", "raw vegetables" to "veg salad", "cooked vegetables" to "vegetables", "sabja seeds" to "chia seeds", "sabja" to "chia seeds", "basil seeds" to "chia seeds", "peas" to "boiled peas", "patani" to "boiled peas", "egg omelette" to "omelette")

    fun amount(s: String): Double? { val t = s.trim().replace(',', '.'); val sp = t.split(' ').filter { it.isNotEmpty() }; if (sp.size == 2) return (amount(sp[0]) ?: return null) + (amount(sp[1]) ?: return null); return Words.number(t) }
    fun parts(text: String, foods: Foods): List<PlanPart> {
        val notes = BRACKET.replace(tidy(text)) { m -> if (m.groupValues[1].any { it in "+/&," } || m.groupValues[1].length > 14) " " else " " + m.groupValues[1] + " " }
        var s = notes.replace(KCAL, " ").replace(GLUED, " $1 ").replace(WORDNUM, " ").replace(NUMWORD, " ").replace(DASHNUM, " "); s = s.replace(Regex("[ \\t]+"), " ")
        return s.split(PLUS).mapNotNull { p -> val o = options(p, foods); if (o.isEmpty()) null else PlanPart(o) }
    }
    private fun options(p: String, foods: Foods): List<PlanChoice> {
        val l = p.split(OR).map { it.trim(' ', '.', ',', '-', ':', '*') }.filter { x -> x.any { it.isLetter() } }.map { one(it, foods) }.filter { it.text.isNotEmpty() }; if (l.size < 2) return l
        // "fish / chicken 100 g": the amount at the end is meant for all before it.
        val out = l.toMutableList(); var a: PlanChoice? = null; for (i in l.indices.reversed()) if (l[i].amount != null) a = l[i] else if (a != null) out[i] = l[i].copy(amount = a.amount, unit = a.unit, text = flat(l[i].text + " " + say(a)))
        // "dal / vegetable gravy" names one food only by its last word; "brown / red rice" is a kind of rice.
        val last = out.last(); if (last.foodId != null) for (i in 0 until out.lastIndex) if (out[i].foodId == null) { val noun = name(last.text).substringAfterLast(' '); food(name(out[i].text) + " " + noun, foods)?.takeIf { it.id != last.foodId }?.let { f -> out[i] = out[i].copy(foodId = f.id) } }
        return out.distinctBy { it.foodId ?: it.text.lowercase() }
    }
    private fun say(c: PlanChoice) = (c.amount?.let { if (it % 1 == 0.0) it.toInt().toString() else it.toString() } ?: "") + (c.unit?.takeIf { it != "piece" }?.let { " $it" } ?: "")
    private fun one(p: String, foods: Foods): PlanChoice {
        val all = AMOUNT.findAll(p).toList(); val best = all.firstOrNull { unit(it.groupValues[3]) in setOf("g", "ml", "kg", "l") } ?: all.firstOrNull { it.groupValues[3].isNotEmpty() } ?: all.firstOrNull()
        val n = best?.let { m -> val a = amount(m.groupValues[1]); val b = m.groupValues[2].toDoubleOrNull(); if (a != null && b != null && b > a) (a + b) / 2 else a }
        return PlanChoice(flat(p), food(name(p), foods)?.id, n, best?.let { unit(it.groupValues[3]) })
    }
    private fun unit(u: String) = u.lowercase().let { if (it.isEmpty()) null else if (it == "no" || it == "numbers") "piece" else Words.UNITS[it] ?: if (it.startsWith("medium")) "medium" else if (it.startsWith("small")) "small" else null }
    fun name(p: String) = flat(p.replace(AMOUNT, " ").replace(Regex("[^\\p{L}\\p{M} ]"), " ")).lowercase()
    fun food(name: String, foods: Foods): Food? {
        if (name.length < 3) return null; fun at(s: String): Food? = SAME[s]?.let { foods.exact(it) } ?: foods.exact(s)
        at(name)?.let { return it }; val bare = flat(name.replace(LOOSE, " ")); if (bare.length < 3) return null; at(bare)?.let { return it }
        for (w in bare.split(' ').let { l -> (l.size - 1 downTo 1).flatMap { n -> (0..l.size - n).map { l.subList(it, it + n).joinToString(" ") }.reversed() } }) if (w.length > 3) at(w)?.let { return it }
        SAME.keys.firstOrNull { it.length >= 5 && Foods.distance(bare, it, 1) <= 1 }?.let { return foods.exact(SAME.getValue(it)) }
        return foods.near(bare) ?: bare.split(' ').reversed().firstNotNullOfOrNull { if (it.length > 4) foods.near(it) else null }
    }
}
