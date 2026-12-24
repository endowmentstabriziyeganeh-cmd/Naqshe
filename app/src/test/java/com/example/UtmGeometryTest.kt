package com.example

import com.example.data.DivisionMode
import com.example.data.DivisionOption
import com.example.data.DivisionType
import com.example.data.UtmGeometry
import com.example.data.UtmPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UtmGeometryTest {

    @Test
    fun parseLine_normalizesPersianDigitsAndSwapsXY() {
        val p1 = UtmGeometry.parseLine("P01, ۵۳۵۱۲۰٫۲۵, ۳۹۵۰۲۱۰٫۴۰, ۱۵۰۰")
        assertNotNull(p1)
        assertEquals("P01", p1!!.name)
        assertEquals(535120.25, p1.x, 1e-6)
        assertEquals(3950210.40, p1.y, 1e-6)
        assertEquals(1500.0, p1.height, 1e-6)

        // Swapped Northing/Easting should auto-swap
        val p2 = UtmGeometry.parseLine("A 3950210.40 535120.25")
        assertNotNull(p2)
        assertEquals("A", p2!!.name)
        assertEquals(535120.25, p2.x, 1e-6)
        assertEquals(3950210.40, p2.y, 1e-6)

        // Invalid coordinates rejected
        assertNull(UtmGeometry.parseLine("BAD 12 34"))
    }

    @Test
    fun parseLines_skipsHeaderAndAssignsSequentialNames() {
        val text = """
            Name,Easting,Northing,El_Height
            535000,3950000
            535100,3950000
            invalid line
        """.trimIndent()
        val batch = UtmGeometry.parseLines(text, existingCount = 0)
        assertEquals(2, batch.addedPoints.size)
        assertEquals(1, batch.skippedLines)
        assertEquals("1", batch.addedPoints[0].name)
        assertEquals("2", batch.addedPoints[1].name)
    }

    @Test
    fun calcPolygon_shoelaceAccurateAtLargeUtmCoords() {
        val pts = listOf(
            UtmPoint("P01", 535000.0, 3950000.0),
            UtmPoint("P02", 535100.0, 3950000.0),
            UtmPoint("P03", 535100.0, 3950200.0),
            UtmPoint("P04", 535000.0, 3950200.0),
        )
        val metrics = UtmGeometry.calcPolygon(pts, listOf(0, 1, 2, 3))
        assertEquals(20_000.0, metrics.area, 1e-4)
        assertEquals(600.0, metrics.perimeter, 1e-4)
        assertFalse(UtmGeometry.hasSelfIntersection(pts, listOf(0, 1, 2, 3)))
        assertTrue(UtmGeometry.hasSelfIntersection(pts, listOf(0, 2, 1, 3)))
    }

    @Test
    fun dividePolygon_parallelByCountAndCutPointNaming() {
        val pts = listOf(
            UtmPoint("P01", 535000.0, 3950000.0),
            UtmPoint("P02", 535100.0, 3950000.0),
            UtmPoint("P03", 535100.0, 3950200.0),
            UtmPoint("P04", 535000.0, 3950200.0),
        )
        val polys = listOf(listOf(0, 1, 2, 3))
        val opt = DivisionOption(
            sideIndex = 0,
            mode = DivisionMode.PARALLEL,
            type = DivisionType.BY_COUNT,
            value = 4.0,
            reverse = false,
        )
        val div = UtmGeometry.dividePolygon(pts, polys[0], opt)
        assertNotNull(div)
        assertEquals(4, div!!.pieces.size)
        assertFalse(div.hasMultiSegment)
        div.pieces.forEach { piece ->
            assertEquals(5_000.0, piece.area, 1e-2)
        }

        val cuts = UtmGeometry.cutPointsForPolygon(pts, polys, mapOf("0,1,2,3" to opt), 0, div)
        assertEquals(6, cuts.size)
        assertEquals("P05", cuts.first().name)
        assertEquals("P10", cuts.last().name)
    }

    @Test
    fun dividePolygon_perpendicularByAreaAndCsvExport() {
        val pts = listOf(
            UtmPoint("P1", 500000.0, 4000000.0, listOf("1200")),
            UtmPoint("P2", 500100.0, 4000000.0, listOf("1205")),
            UtmPoint("P3", 500100.0, 4000100.0, listOf("1210")),
            UtmPoint("P4", 500000.0, 4000100.0, listOf("1202")),
        )
        val opt = DivisionOption(
            sideIndex = 0,
            mode = DivisionMode.PERPENDICULAR,
            type = DivisionType.BY_AREA,
            value = 2500.0,
            reverse = true,
        )
        val div = UtmGeometry.dividePolygon(pts, listOf(0, 1, 2, 3), opt)
        assertNotNull(div)
        assertEquals(4, div!!.pieces.size)
        assertEquals(10_000.0, div.pieces.sumOf { it.area }, 1e-2)

        val csv = UtmGeometry.formatCsv(pts)
        assertTrue(csv.startsWith("\uFEFFName,Easting,Northing,El_Height\r\n"))
        assertTrue(csv.contains("P1,500000.000,4000000.000,1200.000"))
    }
}
