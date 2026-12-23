package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class StitchTest {
    private val buckets = 8
    private val random = Random(7)
    private fun rows(n: Int) = List(n) { IntArray(buckets) { random.nextInt(256) } }

    private val page = rows(400)
    private val head = rows(10)
    private val foot = rows(8)

    private fun screen(at: Int): Stitch.Frame {
        val all = head + page.subList(at, at + 100) + foot
        return Stitch.Frame(all.size, buckets, IntArray(all.size * buckets) { all[it / buckets][it % buckets] })
    }

    @Test
    fun findsFixedBarsAndTheDistanceScrolled() {
        val a = screen(0)
        val b = screen(43)
        assertEquals(10, Stitch.header(a, b))
        assertEquals(8, Stitch.footer(a, b))
        assertEquals(43, Stitch.shift(a, b, 10, a.height - 8, 40))
    }

    @Test
    fun knowsWhenNothingMovedOrNothingFits() {
        assertTrue(Stitch.unchanged(screen(5), screen(5)))
        assertNull(Stitch.shift(screen(0), screen(250), 10, 110, 40))
    }
}
