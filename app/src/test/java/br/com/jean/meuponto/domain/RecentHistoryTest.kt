package br.com.jean.meuponto.domain

import br.com.jean.meuponto.data.Receipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentHistoryTest {

    private fun receipt(
        id: Long,
        date: String,
        entry: String? = null,
        exit: String? = null,
        workTime: String = entry ?: exit ?: "",
        needsReview: Boolean = false
    ) = Receipt(
        id = id,
        capturedAt = id * 1000L,
        workDate = date,
        workTime = workTime,
        imagePath = "/tmp/$id.jpg",
        recognizedText = "",
        entryTime = entry,
        exitTime = exit,
        needsReview = needsReview
    )

    @Test
    fun emptyReceiptsReturnEmptySummary() {
        val summary = buildRecentHistory(
            receipts = emptyList(),
            dayStats = emptyMap(),
            journeysByDay = emptyMap()
        )
        assertTrue(summary.items.isEmpty())
        assertEquals(0, summary.pendingCount)
        assertEquals(0, summary.totalDaysCount)
    }

    @Test
    fun limitsToThreeMostRecentDaysAcrossMonthBoundary() {
        val receipts = listOf(
            receipt(1, "29/11/2026", entry = "08:00", exit = "17:00"),
            receipt(2, "30/11/2026", entry = "08:00", exit = "17:00"),
            receipt(3, "01/12/2026", entry = "08:00", exit = "16:30"),
            receipt(4, "02/12/2026", entry = "08:00", exit = "17:00")
        )
        val dayStats = WorkStatsCalculator.dayStats(receipts)
        val journeys = WorkStatsCalculator.journeys(receipts)

        val summary = buildRecentHistory(receipts, dayStats, journeys)

        assertEquals(4, summary.totalDaysCount)
        assertEquals(listOf("02/12/2026", "01/12/2026", "30/11/2026"), summary.items.map { it.dayKey })
        assertEquals(540, summary.items[0].minutes)
        assertEquals("08:00", summary.items[0].entryTime)
        assertEquals("17:00", summary.items[0].exitTime)
        assertEquals(0, summary.pendingCount)
    }

    @Test
    fun countsPendingReceiptsWithoutHidingThemFromSummary() {
        val receipts = listOf(
            receipt(1, "02/12/2026", entry = "08:00", exit = "17:00"),
            receipt(2, "", workTime = "09:15", needsReview = true),
            receipt(3, "01/12/2026", workTime = "10:00", needsReview = true)
        )
        val dayStats = WorkStatsCalculator.dayStats(receipts)
        val journeys = WorkStatsCalculator.journeys(receipts)

        val summary = buildRecentHistory(receipts, dayStats, journeys)

        assertEquals(2, summary.pendingCount)
        assertEquals(listOf("02/12/2026", "01/12/2026"), summary.items.map { it.dayKey })
        assertFalse(summary.items[0].hasPending)
        assertTrue(summary.items[1].hasPending)
    }

    @Test
    fun preservesNightShiftCarryFromPreviousDay() {
        val receipts = listOf(
            receipt(1, "29/11/2026", entry = "22:00"),
            receipt(2, "30/11/2026", exit = "06:00")
        )
        val dayStats = WorkStatsCalculator.dayStats(receipts)
        val journeys = WorkStatsCalculator.journeys(receipts)

        val summary = buildRecentHistory(receipts, dayStats, journeys)

        assertEquals(listOf("30/11/2026", "29/11/2026"), summary.items.map { it.dayKey })
        val carryDay = summary.items[0]
        assertEquals("29/11/2026", carryDay.carryFromDay)
        assertTrue(carryDay.isNightShift)

        val startDay = summary.items[1]
        assertNull(startDay.carryFromDay)
        assertTrue(startDay.isNightShift)
        assertEquals("22:00", startDay.entryTime)
        assertEquals("06:00", startDay.exitTime)
        assertEquals(480, startDay.minutes)
    }

    @Test
    fun preservesUnclassifiedTimeForPendingReceipt() {
        val pending = Receipt(
            id = 1,
            capturedAt = 1,
            workDate = "16/12/2026",
            workTime = "07:01",
            imagePath = "",
            recognizedText = "",
            unclassifiedTime = "07:01",
            needsReview = true
        )
        val dayStats = WorkStatsCalculator.dayStats(listOf(pending))
        val journeys = WorkStatsCalculator.journeys(listOf(pending))

        val summary = buildRecentHistory(listOf(pending), dayStats, journeys)

        assertEquals("07:01", summary.items.single().unclassifiedTime)
    }
}
