package br.com.jean.meuponto.domain

import br.com.jean.meuponto.data.Receipt
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Motivo pelo qual um dia precisa de revisão.
 *
 * A ordem das constantes é a ordem de exibição no cabeçalho do dia: motivos que impedem o cálculo
 * vêm antes dos que apenas pedem conferência.
 */
enum class DayIssue {
    /** A data do comprovante não foi reconhecida (vazia ou fora do formato `dd/MM/yyyy`). */
    UNKNOWN_DATE,

    /** Entrada e saída no mesmo comprovante resultam em jornada inválida (0 min ou acima de 16h). */
    IMPLAUSIBLE_SHIFT,

    /** O comprovante tem um horário solto, sem indicar se é entrada ou saída. */
    UNTYPED_PUNCH,

    /** Há uma entrada que não encontrou saída dentro do teto de 16h — batida de saída esquecida. */
    MISSING_EXIT,

    /** Há uma saída que não encontrou entrada dentro do teto de 16h — batida de entrada esquecida. */
    MISSING_ENTRY,

    /** O comprovante foi marcado para revisão ([Receipt.needsReview]), sem motivo mais específico. */
    MARKED_FOR_REVIEW
}

data class WorkDayStats(
    val date: String,
    val minutes: Int,
    val receiptCount: Int,
    /** Motivos distintos, na ordem de [DayIssue]; vazio quando o dia está consistente. */
    val issues: List<DayIssue>,
    /** Ocorrências resolvidas no dia (esquecimento, falta, folga, atestado), sem repetição. */
    val occurrences: List<DayOccurrence> = emptyList(),
    /** Horário da saída da última jornada pareada e creditada a este dia, ou `null` quando indisponível. */
    val exitTime: String? = null,
    /** `true` quando [exitTime] pertence ao dia seguinte ao da entrada. */
    val exitCrossesMidnight: Boolean = false
) {
    /** Um dia está pendente quando existe pelo menos um motivo em [issues]. */
    val pending: Boolean get() = issues.isNotEmpty()
}

data class PeriodStats(
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    val totalMinutes: Int,
    val daysWithRecords: Int,
    val averageMinutes: Int,
    val pendingReceipts: Int,
    val incompleteDays: Int,
    val completeDays: Int,
    val missingWorkdays: Int,
    val daysRemaining: Int,
    val projectedMinutes: Int,
    val previousTotalMinutes: Int?,
    val expectedBalanceMinutes: Int?,
    val days: Map<String, WorkDayStats>
)

/**
 * Resultado consolidado de um comprovante lido pelo OCR.
 *
 * [usedTodayFallback] indica quando a data não foi encontrada na imagem e foi assumida como
 * o dia corrente para evitar bloqueio na revisão.
 */
data class ResolvedOcrReceipt(
    val workDate: String,
    val workTime: String,
    val entryTime: String?,
    val exitTime: String?,
    val needsReview: Boolean,
    val usedTodayFallback: Boolean,
    val dateNeedsConfirmation: Boolean = false
)

/**
 * Chave usada no lugar da data quando o OCR não identificou a data do comprovante.
 * Mantida como texto porque é a chave de agrupamento usada na UI e no banco.
 */
const val REVIEW_DATE_KEY = "revisar"

/**
 * Regras de jornada do app: pareamento de batidas, horas por dia e resumo do período.
 *
 * Regra central (ver [PunchPairing]): entrada e saída podem vir em comprovantes diferentes, inclusive
 * em dias diferentes (turno noturno). O pareamento é cronológico e uma entrada só é pareada com a
 * primeira saída posterior dentro de [MAX_SHIFT_MINUTES].
 *
 * Datas e horários chegam como texto ("dd/MM/yyyy" e "HH:mm") do OCR ou do banco; a normalização e
 * a validação acontecem aqui, para que a UI só receba dados já validados.
 */
object WorkStatsCalculator {
    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT)
    private val explicitDatePattern =
        Regex("(?i)(?<![A-Za-z])[DO0][A4][T7][A4][:.;,\\s-]*([0-9OolIiDQ|ZzSsGB]{2})\\s*[./|\\\\,;\\s-]+\\s*([0-9OolIiDQ|ZzSsGB]{2})\\s*[./|\\\\,;\\s-]+\\s*([0-9OolIiDQ|ZzSsGB]{2}|[0-9OolIiDQ|ZzSsGB]{4})(?![0-9])")
    private val generalDatePattern =
        Regex("(?<![0-9A-Za-z])([0-9OolIiDQ|ZzSsGB]{2})\\s*[./|\\\\,;-]\\s*([0-9OolIiDQ|ZzSsGB]{2})\\s*[./|\\\\,;-]\\s*([0-9OolIiDQ|ZzSsGB]{2}|[0-9OolIiDQ|ZzSsGB]{4})(?![0-9])")
    private val explicitHourPattern =
        Regex("(?i)\\bH[O0Q]R[A4]\\s*[:.;]?\\s*[:.;]?\\s*([0-2OolIDQ|Zz][0-9OolIDQ|ZzSsGB])\\s*[:.;]\\s*([0-5OolIDQ|ZzSs][0-9OolIDQ|ZzSsGB])\\b")
    private val timePattern = Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b")
    private val looseTimePattern =
        Regex("(?<![0-9A-Za-z])([0-2OolIDQ|Zz][0-9OolIDQ|ZzSsGB]|[0-9])\\s*[:;.]\\s*([0-5OolIDQ|ZzSs][0-9OolIDQ|ZzSsGB])(?![0-9A-Za-z])")

    private fun fixThermalDigits(raw: String): String = raw
        .replace('O', '0')
        .replace('o', '0')
        .replace('D', '0')
        .replace('Q', '0')
        .replace('I', '1')
        .replace('l', '1')
        .replace('i', '1')
        .replace('|', '1')
        .replace('Z', '2')
        .replace('z', '2')
        .replace('S', '5')
        .replace('s', '5')
        .replace('G', '6')
        .replace('B', '8')

    fun normalizeWorkDate(value: String): String? {
        fun MatchResult.toValidDate(): String? {
            val day = fixThermalDigits(groupValues[1])
            val month = fixThermalDigits(groupValues[2])
            var year = fixThermalDigits(groupValues[3])
            if (year.length == 2) {
                year = "20$year"
            }
            val normalized = "$day/$month/$year"
            return normalized.takeIf { parseWorkDate(it) != null }
        }
        return explicitDatePattern.findAll(value).firstNotNullOfOrNull { it.toValidDate() }
            ?: generalDatePattern.findAll(value).firstNotNullOfOrNull { it.toValidDate() }
    }

    internal fun extractClockTimes(recognizedText: String): List<String> {
        // Cupons térmicos costumam quebrar o campo após HORA e deixar o separador antes do valor.
        val normalizedText = recognizedText
            .replace(Regex("(?i)\\bH[O0Q]R[A4]\\s*[:.;]?\\s*\\r?\\n\\s*[:.;]\\s*"), "HORA ")
            .replace(Regex("(?i)\\bH[O0Q]R[A4]\\s*\\r?\\n\\s*"), "HORA ")
        val explicit = explicitHourPattern.findAll(normalizedText)
            .mapNotNull { match ->
                val h = fixThermalDigits(match.groupValues[1]).toIntOrNull()
                val m = fixThermalDigits(match.groupValues[2]).toIntOrNull()
                if (h != null && m != null && h in 0..23 && m in 0..59) {
                    "%02d:%02d".format(h, m)
                } else {
                    null
                }
            }
            .toList()
        if (explicit.isNotEmpty()) return explicit

        val strict = timePattern.findAll(normalizedText)
            .mapNotNull { normalizeClockTime(it.value) }
            .toList()
        if (strict.isNotEmpty()) return strict

        return looseTimePattern.findAll(normalizedText)
            .mapNotNull { match ->
                val h = fixThermalDigits(match.groupValues[1]).toIntOrNull()
                val m = fixThermalDigits(match.groupValues[2]).toIntOrNull()
                if (h != null && m != null && h in 0..23 && m in 0..59) {
                    "%02d:%02d".format(h, m)
                } else {
                    null
                }
            }
            .toList()
    }

    fun normalizeClockTime(value: String): String? {
        val match = timePattern.find(value) ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        return "%02d:%02d".format(hour, minute)
    }

    fun parseWorkDate(value: String): LocalDate? =
        runCatching { LocalDate.parse(value.trim(), dateFormatter) }.getOrNull()

    fun parseClockTime(value: String?): LocalTime? {
        val normalized = value?.let(::normalizeClockTime) ?: return null
        return runCatching { LocalTime.parse(normalized, timeFormatter) }.getOrNull()
    }

    /**
     * Duração em minutos entre dois horários do **mesmo** comprovante.
     *
     * Saída menor que entrada significa turno que cruzou a meia-noite (soma um dia). Aplica o mesmo
     * teto de [MAX_SHIFT_MINUTES] usado no pareamento entre comprovantes: acima disso o dado é
     * tratado como erro de digitação/OCR e a duração fica indefinida, em vez de inflar as horas.
     */
    fun durationMinutes(entry: String?, exit: String?): Int? {
        val entryTime = parseClockTime(entry) ?: return null
        val exitTime = parseClockTime(exit) ?: return null
        val minutes = Duration.between(entryTime, exitTime).toMinutes().toInt()
            .let { if (it < 0) it + MINUTES_PER_DAY else it }
        return minutes.takeIf { it in 1..MAX_SHIFT_MINUTES }
    }

    fun durationMinutes(receipt: Receipt): Int? =
        durationMinutes(receipt.entryTime, receipt.exitTime)

    /**
     * Horas por dia considerando todos os comprovantes recebidos.
     *
     * Duas origens de minutos, sem sobreposição:
     * 1. comprovante com entrada e saída no mesmo registro -> [durationMinutes];
     * 2. comprovante com apenas uma das batidas -> pareamento cronológico em [PunchPairing], que
     *    credita a duração no dia da *entrada* (turno noturno conta no dia em que começou).
     *
     * O dia fica com [WorkDayStats.pending] quando há pelo menos um [DayIssue]: jornada implausível,
     * batida sem tipo, batida esquecida (sem par dentro do teto de 16h), comprovante marcado para
     * revisão ([Receipt.needsReview]) ou data desconhecida ([REVIEW_DATE_KEY]). O motivo fica em
     * [WorkDayStats.issues] para a UI explicar o "Revisar". Uma batida só já classificada (só entrada
     * ou só saída) **não** é pendência: o par pode chegar depois, em outro comprovante.
     *
     * Minutos e pendências vêm do mesmo passe de [PunchPairing.pair] que alimenta [journeys]: a UI
     * nunca mostra horas de um cálculo e jornadas de outro.
     */
    fun dayStats(receipts: List<Receipt>): Map<String, WorkDayStats> {
        val paired = PunchPairing.pair(receipts)
        return receipts.groupBy { it.workDate.ifBlank { REVIEW_DATE_KEY } }.mapValues { (date, dayReceipts) ->
            val issues = paired.issuesByDate[date].orEmpty().sorted()
            val hasOccurrence = dayReceipts.any { it.occurrence != null }
            val hasIncompleteShift = paired.shifts.any {
                it.key == date && it.occurrence == null && it.minutes == 0 && it.issues.isEmpty() &&
                    (it.entry != null || it.exit != null)
            }
            val lastExit = paired.lastExitByDate[date]
                ?.takeUnless { issues.isNotEmpty() || hasOccurrence || hasIncompleteShift }
            WorkDayStats(
                date = date,
                minutes = paired.minutesByDate[date] ?: 0,
                receiptCount = dayReceipts.size,
                issues = issues,
                // Comprovante com ocorrência não soma horas nem gera motivo; a ocorrência aparece no dia.
                occurrences = dayReceipts.mapNotNull { it.occurrence }.distinct().sorted(),
                exitTime = lastExit?.time,
                exitCrossesMidnight = lastExit?.crossesMidnight == true
            )
        }
    }

    /**
     * Comprovantes da aba/filtro "Revisar": os marcados para revisão e todos os comprovantes de dias
     * pendentes. A batida que falta pode estar em outro comprovante do mesmo dia, então o dia inteiro
     * aparece para o usuário ver o contexto.
     */
    fun receiptsNeedingReview(receipts: List<Receipt>): List<Receipt> {
        val pendingDays = dayStats(receipts).filterValues { it.pending }.keys
        return receipts.filter { receipt ->
            (receipt.needsReview && receipt.occurrence == null) ||
                receipt.workDate.ifBlank { REVIEW_DATE_KEY } in pendingDays
        }
    }

    /** Resultado da leitura de horários feita pelo OCR. */
    data class OcrPunches(val workTime: String, val entry: String?, val exit: String?)

    /**
     * Interpreta os horários lidos pelo OCR **sem presumir a ordem**:
     * - um horário só não diz se é entrada ou saída: fica sem tipo, para o usuário escolher;
     * - dois ou mais: o primeiro vira entrada e o segundo saída. Se a leitura veio invertida, a folha
     *   de edição tem o botão "Inverter"; a jornada invertida também aparece como pendente.
     */
    fun ocrPunches(times: List<String>): OcrPunches = when (times.size) {
        0 -> OcrPunches(workTime = "", entry = null, exit = null)
        1 -> OcrPunches(workTime = times[0], entry = null, exit = null)
        else -> OcrPunches(workTime = times[0], entry = times[0], exit = times[1])
    }

    /**
     * Resolve data, horários e necessidade de revisão a partir do texto lido pelo OCR.
     *
     * Quando o OCR encontra pelo menos um horário válido mas não reconhece a data no comprovante,
     * preenche automaticamente com a data de [today] (`dd/MM/yyyy`) para não bloquear o registro
     * em 3 cliques. Se nem data nem horário forem lidos, a data permanece vazia para revisão.
     */
    fun resolveOcrReceipt(
        recognizedText: String,
        preferredPunch: PunchChoice? = null,
        today: LocalDate = LocalDate.now(),
        nowTime: LocalTime = LocalTime.now(),
        isNightHabit: Boolean = false
    ): ResolvedOcrReceipt {
        val recognizedDate = normalizeWorkDate(recognizedText)
        val dateNeedsConfirmation = recognizedDate?.let { parsed ->
            parseWorkDate(parsed)?.let { kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(today, it)) > 1 } ?: false
        } ?: false
        val times = extractClockTimes(recognizedText)
        val punches = ocrPunches(times)
        var entry = punches.entry
        var exit = punches.exit
        val morningExitConflict = times.size == 1 &&
            preferredPunch == PunchChoice.ENTRY &&
            isNightHabit &&
            (parseClockTime(times[0])?.hour?.let { it in 0..10 } == true)
        if (times.size == 1 && preferredPunch != null && !morningExitConflict) {
            when (preferredPunch) {
                PunchChoice.ENTRY -> entry = times[0]
                PunchChoice.EXIT -> exit = times[0]
                else -> Unit
            }
        }
        val usedTodayFallback = recognizedDate == null && times.isNotEmpty()
        val effectiveDate = recognizedDate ?: if (usedTodayFallback) today.format(dateFormatter) else ""
        val hasTypedPunch = times.size >= 2 ||
            (times.size == 1 && !morningExitConflict && (preferredPunch == PunchChoice.ENTRY || preferredPunch == PunchChoice.EXIT))

        // Se a data dependeu do fallback de hoje mas o horário lido destoa da jornada em curso
        // (ex.: batida noturna >= 20h lida durante a manhã, ou defasagem superior a 4h),
        // exige revisão para não persistir data errada no turno noturno.
        val fallbackNeedsConfirmation = usedTodayFallback && times.isNotEmpty() && run {
            val punchTime = parseClockTime(entry ?: exit ?: times[0])
            if (punchTime == null) {
                true
            } else {
                val diffHours = Math.abs(java.time.Duration.between(punchTime, nowTime).toHours())
                diffHours >= 4 || (punchTime.hour >= 20 && nowTime.hour < 12)
            }
        }

        val needsReview = effectiveDate.isBlank() || !hasTypedPunch || fallbackNeedsConfirmation || dateNeedsConfirmation
        return ResolvedOcrReceipt(
            workDate = effectiveDate,
            workTime = punches.workTime,
            entryTime = entry,
            exitTime = exit,
            needsReview = needsReview,
            usedTodayFallback = usedTodayFallback,
            dateNeedsConfirmation = dateNeedsConfirmation
        )
    }

    fun periodStats(
        receipts: List<Receipt>,
        settings: PayrollSettings,
        today: LocalDate = LocalDate.now()
    ): PeriodStats {
        val start = settings.effectiveStart(today)
        val end = settings.effectiveEnd(today)
        val validRange = !end.isBefore(start)
        val allDays = dayStats(receipts)
        val periodDays = if (validRange) {
            allDays.filterKeys { key ->
                parseWorkDate(key)?.let { !it.isBefore(start) && !it.isAfter(end) } == true
            }
        } else {
            emptyMap()
        }

        val totalMinutes = periodDays.values.sumOf { it.minutes }
        val daysWithRecords = periodDays.values.count { it.receiptCount > 0 }
        val incompleteDays = periodDays.values.count { it.pending }
        val completeDays = periodDays.values.count { !it.pending && it.receiptCount > 0 }
        val pendingReceipts = receiptsNeedingReview(receipts).count { receipt ->
            receipt.workDate.isBlank() ||
                (validRange && parseWorkDate(receipt.workDate)?.let { !it.isBefore(start) && !it.isAfter(end) } == true)
        }
        val averageMinutes = if (daysWithRecords > 0) totalMinutes / daysWithRecords else 0

        val elapsedEnd = when {
            !validRange -> start.minusDays(1)
            today.isBefore(start) -> start.minusDays(1)
            else -> minOf(today, end)
        }
        val elapsedWorkdays = countWorkdays(start, elapsedEnd, settings.daysOff)
        val missingWorkdays = countMissingWorkdays(start, elapsedEnd, periodDays, settings.daysOff)
        val expectedBalance = settings.expectedDailyMinutes?.let { daily ->
            totalMinutes - (daily * elapsedWorkdays)
        }

        val daysRemaining = if (validRange && !today.isAfter(end)) {
            ChronoUnit.DAYS.between(today, end).toInt().coerceAtLeast(0)
        } else {
            0
        }
        val remainingWorkdays = if (validRange) {
            countWorkdays(maxOf(today.plusDays(1), start), end, settings.daysOff)
        } else {
            0
        }
        val projectedMinutes = totalMinutes + (averageMinutes * remainingWorkdays)

        val previousTotal = if (validRange) {
            val length = ChronoUnit.DAYS.between(start, end) + 1
            val previousStart = start.minusDays(length)
            val previousEnd = start.minusDays(1)
            val previousDays = allDays.filterKeys { key ->
                parseWorkDate(key)?.let { !it.isBefore(previousStart) && !it.isAfter(previousEnd) } == true
            }
            previousDays.values.takeIf { days -> days.any { it.receiptCount > 0 } }?.sumOf { it.minutes }
        } else {
            null
        }

        return PeriodStats(
            periodStart = start,
            periodEnd = end,
            totalMinutes = totalMinutes,
            daysWithRecords = daysWithRecords,
            averageMinutes = averageMinutes,
            pendingReceipts = pendingReceipts,
            incompleteDays = incompleteDays,
            completeDays = completeDays,
            missingWorkdays = missingWorkdays,
            daysRemaining = daysRemaining,
            projectedMinutes = projectedMinutes,
            previousTotalMinutes = previousTotal,
            expectedBalanceMinutes = expectedBalance,
            days = periodDays
        )
    }

    fun isWorkday(date: LocalDate, daysOff: Set<LocalDate>): Boolean {
        if (date in daysOff) return false
        return date.dayOfWeek != DayOfWeek.SATURDAY && date.dayOfWeek != DayOfWeek.SUNDAY
    }

    private fun countWorkdays(start: LocalDate, end: LocalDate, daysOff: Set<LocalDate>): Int {
        if (end.isBefore(start)) return 0
        var count = 0
        var cursor = start
        while (!cursor.isAfter(end)) {
            if (isWorkday(cursor, daysOff)) count++
            cursor = cursor.plusDays(1)
        }
        return count
    }

    private fun countMissingWorkdays(
        start: LocalDate,
        end: LocalDate,
        days: Map<String, WorkDayStats>,
        daysOff: Set<LocalDate>
    ): Int {
        if (end.isBefore(start)) return 0
        val formatter = DateTimeFormatter.ofPattern("dd/MM/uuuu")
        var count = 0
        var cursor = start
        while (!cursor.isAfter(end)) {
            if (isWorkday(cursor, daysOff)) {
                val key = cursor.format(formatter)
                if ((days[key]?.receiptCount ?: 0) == 0) count++
            }
            cursor = cursor.plusDays(1)
        }
        return count
    }

    /** Teto de uma jornada plausível: acima disso o pareamento é recusado e o dia fica pendente. */
    internal const val MAX_SHIFT_MINUTES = 16 * 60

    private const val MINUTES_PER_DAY = 24 * 60
}

fun formatMinutes(minutes: Int): String {
    if (minutes <= 0) return "0h"
    if (minutes < 60) return "${minutes}min"
    val hours = minutes / 60
    val remainder = minutes % 60
    return if (remainder == 0) "${hours}h" else "${hours}h${remainder.toString().padStart(2, '0')}"
}

fun formatSignedMinutes(minutes: Int): String {
    val prefix = if (minutes >= 0) "+" else "-"
    return prefix + formatMinutes(abs(minutes))
}
