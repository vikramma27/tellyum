package tellyum.app

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runners.MethodSorters
import tellyum.core.*
import java.io.File

/** A recipe is told like to a friend, corrected, read back and saved; and typed in the form. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class RecipeTest {
    @get:Rule val stuck = Stuck(); @get:Rule val r = createEmptyComposeRule(); private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App; private lateinit var a: ActivityScenario<Main>
    private fun fresh(ta: Boolean = false) { runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1") }; app.store.put(Prefs(tamil = ta), PREFS) }; InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = ta; app.recipeDraft.talk = null; app.recipeDraft.key = "" }; a = ActivityScenario.launch(Main::class.java); r.waitForIdle() }
    @After fun close() { if (::a.isInitialized) a.close() }
    private fun <T> see(f: () -> T): T = try { f() } catch (e: Throwable) { android.util.Log.e("Recipe", "first error", e); runCatching { shot("99-failed-" + System.currentTimeMillis() % 100000) }; throw e }
    private fun shot(n: String) { r.waitForIdle(); Thread.sleep(400); val b = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return; val d = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }; File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun wait(t: String, part: Boolean = false) = see { r.waitUntil(40_000) { r.onAllNodesWithText(t, substring = part).fetchSemanticsNodes().isNotEmpty() } }
    private fun touch(t: String) = see { wait(t); val n = r.onAllNodesWithText(t).filterToOne(hasClickAction() or hasAnyAncestor(hasClickAction())); runCatching { n.performScrollTo() }; n.rest().performClick(); r.waitForIdle() }
    private fun icon(d: String) = see { r.waitUntil(15_000) { r.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty() }; val n = r.onAllNodesWithContentDescription(d).onFirst(); runCatching { n.performScrollTo() }; n.rest().performClick(); r.waitForIdle() }
    private fun field(d: String) = r.onNode(hasSetTextAction() and hasContentDescription(d))
    private fun say(s: String, box: String = "Your recipe", send: String = "Send") { see { field(box).performTextInput(s) }; icon(send) }
    private fun recipes() = app.store.recipes.value.map { it.second }
    private fun begin() { touch("Kitchen"); touch("Tell a recipe"); wait("What goes in first?") }

    @Test fun a_theWholeTalk() { fresh(); begin(); shot("70-talk-empty")
        say("2 medium glasses of water, 3 biryani leaves, a pinch of salt, 1 tablespoon of turmeric"); wait("What else goes in?"); shot("71-talk-first")
        say("1 cup toor dal, 3 onions and some oil"); wait("In the pot: 1 cup of toor dal", true); shot("72-talk-more")
        say("no, 2 onions"); wait("Now it is 2 onions.", true); shot("73-talk-corrected")
        say("remove the salt"); wait("Taken out: salt.", true)
        touch("That is all"); wait("How many people does it feed?"); assertTrue("a button keeps what was said before it", app.recipeDraft.talk!!.let { "toor_dal_raw" in it && "onion" in it }); shot("74-talk-serves"); say("4"); wait("What do you call it?"); say("Amma's sambar")
        r.waitUntil(15_000) { r.onAllNodesWithText("Is that right?", substring = true).fetchSemanticsNodes().isNotEmpty() || r.onAllNodesWithText("Shall I save it?").fetchSemanticsNodes().isNotEmpty() }
        if (r.onAllNodesWithText("Is that right?", substring = true).fetchSemanticsNodes().isNotEmpty()) { shot("75-talk-doubt"); touch("Yes, right") }
        wait("Shall I save it?"); shot("76-talk-readback"); assertEquals("nothing is saved before the yes", 0, recipes().size); say("yes")
        see { r.waitUntil(10_000) { recipes().size == 1 } }; val x = recipes()[0]; assertEquals("Amma's sambar", x.name); assertEquals(4.0, x.servings, .001); assertEquals(2.0, x.items.first { it.foodId == "onion" }.amount, .001); assertTrue(x.items.none { it.foodId == "salt" }); assertTrue(x.items.any { it.foodId == "toor_dal_raw" }); assertTrue(x.items.any { it.foodId == "bay_leaf" }); wait("Ingredients"); shot("77-recipe-saved") }

    @Test fun b_aGuessIsChangedByTouchAndUndone() { fresh(); begin(); say("1 cup rice and a handful of curry leaves"); wait("What else goes in?"); touch("Curry leaves"); shot("78-talk-touch"); icon("More"); touch("Undo"); wait("That is undone."); icon("Remove Curry leaves"); touch("Undo"); wait("Curry leaves"); touch("Start over"); wait("What goes in first?"); touch("Undo"); wait("Curry leaves")
        icon("Back"); touch("Tell a recipe"); wait("Curry leaves"); assertEquals("leaving keeps the pot", 0, recipes().size) }

    @Test fun c_anUnknownWordIsAskedAndLearnt() { fresh(); begin(); say("1 cup rice and 2 glorpal"); wait("What is “glorpal”?"); shot("79-talk-unknown"); touch("Look in the list"); see { field("Search ingredients").performTextClearance(); field("Search ingredients").performTextInput("onion") }; wait("Onion", true); r.onAllNodesWithText("Onion", substring = true).filter(hasSetTextAction().not()).onFirst().performClick(); wait("What else goes in?"); wait("Onion", true); touch("Start over"); say("3 glorpal"); wait("What else goes in?"); shot("80-talk-learnt") }

    @Test fun d_onlyIngredientsAreShown() { fresh(); begin(); say("1 cup rice"); touch("Add from the list"); wait("Finished dishes are left out.", true); shot("81-ingredients"); see { field("Search ingredients").performTextInput("idli") }; r.waitForIdle(); Thread.sleep(600); assertTrue("no idli among ingredients", r.onAllNodes(hasText("Idli", substring = false)).fetchSemanticsNodes().isEmpty()); shot("82-no-dishes"); touch("Search all foods"); wait("Idli"); shot("83-all-foods") }

    @Test fun e_theFormSaysWhatIsMissing() { fresh(); begin(); touch("Type it in a form instead"); wait("New recipe"); shot("84-form"); touch("Save"); wait("Give it a name"); shot("85-form-missing"); assertEquals(0, recipes().size); see { field("Name").performScrollTo().performTextInput("Lemon rice") }; touch("Save"); wait("Add at least one ingredient"); touch("Add ingredient"); see { field("Search ingredients").performTextInput("onion") }; wait("Onion", true); r.waitForIdle(); r.onAllNodesWithText("Onion", substring = true).filter(hasSetTextAction().not()).onFirst().performClick(); wait("kcal in one serving", true)
        see { r.onNodeWithText("kcal in one serving", substring = true).performScrollTo() }; shot("86-form-servings"); see { field("Cooking steps").performScrollTo() }; shot("87-form-steps"); see { field("Cooking steps").performTextInput("Fry it.") }; touch("Save"); see { r.waitUntil(10_000) { recipes().size == 1 } }; assertEquals("Fry it.", recipes()[0].steps); wait("Cooking steps") }

    @Test fun g_oneThingUnderManyNames() { fresh(); begin(); say("2 brinjals and 1 onion"); wait("What else goes in?"); say("and one more kathirikai"); wait("Now it is 3 brinjals.", true); shot("90-second-name"); say("take out the eggplant"); wait("Taken out: brinjal.", true); say("put the brinjals back"); wait("In the pot: 3 brinjals", true); say("1 cup coriander"); wait("I meant coriander seeds", true); shot("91-two-meanings")
        see { r.onNodeWithText("I meant coriander seeds", substring = true).performScrollTo().performClick() }; r.waitForIdle(); wait("Now it is", true); assertTrue(app.recipeDraft.talk!!.contains("\"foodId\":\"coriander_seed\"")); shot("92-other-meaning") }

    @Test fun h_aFinishedDishAndAQuestion() { fresh(); begin(); say("1 cup rice, 1 cup sambar"); wait("“sambar” is a finished dish. Does it go into this pot?"); shot("93-finished-dish"); touch("Yes, it goes in"); wait("What else goes in?"); wait("In the pot: 1 cup of sambar", true); say("how much protein is in toor dal?"); wait("g of protein", true); wait("What else goes in?"); shot("94-question-between") }

    /** The app is closed, the phone is turned, and the pot is still there. */
    @Test fun i_nothingIsLostOnTheWay() { fresh(); begin(); say("2 cups rice, 1 onion"); wait("What else goes in?"); see { r.waitUntil(10_000) { app.store.get("pot")?.contains("onion") == true } }
        val i = InstrumentationRegistry.getInstrumentation(); try { i.uiAutomation.setRotation(android.app.UiAutomation.ROTATION_FREEZE_90); Thread.sleep(1500); r.waitForIdle(); wait("What else goes in?"); shot("95-turned") } finally { i.uiAutomation.setRotation(android.app.UiAutomation.ROTATION_FREEZE_0); Thread.sleep(1500) }
        a.close(); i.runOnMainSync { app.recipeDraft.talk = null }; a = ActivityScenario.launch(Main::class.java); r.waitForIdle(); begun(); wait("In the pot"); assertTrue(app.recipeDraft.talk!!.contains("onion")); shot("96-after-closing"); say("no, 3 onions"); wait("Now it is 3 onions.", true) }
    private fun begun() { touch("Kitchen"); touch("Tell a recipe"); wait("What else goes in?") }

    @Test fun j_twoWithOneNameAndALongOne() { fresh(); val long = "1 cup toor dal, 2 brinjals, 1 drumstick, 10 small onions, 2 tomatoes, 1 carrot, 1 potato, 2 green chillies, 1 sprig curry leaves, half teaspoon turmeric, 2 teaspoons sambar powder, 1 teaspoon chilli powder, 1 teaspoon coriander powder, a pinch of asafoetida, 1 teaspoon mustard, 1 teaspoon cumin, half teaspoon fenugreek seeds, 2 dry red chillies, 1 tablespoon tamarind, 1 teaspoon jaggery, 2 teaspoons salt, 2 tablespoons gingelly oil, 1 teaspoon ghee, 4 cups water, 1 cup pumpkin, 1 cup beans, 1 radish, 2 tablespoons coconut, 1 tablespoon chana dal, 1 tablespoon coriander leaves, 1 teaspoon rice flour"
        for (x in 1..2) { touch("Kitchen"); if (x == 1) touch("Tell a recipe") else icon("New recipe"); wait("What goes in first?"); say(if (x == 1) long else "1 cup rice"); wait("What else goes in?"); if (x == 1) shot("97-long"); say("for 4 people. Call it Big sambar"); wait("Shall I save it?"); if (x == 1) shot("98-long-readback"); touch("Yes, save it"); if (x == 2) { wait("You have Big sambar already. Keep both?"); shot("99-same-name"); assertEquals(1, recipes().size); touch("Keep both") }; see { r.waitUntil(15_000) { recipes().size == x } }; wait("Ingredients"); if (x == 1) { assertEquals(31, recipes()[0].items.size); icon("Back") } }
        assertEquals(setOf("Big sambar", "Big sambar 2"), recipes().map { it.name }.toSet()) }

    @Test fun f_inTamil() { fresh(true); touch("சமையல்"); touch("செய்முறையைச் சொல்"); wait("முதலில் என்ன போடுகிறீர்கள்?"); shot("88-talk-tamil-empty"); say("ரெண்டு கப் அரிசி, நாலு கப் தண்ணி, ஒரு சிட்டிகை உப்பு", "உங்கள் செய்முறை", "அனுப்பு"); wait("வேறு என்ன சேர்க்கிறீர்கள்?"); shot("89-talk-tamil") }
}
