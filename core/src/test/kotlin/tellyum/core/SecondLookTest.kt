package tellyum.core

import kotlin.math.ln
import org.junit.Assert.*
import org.junit.Test

class SecondLookTest {
    private fun d(vararg x: Pair<String, Double>) = x.map { (id, p) -> FOODS[id]!! to p }
    private fun say(names: List<String>, chance: (String) -> Double) = SecondLook.orders(names).let { o -> o to o.map { l -> FloatArray(l.size) { ln(chance(names[l[it]])).toFloat() } } }

    @Test fun aSureNameIsNotAsked() { assertFalse(SecondLook.doubtful(d("idli" to .85, "puttu" to .1))); assertTrue(SecondLook.doubtful(d("idli" to .6, "puttu" to .3))); assertFalse(SecondLook.doubtful(d("idli" to .3))); assertFalse("nothing there", SecondLook.doubtful(d("idli" to .1, "puttu" to .09))) }
    @Test fun everyNameIsAskedOnceInEachOrder() { val n = listOf("Idli", "Puttu", "Appam", "Poori"); val o = SecondLook.orders(n); assertEquals(2, o.size); o.forEach { assertEquals(n.indices.toList(), it.sorted()) }; assertEquals(o[0], o[1].reversed()); assertEquals(o, SecondLook.orders(n))
        val q = SecondLook.question(n, o[0]); n.forEach { assertTrue(it in q) }; assertTrue("A. ${n[o[0][0]]}\n" in q); assertTrue("D. " in q && "E. " !in q) }
    @Test fun itsWordTurnsADoubtfulName() { val l = d("ven_pongal" to .4, "curd_rice" to .35, "puttu" to .1); val names = l.map { it.first.name(false) }; val (o, s) = say(names) { if (it == names[1]) .9 else .05 }; val r = SecondLook.join(l, o, s); assertEquals("curd_rice", r[0].first.id); assertEquals(1.0, r.sumOf { it.second }, 1e-6); assertTrue(r[0].second > .7) }
    /** Likes the letter A whatever stands there: the two orders cancel that out. */
    @Test fun aHabitForTheFirstLetterChangesNothing() { val l = d("sambar" to .5, "rasam" to .3); val o = SecondLook.orders(l.map { it.first.name(false) }); val r = SecondLook.join(l, o, o.map { floatArrayOf(ln(.9f), ln(.1f)) }); assertEquals("sambar", r[0].first.id) }
    @Test fun nonsenseIsIgnored() { val l = d("sambar" to .5, "rasam" to .3); val o = SecondLook.orders(listOf("a", "b")); assertSame(l, SecondLook.join(l, o, listOf(floatArrayOf(Float.NaN, 0f), floatArrayOf(0f, 0f)))); assertSame(l, SecondLook.join(l, o, emptyList())) }
    @Test fun namesBeyondEightStayBehind() { val ids = FOODS.all.take(11); val l = ids.mapIndexed { i, f -> f to (.2 - i * .01) }; val names = l.take(8).map { it.first.name(false) }; val (o, s) = say(names) { if (it == names[7]) .9 else .01 }; val r = SecondLook.join(l, o, s); assertEquals(11, r.size); assertEquals(ids[7], r[0].first); assertEquals(ids.drop(8), r.takeLast(3).map { it.first }); assertEquals(r.map { it.second }.sortedDescending(), r.map { it.second }) }
}
