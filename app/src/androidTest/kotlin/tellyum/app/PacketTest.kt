package tellyum.app

import android.graphics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import tellyum.app.ui.barcode
import tellyum.core.*
import java.io.File

/** From a barcode to three biscuits of ten, and the amount of everything else that is about to be logged. */
class PacketTest {
    @get:Rule val stuck = Stuck(); @get:Rule val r = createEmptyComposeRule(); private val ui = InstrumentationRegistry.getInstrumentation(); private val app get() = ui.targetContext.applicationContext as App; private lateinit var a: ActivityScenario<Main>
    @After fun close() { if (::a.isInitialized) a.close() }
    private fun fresh() { runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1"); app.store.set("bell", "1") } }; ui.runOnMainSync { tamil = false; app.companion.cards.value = emptyList() }; a = ActivityScenario.launch(Main::class.java); r.waitForIdle() }
    private fun shot(n: String) { r.waitForIdle(); Thread.sleep(700); val b = ui.uiAutomation.takeScreenshot() ?: return; val d = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }; File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun <T> see(f: () -> T): T = try { f() } catch (e: Throwable) { android.util.Log.e("Journey", "first error", e); runCatching { shot("missing-" + System.currentTimeMillis() % 100_000) }; throw e }
    private fun wait(t: String, part: Boolean = false, ms: Long = 15_000) = see { r.waitUntil(ms) { r.onAllNodesWithText(t, substring = part).fetchSemanticsNodes().isNotEmpty() } }
    private fun touch(t: String) = see { wait(t); val n = r.onAllNodesWithText(t).filter(hasClickAction() or hasAnyAncestor(hasClickAction())).onFirst(); runCatching { n.performScrollTo() }; n.rest().performClick(); r.waitForIdle() }
    private fun icon(d: String) = see { r.waitUntil(15_000) { r.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty() }; val n = r.onAllNodesWithContentDescription(d).onFirst(); runCatching { n.performScrollTo() }; n.rest().performClick(); r.waitForIdle() }
    private fun meals() = runBlocking { app.store.list(0, 99_999, "meal") }.map { it.body as Meal }
    private fun number(s: String) { icon("Tell what you ate"); touch("Barcode"); see { r.onAllNodes(hasSetTextAction()).onFirst().performTextInput(s) } }
    private fun bars(s: String): Bitmap { val m = com.google.zxing.MultiFormatWriter().encode(s, com.google.zxing.BarcodeFormat.EAN_13, 500, 220); val b = Bitmap.createBitmap(1400, 1000, Bitmap.Config.ARGB_8888); b.eraseColor(Color.rgb(230, 226, 210)); for (x in 0 until m.width) for (y in 0 until m.height) b.setPixel(450 + x, 390 + y, if (m[x, y]) Color.rgb(25, 25, 30) else Color.WHITE); return b }

    @Test fun a_barsAreRead() { val b = bars("8901719101038"); for (t in listOf(0f, 8f, 90f, 180f, 270f)) { val x = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(t) }, true); assertEquals("turned by $t", "8901719101038", barcode(x)) }; assertEquals("8901719101038", barcode(b, true)); val plain = Bitmap.createBitmap(1000, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }; assertNull(barcode(plain)) }

    @Test fun b_threeOfTenBiscuits() { fresh(); val pic = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(250, 200, 40)) }; val raw = "{\"code\":\"8901719101038\",\"product\":{\"code\":\"8901719101038\",\"product_name\":\"Tea biscuits\",\"brands\":\"Test\",\"quantity\":\"80 g\",\"nutriments\":{\"energy-kcal_100g\":460,\"proteins_100g\":7,\"carbohydrates_100g\":78,\"fat_100g\":12.4}}}"
        runBlocking { val look = "photo:" + app.photos.keep(pic); app.store.put(OwnFood(Packets.food("own:p1", Packets.read(raw, "8901719101038")!!, look), "8901719101038", "Test"), "p1"); withTimeout(10_000) { app.foods.first { it["own:p1"] != null } } }
        number("8901719101038"); wait("How much did you eat?"); wait("How many are in the packet?"); shot("99-packet-new"); see { r.onNodeWithContentDescription("Pieces in the packet", useUnmergedTree = true) }; val fields = r.onAllNodes(hasSetTextAction()); see { fields[0].performScrollTo(); fields[0].performTextInput("10") }; touch("Save"); wait("10 in a packet of 80 g"); shot("99-packet-known"); icon("More"); icon("More"); wait("3 pieces", true); shot("99-packet-three")
        touch("Add to meal"); wait("Is this right?"); shot("99-packet-confirm"); touch("Log it"); see { r.waitUntil(8000) { meals().size == 1 } }; val m = meals().single(); assertEquals(Origin.BARCODE, m.origin); assertEquals(24.0, m.items.single().grams, .01); assertEquals(110.4, m.total[Nutrient.KCAL], .5); assertTrue(m.items.single().look.startsWith("photo:")); Thread.sleep(2500); shot("99-packet-leaf") }

    /** The real list, over the real network. Without an answer the page has to say so. */
    @Test fun c_thePublicList() { fresh(); number("8901491101837"); see { r.waitUntil(45_000) { listOf("How much did you eat?", "Add it by hand", "Add this packet").any { r.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() } } }; Thread.sleep(1500); shot("99-list"); val f = app.shelf.known("8901491101837"); android.util.Log.i("Journey", "the list says: ${f?.second}"); if (f != null) { val g = f.second.food; assertNotEquals("never the whole packet", "packet", g.def.name); Packets.weight(g)?.let { assertTrue(Nutrition.grams(g, g.def.value, g.def.name)!! <= it * .6) } } }

    /** Half an egg was recognised and two were eaten: two touches, without opening anything. */
    @Test fun d_fromHalfAnEggToTwo() { fresh(); val f = app.foods.value; val egg = Parser(f).make(f["egg_boiled"]!!, .5, "piece", .8)!!.item(); val rice = Parser(f).make(f["kuska"]!!, null, null, .5)!!.item(); val fry = Parser(f).make(f["vadam"]!!, null, null, .8)!!.item()
        runBlocking { app.store.put(Meal(today(), System.currentTimeMillis(), MealType.LUNCH, listOf(rice, egg, fry), "My plate", origin = Origin.PHOTO)) }; touch("My plate"); touch("Correct this meal"); wait("Change the meal"); shot("99-amounts"); icon("More ${egg.name}"); icon("More ${egg.name}"); wait("2 pieces"); shot("99-amounts-two"); touch("Save"); see { r.waitUntil(8000) { meals().single().items.single { it.foodId == "egg_boiled" }.amount == 2.0 } } }

    @Test fun e_inTheConversation() { fresh(); icon("Tell what you ate"); see { r.onAllNodes(hasSetTextAction()).onFirst().performTextInput("half an egg") }; icon("Send"); wait("Log it"); val i = (app.companion.cards.value.single() as tellyum.app.ai.Card.MealCard).draft.items.single(); assertEquals(.5, i.amount, .01); icon("More ${i.name}"); icon("More ${i.name}"); wait("2 pieces"); shot("99-chat-amount"); touch("Log it"); see { r.waitUntil(8000) { meals().size == 1 } }; assertEquals(2.0, meals().single().items.single().amount, .01) }

    /** The card in the conversation is the shortest way to log a meal, so the warning has to be there. */
    @Test fun f_theCardWarnsAboutAllergies() { fresh(); val egg = app.foods.value["egg_boiled"]!!; runBlocking { val p = app.store.profile.value; app.store.put(p.copy(avoid = listOf("egg", "peanut")), PROFILE); app.store.put(OwnFood(Food("own:q1", "Zorbix", n = listOf(100.0) + List(7) { null })), "q1"); withTimeout(10_000) { app.store.profile.first { "egg" in it.avoid }; app.foods.first { it["own:q1"] != null } } }
        icon("Tell what you ate"); see { r.onAllNodes(hasSetTextAction()).onFirst().performTextInput("2 boiled eggs and zorbix") }; icon("Send"); wait("Log it"); wait("Usually contains egg"); wait("Allergens not known"); /* On a small phone the card fills the page; the sentence stands above it. */ see { r.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasText("${egg.en}: Usually contains egg.", substring = true)) }; shot("99-allergy-card") }
}
