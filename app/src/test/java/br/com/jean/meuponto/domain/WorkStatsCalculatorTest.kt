package br.com.jean.meuponto.domain

import br.com.jean.meuponto.data.Receipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class WorkStatsCalculatorTest {

    private fun receipt(
        date: String = "22/10/2026",
        entry: String? = null,
        exit: String? = null,
        workTime: String = "",
        needsReview: Boolean = false,
        occurrence: DayOccurrence? = null
    ) = Receipt(
        capturedAt = 0L,
        workDate = date,
        workTime = workTime,
        imagePath = "",
        recognizedText = "",
        entryTime = entry,
        exitTime = exit,
        needsReview = needsReview,
        occurrence = occurrence
    )

    @Test
    fun `calcula horas de entrada e saida no mesmo comprovante`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(entry = "08:00", exit = "17:00"))
        )

        assertEquals(540, days.getValue("22/10/2026").minutes)
        assertFalse(days.getValue("22/10/2026").pending)
        assertEquals("17:00", days.getValue("22/10/2026").exitTime)
        assertFalse(days.getValue("22/10/2026").exitCrossesMidnight)
    }

    @Test
    fun `calcula horas de comprovantes separados no mesmo dia`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(entry = "08:00"),
                receipt(exit = "17:00")
            )
        )

        assertEquals(540, days.getValue("22/10/2026").minutes)
        assertFalse(days.getValue("22/10/2026").pending)
        assertEquals("17:00", days.getValue("22/10/2026").exitTime)
    }

    @Test
    fun `batida unica classificada nao deixa o dia pendente`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(entry = "08:00"))
        )

        assertEquals(0, days.getValue("22/10/2026").minutes)
        assertFalse(days.getValue("22/10/2026").pending)
    }

    @Test
    fun `calcula jornada noturna no mesmo comprovante`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(entry = "22:00", exit = "06:00"))
        )

        assertEquals(480, days.getValue("22/10/2026").minutes)
    }

    @Test
    fun `mesma jornada conta igual em um comprovante ou em dois`() {
        val juntos = WorkStatsCalculator.dayStats(
            listOf(receipt(entry = "22:00", exit = "06:00"))
        )
        val separados = WorkStatsCalculator.dayStats(
            listOf(
                receipt(date = "22/10/2026", entry = "22:00"),
                receipt(date = "23/10/2026", exit = "06:00")
            )
        )

        assertEquals(480, juntos.getValue("22/10/2026").minutes)
        assertEquals(480, separados.getValue("22/10/2026").minutes)
        assertFalse(juntos.getValue("22/10/2026").pending)
        assertFalse(separados.getValue("22/10/2026").pending)
    }

    @Test
    fun `jornada acima de 16 horas no mesmo comprovante fica pendente`() {
        // 08:00 de um dia até 01:00 do dia seguinte = 17h, acima do teto de 16h.
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(entry = "08:00", exit = "01:00"))
        )

        assertEquals(0, days.getValue("22/10/2026").minutes)
        assertTrue(days.getValue("22/10/2026").pending)
        assertNull(WorkStatsCalculator.durationMinutes("08:00", "01:00"))
    }

    @Test
    fun `duracao aceita de 1 minuto ate 16 horas`() {
        assertEquals(1, WorkStatsCalculator.durationMinutes("08:00", "08:01"))
        assertEquals(60, WorkStatsCalculator.durationMinutes("08:00", "09:00"))
        assertEquals(960, WorkStatsCalculator.durationMinutes("00:00", "16:00"))
        assertEquals(480, WorkStatsCalculator.durationMinutes("22:00", "06:00"))
        assertNull(WorkStatsCalculator.durationMinutes("00:00", "16:01"))
        assertNull(WorkStatsCalculator.durationMinutes("08:00", "08:00"))
        assertNull(WorkStatsCalculator.durationMinutes(null, "08:00"))
    }

    @Test
    fun `pareia entrada e saida de turno que cruza a meia-noite`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(date = "21/10/2026", entry = "22:42"),
                receipt(date = "22/10/2026", exit = "06:57")
            )
        )

        assertEquals(495, days.getValue("21/10/2026").minutes)
        assertFalse(days.getValue("21/10/2026").pending)
        assertFalse(days.getValue("22/10/2026").pending)
        assertEquals("06:57", days.getValue("21/10/2026").exitTime)
        assertTrue(days.getValue("21/10/2026").exitCrossesMidnight)
        assertNull(days.getValue("22/10/2026").exitTime)
    }

    @Test
    fun `pareia sequencia de turnos noturnos separados por comprovante`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(date = "21/10/2026", entry = "22:42"),
                receipt(date = "22/10/2026", exit = "06:57"),
                receipt(date = "22/10/2026", entry = "22:43"),
                receipt(date = "23/10/2026", exit = "07:00")
            )
        )

        assertEquals(495, days.getValue("21/10/2026").minutes)
        assertEquals(497, days.getValue("22/10/2026").minutes)
        assertEquals(0, days.getValue("23/10/2026").minutes)
        assertFalse(days.getValue("23/10/2026").pending)
    }

    @Test
    fun `saida unica classificada nao deixa o dia pendente`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(date = "22/10/2026", exit = "06:57"))
        )

        assertEquals(0, days.getValue("22/10/2026").minutes)
        assertFalse(days.getValue("22/10/2026").pending)
    }

    @Test
    fun `entrada sem saida em ate 16 horas fica pendente`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(date = "21/10/2026", entry = "08:00"),
                receipt(date = "22/10/2026", exit = "09:00")
            )
        )

        assertEquals(0, days.getValue("21/10/2026").minutes)
        assertTrue(days.getValue("21/10/2026").pending)
        assertTrue(days.getValue("22/10/2026").pending)
    }

    @Test
    fun `horario sem tipo fica pendente`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(date = "22/10/2026", workTime = "22:43"))
        )

        assertEquals(0, days.getValue("22/10/2026").minutes)
        assertTrue(days.getValue("22/10/2026").pending)
    }

    @Test
    fun `calcula varios pares de batidas`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(entry = "08:00"),
                receipt(exit = "12:00"),
                receipt(entry = "13:00"),
                receipt(exit = "17:00")
            )
        )

        assertEquals(480, days.getValue("22/10/2026").minutes)
        assertEquals("17:00", days.getValue("22/10/2026").exitTime)
        assertFalse(days.getValue("22/10/2026").exitCrossesMidnight)
    }

    @Test
    fun `duas jornadas escolhem a ultima saida cronologica`() {
        val day = WorkStatsCalculator.dayStats(
            listOf(
                receipt(entry = "08:00"),
                receipt(exit = "12:00"),
                receipt(entry = "13:00"),
                receipt(exit = "17:00")
            )
        ).getValue("22/10/2026")

        assertEquals(480, day.minutes)
        assertEquals("17:00", day.exitTime)
    }

    @Test
    fun `saida sem entrada nao informa saida pareada`() {
        val day = WorkStatsCalculator.dayStats(listOf(receipt(exit = "06:57"))).getValue("22/10/2026")

        assertNull(day.exitTime)
        assertFalse(day.exitCrossesMidnight)
    }

    @Test
    fun `entrada sem saida nao informa saida pareada`() {
        val day = WorkStatsCalculator.dayStats(listOf(receipt(entry = "22:00"))).getValue("22/10/2026")

        assertNull(day.exitTime)
        assertFalse(day.exitCrossesMidnight)
    }

    @Test
    fun `horario sem tipo nao informa saida pareada`() {
        val day = WorkStatsCalculator.dayStats(listOf(receipt(workTime = "22:00"))).getValue("22/10/2026")

        assertNull(day.exitTime)
        assertFalse(day.exitCrossesMidnight)
    }

    @Test
    fun `ocorrencia nao informa saida pareada`() {
        val day = WorkStatsCalculator.dayStats(
            listOf(receipt(entry = "08:00", exit = "17:00", occurrence = DayOccurrence.ABSENCE))
        ).getValue("22/10/2026")

        assertNull(day.exitTime)
        assertFalse(day.exitCrossesMidnight)
    }

    @Test
    fun `batida incompleta adicional invalida a saida do dia`() {
        val day = WorkStatsCalculator.dayStats(
            listOf(receipt(entry = "08:00", exit = "12:00"), receipt(entry = "13:00"))
        ).getValue("22/10/2026")

        assertEquals(240, day.minutes)
        assertNull(day.exitTime)
        assertFalse(day.exitCrossesMidnight)
    }

    @Test
    fun `dia sem registro nao possui metadados de saida`() {
        val days = WorkStatsCalculator.dayStats(emptyList())

        assertNull(days["22/10/2026"]?.exitTime)
        assertFalse(days.containsKey("22/10/2026"))
    }

    @Test
    fun `metadados de saida nao alteram os minutos calculados`() {
        val day = WorkStatsCalculator.dayStats(
            listOf(receipt(entry = "08:00", exit = "17:00"))
        ).getValue("22/10/2026")

        assertEquals(540, day.minutes)
        assertEquals("17:00", day.exitTime)
    }

    @Test
    fun `data vazia fica no grupo de revisao`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(date = "", entry = "08:00", needsReview = true))
        )

        assertTrue(days.getValue("revisar").pending)
    }

    @Test
    fun `resumo do periodo calcula total e dias restantes`() {
        val settings = PayrollSettings(
            periodStart = LocalDate.of(2026, 10, 1),
            periodEnd = LocalDate.of(2026, 10, 31)
        )
        val receipts = listOf(
            receipt(date = "22/10/2026", entry = "08:00", exit = "17:00"),
            receipt(date = "21/10/2026", entry = "09:00", exit = "17:00")
        )

        val stats = WorkStatsCalculator.periodStats(
            receipts = receipts,
            settings = settings,
            today = LocalDate.of(2026, 10, 22)
        )

        assertEquals(1020, stats.totalMinutes)
        assertEquals(2, stats.daysWithRecords)
        assertEquals(9, stats.daysRemaining)
        assertEquals(0, stats.incompleteDays)
    }

    @Test
    fun `resumo ignora comprovante fora do periodo`() {
        val settings = PayrollSettings(
            periodStart = LocalDate.of(2026, 10, 1),
            periodEnd = LocalDate.of(2026, 10, 31)
        )
        val receipts = listOf(
            receipt(date = "30/09/2026", entry = "08:00", exit = "17:00"),
            receipt(date = "22/10/2026", entry = "08:00", exit = "17:00")
        )

        val stats = WorkStatsCalculator.periodStats(
            receipts = receipts,
            settings = settings,
            today = LocalDate.of(2026, 10, 22)
        )

        assertEquals(540, stats.totalMinutes)
    }

    @Test
    fun `conta dias uteis sem registro e saldo esperado`() {
        val settings = PayrollSettings(
            periodStart = LocalDate.of(2026, 10, 19),
            periodEnd = LocalDate.of(2026, 10, 31),
            expectedDailyMinutes = 8 * 60
        )
        val receipts = listOf(
            receipt(date = "21/10/2026", entry = "08:00", exit = "17:00"),
            receipt(date = "22/10/2026", entry = "09:00", exit = "17:00")
        )

        val stats = WorkStatsCalculator.periodStats(
            receipts = receipts,
            settings = settings,
            today = LocalDate.of(2026, 10, 22)
        )

        assertEquals(2, stats.missingWorkdays)
        assertEquals(1020 - (8 * 60 * 4), stats.expectedBalanceMinutes)
    }

    @Test
    fun `normaliza data e hora do OCR`() {
        assertEquals("22/10/2026", WorkStatsCalculator.normalizeWorkDate("Data: 22-10-2026"))
        assertEquals("10:20", WorkStatsCalculator.normalizeClockTime("Hora 10:20"))
        assertNull(WorkStatsCalculator.normalizeWorkDate("sem data"))
        assertNull(WorkStatsCalculator.normalizeClockTime("sem hora"))
    }

    @Test
    fun `formata minutos`() {
        assertEquals("0h", formatMinutes(0))
        assertEquals("45min", formatMinutes(45))
        assertEquals("8h", formatMinutes(480))
        assertEquals("8h05", formatMinutes(485))
    }

    @Test
    fun `dia consistente nao tem motivo de revisao`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(entry = "08:00", exit = "17:00"))
        )

        assertEquals(emptyList<DayIssue>(), days.getValue("22/10/2026").issues)
    }

    @Test
    fun `saida sem entrada nao gera motivo enquanto o par nao chega`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(date = "22/10/2026", exit = "06:57"))
        )

        assertEquals(emptyList<DayIssue>(), days.getValue("22/10/2026").issues)
    }

    @Test
    fun `entrada sem saida nao gera motivo enquanto o par nao chega`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(date = "22/10/2026", entry = "22:43"))
        )

        assertEquals(emptyList<DayIssue>(), days.getValue("22/10/2026").issues)
    }

    @Test
    fun `jornada acima de 16 horas informa o motivo`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(entry = "08:00", exit = "01:00"))
        )

        assertEquals(listOf(DayIssue.IMPLAUSIBLE_SHIFT), days.getValue("22/10/2026").issues)
    }

    @Test
    fun `horario sem tipo informa o motivo`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(workTime = "22:43"))
        )

        assertEquals(listOf(DayIssue.UNTYPED_PUNCH), days.getValue("22/10/2026").issues)
    }

    @Test
    fun `data desconhecida informa o motivo`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(date = "", entry = "08:00"))
        )

        assertEquals(listOf(DayIssue.UNKNOWN_DATE), days.getValue("revisar").issues)
    }

    @Test
    fun `comprovante marcado para revisao sem outro motivo`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(needsReview = true))
        )

        assertEquals(listOf(DayIssue.MARKED_FOR_REVIEW), days.getValue("22/10/2026").issues)
    }

    @Test
    fun `marcacao de revisao nao repete motivo de batida sozinha`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(receipt(entry = "08:00"), receipt(needsReview = true))
        )

        // A batida sozinha não é pendência; só o comprovante marcado pede revisão.
        assertEquals(
            listOf(DayIssue.MARKED_FOR_REVIEW),
            days.getValue("22/10/2026").issues
        )
    }

    @Test
    fun `motivos ficam em ordem de prioridade`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(date = "22/10/2026", entry = "08:00"),
                receipt(date = "22/10/2026", workTime = "12:00"),
                receipt(date = "22/10/2026", workTime = "22:43"),
                receipt(date = "22/10/2026", needsReview = true)
            )
        )

        assertEquals(
            listOf(DayIssue.UNTYPED_PUNCH, DayIssue.MARKED_FOR_REVIEW),
            days.getValue("22/10/2026").issues
        )
    }

    @Test
    fun `horario sem tipo fecha o dia quando so ha uma batida tipada`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(date = "22/10/2026", entry = "08:00"),
                receipt(date = "22/10/2026", workTime = "18:30")
            )
        )

        val day = days.getValue("22/10/2026")
        assertEquals(630, day.minutes)
        assertFalse(day.pending)
    }

    @Test
    fun `horario sem tipo antes da entrada continua pendente`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(date = "22/10/2026", entry = "08:00"),
                receipt(date = "22/10/2026", workTime = "07:00")
            )
        )

        val day = days.getValue("22/10/2026")
        assertEquals(0, day.minutes)
        assertEquals(listOf(DayIssue.UNTYPED_PUNCH), day.issues)
    }

    @Test
    fun `dois horarios sem tipo continuam pendentes`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(date = "22/10/2026", entry = "08:00"),
                receipt(date = "22/10/2026", workTime = "12:00"),
                receipt(date = "22/10/2026", workTime = "18:00")
            )
        )

        val day = days.getValue("22/10/2026")
        assertEquals(0, day.minutes)
        assertEquals(listOf(DayIssue.UNTYPED_PUNCH), day.issues)
    }

    @Test
    fun `entrada e saida no mesmo minuto nao viram jornada`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(date = "22/10/2026", entry = "08:00"),
                receipt(date = "22/10/2026", exit = "08:00")
            )
        )

        assertEquals(0, days.getValue("22/10/2026").minutes)
        assertEquals(listOf(DayIssue.IMPLAUSIBLE_SHIFT), days.getValue("22/10/2026").issues)
    }

    @Test
    fun `turno acima de 16 horas pendente nos dois dias com motivos distintos`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(date = "21/10/2026", entry = "08:00"),
                receipt(date = "22/10/2026", exit = "09:00")
            )
        )

        assertEquals(listOf(DayIssue.MISSING_EXIT), days.getValue("21/10/2026").issues)
        assertEquals(listOf(DayIssue.MISSING_ENTRY), days.getValue("22/10/2026").issues)
    }

    @Test
    fun `ocr com data e horario reconhecidos mantem data original e classifica batida`() {
        val resolved = WorkStatsCalculator.resolveOcrReceipt(
            recognizedText = "COMPROVANTE 21/10/2026 08:05",
            preferredPunch = PunchChoice.ENTRY,
            today = LocalDate.of(2026, 10, 22)
        )

        assertEquals("21/10/2026", resolved.workDate)
        assertEquals("08:05", resolved.workTime)
        assertEquals("08:05", resolved.entryTime)
        assertNull(resolved.exitTime)
        assertFalse(resolved.needsReview)
        assertFalse(resolved.usedTodayFallback)
    }

    @Test
    fun `ocr com horario mas sem data usa data de hoje automaticamente`() {
        val resolved = WorkStatsCalculator.resolveOcrReceipt(
            recognizedText = "HORA 17:12 REGISTRO",
            preferredPunch = PunchChoice.EXIT,
            today = LocalDate.of(2026, 10, 22),
            nowTime = LocalTime.of(17, 20)
        )

        assertEquals("22/10/2026", resolved.workDate)
        assertEquals("17:12", resolved.workTime)
        assertNull(resolved.entryTime)
        assertEquals("17:12", resolved.exitTime)
        assertFalse(resolved.needsReview)
        assertTrue(resolved.usedTodayFallback)
    }

    @Test
    fun `ocr com um horario sem data e sem escolha previa usa data de hoje mas pede revisao de tipo`() {
        val resolved = WorkStatsCalculator.resolveOcrReceipt(
            recognizedText = "BATIDA 08:00",
            preferredPunch = null,
            today = LocalDate.of(2026, 10, 22)
        )

        assertEquals("22/10/2026", resolved.workDate)
        assertEquals("08:00", resolved.workTime)
        assertNull(resolved.entryTime)
        assertNull(resolved.exitTime)
        assertTrue(resolved.needsReview)
        assertTrue(resolved.usedTodayFallback)
    }

    @Test
    fun `ocr sem data e sem horario mantem data vazia e pede revisao`() {
        val resolved = WorkStatsCalculator.resolveOcrReceipt(
            recognizedText = "PAPEL ILEGIVEL",
            preferredPunch = PunchChoice.ENTRY,
            today = LocalDate.of(2026, 10, 22)
        )

        assertEquals("", resolved.workDate)
        assertEquals("", resolved.workTime)
        assertNull(resolved.entryTime)
        assertNull(resolved.exitTime)
        assertTrue(resolved.needsReview)
        assertFalse(resolved.usedTodayFallback)
    }

    @Test
    fun `ocr com data com ruidos termicos e prefixo DATA extrai data correta`() {
        val text = "NSR: 000199170 DATA: 25/11/2026 HORA: 22:41 AD: 05"
        val resolved = WorkStatsCalculator.resolveOcrReceipt(
            recognizedText = text,
            preferredPunch = PunchChoice.ENTRY,
            today = LocalDate.of(2026, 11, 26)
        )

        assertEquals("25/11/2026", resolved.workDate)
        assertEquals("22:41", resolved.entryTime)
        assertFalse(resolved.needsReview)
        assertFalse(resolved.usedTodayFallback)
    }

    @Test
    fun `ocr recupera horario quando HORA e separador quebram de linha`() {
        val resolved = WorkStatsCalculator.resolveOcrReceipt(
            recognizedText = "DATA: 07/12/2026\nHORA\n:06:56",
            preferredPunch = PunchChoice.EXIT,
            today = LocalDate.of(2026, 12, 7)
        )

        assertEquals("07/12/2026", resolved.workDate)
        assertEquals("06:56", resolved.exitTime)
        assertFalse(resolved.needsReview)
    }

    @Test
    fun `ocr pede revisao quando data do cupom difere da captura por mais de um dia`() {
        val resolved = WorkStatsCalculator.resolveOcrReceipt(
            recognizedText = "DATA: 02/12/2026 HORA: 08:00",
            preferredPunch = PunchChoice.ENTRY,
            today = LocalDate.of(2026, 12, 7)
        )

        assertEquals("02/12/2026", resolved.workDate)
        assertTrue(resolved.needsReview)
        assertTrue(resolved.dateNeedsConfirmation)
    }

    @Test
    fun `ocr com ano curto de 2 digitos normaliza para 4 digitos`() {
        val text = "COMPROVANTE DATA 25/11/26 22:41"
        val resolved = WorkStatsCalculator.resolveOcrReceipt(
            recognizedText = text,
            preferredPunch = PunchChoice.ENTRY,
            today = LocalDate.of(2026, 11, 26)
        )

        assertEquals("25/11/2026", resolved.workDate)
        assertEquals("22:41", resolved.entryTime)
        assertFalse(resolved.needsReview)
        assertFalse(resolved.usedTodayFallback)
    }

    @Test
    fun `ocr sem data e horario noturno lido pela manha exige revisao para nao assumir hoje silenciosamente`() {
        val text = "REGISTRO HORA 22:41"
        val resolved = WorkStatsCalculator.resolveOcrReceipt(
            recognizedText = text,
            preferredPunch = PunchChoice.ENTRY,
            today = LocalDate.of(2026, 11, 26),
            nowTime = java.time.LocalTime.of(8, 18)
        )

        assertEquals("26/11/2026", resolved.workDate)
        assertEquals("22:41", resolved.entryTime)
        assertTrue(resolved.needsReview)
        assertTrue(resolved.usedTodayFallback)
    }

    @Test
    fun `ocr recupera cupom termico com ruido de letras em DATA e quebra de linha em HORA`() {
        val text = "NSR:000201206 D4TA: O8/12/2O26 H0RA\n:ZZ:4Z AD:R07W"
        val resolved = WorkStatsCalculator.resolveOcrReceipt(
            recognizedText = text,
            preferredPunch = PunchChoice.ENTRY,
            today = LocalDate.of(2026, 12, 9)
        )

        assertEquals("08/12/2026", resolved.workDate)
        assertEquals("22:42", resolved.entryTime)
        assertFalse(resolved.needsReview)
        assertFalse(resolved.usedTodayFallback)
    }

    @Test
    fun `ocr com habito noturno nao classifica batida da manha como entrada automaticamente`() {
        val resolved = WorkStatsCalculator.resolveOcrReceipt(
            recognizedText = "DATA: 09/12/2026 HORA\n:06:58",
            preferredPunch = PunchChoice.ENTRY,
            today = LocalDate.of(2026, 12, 9),
            nowTime = LocalTime.of(8, 15),
            isNightHabit = true
        )

        assertEquals("09/12/2026", resolved.workDate)
        assertEquals("06:58", resolved.workTime)
        assertNull(resolved.entryTime)
        assertNull(resolved.exitTime)
        assertTrue(resolved.needsReview)
    }

    @Test
    fun `horario sem tipo na manha seguinte fecha turno noturno com entrada aberta do dia anterior`() {
        val days = WorkStatsCalculator.dayStats(
            listOf(
                receipt(date = "08/12/2026", entry = "22:42"),
                receipt(date = "09/12/2026", workTime = "06:58", needsReview = true)
            )
        )

        assertEquals(496, days.getValue("08/12/2026").minutes)
        assertFalse(days.getValue("08/12/2026").pending)
        assertFalse(days.getValue("09/12/2026").pending)
        assertEquals("06:58", days.getValue("08/12/2026").exitTime)
        assertTrue(days.getValue("08/12/2026").exitCrossesMidnight)
    }

    @Test
    fun `resumo do periodo conta pendencias estruturais do dia da mesma forma que receiptsNeedingReview`() {
        val settings = PayrollSettings(
            periodStart = LocalDate.of(2026, 11, 5),
            periodEnd = LocalDate.of(2026, 12, 5)
        )
        val receipts = listOf(
            receipt(date = "02/12/2026", entry = "08:00"),
            receipt(date = "03/12/2026", exit = "09:00")
        )

        val stats = WorkStatsCalculator.periodStats(
            receipts = receipts,
            settings = settings,
            today = LocalDate.of(2026, 12, 9)
        )

        assertEquals(2, WorkStatsCalculator.receiptsNeedingReview(receipts).size)
        assertEquals(2, stats.pendingReceipts)
    }

    @Test
    fun `normalizeWorkDate reconhece DATA colada com HORA e ruidos termicos`() {
        assertEquals("14/12/2026", WorkStatsCalculator.normalizeWorkDate("NSR:000202369DATA:14/12/2026HORA:21:47"))
        assertEquals("14/12/2026", WorkStatsCalculator.normalizeWorkDate("OATA;14,12,2026"))
        assertEquals("14/12/2026", WorkStatsCalculator.normalizeWorkDate("DATA:\ni4/12/2026"))
    }

    @Test
    fun `periodStats conta dia de saida noturna como completo para fechar total de dias`() {
        val receipts = listOf(
            receipt(1, "14/12/2026", entry = "21:47"),
            receipt(2, "15/12/2026", exit = "07:01")
        )
        val settings = PayrollSettings(
            customStartDate = "01/12/2026",
            customEndDate = "31/12/2026"
        )
        val stats = WorkStatsCalculator.periodStats(receipts, settings, today = java.time.LocalDate.of(2026, 12, 16))

        assertEquals(2, stats.daysWithRecords)
        assertEquals(2, stats.completeDays)
        assertEquals(0, stats.incompleteDays)
    }
}
