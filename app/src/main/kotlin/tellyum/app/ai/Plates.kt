package tellyum.app.ai

import android.graphics.Bitmap
import kotlinx.coroutines.flow.StateFlow
import tellyum.app.title
import tellyum.core.*

/** Finds every food on a photo by itself, on the phone: first where there is food, then what each one is, then how many. The person always says whether it is right. */
class Plates(private val sight: Sight, private val foods: StateFlow<Foods>) {
    /** [others]: for each item, what else it could be. [seen]: for each item, how it looked, to learn from the person's answer. */
    class Look(val items: List<MealItem>, val others: Map<String, List<String>>, val unknown: List<String>, val seen: Map<String, Seen>, /** Offered, not listed. */ val also: List<MealItem> = emptyList())
    val on get() = sight.on

    /** [found]: the names so far, while the app is still looking. Null: there is no food in it. */
    suspend fun look(b: Bitmap, patience: Long = 25_000, found: (List<String>) -> Unit = {}): Look? {
        val t = sight.table(b, patience) { l -> found(l.mapNotNull { it.dishes.firstOrNull()?.first?.title() }.distinct()) }
        val spots = t.places.map { p -> Plate.Spot(p.spot.left.toDouble(), p.spot.top.toDouble(), p.spot.right.toDouble(), p.spot.bottom.toDouble(), p.spot.sure.toDouble(), p.seen.dishes.take(12), p.colour) }
        val r = Plate.place(spots, foods.value)
        if (r != null) { val l = r.result.parts.map { it.food.item() to it.others.map { o -> o.id } }
            return Look(l.map { it.first }, l.associate { (i, o) -> i.id to o }, emptyList(), l.mapIndexed { k, (i, _) -> i.id to t.places[r.spots[k]].seen }.toMap(), r.maybe.map { it.food.item() }) }
        // No single food stands out: the photo as a whole, if it looks like a dish at all.
        val best = t.whole.dishes.firstOrNull()?.takeIf { it.second >= WHOLE } ?: return null
        val i = Parser(foods.value).make(best.first, null, null, if (best.second >= Seen.SURE) .8 else .5)?.item() ?: return null
        return Look(listOf(i), mapOf(i.id to t.whole.dishes.drop(1).take(Seen.SHOWN - 1).map { it.first.id }), emptyList(), mapOf(i.id to t.whole))
    }
    private companion object { const val WHOLE = 0.3 }
}
