package tellyum.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import tellyum.app.data.*
import tellyum.core.*
import java.io.File
import java.net.URI

/**
 * The promise of the app, in two halves. Between them the build script really removes the app from the phone and installs it again.
 * The server is Google's own emulator, running next to the virtual phone. The words are kept outside the app, like on paper.
 */
class LostPhoneTest {
    @get:Rule val r = createEmptyComposeRule(); private val ui = InstrumentationRegistry.getInstrumentation(); private val app get() = ui.targetContext.applicationContext as App; private lateinit var a: ActivityScenario<Main>
    @After fun close() { if (::a.isInitialized) a.close() }
    private fun shell(c: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(ui.uiAutomation.executeShellCommand(c)).use { it.readBytes().decodeToString() }
    private fun wait(t: String, part: Boolean = false, ms: Long = 40_000) { r.waitUntil(ms) { r.onAllNodesWithText(t, substring = part).fetchSemanticsNodes().isNotEmpty() } }
    private fun touch(t: String) { wait(t); val n = r.onAllNodesWithText(t).filterToOne(hasClickAction() or hasAnyAncestor(hasClickAction())); runCatching { n.performScrollTo() }; n.performClick(); r.waitForIdle() }
    private fun field(d: String) = r.onNode(hasSetTextAction() and hasContentDescription(d))
    private fun open() { runBlocking { withTimeout(30_000) { app.started.first { it } } }; a = ActivityScenario.launch(Main::class.java); r.waitForIdle() }
    private fun diary() = runBlocking { app.store.everything(false).filter { !it.deleted }.sortedBy { it.id }.joinToString("\n") { it.id + " " + json.encodeToString(Body.serializer(), it.body) } }
    private fun synced(ms: Long = 90_000) = r.waitUntil(ms) { runBlocking { app.online.state.value == SyncState.REST && app.online.last.value > 0 && app.online.waiting.first() == 0 } }

    @Test fun before() {
        open(); touch("Begin"); touch("Next"); touch("Vegetarian"); touch("Next"); touch("Start with a bare leaf"); val p = Parser(app.foods.value); val t = today(); val at = System.currentTimeMillis()
        runBlocking { app.store.put(app.store.profile.value.copy(name = "Meena", heightCm = 160.0), PROFILE); app.store.put(Memory(MemoryKind.LIKE, "like:idli", "idli", state = MemoryState.CONFIRMED), newId()); app.store.put(Weight(t, at, 61.5), newId())
            for (d in 0..119) app.store.put(Meal(t - d, at - d * 86_400_000L, MealType.LUNCH, listOf(p.make(app.foods.value["curd_rice"]!!, 1.0 + d % 3, "cup", 1.0)!!.item())), newId()) }
        val mail = "phone${System.nanoTime()}@example.com"; touch("You"); touch("Keep a copy"); touch("Sign in or sign up"); field("Mail address").performTextInput(mail); field("Password").performTextInput("a long password"); touch("Create account"); wait("Look into your mail")
        touch("I touched the link"); wait("Not confirmed yet", true)
        val l = URI("http://10.0.2.2:9099/emulator/v1/projects/demo-tellyum/oobCodes").toURL().readText(); val link = Regex("http[^\"]*mode=verifyEmail[^\"]*").findAll(l).last().value.replace(Regex("//[^/]*:9099"), "//10.0.2.2:9099"); URI(link).toURL().readText(); touch("I touched the link")
        touch("Show my words"); wait("Write these down on paper"); val all = r.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text }.filter { Regex("[a-z]{3,8}").matches(it) }; assertEquals(12, all.size)
        val words = all.filterIndexed { i, _ -> i % 2 == 0 } + all.filterIndexed { i, _ -> i % 2 == 1 }; assertNotNull("these are real words of the list", Phrase.entropy(words.joinToString(" ")))
        touch("I wrote them down"); words.forEachIndexed { i, w -> val f = r.onAllNodes(hasSetTextAction() and hasContentDescription("Word ${i + 1}")); if (f.fetchSemanticsNodes().isNotEmpty()) f.onFirst().performTextInput(w) }; touch("Finish"); wait("Sync is on."); synced()
        File(app.getExternalFilesDir(null), "paper.txt").writeText(mail + "\n" + words.joinToString(" ") + "\n" + diary()); shell("cp ${app.getExternalFilesDir(null)}/paper.txt /sdcard/paper.txt")
    }

    @Test fun after() {
        val paper = shell("cat /sdcard/paper.txt").split("\n", limit = 3); assertEquals(3, paper.size); open(); assertTrue("the phone is really empty", diary().isEmpty())
        touch("I already have an account"); touch("Sign in"); field("Mail address").performTextInput(paper[0]); field("Password").performTextInput("a wrong password"); r.onAllNodesWithText("Sign in").filter(hasClickAction()).onLast().performClick(); r.waitForIdle(); wait("is not right", true)
        field("Password").performTextReplacement("a long password"); r.onAllNodesWithText("Sign in").filter(hasClickAction()).onLast().performClick(); wait("Your twelve words, please")
        field("Twelve words").performTextInput(Phrase.make().joinToString(" ")); touch("Open my diary"); wait("These are not the words of this account", true); assertTrue(diary().isEmpty())
        field("Twelve words").performTextReplacement(paper[1]); touch("Open my diary"); synced(); r.waitUntil(30_000) { app.store.profile.value.name == "Meena" }; assertEquals("everything is back, exactly", paper[2].trim(), diary().trim())
        val d = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }; Thread.sleep(1500); ui.uiAutomation.takeScreenshot()?.let { x -> File(d, "70-restored.png").outputStream().use { x.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) } }
    }
}
