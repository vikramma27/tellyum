package tellyum.app

import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Waits until it stands still on the screen. A keyboard that slides in carries the button away from under a tap, and a person waits for that too. */
fun SemanticsNodeInteraction.rest(): SemanticsNodeInteraction {
    // The first keyboard of a slow phone comes seconds after it was called.
    (fetchSemanticsNode().root as? ViewRootForTest)?.view?.let { v -> val im = v.context.getSystemService(InputMethodManager::class.java); val until = System.nanoTime() + 8_000_000_000
        while (im.isAcceptingText && ViewCompat.getRootWindowInsets(v)?.isVisible(WindowInsetsCompat.Type.ime()) == false && System.nanoTime() < until) Thread.sleep(80) }
    var last = fetchSemanticsNode().positionOnScreen; var same = 0; val end = System.nanoTime() + 4_000_000_000
    while (same < 4 && System.nanoTime() < end) { Thread.sleep(80); val p = fetchSemanticsNode().positionOnScreen; if (p == last) same++ else { same = 0; last = p } }
    return this
}

/** A tap as a person does it: bring it into sight, wait until nothing moves, look again whether it is still in sight, then touch. The keyboard may have made the page smaller in between. */
fun SemanticsNodeInteraction.tap() { repeat(2) { runCatching { performScrollTo() }; rest() }; performClick() }
