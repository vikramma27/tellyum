package tellyum.core

/**
 * Dishes no list can hold in full: an ingredient and a way of cooking it. "Vendakkai sambar" is the sambar of the list with okra in place of its vegetables,
 * calculated like every other dish and marked as an estimate.
 */
internal class Blend(private val foods: Foods) {
    /** [take]: what of the base dish gives way to the ingredient. Empty: the ingredient comes on top, [plus] grams of it. */
    private class Way(val base: String, val take: List<String>, val plus: Double = 0.0)
    private class Method(val words: String, val ways: Map<String, Way>, val before: Boolean = false)
    private fun way(base: String, take: String = "", plus: Int = 0) = Way(base, take.split(' ').filter { it.isNotEmpty() }, plus.toDouble())
    private fun m(words: String, vararg w: Pair<String, Way>, before: Boolean = false) = Method(words, w.flatMap { (k, v) -> k.split(' ').map { it to v } }.toMap(), before)

    private val methods = listOf(
        m("sambar;sambhar;sambaar;samber;சாம்பார்", "veg" to way("sambar", "drumstick carrot brinjal")),
        m("rasam;ரசம்;soupy rasam", "veg fruit legume" to way("rasam", "", 60), "meat fish" to way("rasam", "", 120)),
        m("poriyal;poriyel;thoran;upperi;பொரியல்", "veg" to way("beans_poriyal", "beans")),
        m("fry;varuval;roast;varuthadhu;வறுவல்;ஃப்ரை;ரோஸ்ட்;podimas;பொடிமாஸ்", "veg" to way("potato_fry", "potato"), "fish" to way("fish_fry", "fish_vanjaram_raw"), "meat" to way("mutton_chukka", "mutton_raw")),
        m("chukka;sukka;chops;சுக்கா", "meat fish" to way("mutton_chukka", "mutton_raw")),
        m("kootu;koottu;கூட்டு", "veg" to way("kootu", "chow_chow")),
        m("kuzhambu;kulambu;kolambu;kulambhu;kuzhambhu;குழம்பு", "veg" to way("vatha_kuzhambu", "", 180), "fish" to way("fish_kuzhambu", "fish_vanjaram_raw"), "meat" to way("mutton_kuzhambu", "mutton_raw"), "legume" to way("rajma_masala", "rajma_raw"), "egg" to way("egg_curry", "")),
        m("curry;gravy;masala;kari;கறி;மசாலா;கிரேவி", "veg" to way("mushroom_masala", "mushroom"), "fish" to way("prawn_masala", "prawn_raw"), "meat" to way("chicken_curry", "chicken_lean_raw"), "legume" to way("rajma_masala", "rajma_raw"), "paneer" to way("mushroom_masala", "mushroom")),
        m("kurma;korma;kuruma;குருமா", "veg paneer" to way("veg_kurma", "potato cauliflower"), "meat" to way("chicken_curry", "chicken_lean_raw")),
        m("butter masala;பட்டர் மசாலா;tikka masala;makhani", "veg paneer meat fish" to way("paneer_butter_masala", "paneer")),
        m("dal;pappu;paruppu;பருப்பு", "veg fruit" to way("dal_tadka", "", 120)),
        m("masiyal;kadayal;மசியல்;கடையல்", "veg" to way("keerai_masiyal", "amaranth_leaves")),
        m("chutney;chatni;chutny;thogayal;thuvaiyal;thogaiyal;சட்னி;துவையல்", "veg fruit" to way("tomato_chutney", "tomato"), "nut legume" to way("peanut_chutney", "peanut_roasted")),
        m("thokku;தொக்கு", "veg fruit meat fish" to way("tomato_thokku", "tomato")),
        m("pickle;oorugai;urugai;ஊறுகாய்", "veg fruit fish meat" to way("lemon_pickle", "lemon")),
        m("pachadi;raita;thayir pachadi;பச்சடி", "veg fruit" to way("raita", "onion cucumber")),
        m("rice;sadam;sadham;satham;saadam;சாதம்", "veg" to way("tomato_rice", "tomato")),
        m("biryani;briyani;biriyani;biriani;pulao;pulav;பிரியாணி;புலாவ்", "veg paneer legume" to way("veg_biryani", "carrot beans green_peas potato"), "meat fish" to way("chicken_biryani", "chicken_lean_raw")),
        m("fried rice;friedrice;ஃப்ரைட் ரைஸ்;பிரைட் ரைஸ்", "veg paneer" to way("veg_fried_rice", "", 120), "meat fish" to way("chicken_fried_rice", "chicken_lean_raw")),
        m("noodles;நூடுல்ஸ்", "veg paneer egg" to way("veg_noodles", "", 100), "meat fish" to way("chicken_noodles", "chicken_lean_raw")),
        m("dosa;dosai;thosai;தோசை", "grain" to way("ragi_dosa", "ragi_flour"), "legume" to way("moong_dosa", "moong_dal_raw"), "veg paneer meat" to way("onion_dosa", "onion")),
        m("uthappam;uttapam;oothappam;uthapam;ஊத்தப்பம்", "veg paneer" to way("uttapam", "onion")),
        m("idli;idly;இட்லி", "grain" to way("ragi_dosa", "ragi_flour"), "veg" to way("idli", "", 100)),
        m("paratha;parotta;பராத்தா", "veg paneer" to way("aloo_paratha", "potato_boiled")),
        m("chapati;chapathi;roti;சப்பாத்தி;ரொட்டி", "grain" to way("chapati", "wheat_flour"), "veg paneer" to way("chapati", "", 80)),
        m("puttu;புட்டு", "grain" to way("ragi_puttu", "ragi_flour"), "fish" to way("fish_fry", "fish_vanjaram_raw")),
        m("upma;uppuma;uppumavu;உப்புமா", "grain" to way("upma", "rava")), m("pongal;பொங்கல்", "grain" to way("ven_pongal", "rice_white_raw")),
        m("adai;அடை", "veg" to way("adai", "drumstick_leaves")), m("kali;களி", "grain" to way("ragi_kali", "ragi_flour")),
        m("kanji;koozh;kool;porridge;கஞ்சி;கூழ்", "grain legume" to way("ragi_koozh", "ragi_flour")),
        m("soup;சூப்", "veg legume" to way("soup_veg"), "meat fish" to way("soup_chicken")),
        m("juice;ஜூஸ்;சாறு", "fruit veg" to way("watermelon_juice", "watermelon")),
        m("milkshake;milk shake;shake;smoothie;மில்க் ஷேக்", "fruit nut" to way("mango_milkshake", "mango")), m("lassi;லஸ்ஸி", "fruit" to way("mango_lassi", "mango")),
        m("halwa;alwa;halva;அல்வா", "veg fruit nut" to way("carrot_halwa", "carrot"), "grain" to way("wheat_halwa", "maida")),
        m("payasam;kheer;பாயசம்;பாயாசம்", "legume" to way("paruppu_payasam", "moong_dal_raw"), "grain" to way("semiya_payasam", "semiya_raw"), "veg fruit nut" to way("semiya_payasam", "semiya_raw")),
        m("kesari;கேசரி", "fruit" to way("kesari", "", 120), "grain" to way("kesari", "rava")),
        m("burfi;barfi;mittai;பர்பி;மிட்டாய்", "nut veg" to way("coconut_burfi", "coconut")), m("laddu;ladoo;laddoo;urundai;லட்டு;உருண்டை", "grain nut legume" to way("ragi_laddu", "ragi_flour")),
        m("sundal;சுண்டல்", "legume" to way("karamani_sundal", "karamani_raw")),
        m("bajji;baji;pakoda;pakora;pakkoda;பஜ்ஜி;பக்கோடா", "veg paneer egg fruit" to way("bajji", "raw_banana"), "meat fish" to way("chicken_65", "chicken_lean_raw")),
        m("bonda;போண்டா", "veg egg" to way("potato_bonda", "potato_boiled")), m("vadai;vada;வடை", "veg" to way("medu_vada", "", 80), "legume" to way("masala_vada", "chana_dal_raw")),
        m("cutlet;கட்லெட்;tikki", "veg meat fish paneer egg" to way("veg_cutlet", "carrot beans green_peas")), m("chips;சிப்ஸ்", "veg" to way("banana_chips", "raw_banana")),
        m("65;manchurian;மஞ்சூரியன்", "veg paneer" to way("gobi_65", "cauliflower"), "meat fish" to way("chicken_65", "chicken_lean_raw")),
        m("omelette;omelet;omlet;omlette;ஆம்லெட்", "veg paneer meat" to way("omelette", "", 40)),
        m("sandwich;sandwitch;சாண்ட்விச்", "veg paneer egg" to way("veg_sandwich", "cucumber tomato"), "meat fish" to way("chicken_sandwich", "chicken_grilled")),
        m("roll;wrap;ரோல்", "meat paneer egg veg" to way("chicken_roll", "chicken_grilled")), m("samosa;samoosa;சமோசா", "veg meat paneer" to way("samosa", "potato_boiled")), m("puff;puffs;பஃப்ஸ்;பப்ஸ்", "veg paneer meat" to way("veg_puff", "potato_boiled")),
        m("pizza;பீட்சா", "veg paneer" to way("pizza_cheese"), "meat" to way("pizza_chicken")), m("burger;பர்கர்", "veg paneer egg" to way("veg_burger"), "meat fish" to way("burger_chicken")),
        m("ice cream;icecream;ஐஸ்கிரீம்", "fruit nut" to way("ice_cream")), m("cake;pastry;கேக்", "fruit nut veg" to way("sponge_cake")),
        m("fried;varutha;வறுத்த", "fish" to way("fish_fry", "fish_vanjaram_raw"), "meat" to way("chicken_65", "chicken_lean_raw"), "veg" to way("potato_fry", "potato"), before = true),
        m("grilled;tandoori;bbq;barbecue;தந்தூரி;tikka", "meat fish paneer" to way("tandoori_chicken", "chicken_lean_raw"), before = true), m("chilli;chilly;சில்லி", "veg paneer" to way("gobi_65", "cauliflower"), "meat fish" to way("chicken_65", "chicken_lean_raw"), before = true))
    private val after = methods.filter { !it.before }.flatMap { m -> m.words.split(';').map { Foods.norm(it) to m } }.toMap(); private val ahead = methods.filter { it.before }.flatMap { m -> m.words.split(';').map { Foods.norm(it) to m } }.toMap()
    /** What people say first and the list knows as a cooked dish. */
    private val plain = HashMap<String, String>().apply { fun p(id: String, s: String) { s.split(' ').forEach { put(it, id) } }
        p("chicken_lean_raw", "chicken kozhi koli சிக்கன் கோழி"); p("mutton_raw", "mutton aattu goat lamb மட்டன் ஆட்டு"); p("prawn_raw", "prawn prawns shrimp eral iral eraal இறால்"); p("crab_raw", "crab nandu நண்டு"); p("squid_raw", "squid kanava kanavai கணவாய்"); p("beef_raw", "beef maattu பீஃப்"); p("fish_vanjaram_raw", "fish meen மீன்"); p("egg_raw", "egg muttai mutta முட்டை") }
    /** Says where or how good, not what. */
    private val style = "madurai chettinad chettinadu kongu andhra kerala malabar hyderabadi ambur dindigul thalappakatti salem tirunelveli nellai karaikudi thanjavur coimbatore mangalorean mangalore udupi mumbai bombay punjabi special spl spicy homemade hotel style village nattu naatu country fresh mini roadside dhaba restaurant kalyana traditional crispy masala plain simple veg செட்டிநாடு நாட்டு ஸ்பெஷல் மதுரை".split(' ').toSet()
    private val extra = mapOf("ghee" to "ghee", "nei" to "ghee", "நெய்" to "ghee", "butter" to "butter", "பட்டர்" to "butter", "cheese" to "cheese_cheddar", "சீஸ்" to "cheese_cheddar", "podi" to "idli_podi")

    private val memo = object : LinkedHashMap<String, Food?>(64, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Food?>?) = size > 300 }
    fun of(text: String): Food? { val k = Foods.norm(text); if (k.length < 5 || ' ' !in k) return null; synchronized(memo) { if (k in memo) return memo[k] }; val f = make(k); synchronized(memo) { memo[k] = f }; return f }

    private fun make(k: String): Food? {
        val w = k.split(' '); if (w.size > 5) return null
        if (w.size > 1 && w[0] in style) foods.exact(w.drop(1).joinToString(" "))?.takeIf { group(it) == null }?.let { return named(it, k, it.n, it.allergens, it.diet) }
        for (n in 2 downTo 1) { if (w.size <= n) continue; val tail = w.takeLast(n).joinToString(" "); val m = after[tail] ?: Words.stems(tail).firstNotNullOfOrNull { after[it] } ?: continue; w.dropLast(n).let { v -> things(v)?.singleOrNull() }?.let { x -> (listOf(x.en) + x.alias).firstNotNullOfOrNull { a -> foods.named("$a $tail") ?: foods.named("$a ${m.words.substringBefore(';')}") } }?.let { return it }; cook(m, w.dropLast(n), k)?.let { return it } }
        ahead[w[0]]?.let { m -> cook(m, w.drop(1), k)?.let { return it } }
        // "Chettinad chicken curry", "ghee pongal"
        if (w[0] in style) return (foods.exact(k.substringAfter(' ')) ?: of(k.substringAfter(' ')))?.let { named(it, k, it.n, it.allergens, it.diet) }
        extra[w[0]]?.let { foods[it] }?.let { x -> val b = (foods.exact(k.substringAfter(' ')) ?: of(k.substringAfter(' ')))?.takeIf { it.cat in setOf("tiffin", "rice", "bread", "egg", "western", "curry") } ?: return null; return named(b, k, Nutrition.recipe(listOf(b to 100.0, x to 8.0), 108.0), b.allergens + x.allergens, worst(listOf(b, x))) }
        return null
    }
    private fun group(f: Food) = when (f.cat) { "vegetable" -> "veg"; "fruit" -> "fruit"; "meat" -> "meat".takeIf { f.id.endsWith("_raw") }; "fish" -> "fish".takeIf { f.id.endsWith("_raw") }; "egg" -> "egg".takeIf { f.id == "egg_raw" }; "legume" -> if (f.id == "tofu" || f.id == "soya_chunks_raw") "paneer" else "legume".takeIf { f.state == "raw" }; "grain" -> "grain"; "nut" -> "nut"; "dairy" -> "paneer".takeIf { f.id == "paneer" }; else -> null }
    private fun thing(s: String): Food? = plain[s]?.let { foods[it] } ?: foods.exact(s)?.takeIf { group(it) != null } ?: foods.near(s)?.takeIf { s.length > 5 && s !in Common.WORDS && group(it) != null }
    private fun things(w: List<String>): List<Food>? { val l = w.dropWhile { it in style }.ifEmpty { return null }; val out = ArrayList<Food>(); var i = 0
        while (i < l.size) { val n = minOf(3, l.size - i).downTo(1).firstOrNull { thing(l.subList(i, i + it).joinToString(" ")) != null } ?: return null; out += thing(l.subList(i, i + n).joinToString(" "))!!; i += n }; return out }
    private fun cook(m: Method, w: List<String>, k: String): Food? {
        val l = things(w) ?: return null; val g = l.map { group(it)!! }.distinct(); val way = g.map { m.ways[it] ?: return null }.first(); val base = (if (l.any { it.id == "chicken_lean_raw" } && way.base == "mutton_kuzhambu") foods["chicken_curry"] else null) ?: foods[way.base] ?: return null
        // "Rava upma" is simply upma.
        if (l.all { it.id in way.take }) return base
        val r = base.recipe ?: return named(base, k, base.n, base.allergens + l.flatMap { it.allergens }, worst(l + base))
        val out = r.items.filter { it.name in way.take }.sumOf { it.value }; if (out <= 0 && way.plus <= 0) return null; val grams = if (out > 0) out else way.plus
        val parts = r.items.filter { it.name !in way.take }.mapNotNull { p -> foods[p.name]?.let { it to p.value } } + l.map { it to grams / l.size }
        return named(base, k, Nutrition.recipe(parts, r.yield + if (out > 0) 0.0 else grams * .85), base.allergens + l.flatMap { it.allergens }, worst(parts.map { it.first }), Made(r.yield, parts.map { (f, x) -> Portion(f.id, x) })).takeIf { Nutrition.plausible(it.n) }
    }
    private fun worst(l: List<Food>): String { val o = listOf("vegan", "veg", "egg", "fish", "meat"); return if (l.any { it.diet !in o }) "" else o[l.maxOf { o.indexOf(it.diet) }] }
    private fun named(b: Food, k: String, n: Values, allergens: List<String>, diet: String, made: Made? = b.recipe) = b.copy(id = "mix:$k", en = k.replaceFirstChar { it.uppercase() }, ta = if (k.any { it in '஀'..'௿' }) k else "", alias = emptyList(), n = n.map { v -> v?.let { Math.round(it * 100) / 100.0 } }, allergens = allergens.distinct(), diet = diet, conf = "estimated", src = "like:${b.id}", note = null, recipe = made)
}
