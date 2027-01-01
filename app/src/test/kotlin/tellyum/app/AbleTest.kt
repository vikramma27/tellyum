package tellyum.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tellyum.app.ai.*

class AbleTest {
    /** An old processor still gets the photo reader, the voices and the Tamil listener. */
    @Test fun whatNeedsANewProcessor() {
        val old = Pack.Kind.entries.filter { !needsNew(it, null) }; assertEquals(Pack.Kind.entries - Pack.Kind.BRAIN - Pack.Kind.CLOSER, old)
        assertEquals(listOf(Ear.CONFORMER), Ear.entries.filter { !needsNew(Pack.Kind.EARS_TA, it) }) }
}
