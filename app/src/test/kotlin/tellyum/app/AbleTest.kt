package tellyum.app

import org.junit.Assert.*
import org.junit.Test
import tellyum.app.ai.*

class AbleTest {
    /** An old processor still gets the photo reader, the voices and the Tamil listener. */
    @Test fun whatNeedsANewProcessor() {
        val old = Pack.Kind.entries.filter { !needsNew(it, null) }; assertEquals(Pack.Kind.entries - Pack.Kind.BRAIN - Pack.Kind.CLOSER, old)
        val l = Listeners.on(false); assertFalse("Tamil is heard on old processors too", needsNew(l.kind(l.tamil), l.tamil)); assertEquals(Ear.TINY_TAMIL, Listeners.on(true).tamil)
        assertEquals(listOf(Ear.CONFORMER), Ear.entries.filter { !needsNew(Pack.Kind.EARS_TA, it) }) }
}
