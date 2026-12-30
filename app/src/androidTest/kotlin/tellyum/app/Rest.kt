package tellyum.app

import androidx.compose.ui.test.SemanticsNodeInteraction

/** Waits until it stands still on the screen. A keyboard that slides in carries the button away from under a tap, and a person waits for that too. */
fun SemanticsNodeInteraction.rest(): SemanticsNodeInteraction {
    var last = fetchSemanticsNode().positionOnScreen; var same = 0; val end = System.nanoTime() + 4_000_000_000
    while (same < 4 && System.nanoTime() < end) { Thread.sleep(80); val p = fetchSemanticsNode().positionOnScreen; if (p == last) same++ else { same = 0; last = p } }
    return this
}
