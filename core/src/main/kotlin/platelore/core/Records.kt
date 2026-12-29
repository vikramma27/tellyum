package platelore.core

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

@Serializable @SerialName("meal") data class Meal(override val day: Int, val time: Long, val type: MealType, val items: List<MealItem>, val name: String = "", val note: String = "", val favourite: Boolean = false, val origin: Origin = Origin.MANUAL, /** A file on this phone only. */ val photo: String? = null) : Body { val total get() = Nutrition.of(items) }
@Serializable @SerialName("water") data class Water(override val day: Int, val time: Long, val ml: Int) : Body
@Serializable @SerialName("weight") data class Weight(override val day: Int, val time: Long, val kg: Double, val note: String = "") : Body
@Serializable @SerialName("activity") data class Activity(override val day: Int, val time: Long, val kind: String, val minutes: Int, val km: Double? = null, /** 1 easy, 2 medium, 3 hard */ val effort: Int = 2, val kcal: Int? = null, val estimated: Boolean = true, val name: String = "") : Body
@Serializable @SerialName("profile") data class Profile(val name: String = "", val birthYear: Int? = null, val heightCm: Double? = null, val startKg: Double? = null, val targetKg: Double? = null, val sex: Sex = Sex.AVERAGE, val moves: Moves = Moves.SOME, val goal: Goal = Goal.GENERAL, val diet: Diet = Diet.ANY, val avoid: List<String> = emptyList()) : Body
/** Applies from [day] on, so that older days keep the goal they had. */
@Serializable @SerialName("target") data class Target(override val day: Int, val kcal: Int, val protein: Int, val carbs: Int, val fat: Int, val fibre: Int, val waterMl: Int, val own: Boolean = false) : Body
@Serializable @SerialName("food") data class OwnFood(val food: Food, val barcode: String? = null, val brand: String = "") : Body
@Serializable @SerialName("recipe") data class Recipe(val name: String, val servings: Double, val items: List<MealItem>, val yieldGrams: Double? = null, val steps: String = "", val look: String = "plate", val favourite: Boolean = false) : Body
@Serializable @SerialName("plan") data class Plan(override val day: Int, val type: MealType, val items: List<MealItem>, val recipeId: String? = null, val name: String = "", val eaten: Boolean = false) : Body
@Serializable @SerialName("grocery") data class Grocery(val name: String, val ta: String = "", val foodId: String? = null, val grams: Double? = null, val amount: String = "", val cat: String = "own", val done: Boolean = false, val planned: Boolean = false) : Body

enum class MemoryKind { LIKE, DISLIKE, HABIT, PORTION, CORRECTION, CONTEXT }
enum class MemoryState { /** The app noticed it and asks. */ SUGGESTED, /** The person said or approved it. */ CONFIRMED, DISMISSED }
@Serializable data class Evidence(val time: Long, val recordId: String? = null, val text: String = "")
@Serializable @SerialName("memory") data class Memory(val kind: MemoryKind, /** What it is about, so that the same thing is never noted twice. */ val key: String, val foodId: String? = null, val text: String = "", val amount: Double? = null, val unit: String? = null, val meal: MealType? = null, val toFoodId: String? = null, val state: MemoryState, val evidence: List<Evidence> = emptyList()) : Body

@Serializable @SerialName("message") data class Message(val chat: String, val time: Long, val mine: Boolean, val text: String, /** rules or the id of the model */ val by: String = "rules", val recordIds: List<String> = emptyList(), val photo: String? = null) : Body
/** Choices that move to a new phone. Those that belong to one phone (models, lock) are not here. */
@Serializable @SerialName("prefs") data class Prefs(val tamil: Boolean = false, val pounds: Boolean = false, val feet: Boolean = false, val theme: Int = 0, val wallpaperColours: Boolean = false, val chatsInBackup: Boolean = false, val reminders: List<Reminder> = emptyList(), val speak: Boolean = false, val glassMl: Int = 250) : Body
@Serializable data class Reminder(val kind: String, val minute: Int, val on: Boolean = true, val days: Int = 127)

@Serializable data class Record(val id: String, val body: Body, val created: Long, val updated: Long, val device: String, val deleted: Boolean = false, val schema: Int = SCHEMA) { companion object { const val SCHEMA = 1 } }

const val PROFILE = "profile"; const val PREFS = "prefs"
fun newId(): String = UUID.randomUUID().toString()
