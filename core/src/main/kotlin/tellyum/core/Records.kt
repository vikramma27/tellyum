package tellyum.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

enum class MealType { BREAKFAST, MORNING_SNACK, LUNCH, EVENING_SNACK, DINNER, OTHER;
    companion object { /** What people usually eat at this hour. */ fun at(hour: Int) = when (hour) { in 4..9 -> BREAKFAST; 10, 11 -> MORNING_SNACK; in 12..15 -> LUNCH; in 16..18 -> EVENING_SNACK; in 19..23 -> DINNER; else -> OTHER } } }
enum class Origin { MANUAL, TEXT, VOICE, PHOTO, BARCODE, REPEAT, RECIPE, PLAN }
enum class Goal { MAINTAIN, LOSE, GAIN, GENERAL, FITNESS }
enum class Diet { ANY, FISH, EGG, VEG, VEGAN }
enum class Moves(val factor: Double) { LITTLE(1.2), SOME(1.375), ACTIVE(1.55), VERY(1.725) }
enum class Sex { MALE, FEMALE, AVERAGE }

/** Everything a person owns is one of these. A whole meal is one record, so it can never arrive by halves. */
@Serializable sealed interface Body { val day: Int? get() = null }

@Serializable data class MealItem(
    val id: String = newId(), val foodId: String? = null, val name: String, val ta: String = "", val amount: Double, val unit: String, val grams: Double,
    /** A copy from the day of the meal: a better food list later never rewrites the past. */ val per100: List<Double?>,
    val source: String, val conf: String, val look: String = "plate", /** How the app came to it, 0 to 1; null when a person chose it. */ val sure: Double? = null, /** Changed ingredients in grams, for this meal only. */ val changed: List<Portion>? = null,
) { val total get() = Nutrition.of(per100, grams) }

@Serializable @SerialName("meal") data class Meal(override val day: Int, val time: Long, val type: MealType, val items: List<MealItem>, val name: String = "", val note: String = "", val favourite: Boolean = false, val origin: Origin = Origin.MANUAL, /** A file on this phone only. */ val photo: String? = null, /** The planned meal it was: id of the diet plan / moment of the day. */ val plan: String? = null) : Body { val total get() = Nutrition.of(items) }
@Serializable @SerialName("water") data class Water(override val day: Int, val time: Long, val ml: Int) : Body
@Serializable @SerialName("weight") data class Weight(override val day: Int, val time: Long, val kg: Double, val note: String = "") : Body
@Serializable @SerialName("activity") data class Activity(override val day: Int, val time: Long, val kind: String, val minutes: Int, val km: Double? = null, /** 1 easy, 2 medium, 3 hard */ val effort: Int = 2, val kcal: Int? = null, val estimated: Boolean = true, val name: String = "") : Body
@Serializable @SerialName("profile") data class Profile(val name: String = "", val birthYear: Int? = null, val heightCm: Double? = null, val startKg: Double? = null, val targetKg: Double? = null, val sex: Sex = Sex.AVERAGE, val moves: Moves = Moves.SOME, val goal: Goal = Goal.GENERAL, val diet: Diet = Diet.ANY, val avoid: List<String> = emptyList(), /** The body shape somebody picked, for the first step goal. */ val build: String? = null, /** The person's own step goal; null: it follows their weeks. */ val stepGoal: Int? = null, /** Walking adds room to the energy goal of a day. */ val stepRoom: Boolean = true) : Body
/** Applies from [day] on, so that older days keep the goal they had. */
@Serializable @SerialName("target") data class Target(override val day: Int, val kcal: Int, val protein: Int, val carbs: Int, val fat: Int, val fibre: Int, val waterMl: Int, val own: Boolean = false) : Body
@Serializable @SerialName("food") data class OwnFood(val food: Food, val barcode: String? = null, val brand: String = "") : Body
@Serializable @SerialName("recipe") data class Recipe(val name: String, val servings: Double, val items: List<MealItem>, val yieldGrams: Double? = null, val steps: String = "", val look: String = "plate", val favourite: Boolean = false) : Body
@Serializable @SerialName("plan") data class Plan(override val day: Int, val type: MealType, val items: List<MealItem>, val recipeId: String? = null, val name: String = "", val eaten: Boolean = false, /** The planned meal of the diet plan it stands in for: id of the diet plan / moment of the day. */ val instead: String? = null, val note: String = "") : Body
@Serializable @SerialName("grocery") data class Grocery(val name: String, val ta: String = "", val foodId: String? = null, val grams: Double? = null, val amount: String = "", val cat: String = "own", val done: Boolean = false, val planned: Boolean = false) : Body

enum class Fate { /** Left out on purpose. */ SKIPPED, /** Eaten on another day, [PlanFate.to]. */ MOVED, /** Something else was eaten. */ CHANGED }
/** What became of a meal of the diet plan that was not eaten as written. [plan]: id of the diet plan / moment of the day. */
@Serializable @SerialName("fate") data class PlanFate(override val day: Int, val plan: String, val fate: Fate, val to: Int? = null, /** The moment it moved to, when it is another one. */ val toSlot: Slot? = null, val note: String = "", val time: Long = 0) : Body

/** When a medicine is taken: before or after a meal. [minute]: a fixed time instead, when the person wants one. */
@Serializable data class PillTime(val meal: MealType, val before: Boolean = false, val minute: Int? = null) { val key get() = meal.name + if (before) "/before" else "/after" }
/** Something taken regularly, in the person's own words. The app reminds; it never advises. */
@Serializable @SerialName("pill") data class Pill(val name: String, val dose: String = "", val times: List<PillTime>, /** A bit for each weekday, Monday first. */ val days: Int = 127, val from: Int? = null, val to: Int? = null, val on: Boolean = true, val note: String = "") : Body
/** One answer about one medicine at one time. [at] is [PillTime.key]. */
@Serializable @SerialName("dose") data class Dose(override val day: Int, val time: Long, val pill: String, val at: String, val taken: Boolean) : Body
/** The steps of one day, counted by one phone. */
@Serializable @SerialName("steps") data class Steps(override val day: Int, val count: Int, val goal: Int, val kcal: Int? = null, val km: Double? = null, val minutes: Int? = null, /** Steps in each of the 24 hours, by the clock of the place; -1: nothing is known of that hour, which is no zero. */ val hours: List<Int>? = null, /** Kcal of walking that the energy goal of that day already held. */ val held: Int? = null) : Body

enum class MemoryKind { LIKE, DISLIKE, HABIT, PORTION, CORRECTION, CONTEXT }
enum class MemoryState { /** The app noticed it and asks. */ SUGGESTED, /** The person said or approved it. */ CONFIRMED, DISMISSED }
@Serializable data class Evidence(val time: Long, val recordId: String? = null, val text: String = "")
@Serializable @SerialName("memory") data class Memory(val kind: MemoryKind, /** What it is about, so that the same thing is never noted twice. */ val key: String, val foodId: String? = null, val text: String = "", val amount: Double? = null, val unit: String? = null, val meal: MealType? = null, val toFoodId: String? = null, val state: MemoryState, val evidence: List<Evidence> = emptyList()) : Body

@Serializable @SerialName("message") data class Message(val chat: String, val time: Long, val mine: Boolean, val text: String, /** rules or the id of the model */ val by: String = "rules", val recordIds: List<String> = emptyList(), val photo: String? = null) : Body
/** Choices that move to a new phone. Those that belong to one phone (models, lock) are not here. */
@Serializable @SerialName("prefs") data class Prefs(val tamil: Boolean = false, val pounds: Boolean = false, val feet: Boolean = false, val theme: Int = 0, val wallpaperColours: Boolean = false, val chatsInBackup: Boolean = false, val reminders: List<Reminder> = emptyList(), val speak: Boolean = false, val glassMl: Int = 250, /** Names from the voice module. */ val tamilVoice: String = "female", val englishVoice: String = "female") : Body
@Serializable data class Reminder(val kind: String, val minute: Int, val on: Boolean = true, val days: Int = 127, /** Its time is only when a forgotten meal is asked for, and says nothing about when it is eaten. */ val asks: Boolean = false)

@Serializable data class Record(val id: String, val body: Body, val created: Long, val updated: Long, val device: String, val deleted: Boolean = false, val schema: Int = SCHEMA) { companion object { const val SCHEMA = 1 } }

const val PROFILE = "profile"; const val PREFS = "prefs"
/** What is left of a removed record: its kind, and nothing a person wrote or did. */
fun Body.emptied(): Body = when (this) {
    is Meal -> Meal(0, 0, MealType.OTHER, emptyList()); is Water -> Water(0, 0, 0); is Weight -> Weight(0, 0, 0.0); is Activity -> Activity(0, 0, "", 0); is Profile -> Profile(); is Target -> Target(0, 0, 0, 0, 0, 0, 0)
    is OwnFood -> OwnFood(Food("", "", n = List(8) { null })); is Recipe -> Recipe("", 1.0, emptyList()); is Plan -> Plan(0, MealType.OTHER, emptyList()); is Grocery -> Grocery(""); is Memory -> Memory(MemoryKind.CONTEXT, "", state = MemoryState.DISMISSED); is Message -> Message("", 0, true, ""); is Prefs -> Prefs(); is DietPlan -> DietPlan(0)
    is PlanFate -> PlanFate(0, "", Fate.SKIPPED); is Pill -> Pill("", times = emptyList()); is Dose -> Dose(0, 0, "", "", false); is Steps -> Steps(0, 0, 0)
}

private val ID = Regex("[A-Za-z0-9:_.-]{1,80}")
/** Records from a file or from the server may be written by anybody who has the password. Whatever could trip the app is not let in. */
fun Record.sane(): Boolean {
    fun n(vararg x: Double?) = x.all { it == null || it.isFinite() && it in -1e7..1e7 };
        fun s(vararg x: String?) = x.all { it == null || it.length <= 20_000 };
        fun day(d: Int) = d in 0..100_000;
        fun time(t: Long) = t in 0..8_000_000_000_000
    fun item(i: MealItem) = i.per100.size == 8 && n(*i.per100.toTypedArray()) && n(i.amount, i.grams, i.sure) && i.grams >= 0 && s(i.id, i.foodId, i.name, i.ta, i.unit, i.source, i.conf, i.look) && (i.changed?.all { n(it.value) && s(it.name) } ?: true);
        fun items(l: List<MealItem>) = l.size <= 200 && l.all(::item)
    return ID.matches(id) && id != "." && id != ".." && !id.startsWith("__") && time(created) && time(updated) && s(device) && when (val b = body) {
        is Meal -> day(b.day) && time(b.time) && items(b.items) && s(b.name, b.note) && (b.photo?.matches(Regex("[A-Za-z0-9-]{1,60}\\.(jpg|webp)")) ?: true); is Water -> day(b.day) && time(b.time) && b.ml in 0..100_000; is Weight -> day(b.day) && time(b.time) && n(b.kg) && b.kg >= 0 && s(b.note)
        is Activity -> day(b.day) && time(b.time) && b.minutes in 0..10_000 && n(b.km) && s(b.kind, b.name); is Profile -> s(b.name) && n(b.heightCm, b.startKg, b.targetKg) && b.birthYear.let { it == null || it in 1900..2100 } && b.avoid.size <= 200 && s(*b.avoid.toTypedArray()) && s(b.build) && (b.stepGoal == null || b.stepGoal in 0..200_000)
        is Target -> day(b.day) && listOf(b.kcal, b.protein, b.carbs, b.fat, b.fibre, b.waterMl).all { it in 0..100_000 }
        is OwnFood -> b.food.let { f -> f.n.size == 8 && n(*f.n.toTypedArray()) && n(f.def.value) && f.units.size <= 100 && f.units.all { n(it.value) && s(it.name) } && f.alias.size <= 200 && s(f.id, f.en, f.ta, f.note, b.barcode, b.brand) }
        is Recipe -> b.servings.isFinite() && b.servings > 0 && n(b.servings, b.yieldGrams) && items(b.items) && s(b.name, b.steps); is Plan -> day(b.day) && items(b.items) && s(b.name, b.instead, b.note); is Grocery -> n(b.grams) && s(b.name, b.ta, b.amount, b.cat); is DietPlan -> b.sane() && s(b.title, b.by, b.person, b.note) && n(b.saltG, b.sleepH, b.heightCm, b.weightKg) && (b.file?.matches(Regex("[A-Za-z0-9-]{1,60}\\.pdf")) ?: true); is Memory -> n(b.amount) && b.evidence.size <= 1000 && s(b.key, b.text)
        is PlanFate -> day(b.day) && time(b.time) && (b.to == null || day(b.to)) && s(b.plan, b.note)
        is Pill -> s(b.name, b.dose, b.note) && b.days in 0..127 && b.times.size <= 20 && b.times.all { it.minute == null || it.minute in 0..1439 } && (b.from == null || day(b.from)) && (b.to == null || day(b.to)); is Dose -> day(b.day) && time(b.time) && s(b.pill, b.at)
        is Steps -> day(b.day) && b.count in 0..1_000_000 && b.goal in 0..200_000 && (b.kcal == null || b.kcal in 0..100_000) && n(b.km) && (b.minutes == null || b.minutes in 0..1500) && (b.hours == null || b.hours.size == 24 && b.hours.all { it in -1..200_000 }) && (b.held == null || b.held in 0..100_000)
        is Message -> time(b.time) && s(b.text) && b.recordIds.size <= 200; is Prefs -> b.glassMl in 1..5000 && b.reminders.size <= 50 && b.reminders.all { it.minute in 0..1439 && s(it.kind) }
    }
}

private fun DietPlan.sane() = day in 0..100_000 && (to == null || to in day..100_000) && listOf(kcal, kcalGiven, protein, carbs, fat, fibre, waterMl, moveMin, moveMax, daysMin, daysMax).all { it == null || it in 0..100_000 } && week.size <= 100 && rules.size <= 1000 && rules.all { it.text.length <= 5000 && it.group.length <= 500 } &&
    week.all { d -> d.days in 0..127 && d.nth in 0..366 && d.name.length <= 200 && d.meals.size <= 30 && d.meals.all { m -> m.text.length <= 5000 && (m.from == null || m.from in 0..1439) && (m.to == null || m.to in 0..2879) && m.parts.size <= 100 && m.parts.all { p -> p.options.size in 1..50 && p.options.all { it.text.length <= 1000 && (it.amount == null || it.amount.isFinite() && it.amount in 0.0..1e6) } } } }

fun newId(): String = UUID.randomUUID().toString()
