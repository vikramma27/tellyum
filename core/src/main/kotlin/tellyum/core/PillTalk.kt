package tellyum.core

/** What a sentence about medicines asks for. */
sealed interface PillWish {
    /** [odd]: the rhythm cannot be told by weekdays, such as every other day. */ data class Add(val pills: List<Pill>, val odd: Boolean = false) : PillWish
    /** Taken or missed. [rest]: words that are no medicine of this person. */ data class Tell(val taken: Boolean, val ids: List<String>, val meal: MealType?, val daysAgo: Int, val rest: String = "") : PillWish
    /** Did I take it? */ data class Ask(val ids: List<String>, val meal: MealType?, val daysAgo: Int) : PillWish
    /** Which ones are there today? */ data class Show(val daysAhead: Int) : PillWish
    /** Something only a doctor or pharmacist may answer. */ data object Doctor : PillWish
}

/** Understands sentences about medicines in English, Tamil and Tamil in Latin letters. Anything not surely about them gives null. */
object PillTalk {
    private class W(val raw: String) { val s = raw.lowercase().replace("’", "'") }
    private val token = Regex("[\\p{L}\\p{M}\\p{N}½](?:[\\p{L}\\p{M}\\p{N}½'’]|[.:](?=\\p{N}))*|[,;+&?\\n]")
    private fun split(t: String) = token.findAll(java.text.Normalizer.normalize(t.take(600), java.text.Normalizer.Form.NFC)).map { W(it.value) }.toList()
    private fun set(s: String) = s.trim().split(Regex("\\s+")).toSet()

    private val med = Regex("tablets?|tabs?|pills?|medicines?|medications?|meds|capsules?|insulin|injections?|vitamins?|ma+th?ir(ai|a)[a-z]*|marun(dh|th|d)u[a-z]*|மாத்திர\\S*|மருந்\\S*|டேப்லெட்\\S*|டேப்ளட்\\S*|இன்சுலின்\\S*|விட்டமின்\\S*|வைட்டமின்\\S*")
    private fun isMed(s: String) = med.matches(s)
    private fun meal(s: String): MealType? = when { s in set("breakfast morning mornings kaalai kaalaila kalaila kaalaiku kalai tiffin காலைல") || s.startsWith("காலை") -> MealType.BREAKFAST; s in set("lunch noon afternoon midday madhiyam mathiyam madhiya mathiya madhyanam matiyam madhiyanam") || s.startsWith("மதிய") || s.startsWith("மத்தியான") -> MealType.LUNCH
        s in set("dinner supper night nights tonight nightu iravu raathiri rathiri ratri") || s.startsWith("இரவு") || s.startsWith("ராத்திரி") || s.startsWith("நைட்") -> MealType.DINNER; s in set("evening evenings maalai malai saayangalam sayangalam sayandhiram") || s.startsWith("மாலை") || s.startsWith("சாயந்") || s.startsWith("சாயங்") -> MealType.EVENING_SNACK; s in set("bedtime bed sleep sleeping thoongum thoonga") || s.startsWith("தூங்") || s.startsWith("படுக்") -> MealType.OTHER; else -> null }
    private val first = mapOf("before" to true, "after" to false, "with" to false); private val then = HashMap<String, Boolean>().apply { set("முன் முன்பு முன்னாடி முன்னாடியே முன்னால் munnadi munnaadi munadi mun munbu").forEach { put(it, true) }; set("பின் பின்பு பின்னாடி பிறகு அப்புறம் அப்பறம் பின்னால் pinnadi pinnaadi piragu appuram apparam apram aprom pin pinbu").forEach { put(it, false) } }
    private val dayWords = listOf(set("monday mondays mon thingal thingalkizhamai") to "திங்க", set("tuesday tuesdays tue tues sevvai chevvai") to "செவ்வா", set("wednesday wednesdays wed budhan puthan") to "புத", set("thursday thursdays thu thurs viyazhan viyalan") to "வியாழ", set("friday fridays fri velli vellikizhamai") to "வெள்ளி", set("saturday saturdays sat sani sanikizhamai") to "சனி", set("sunday sundays nyayiru gnayiru nyaayiru") to "ஞாயி")
    private fun days(s: String): Int { dayWords.forEachIndexed { i, (l, t) -> if (s in l || s.startsWith(t)) return 1 shl i }; return when (s) { "weekdays", "weekday" -> 31; "weekends", "weekend" -> 96; else -> 0 } }
    private val yesterday = set("yesterday yesterday's nethu nethiku netru நேற்று நேத்து நேத்திக்கு நேற்றைய"); private val before = set("முந்தாநாள் முந்தாநேத்து mundhanaal munthanal"); private val now = set("today today's innaiku inniku indru இன்று இன்னைக்கு இன்னிக்கு இன்றைய இன்னைய now இப்போ ippo just already"); private val tomorrow = set("tomorrow tomorrow's naalaiku nalaiku naalai நாளை நாளைக்கு")
    private val took = set("took taken had ate swallowed finished done potten poten pottachu potachu pottuten potuten pottutten eduthen eduthuten eduthutten eduthachu edutachu saptachu saaptachu sapten saapten saptuten போட்டேன் போட்டாச்சு போட்டுட்டேன் போட்டுவிட்டேன் எடுத்தேன் எடுத்துட்டேன் எடுத்தாச்சு எடுத்துக்கிட்டேன் எடுத்துக்கொண்டேன் எடுத்துவிட்டேன் சாப்பிட்டேன் சாப்டேன் சாப்பிட்டுட்டேன் சாப்பிட்டாச்சு சாப்டாச்சு முடிச்சாச்சு")
    private val miss = set("missed forgot forgotten skipped skip maranthuten marandhutten marandhuten maranthutten maranthen marandhen podala podalai edukala edukkala edukalai sapdala saapidala மறந்துட்டேன் மறந்தேன் மறந்துவிட்டேன் மறந்துட்டன் போடல போடலை போடவில்லை எடுக்கல எடுக்கலை எடுக்கவில்லை சாப்பிடல சாப்பிடவில்லை சாப்பிடலை"); private val not = set("not didn't didnt haven't havent never"); private val didAsk = set("pottena potena potteno eduthena eduthenaa sapptena saptena saaptena pottachaa pottacha potachaa eduthacha போட்டேனா போட்டாச்சா எடுத்தேனா எடுத்தாச்சா சாப்பிட்டேனா சாப்பிட்டாச்சா போட்டுட்டேனா எடுத்துட்டேனா மறந்துட்டேனா")
    private val order = set("add remind reminder start take taking takes சேர் சேர்க்கவும் நினைவூட்டு ஞாபகப்படுத்து எடுக்கணும் போடணும் போடனும் சாப்பிடணும் எடுக்க podanum podanam edukanum edukkanum eduthukanum sapdanum gnabagapaduthu nyabagapaduthu serthuko")
    private val doctor = set("should safe side effect effects double overdose harmful instead லாமா போடலாமா எடுக்கலாமா சாப்பிடலாமா நிறுத்தலாமா podalama edukalama edukkalama sapdalama sapidalama niruthalama")
    private val list = set("what whats what's which list show when என்ன எந்த எப்போ எப்போது enna endha eppo"); private val fill = set("i i'm im me my mine the a an of for to on in at is are was it its please can could you have has need must do did am be been also regularly regular daily everyday every each day days once per usual food meals meal stomach that this all both them left due any time times today நான் எனக்கு என் என்னோட என்னுடைய ஒரு தினமும் தினசரி தினம் உணவு உணவுக்கு உணவுக்குப் சாப்பாட்டுக்கு சாப்பாடு சாப்பாட்டு சாப்பிட்ட சாப்பிடும் சாப்பிட்டதும் வேளை வேளைக்கு வயிறு வயிற்றில் வெறும் கிழமை கிழமைகளில் எல்லாம் naan nan enaku enakku en ennoda oru dhinamum dinamum thinamum thinam unavuku unavukku saapaatuku sapatuku saapattuku sapattuku saptathuku saaptathuku saptutu verum vayiru vayithula velai vela kizhamai ellam ku la")

    private class Made(val p: Piece, val name: String)
    /** One stretch between commas. */
    private class Piece { val name = ArrayList<String>(); val meals = ArrayList<Triple<MealType, Boolean?, Int?>>(); var days = 0; var length: Int? = null; var dose = ""; var word = ""; var often = 0; var odd = false; var daily = false; var dir: Boolean? = null }
    private val clock = Regex("(\\d{1,2})(?:[:.](\\d\\d))?(am|pm)?"); private val units = set("mg mcg ml iu unit units g gm gram grams drop drops puff puffs spoon spoons tsp மில்லி மி.கி"); private val numbers = mapOf("half" to "½", "one" to "1", "two" to "2", "three" to "3", "ரெண்டு" to "2", "இரண்டு" to "2", "மூணு" to "3", "மூன்று" to "3", "rendu" to "2", "moonu" to "3", "பாதி" to "½", "அரை" to "½", "ara" to "½")
    private fun hour(h: Int, min: Int, half: String?, near: MealType?): Int? { if (h !in 0..23 || min !in 0..59) return null; val x = when { half == "am" -> h % 12; half == "pm" -> h % 12 + 12; h > 12 || h == 0 -> h; near == MealType.DINNER || near == MealType.EVENING_SNACK || near == MealType.OTHER -> h % 12 + 12; near == MealType.LUNCH -> if (h == 12 || h == 11) h else h + 12; near == MealType.BREAKFAST -> h; h < 5 -> h + 12; else -> h }; return (x % 24) * 60 + min }
    private fun ofHour(m: Int) = when (m / 60) { in 4..10 -> MealType.BREAKFAST; in 11..15 -> MealType.LUNCH; in 16..18 -> MealType.EVENING_SNACK; else -> MealType.DINNER }

    private fun piece(w: List<W>): Piece { val p = Piece(); var dir: Boolean? = null; var i = 0; val fixed = ArrayList<Int>(); val near = w.firstNotNullOfOrNull { meal(it.s) }
        fun next(k: Int) = w.getOrNull(i + k)?.s.orEmpty()
        while (i < w.size) { val s = w[i].s; val n = numbers[s] ?: s; val m = meal(s); val d = days(s); val t = clock.matchEntire(n); val half = t?.groupValues?.get(3)?.ifEmpty { null } ?: next(1).takeIf { it == "am" || it == "pm" || it == "a.m" || it == "p.m" }?.replace(".", "")
            when {
                (s == "alternate" || s == "alternative") && next(1).startsWith("day") || s == "every" && next(1) == "other" -> { p.odd = true; i += if (s == "every") 3 else 2; continue }
                s in setOf("daily", "everyday", "தினமும்", "dhinamum", "dinamum", "thinamum") || s == "every" && next(1) == "day" -> p.daily = true
                s == "empty" || s == "வெறும்" || s == "verum" -> { p.meals += Triple(MealType.BREAKFAST, true, null); i++ }
                s == "twice" -> p.often = 2; s == "thrice" -> p.often = 3
                n in setOf("2", "3") && (next(1) == "times" || next(1).startsWith("வேளை") || next(1) in setOf("velai", "vela", "time")) -> { p.often = n.toInt(); i++ }
                s in setOf("for", "next") && next(1).toIntOrNull() != null && next(2).let { it.startsWith("day") || it.startsWith("week") || it.startsWith("month") } -> { p.length = next(1).toInt().coerceIn(1, 400) * unit(next(2)); i += 2 }
                s == "for" && next(1) in setOf("a", "one") && next(2) in setOf("week", "month") -> { p.length = unit(next(2)); i += 2 }
                n.toIntOrNull() != null && next(1).let { it.startsWith("நாள") || it.startsWith("வார") || it in setOf("naal", "naalaiku", "naaluku", "vaaram", "varam") } -> { p.length = n.toInt().coerceIn(1, 400) * (if (next(1).startsWith("வார") || next(1).endsWith("aram")) 7 else 1); i++ }
                t != null && (half != null || t.groupValues[2].isNotEmpty() && ':' in n || next(1).startsWith("மணி") || next(1).startsWith("mani") || next(1) in setOf("o'clock", "oclock") || w.getOrNull(i - 1)?.s == "at") -> { hour(t.groupValues[1].toInt(), t.groupValues[2].toIntOrNull() ?: 0, half, near)?.let { fixed += it }; if (t.groupValues[3].isEmpty() && half != null || next(1).startsWith("மணி") || next(1).startsWith("mani") || next(1).endsWith("clock")) i++ }
                // "Dolo 650 tablet": nobody takes 650 of them, so it belongs to the name.
                p.name.isNotEmpty() && isMed(next(1)) && (n.toIntOrNull() ?: 0) > 9 -> p.name += w[i].raw
                n.first().let { it.isDigit() || it == '½' } && (next(1) in units || isMed(next(1))) -> { if (next(1) in units) { p.dose = "$n ${w[i + 1].raw}"; i++ } else if (n != "1") p.dose = if (n == "½") "½" else "$n × 1" }
                Regex("\\d+(\\.\\d+)?(mg|mcg|ml|iu|g)").matches(s) -> p.dose = s.replace(Regex("(?<=\\d)(?=[a-z])"), " ")
                s in first -> { dir = first[s]; p.dir = dir }
                s in then -> { p.dir = then[s]; for (k in p.meals.indices) if (p.meals[k].second == null) p.meals[k] = p.meals[k].copy(second = then[s]) }
                m != null -> if (m == MealType.OTHER) { if (p.meals.none { it.first == m }) p.meals += Triple(m, false, 1290) } else if (p.meals.none { it.first == m }) p.meals += Triple(m, dir, null)
                d != 0 -> p.days = p.days or d
                isMed(s) -> if (s.startsWith("vitamin") || s.contains("ட்டமின்") || s == "insulin" || s.startsWith("இன்சுலின்")) p.name += w[i].raw else p.word = w[i].raw
                s in fill || s in order || s in took || s in now || s in numbers && p.name.isEmpty() -> {}
                else -> p.name += w[i].raw }
            i++ }
        if (fixed.isNotEmpty()) { p.meals.clear(); fixed.distinct().forEach { f -> p.meals += Triple(ofHour(f), false, f) } }
        if (p.often > 0 && p.meals.none { it.third != null }) { val x = p.dir ?: p.meals.firstOrNull()?.second; p.meals.clear(); listOfNotNull(MealType.BREAKFAST, MealType.LUNCH.takeIf { p.often == 3 }, MealType.DINNER).forEach { p.meals += Triple(it, x, null) } }
        return p }
    private fun unit(s: String) = if (s.startsWith("week")) 7 else if (s.startsWith("month")) 30 else 1

    private val grid = Regex("\\b([0-9½])\\s*-\\s*([0-9½])\\s*-\\s*([0-9½])(?:\\s*-\\s*([0-9½]))?\\b")
    /** Times of a medicine, each with a place of its own: "8 am and 10 am" are two. */
    private fun times(l: List<PillTime>): List<PillTime> { val (clock, meal) = l.partition { it.minute != null }; val out = ArrayList(meal.distinctBy { it.key }); for (x in clock.distinctBy { it.minute }) pillAt(x.minute!!, x.meal, out.map { it.key })?.let { out += it }; return out.sortedBy { it.meal.ordinal * 2 + if (it.before) 0 else 1 } }

    /** Rhythms that weekdays cannot tell. Without this "every second day" would quietly become every day. */
    private val rare = Regex("\\b(?:every|each|once (?:in|every)|once) (?:second|2nd|third|3rd|fourth|4th|two|three|four|[2-9]|[1-9]\\d) ?(?:days?|weeks?|months?)\\b|\\b(?:once|twice|thrice|[2-6] times|two times|three times) (?:a|per|every|in a) (?:week|month)\\b|\\b(?:weekly|fortnightly|monthly)\\b|ஒரு ?நாள் விட்டு(?: ஒரு ?நாள்)?|\\boru naal vittu(?: oru naal)?\\b|(?:வாரம்|வாரத்திற்கு|வாரத்துக்கு|மாதம்) ஒரு ?முறை", RegexOption.IGNORE_CASE)
    private val weekly = Regex("(?:once|twice|thrice|[2-6] times|two times|three times) (?:a|per|every|in a) week|weekly|வார\\S* ஒரு ?முறை", RegexOption.IGNORE_CASE)

    /** The medicines of a sentence. Where no time was said, [Pill.times] is empty and the person has to be asked. */
    fun pills(text: String, today: Int): PillWish.Add? {
        // Doctors write 1-0-1: morning, noon, night.
        val seldom = rare.findAll(text).map { it.value }.toList(); val t = grid.replace(rare.replace(text, " ")) { m -> val g = m.groupValues.drop(1); " " + listOf("morning", "noon", "night", "bedtime").filterIndexed { i, _ -> g[i].isNotEmpty() && g[i] != "0" }.joinToString(" ") + " " }
        val parts = ArrayList<MutableList<W>>().apply { add(ArrayList()) }; for (w in split(t)) if (w.s in setOf(",", ";", "\n", "+", "&", "?", "and", "மற்றும்", "then", "also")) parts += ArrayList<W>() else parts.last() += w
        val out = ArrayList<Made>(); var lead: Piece? = null
        for (p in parts.filter { it.isNotEmpty() }.map(::piece)) { val name = p.name.joinToString(" ").trim(); val said = name.isNotEmpty() || p.word.isNotEmpty() && out.isEmpty()
            if (said) { if (lead != null && p.meals.isEmpty()) { p.meals += lead.meals; if (p.days == 0) p.days = lead.days }; lead = null; out += Made(p, name) }
            else if (out.isEmpty()) lead = p else { val o = out.last().p; val dir = p.dir ?: o.meals.lastOrNull()?.second; p.meals.forEach { x -> if (o.meals.none { it.first == x.first && (it.third == x.third || it.third == null || x.third == null) }) o.meals += x.copy(second = x.second ?: dir) }; o.days = o.days or p.days; if (p.length != null) o.length = p.length; if (p.dose.isNotEmpty()) o.dose = p.dose; if (o.dir == null) o.dir = p.dir; o.odd = o.odd || p.odd } }
        if (out.isEmpty()) return null
        // "BP tablet and vitamin D after lunch": the time belongs to both.
        for (i in out.indices.reversed()) if (out[i].p.meals.isEmpty()) (out.getOrNull(i + 1) ?: out.getOrNull(i - 1))?.p?.let { x -> out[i].p.meals += x.meals; if (out[i].p.days == 0 && !out[i].p.daily) out[i].p.days = x.days; if (out[i].p.length == null) out[i].p.length = x.length }
        return PillWish.Add(out.map { o -> val p = o.p; val name = o.name; val word = p.word.lowercase().let { if (it.endsWith("s") && it.length > 4 && it[0] < '\u0b80') it.dropLast(1) else p.word.ifEmpty { "" } }; val n = listOf(name.replaceFirstChar { it.uppercase() }, word).filter { it.isNotEmpty() }.joinToString(" ").replaceFirstChar { it.uppercase() }.take(60)
            Pill(n, p.dose, p.meals.map { (m, b, f) -> PillTime(m, b ?: p.dir ?: false, f) }.let(::times), if (p.days == 0) 127 else p.days, today, p.length?.let { today + it - 1 }) }.take(12), out.any { it.p.odd || seldom.isNotEmpty() && (it.p.days == 0 || seldom.any { x -> !weekly.matches(x) }) })
    }

    /** [own]: the medicines this person has. */
    fun read(text: String, own: List<Pair<String, Pill>>, today: Int): PillWish? {
        val w = split(text); val s = w.map { it.s }; if (s.isEmpty()) return null; val words = s.toSet()
        fun names(p: Pill) = split(p.name).map { it.s }.filter { !isMed(it) || it.startsWith("vitamin") || it == "insulin" }
        val mine = own.filter { (_, p) -> names(p).let { n -> n.isNotEmpty() && n.all { it in words } } }; val about = s.any(::isMed); if (!about && mine.isEmpty()) return null
        val ask = "?" in words || s[0] in setOf("did", "have", "has", "was"); val meal = s.firstNotNullOfOrNull(::meal); val ago = if (words.any { it in before } || s.windowed(3).any { it == listOf("day", "before", "yesterday") }) 2 else if (words.any { it in yesterday }) 1 else 0
        val known = mine.flatMap { names(it.second) }.toSet(); val rest = w.filter { x -> x.s.let { it !in known && it !in fill && it !in took && it !in miss && it !in not && it !in didAsk && it !in yesterday && it !in before && it !in now && it !in first && it !in then && !isMed(it) && meal(it) == null && it !in setOf(",", "?", ".", "and", "forget", "take", "உணவுக்கு") } }.joinToString(" ") { it.raw }; val ids = mine.map { it.first }
        val remind = words.any { it in setOf("remind", "reminder", "add") || it.startsWith("நினைவூட்ட") || it.startsWith("ஞாபகப்படுத்") || it == "சேர்" }
        if (words.any { it in list } && !remind && w.filter { x -> x.s !in list && x.s !in fill && x.s !in known && x.s !in now && x.s !in tomorrow && x.s != "?" && x.s !in setOf("take", "should", "next") && !isMed(x.s) && meal(x.s) == null }.isEmpty()) return PillWish.Show(if (words.any { it in tomorrow }) 1 else 0)
        if (!remind && (words.any { it in doctor || it == "extra" } || s[0] in setOf("can", "may", "could", "is", "are"))) return if (about) PillWish.Doctor else null
        if (!remind && (words.any { it in didAsk } || ask && words.any { it in took || it in miss || it == "take" || it == "have" } && s[0] !in setOf("what", "which", "when", "can", "how", "is"))) return if (rest.isEmpty()) PillWish.Ask(ids, meal, ago) else null
        if (!remind && !ask) { val missed = words.any { it in miss } || words.any { it in not } && words.any { it in took || it == "take" }; if (missed || words.any { it in took }) return PillWish.Tell(!missed, ids, meal, ago, rest) }
        if (ask && !remind || !about) return null
        val a = pills(text, today) ?: return null; return a.takeIf { remind || words.none { it in list } && a.pills.any { it.times.isNotEmpty() } }
    }
}
