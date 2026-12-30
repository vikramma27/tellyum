package tellyum.core

private val PACKETS = setOf("fish_oil", "breast_milk", "infant_formula", "yogurt_fruit", "yogurt_vanilla", "kefir", "ice_cream_cone", "chocos", "bran_flakes", "oat_rings", "wheat_biscuit_cereal", "baby_cereal", "cornflakes", "granola", "apple_puree", "fish_dry")
private val MORE = setOf("water", "coconut_milk", "coffee_instant", "sambar_powder", "garam_masala", "rasam_powder", "curry_masala_powder", "pori", "papad_raw", "bread_white", "bread_wheat", "bread_multigrain", "bread_crumbs", "instant_noodles_raw", "noodles_dry", "noodles_plain_dry", "soya_chunks_raw", "tuna_canned")

/** Something one cooks with: raw things, spices, oil, water and what comes out of a packet of one's own. Never a finished dish. */
fun Food.isIngredient(): Boolean = when {
    src == "recipe" || id.startsWith("mix:") || id in PACKETS -> false
    id in MORE || conf == "yours" -> true
    recipe != null || state == "cooked" -> false
    cat in setOf("oil", "condiment", "nut", "legume") -> true
    cat == "dairy" -> true
    else -> state == "raw" && cat in setOf("meat", "fish", "vegetable", "veg", "grain", "fruit", "egg")
}

/** For the search while cooking: ingredients only, best first. Without a word: what most pots begin with. */
fun Foods.ingredients(text: String, limit: Int = 40): List<Food> {
    val spices = Spices.missing(this)
    if (Foods.norm(text).isEmpty()) return USUAL.mapNotNull { this[it] ?: spices.firstOrNull { s -> s.id == it } }.take(limit)
    val few = if (spices.isEmpty()) emptyList() else Foods(spices).search(text, limit)
    val named = few.filter { s -> (listOf(s.en, s.ta) + s.alias).any { Foods.norm(it).startsWith(Foods.norm(text)) } }
    return (named + search(text, 600).filter { it.isIngredient() } + few).distinctBy { it.id }.take(limit)
}
private val USUAL = listOf("onion", "tomato", "rice_white_raw", "toor_dal_raw", "sunflower_oil", "salt", "water", "green_chilli", "garlic", "ginger", "potato", "coconut", "turmeric", "chilli_powder", "mustard_seed", "cumin", "curry_leaves", "coriander_leaves", "tamarind", "urad_dal_raw", "ghee", "egg_raw", "chicken_lean_raw", "curd", "milk", "wheat_flour", "rava", "sugar")

/** Spices the food list does not have yet. Each borrows its values from a similar thing in the list and is marked as an estimate; a pot holds a gram or two of them. */
object Spices {
    private class S(val id: String, val en: String, val ta: String, val like: String, val alias: String, val units: String, val def: String, val allergens: List<String>? = null)
    private val all = listOf(
        S("bay_leaf", "Bay leaf", "பிரியாணி இலை", "cinnamon", "biryani leaf;biryani leaves;biriyani leaf;biriyani leaves;briyani leaf;briyani leaves;bay leaves;tej patta;brinji ilai;biryani ilai;biriyani ilai;briyani ilai;பிரிஞ்சி இலை;பிரியாணி இலைகள்", "leaf 0.3,piece 0.3,tsp 0.6", "leaf 1"),
        S("curry_leaves", "Curry leaves", "கறிவேப்பிலை", "drumstick_leaves", "curry leaf;karuveppilai;kariveppilai;karuvepilai;karivepilai;kari patta;கருவேப்பிலை;கறிவேப்பில;கருவேப்பில;கறிவேப்பிலைகள்", "sprig 1.5,leaf 0.1,handful 8,tbsp 1.5,cup 25", "sprig 1"),
        S("asafoetida", "Asafoetida (hing)", "பெருங்காயம்", "wheat_flour", "hing;asafoetida;perungayam;perungaayam;kaayam;asafetida;hing powder;perungaya thool;பெருங்காயத் தூள்;பெருங்காயத்தூள்", "pinch 0.3,tsp 2.5", "pinch 1", listOf("gluten")),
        S("star_anise", "Star anise", "அன்னாசிப்பூ", "fennel", "annasi poo;anasipoo;annachi poo;star aniseed;அன்னாசி பூ;நட்சத்திர சோம்பு", "piece 1,tsp 2", "piece 1"),
        S("nutmeg", "Nutmeg", "ஜாதிக்காய்", "cloves", "jathikai;jaathikaai;jadhikai;jaiphal", "pinch 0.3,tsp 2.2,piece 5", "pinch 1"),
        S("mace", "Mace", "ஜாதிபத்திரி", "cloves", "jathipathri;jaathipathiri;javitri", "piece 0.5,tsp 1.7", "piece 1"),
        S("kalpasi", "Kalpasi (black stone flower)", "கல்பாசி", "cinnamon", "kalpasi;kalpaasi;stone flower;dagad phool", "piece 0.3,tsp 0.5", "piece 1"),
        S("ajwain", "Ajwain (omam)", "ஓமம்", "cumin", "omam;ajwain;carom seeds;carom;oomam", "tsp 2.1,tbsp 6,pinch 0.3", "tsp 1"),
        S("fenugreek_leaves", "Fenugreek leaves", "வெந்தயக் கீரை", "spinach", "methi leaves;kasuri methi;kasoori methi;vendhaya keerai;methi;வெந்தயக்கீரை", "cup 30,handful 20,tsp 0.5,tbsp 1.5", "handful 1"),
        S("saffron", "Saffron", "குங்குமப்பூ", "turmeric", "kungumapoo;kunguma poo;kesar;குங்குமப் பூ", "pinch 0.05,tsp 0.7", "pinch 1"),
        S("baking_powder", "Baking powder", "பேக்கிங் பவுடர்", "baking_soda", "baking powder", "tsp 4.6,pinch 0.5", "tsp 1"),
        S("tea_powder", "Tea powder", "டீத்தூள்", "tea_black", "tea dust;tea leaves;theyilai;thool tea;tea thool;theyilai thool;தேயிலை;டீ தூள்;தேயிலைத் தூள்", "tsp 2,tbsp 6", "tsp 1"))
    private fun portion(s: String) = s.split(' ').let { Portion(it[0], it[1].toDouble()) }
    /** Only those whose name the list itself does not know. */
    fun missing(f: Foods): List<Food> = all.mapNotNull { s -> val l = f[s.like]; if (l == null || f[s.id] != null || f.named(s.en) != null) null else
        Food(s.id, s.en, s.ta, s.alias.split(';'), "condiment", "raw", "raw", if (s.id.endsWith("leaves")) "vegetable" else "powder", "vegan", s.allergens ?: emptyList(), l.n, s.units.split(',').map(::portion), portion(s.def), l.src, "estimated", "Values borrowed from ${l.en.lowercase()}.") }
}
