package br.com.jean.meuponto.domain

import br.com.jean.meuponto.data.Receipt
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

enum class TodayShiftState {
    NO_RECORD,       // Nenhuma batida registrada hoje
    IN_PROGRESS,     // Em turno agora (entrada aberta)
    ON_BREAK,        // Em intervalo/almoço (saída intermediária registrada, meta diária ainda não cumprida)
    COMPLETED        // Jornada finalizada (todas as batidas fechadas e meta cumprida ou fim do dia)
}

data class TodayShiftStatus(
    val state: TodayShiftState,
    val entryTime: String? = null,
    val exitTime: String? = null,
    val minutesWorked: Int = 0,
    val estimatedExitTime: String? = null,
    val rawEntryTime: LocalTime? = null,
    val breakStartTime: String? = null,
    val suggestedReturnTime: String? = null,
    val remainingMinutesNeeded: Int = 0,
    val isNightShift: Boolean = false,
    val nightShiftStartDay: String? = null,
    val hasMissingEntry: Boolean = false,
    val hasPendingReview: Boolean = false
)

/** Janela máxima (em minutos) após a última saída para considerar o usuário em intervalo (4 horas). */
private const val MAX_BREAK_WINDOW_MINUTES = 240L

/** Intervalo padrão de descanso/almoço assumido pela legislação (60 minutos). */
private const val DEFAULT_BREAK_MINUTES = 60L

/** Margem de tolerância em minutos para considerar a jornada do dia cumprida (15 minutos). */
private const val SHIFT_COMPLETION_TOLERANCE_MINUTES = 15

fun calculateTodayShiftStatus(
    receipts: List<Receipt>,
    now: LocalDateTime = LocalDateTime.now(),
    expectedDailyMinutes: Int = 480
): TodayShiftStatus {
    if (receipts.isEmpty()) {
        return TodayShiftStatus(state = TodayShiftState.NO_RECORD)
    }

    val pairing = PunchPairing.pair(receipts)
    val todayDate = now.toLocalDate()
    val todayKey = todayDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))

    // Verifica se há um turno em aberto (entrada sem saída dentro de MAX_SHIFT_MINUTES)
    val openShift = pairing.shifts.firstOrNull { shift ->
        if (shift.occurrence != null || shift.entry == null || shift.exit != null) {
            false
        } else {
            val entryDate = WorkStatsCalculator.parseWorkDate(shift.entry.receipt.workDate)
            if (entryDate == null) false
            else {
                val entryAt = entryDate.atTime(shift.entry.time)
                val elapsed = Duration.between(entryAt, now).toMinutes()
                elapsed in 0L..WorkStatsCalculator.MAX_SHIFT_MINUTES.toLong()
            }
        }
    }

    val clockFmt = DateTimeFormatter.ofPattern("HH:mm")

    if (openShift != null) {
        val entryDate = WorkStatsCalculator.parseWorkDate(openShift.entry!!.receipt.workDate) ?: todayDate
        val entryAt = entryDate.atTime(openShift.entry.time)
        val elapsedMinutes = Duration.between(entryAt, now).toMinutes().coerceAtLeast(0).toInt()
        val isNightShift = entryDate.isBefore(todayDate)

        // Soma minutos de turnos já concluídos hoje (ex: turno da manhã)
        val completedMinutesToday = pairing.shifts
            .filter { it.key == todayKey && it != openShift && it.minutes > 0 }
            .sumOf { it.minutes }

        val remainingMinutesNeeded = (expectedDailyMinutes - completedMinutesToday).coerceAtLeast(0)
        val estimatedExit = openShift.entry.time.plusMinutes(remainingMinutesNeeded.toLong())

        return TodayShiftStatus(
            state = TodayShiftState.IN_PROGRESS,
            entryTime = openShift.entry.time.format(clockFmt),
            minutesWorked = completedMinutesToday + elapsedMinutes,
            estimatedExitTime = estimatedExit.format(clockFmt),
            rawEntryTime = openShift.entry.time,
            remainingMinutesNeeded = remainingMinutesNeeded,
            isNightShift = isNightShift
        )
    }

    // Se não há turno aberto, verifica se há turnos concluídos hoje
    val todayCompletedShifts = pairing.shifts.filter {
        it.key == todayKey && it.occurrence == null && (it.entry != null || it.exit != null)
    }
    if (todayCompletedShifts.isNotEmpty()) {
        val firstEntry = todayCompletedShifts.mapNotNull { it.entry?.time }.minOrNull()
        val lastExit = todayCompletedShifts.mapNotNull { it.exit?.time }.maxOrNull()
        val totalMinutes = todayCompletedShifts.sumOf { it.minutes }

        if (firstEntry == null && lastExit != null) {
            return TodayShiftStatus(
                state = TodayShiftState.COMPLETED,
                exitTime = lastExit.format(clockFmt),
                minutesWorked = 0,
                hasMissingEntry = true
            )
        }

        // Se cumpriu a meta do dia ou se passou muito tempo da última saída (mais de 4h), considera finalizado
        val lastExitDate = todayDate
        val lastExitAt = lastExit?.let { lastExitDate.atTime(it) }
        val minutesSinceLastExit = lastExitAt?.let { Duration.between(it, now).toMinutes() } ?: Long.MAX_VALUE

        val isGoalMet = totalMinutes >= (expectedDailyMinutes - SHIFT_COMPLETION_TOLERANCE_MINUTES)
        val isLongAfterExit = minutesSinceLastExit > MAX_BREAK_WINDOW_MINUTES

        if (!isGoalMet && !isLongAfterExit && lastExit != null && firstEntry != null) {
            // Em intervalo/almoço: o usuário saiu, mas ainda faltam horas para a meta do dia
            val remainingNeeded = (expectedDailyMinutes - totalMinutes).coerceAtLeast(0)
            val suggestedReturn = lastExit.plusMinutes(DEFAULT_BREAK_MINUTES)
            val estimatedExit = suggestedReturn.plusMinutes(remainingNeeded.toLong())

            return TodayShiftStatus(
                state = TodayShiftState.ON_BREAK,
                entryTime = firstEntry.format(clockFmt),
                exitTime = lastExit.format(clockFmt),
                minutesWorked = totalMinutes,
                estimatedExitTime = estimatedExit.format(clockFmt),
                rawEntryTime = firstEntry,
                breakStartTime = lastExit.format(clockFmt),
                suggestedReturnTime = suggestedReturn.format(clockFmt),
                remainingMinutesNeeded = remainingNeeded
            )
        }

        return TodayShiftStatus(
            state = TodayShiftState.COMPLETED,
            entryTime = firstEntry?.format(clockFmt),
            exitTime = lastExit?.format(clockFmt),
            minutesWorked = totalMinutes,
            rawEntryTime = firstEntry,
            remainingMinutesNeeded = 0
        )
    }

    // Verifica se um turno noturno iniciado em dia anterior foi encerrado hoje
    val nightShiftEndedToday = pairing.shifts.lastOrNull { shift ->
        shift.occurrence == null &&
            shift.entry != null &&
            shift.exit?.receipt?.workDate?.trim() == todayKey &&
            shift.key != todayKey
    }
    if (nightShiftEndedToday != null) {
        return TodayShiftStatus(
            state = TodayShiftState.COMPLETED,
            entryTime = nightShiftEndedToday.entry?.time?.format(clockFmt),
            exitTime = nightShiftEndedToday.exit?.time?.format(clockFmt),
            minutesWorked = nightShiftEndedToday.minutes,
            rawEntryTime = nightShiftEndedToday.entry?.time,
            isNightShift = true,
            nightShiftStartDay = nightShiftEndedToday.key
        )
    }

    val todayHasPendingReceipt = receipts.any {
        it.workDate.trim() == todayKey &&
            it.entryTime == null &&
            it.exitTime == null &&
            (it.needsReview || it.unclassifiedTime.isNotBlank())
    }
    return TodayShiftStatus(
        state = TodayShiftState.NO_RECORD,
        hasPendingReview = todayHasPendingReceipt
    )
}
