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
    val best = COOK_NAMES.entries.firstOrNull { Foods.norm(it.key) == Foods.norm(text) }?.let { this[it.value] }
    return (listOfNotNull(best) + named + search(text, 600).filter { it.isIngredient() } + few).distinctBy { it.id }.take(limit)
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

/** Names of raw things that mean a finished dish elsewhere in the app, or are missing there. */
internal val COOK_NAMES = listOf("rice_white_raw" to "rice;basmati rice;basmati;ponni rice;sona masoori;pachai arisi;பாஸ்மதி அரிசி;பாஸ்மதி;biryani rice;jeeraga samba;seeraga samba;சீரக சம்பா", "toor_dal_raw" to "dal;dhal;paruppu;parupu;பருப்பு;sambar dal;toor dal;tur dal;thur dal;தொவரம் பருப்பு", "urad_dal_raw" to "urad dal;uluthu;ulundhu;uluthamparuppu;ulutham paruppu;உளுத்தம்பருப்பு;உளுந்து பருப்பு", "chana_dal_raw" to "chana dal;channa dal;கடலை பருப்பு;கடலைபருப்பு", "moong_dal_raw" to "moong dal;mung dal;pasi paruppu;பாசிப்பருப்பு;பாசிபருப்பு;பாசி பருப்பு", "chicken_lean_raw" to "chicken;kozhi;கோழி;கோழி கறி;கோழிக்கறி;kozhi kari", "mutton_raw" to "mutton;ஆட்டுக்கறி", "egg_raw" to "eggs;முட்டைகள்",
    "chilli_powder" to "red chilli powder;red chili powder;chilli flakes;dried red chilli;dry chilli;dry chillies;kashmiri chilli powder;மிளகாய் தூள்;மிளகாய்த்தூள்;மிளகாய் பொடி;milagai podi;red chillies;dry red chillies;dried red chillies", "coriander_seed" to "dhania powder;dhania;மல்லித்தூள்;மல்லி தூள்;மல்லி பொடி;malli podi;coriander seed", "turmeric" to "turmeric powder;மஞ்சள் பொடி;மஞ்சத்தூள்;மஞ்சள்தூள்;manjal podi;manjal", "cumin" to "cumin powder;jeera powder;jeera;ஜீரகம்;jeeragam;seeraga thool", "pepper" to "black pepper;pepper powder;peppercorns;milagu thool;மிளகுத்தூள்;மிளகு தூள்", "coriander_leaves" to "cilantro;fresh coriander;coriander;கொத்தமல்லி;கொத்தமல்லி இலை;கொத்தமல்லித்தழை;kothamalli thazhai", "mint_leaves" to "புதினா இலை;pudhina;puthina",
    "ginger" to "ginger garlic;garlic ginger paste;ginger paste;inji poondu;inji poondu paste;inji poondu vizhudhu;இஞ்சி பூண்டு விழுது;இஞ்சி பூண்டு;இஞ்சி பூண்டு பேஸ்ட்", "garlic" to "garlic paste;பூண்டு விழுது", "sunflower_oil" to "vegetable oil;samayal ennai;ennai;yennai;ennei;yenna;எண்ணை;frying oil", "gingelly_oil" to "nallennai;nalla ennai;நல்லெண்ணை", "coconut_oil" to "thengai ennai;தேங்காய் எண்ணெய்", "groundnut_oil" to "kadalai ennai;peanut oil;கடலை எண்ணெய்", "coconut" to "grated coconut;thengai;தேங்காய் துருவல்;thengai thuruval;fresh coconut", "lemon_juice" to "lemon juice;lime juice;எலுமிச்சை சாறு;elumichai saaru", "besan" to "besan;gram flour;chickpea flour", "maida" to "maida;plain flour;flour", "rava" to "rava;semolina", "wheat_flour" to "atta;wheat flour", "ragi_flour" to "ragi flour", "chickpeas_boiled" to "boiled chickpeas",
    "ladies_finger" to "ladies finger;okra;bhindi", "beans" to "french beans;green beans;பீன்ஸ்", "green_chilli" to "green chillies;green chilies;pachamilagai;பச்சமிளகாய்;பச்ச மிளகாய்;பச்சைமிளகாய்;chillies", "tomato" to "tomato puree;tomato paste", "raw_banana" to "vazhakkai;vaazhakkai;plantain;வாழைக்காய்", "cloves" to "clove", "curd" to "yogurt;yoghurt;thayir", "poppy_seed" to "poppy seeds;kasa kasa;gasagasa", "fennel" to "fennel seeds;saunf", "mushroom" to "kaalaan;kalan", "water" to "thanni;thani;thaneer;thanneer;தண்ணி;தண்ணீ;venneer", "sugar" to "seeni;சீனி;சக்கரை;chakkarai", "salt" to "kallu uppu;rock salt;கல்லுப்பு", "jaggery" to "vella;karupatti;கருப்பட்டி;palm sugar", "cashew" to "cashewnuts;cashew nuts;முந்திரிப்பருப்பு;mundhiri paruppu").flatMap { (id, l) -> l.split(';').map { it to id } }.toMap()
