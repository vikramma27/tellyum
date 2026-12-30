package tellyum.core

/** What the search while cooking shows. Without a word: what most pots begin with. */
fun Foods.pantry(text: String, limit: Int = 40): List<Food> = if (Foods.norm(text).isEmpty()) USUAL.mapNotNull { this[it] }.take(limit) else ingredients(text, limit)
private val USUAL = listOf("onion", "tomato", "rice_white_raw", "toor_dal_raw", "sunflower_oil", "salt", "water", "green_chilli", "garlic", "ginger", "potato", "coconut", "turmeric", "chilli_powder", "mustard_seed", "cumin", "curry_leaves", "coriander_leaves", "tamarind", "urad_dal_raw", "ghee", "egg_raw", "chicken_lean_raw", "curd", "milk", "wheat_flour", "rava", "sugar")

/** Only things one cooks with, under the names they have in a kitchen: "rice" is the raw one, whatever it is at the table. */
fun Foods.forCooking(): Foods { val cook = builtIn.filter { it.isIngredient() }; val names = HashMap<String, String>(); for (f in cook) for ((w, k) in f.said) if (k == 0) names[w] = f.id
    fun theirs(f: Food, n: String) = names[Foods.norm(n)].let { it == null || it == f.id }
    return Foods(cook.map { f -> if (f.alias.all { theirs(f, it) }) f else f.copy(alias = f.alias.filter { theirs(f, it) }) }, own.filter { it.isIngredient() || it.conf == "yours" }, names) }
