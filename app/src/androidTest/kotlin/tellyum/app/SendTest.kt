package tellyum.app

import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*

class SendTest { @get:Rule val r = createEmptyComposeRule(); private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App
    private fun go(calm: Boolean) { runBlocking { withTimeout(30_000) { app.started.first { it } }; app.store.clear(); withContext(Dispatchers.IO) { app.store.set("welcomed", "1") } }; InstrumentationRegistry.getInstrumentation().runOnMainSync { tamil = false; app.companion.cards.value = emptyList() }; ActivityScenario.launch(Main::class.java); r.waitForIdle()
        fun icon(d: String) = r.onAllNodesWithContentDescription(d).onFirst()
        r.waitUntil(15_000) { r.onAllNodesWithContentDescription("Tell what you ate").fetchSemanticsNodes().isNotEmpty() }; icon("Tell what you ate").performClick(); r.waitUntil(15_000) { r.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }; var lost = 0
        repeat(25) { k -> r.onNode(hasSetTextAction()).performTextInput("can I eat pickle $k"); r.waitUntil(5000) { r.onAllNodesWithContentDescription("Send").fetchSemanticsNodes().isNotEmpty() }; val n = icon("Send"); if (calm) n.rest(); val a = n.fetchSemanticsNode().positionOnScreen; n.performClick(); val b = runCatching { icon("Send").fetchSemanticsNode().positionOnScreen }.getOrNull(); Thread.sleep(1200); r.waitForIdle()
            val left = r.onNode(hasSetTextAction()).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty(); if (left.isNotEmpty()) { lost++; val c = runCatching { icon("Send").fetchSemanticsNode().positionOnScreen }.getOrNull(); android.util.Log.e("Journey", "calm=$calm lost touch $k: at $a, just after $b, at rest $c"); r.onNode(hasSetTextAction()).performTextClearance() } }
        android.util.Log.e("Journey", "calm=$calm: $lost of 25 touches lost") }
    @Test fun a_atOnce() = go(false)
    @Test fun b_atRest() = go(true) }
