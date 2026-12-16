package br.com.jean.meuponto.domain

import br.com.jean.meuponto.data.Receipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class TodayShiftTest {

    private val today = LocalDate.of(2026, 11, 23)
    private val todayStr = "23/11/2026"

    private fun receipt(id: Long, date: String, entry: String? = null, exit: String? = null) = Receipt(
        id = id,
        capturedAt = id,
        workDate = date,
        workTime = "",
        imagePath = "",
        recognizedText = "",
        entryTime = entry,
        exitTime = exit
    )

    @Test
    fun `lista vazia retorna estado NO_RECORD`() {
        val now = LocalDateTime.of(today, LocalTime.of(10, 0))
        val status = calculateTodayShiftStatus(emptyList(), now)
        assertEquals(TodayShiftState.NO_RECORD, status.state)
        assertEquals(0, status.minutesWorked)
        assertNull(status.entryTime)
        assertNull(status.exitTime)
        assertNull(status.estimatedExitTime)
    }

    @Test
    fun `entrada aberta hoje retorna IN_PROGRESS com horario e previsao`() {
        val receipts = listOf(
            receipt(1, todayStr, entry = "07:00")
        )
        val now = LocalDateTime.of(today, LocalTime.of(10, 0)) // 3h trabalhadas
        val status = calculateTodayShiftStatus(receipts, now, expectedDailyMinutes = 480)

        assertEquals(TodayShiftState.IN_PROGRESS, status.state)
        assertEquals("07:00", status.entryTime)
        assertEquals(180, status.minutesWorked) // 3h = 180 min
        assertEquals("15:00", status.estimatedExitTime) // 07:00 + 8h = 15:00
        assertNull(status.exitTime)
    }

    @Test
    fun `turno da manha encerrado com meta pendente retorna ON_BREAK com horarios de retorno e saida previstos`() {
        val receipts = listOf(
            receipt(1, todayStr, entry = "08:00", exit = "12:00") // 4h trabalhadas = 240 min
        )
        val now = LocalDateTime.of(today, LocalTime.of(12, 30))
        val status = calculateTodayShiftStatus(receipts, now, expectedDailyMinutes = 480)

        assertEquals(TodayShiftState.ON_BREAK, status.state)
        assertEquals("08:00", status.entryTime)
        assertEquals("12:00", status.breakStartTime)
        assertEquals("13:00", status.suggestedReturnTime) // 12:00 + 60 min
        assertEquals("17:00", status.estimatedExitTime)   // 13:00 + 4h restantes
        assertEquals(240, status.minutesWorked)
        assertEquals(240, status.remainingMinutesNeeded)
    }

    @Test
    fun `jornada concluida hoje retorna COMPLETED com total trabalhado`() {
        val receipts = listOf(
            receipt(1, todayStr, entry = "07:00", exit = "16:00") // 9h trabalhadas = 540 min
        )
        val now = LocalDateTime.of(today, LocalTime.of(18, 0))
        val status = calculateTodayShiftStatus(receipts, now)

        assertEquals(TodayShiftState.COMPLETED, status.state)
        assertEquals("07:00", status.entryTime)
        assertEquals("16:00", status.exitTime)
        assertEquals(540, status.minutesWorked) // 9 horas = 540 min
    }

    @Test
    fun `turno parcial encerrado ha mais de 4 horas retorna COMPLETED`() {
        val receipts = listOf(
            receipt(1, todayStr, entry = "08:00", exit = "12:00") // 4h trabalhadas
        )
        // Mais de 4h decorridas desde as 12:00 (17:00)
        val now = LocalDateTime.of(today, LocalTime.of(17, 0))
        val status = calculateTodayShiftStatus(receipts, now, expectedDailyMinutes = 480)

        assertEquals(TodayShiftState.COMPLETED, status.state)
        assertEquals(240, status.minutesWorked)
    }

    @Test
    fun `turno noturno aberto desde ontem e reconhecido como IN_PROGRESS`() {
        val yesterdayStr = "22/11/2026"
        val receipts = listOf(
            receipt(1, yesterdayStr, entry = "23:50")
        )
        val now = LocalDateTime.of(today, LocalTime.of(4, 0)) // 4h10 decorridos
        val status = calculateTodayShiftStatus(receipts, now, expectedDailyMinutes = 480)

        assertEquals(TodayShiftState.IN_PROGRESS, status.state)
        assertEquals("23:50", status.entryTime)
        assertEquals(250, status.minutesWorked) // 250 min
        org.junit.Assert.assertTrue(status.isNightShift)
    }

    @Test
    fun `turno noturno com entrada as 22h41 de ontem e visualizado pela manha sugere saida`() {
        val yesterdayStr = "22/11/2026"
        val receipts = listOf(
            receipt(1, yesterdayStr, entry = "22:41")
        )
        val now = LocalDateTime.of(today, LocalTime.of(8, 18)) // 9h37 = 577 min decorridos
        val status = calculateTodayShiftStatus(receipts, now, expectedDailyMinutes = 480)

        assertEquals(TodayShiftState.IN_PROGRESS, status.state)
        assertEquals("22:41", status.entryTime)
        assertEquals(577, status.minutesWorked)
        org.junit.Assert.assertTrue(status.isNightShift)
        assertEquals(PunchChoice.EXIT, suggestedNextPunch(receipts, now))
    }

    @Test
    fun `saida isolada sem entrada hoje nao entra em ON_BREAK e sinaliza falta entrada`() {
        val receipts = listOf(
            receipt(1, todayStr, exit = "07:01")
        )
        val now = LocalDateTime.of(today, LocalTime.of(8, 20))
        val status = calculateTodayShiftStatus(receipts, now, expectedDailyMinutes = 480)

        assertEquals(TodayShiftState.COMPLETED, status.state)
        org.junit.Assert.assertTrue(status.hasMissingEntry)
        assertEquals("07:01", status.exitTime)
        assertEquals(0, status.minutesWorked)
    }

    @Test
    fun `turno noturno encerrado hoje exibe COMPLETED com dados do turno`() {
        val yesterdayStr = "22/11/2026"
        val receipts = listOf(
            receipt(1, yesterdayStr, entry = "21:48"),
            receipt(2, todayStr, exit = "07:01")
        )
        val now = LocalDateTime.of(today, LocalTime.of(8, 20))
        val status = calculateTodayShiftStatus(receipts, now, expectedDailyMinutes = 480)

        assertEquals(TodayShiftState.COMPLETED, status.state)
        org.junit.Assert.assertTrue(status.isNightShift)
        assertEquals(yesterdayStr, status.nightShiftStartDay)
        assertEquals("21:48", status.entryTime)
        assertEquals("07:01", status.exitTime)
        assertEquals(553, status.minutesWorked)
    }

    @Test
    fun `comprovante pendente de classificacao hoje nao exibe COMPLETED`() {
        val pending = Receipt(
            id = 1,
            capturedAt = 1,
            workDate = todayStr,
            workTime = "07:01",
            imagePath = "",
            recognizedText = "",
            unclassifiedTime = "07:01",
            needsReview = true
        )
        val now = LocalDateTime.of(today, LocalTime.of(8, 20))
        val status = calculateTodayShiftStatus(listOf(pending), now, expectedDailyMinutes = 480)

        assertEquals(TodayShiftState.NO_RECORD, status.state)
        org.junit.Assert.assertTrue(status.hasPendingReview)
    }
}
