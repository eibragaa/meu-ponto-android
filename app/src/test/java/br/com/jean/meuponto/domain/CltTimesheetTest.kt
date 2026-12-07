package br.com.jean.meuponto.domain

import br.com.jean.meuponto.data.Receipt
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class CltTimesheetTest {
    @Test
    fun `inclui dia vazio e calcula prorrogação noturna após cinco`() {
        val start = LocalDate.of(2026, 12, 7)
        val receipts = listOf(
            Receipt(
                capturedAt = 0,
                workDate = "07/12/2026",
                workTime = "22:55 - 06:55",
                imagePath = "",
                recognizedText = "",
                entryTime = "22:55",
                exitTime = "06:55"
            )
        )
        val summary = CltTimesheetCalculator.buildPeriodSummary(
            receipts,
            PayrollSettings(periodStart = start, periodEnd = start.plusDays(1)),
            today = start
        )

        assertEquals(2, summary.rows.size)
        assertEquals(480, summary.totalNightClockMinutes)
        assertEquals(69, summary.totalNightReductionMinutes)
    }

    @Test
    fun `desconta da hora extra a tolerância diária configurada`() {
        val date = LocalDate.of(2026, 12, 7)
        val receipt = Receipt(
            capturedAt = 0,
            workDate = "07/12/2026",
            workTime = "08:00 - 16:15",
            imagePath = "",
            recognizedText = "",
            entryTime = "08:00",
            exitTime = "16:15"
        )
        val summary = CltTimesheetCalculator.buildPeriodSummary(
            listOf(receipt),
            PayrollSettings(periodStart = date, periodEnd = date, expectedDailyMinutes = 8 * 60),
            today = date
        )

        assertEquals(5, summary.totalOvertimeMinutes)
    }
}
