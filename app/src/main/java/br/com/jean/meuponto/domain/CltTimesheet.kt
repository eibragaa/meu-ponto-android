package br.com.jean.meuponto.domain

import br.com.jean.meuponto.data.Receipt
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Linha diária consolidada para o Espelho de Conferência CLT.
 */
data class CltDayRow(
    val date: LocalDate,
    val dateText: String,
    val punches: List<String>,
    val grossMinutes: Int,
    val breakDeductedMinutes: Int,
    val netMinutes: Int,
    val overtimeMinutes: Int,
    val shortfallMinutes: Int,
    val nightClockMinutes: Int,
    val nightReductionMinutes: Int,
    val note: String
)

/**
 * Resumo CLT do período: horas líquidas, extras, faltas/atrasos e adicional noturno (52m30s).
 */
data class CltPeriodSummary(
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    val rows: List<CltDayRow>,
    val daysWithWork: Int,
    val totalNetMinutes: Int,
    val totalOvertimeMinutes: Int,
    val totalShortfallMinutes: Int,
    val totalNightClockMinutes: Int,
    val totalNightReductionMinutes: Int
)

/**
 * Motor puro de conferência CLT para o espelho de ponto e Insights.
 *
 * Regras implementadas:
 * - Intervalo intrajornada pré-assinalado: quando `autoBreakMinutes > 0` e o dia tem 1 turno
 *   contínuo (2 batidas) com duração bruta acima de 6h (`360 min`), desconta o intervalo configurado.
 * - Tolerância diária (Art. 58 §1º CLT): variações dentro de `dailyToleranceMinutes` em relação à
 *   jornada esperada (`expectedDailyMinutes`) não geram hora extra nem atraso.
 * - Adicional noturno urbano (`22:00` às `05:00`) + prorrogação após `05:00` (Súmula 60 TST,
 *   quando `nightExtensionAfter5am = true` e o turno teve ao menos 2h na janela noturna).
 * - Hora noturna reduzida (`52min30s`): cada 52,5 min reais equivalem a 60 min fictos (+1/7).
 */
object CltTimesheetCalculator {
    private const val MINUTES_PER_DAY = 24 * 60
    private const val NIGHT_START_MIN = 22 * 60
    private const val NIGHT_END_MIN = 5 * 60
    private const val AUTO_BREAK_THRESHOLD_MIN = 6 * 60
    private const val NIGHT_EXTENSION_MIN_OVERLAP = 2 * 60

    private val dayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu")

    fun buildPeriodSummary(
        receipts: List<Receipt>,
        settings: PayrollSettings,
        today: LocalDate = LocalDate.now()
    ): CltPeriodSummary {
        val start = settings.effectiveStart(today)
        val end = settings.effectiveEnd(today)
        val validRange = !end.isBefore(start)
        val allDays = WorkStatsCalculator.dayStats(receipts)
        val journeysByDate = WorkStatsCalculator.journeys(receipts)

        val rows = mutableListOf<CltDayRow>()
        if (validRange) {
            var cursor = start
            while (!cursor.isAfter(end)) {
                val dateKey = cursor.format(dayFormatter)
                val stats = allDays[dateKey]
                val dayJourneys = journeysByDate[dateKey].orEmpty()
                rows.add(buildDayRow(cursor, dateKey, stats, dayJourneys, settings))
                cursor = cursor.plusDays(1)
            }
        }

        return CltPeriodSummary(
            periodStart = start,
            periodEnd = end,
            rows = rows,
            daysWithWork = rows.count { it.netMinutes > 0 },
            totalNetMinutes = rows.sumOf { it.netMinutes },
            totalOvertimeMinutes = rows.sumOf { it.overtimeMinutes },
            totalShortfallMinutes = rows.sumOf { it.shortfallMinutes },
            totalNightClockMinutes = rows.sumOf { it.nightClockMinutes },
            totalNightReductionMinutes = rows.sumOf { it.nightReductionMinutes }
        )
    }

    private fun buildDayRow(
        date: LocalDate,
        dateKey: String,
        stats: WorkDayStats?,
        dayJourneys: List<Journey>,
        settings: PayrollSettings
    ): CltDayRow {
        val punches = mutableListOf<String>()
        var rawNightMinutes = 0

        dayJourneys.forEach { journey ->
            journey.entryTime?.let { punches.add(it) }
            journey.exitTime?.let { punches.add(it) }
            if (journey.entryTime != null && journey.exitTime != null && journey.minutes > 0) {
                rawNightMinutes += calculateShiftNightMinutes(
                    entry = journey.entryTime,
                    exit = journey.exitTime,
                    extendAfter5am = settings.nightExtensionAfter5am
                )
            }
        }

        val grossMinutes = stats?.minutes ?: 0
        val singleContinuousShift = dayJourneys.count { it.minutes > 0 } == 1
        val breakDeducted = if (
            settings.autoBreakMinutes > 0 &&
            singleContinuousShift &&
            grossMinutes > AUTO_BREAK_THRESHOLD_MIN
        ) {
            settings.autoBreakMinutes.coerceAtMost(grossMinutes)
        } else {
            0
        }
        val netMinutes = (grossMinutes - breakDeducted).coerceAtLeast(0)

        val nightClockMinutes = if (rawNightMinutes > 0 && breakDeducted > 0) {
            (rawNightMinutes - breakDeducted).coerceAtLeast(0)
        } else {
            rawNightMinutes
        }
        val nightReductionMinutes = calculateNightReductionBonus(nightClockMinutes)

        val expected = settings.expectedDailyMinutes
        val tolerance = settings.dailyToleranceMinutes.coerceAtLeast(0)
        var overtime = 0
        var shortfall = 0
        if (expected != null && expected > 0 && netMinutes > 0) {
            val delta = netMinutes - expected
            if (delta > tolerance) {
                overtime = delta - tolerance
            } else if (delta < -tolerance) {
                shortfall = -delta - tolerance
            }
        }

        val note = when {
            stats?.occurrences?.isNotEmpty() == true ->
                stats.occurrences.joinToString(", ") { occurrenceLabel(it) }
            stats?.pending == true ->
                stats.issues.firstOrNull()?.let(::dayIssueLabel) ?: "Revisar"
            date in settings.daysOff ->
                "Dia livre"
            netMinutes > 0 && breakDeducted > 0 ->
                "Int. -${formatMinutes(breakDeducted)}"
            netMinutes > 0 ->
                "Normal"
            else ->
                ""
        }

        return CltDayRow(
            date = date,
            dateText = dateKey,
            punches = punches,
            grossMinutes = grossMinutes,
            breakDeductedMinutes = breakDeducted,
            netMinutes = netMinutes,
            overtimeMinutes = overtime,
            shortfallMinutes = shortfall,
            nightClockMinutes = nightClockMinutes,
            nightReductionMinutes = nightReductionMinutes,
            note = note
        )
    }

    /**
     * Calcula quantos minutos reais de uma jornada caem na janela noturna CLT (`22:00`–`05:00`),
     * incluindo prorrogação após `05:00` quando [extendAfter5am] estiver ativo e o turno tiver
     * ao menos 2h na janela noturna.
     */
    internal fun calculateShiftNightMinutes(
        entry: String,
        exit: String,
        extendAfter5am: Boolean = true
    ): Int {
        val entryTime = WorkStatsCalculator.parseClockTime(entry) ?: return 0
        val exitTime = WorkStatsCalculator.parseClockTime(exit) ?: return 0
        val startMin = entryTime.hour * 60 + entryTime.minute
        var endMin = exitTime.hour * 60 + exitTime.minute
        if (endMin <= startMin) endMin += MINUTES_PER_DAY
        val duration = endMin - startMin
        if (duration !in 1..WorkStatsCalculator.MAX_SHIFT_MINUTES) return 0

        // Janelas noturnas possíveis no eixo [0, 48h): [00:00..05:00], [22:00..29:00], [46:00..48:00]
        val windows = listOf(
            0 to NIGHT_END_MIN,
            NIGHT_START_MIN to (MINUTES_PER_DAY + NIGHT_END_MIN),
            (MINUTES_PER_DAY + NIGHT_START_MIN) to (2 * MINUTES_PER_DAY)
        )
        val baseNight = windows.sumOf { (wStart, wEnd) ->
            (minOf(endMin, wEnd) - maxOf(startMin, wStart)).coerceAtLeast(0)
        }

        if (!extendAfter5am || baseNight < NIGHT_EXTENSION_MIN_OVERLAP) {
            return baseNight
        }

        // Prorrogação após 05:00 (Súmula 60 TST): se o turno atravessou 05:00 vindo da noite
        val fiveAmFirst = NIGHT_END_MIN
        val fiveAmNext = MINUTES_PER_DAY + NIGHT_END_MIN
        val extension = when {
            startMin < fiveAmNext && endMin > fiveAmNext -> endMin - fiveAmNext
            startMin < fiveAmFirst && endMin > fiveAmFirst -> endMin - fiveAmFirst
            else -> 0
        }
        return (baseNight + extension).coerceAtMost(duration)
    }

    /**
     * Ganho de tempo da hora noturna reduzida CLT (52min30s -> 60min), em minutos.
     * Fórmula exata: `nightClockMinutes * (7.5 / 52.5)` = `nightClockMinutes / 7.0`.
     */
    internal fun calculateNightReductionBonus(nightClockMinutes: Int): Int {
        if (nightClockMinutes <= 0) return 0
        return (nightClockMinutes / 7.0).roundToInt()
    }
}
