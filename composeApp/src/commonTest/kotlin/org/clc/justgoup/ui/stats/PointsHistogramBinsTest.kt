package org.clc.justgoup.ui.stats

import kotlin.test.Test
import kotlin.test.assertEquals

class PointsHistogramBinsTest {

    @Test
    fun `ten bins include boundaries and maximum`() {
        val bins = pointsHistogramBins(listOf(0.0, 10.0, 20.0, 100.0))

        assertEquals(10, bins.size)
        assertEquals(1, bins[0].count)
        assertEquals(1, bins[1].count)
        assertEquals(1, bins[2].count)
        assertEquals(1, bins.last().count)
        assertEquals(100.0, bins.last().upper)
    }

    @Test
    fun `empty and identical inputs are handled`() {
        assertEquals(emptyList(), pointsHistogramBins(emptyList()))
        assertEquals(emptyList(), pointsHistogramBins(listOf(Double.NaN)))
        assertEquals(listOf(PointsBin(5.0, 5.0, 2)), pointsHistogramBins(listOf(5.0, 5.0)))
    }
}
