package br.com.jean.meuponto.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.jean.meuponto.domain.PeriodStats
import br.com.jean.meuponto.domain.WorkDayStats
import br.com.jean.meuponto.domain.WorkStatsCalculator
import br.com.jean.meuponto.domain.dayIssueSummary
import br.com.jean.meuponto.domain.dayOccurrenceSummary
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val calendarDateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val calendarMonthTitleFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("pt-BR"))

/** Cabeçalho da grade do mês, domingo primeiro (calendário brasileiro). */
private val weekdayHeaders = listOf("D", "S", "T", "Q", "Q", "S", "S")

/** Colunas da grade do mês: uma por dia da semana. */
private const val DAYS_PER_WEEK = 7

/** Porcentagem da referência a partir da qual um dia sai de [HeatLevel.LOW] e vai a [HeatLevel.MEDIUM]. */
private const val HEAT_MEDIUM_PERCENT = 50

/** Duração de uma volta completa do relógio nos dias incompletos, em milissegundos. */
internal const val CLOCK_ROTATION_DURATION_MS = 2_000

/** Ângulo de uma volta completa do relógio animado, em graus. */
internal const val FULL_ROTATION_DEGREES = 360f

/** Transparência aplicada a dias fora do período sem comprovante registrado. */
private const val MUTED_DAY_ALPHA = 0.35f

/**
 * Nível de preenchimento de um dia na grade do mês ("Mapa do mês").
 *
 * - [NONE]: sem horas (sem registro, dia só com ocorrência ou zerado);
 * - [LOW]: houve horas, mas menos da metade da referência, ou não há referência (ver [dayHeatLevel]);
 * - [MEDIUM]: de metade da referência até antes dela;
 * - [FULL]: na referência ou acima.
 */
enum class HeatLevel { NONE, LOW, MEDIUM, FULL }

/**
 * Converte os minutos trabalhados no dia em um [HeatLevel].
 *
 * [targetMinutes] é a referência diária. A tela passa a meta da escala quando existe; senão passa a
 * média do período ([PeriodStats.averageMinutes]). Regras:
 * - `minutes <= 0` -> [HeatLevel.NONE], com ou sem referência;
 * - `targetMinutes == null` (e também `<= 0`, tratado da mesma forma): não há como graduar. Qualquer dia
 *   com horas fica em [HeatLevel.LOW], mostrando só que houve registro, sem afirmar que a meta foi batida;
 * - com referência positiva: `minutes >= target` -> [HeatLevel.FULL]; `minutes >= 50%` do target ->
 *   [HeatLevel.MEDIUM]; abaixo disso -> [HeatLevel.LOW].
 */
internal fun dayHeatLevel(minutes: Int, targetMinutes: Int?): HeatLevel {
    if (minutes <= 0) return HeatLevel.NONE
    val target = targetMinutes?.takeIf { it > 0 } ?: return HeatLevel.LOW
    return when {
        minutes >= target -> HeatLevel.FULL
        minutes * 100 >= target * HEAT_MEDIUM_PERCENT -> HeatLevel.MEDIUM
        else -> HeatLevel.LOW
    }
}

/**
 * Retorna os meses tocados pelo intervalo inclusivo [start]..[end], em ordem cronológica.
 *
 * A lista é vazia quando o intervalo é inválido. A regra fica aqui, junto da formatação da grade,
 * para que a tela não tenha de inferir quantos calendários precisa exibir.
 */
internal fun monthsInPeriod(start: LocalDate, end: LocalDate): List<YearMonth> {
    if (end.isBefore(start)) return emptyList()
    val lastMonth = YearMonth.from(end)
    val months = buildList {
        var current = YearMonth.from(start)
        while (!current.isAfter(lastMonth)) {
            add(current)
            current = current.plusMonths(1)
        }
    }
    return months
}

/** Estado visual derivado do resumo do dia; não depende de animação nem de Compose. */
internal enum class DayVisualState { NONE, COMPLETE, INCOMPLETE }

/**
 * Decide se uma célula mostra estado completo, pendência ou nada.
 * Dias só com saída, ocorrência ou sem horas não ganham relógio: falta contexto de jornada.
 */
internal fun dayVisualState(day: WorkDayStats?, inPeriod: Boolean): DayVisualState {
    if (!inPeriod || day == null || day.occurrences.isNotEmpty()) return DayVisualState.NONE
    if (day.issues.isEmpty() && day.exitTime != null) return DayVisualState.COMPLETE
    return if (day.issues.isNotEmpty() || day.minutes > 0) {
        DayVisualState.INCOMPLETE
    } else {
        DayVisualState.NONE
    }
}

/** Progresso inicial/final da animação de entrada; movimento reduzido começa no estado final. */
internal fun initialDayAnimationProgress(reduceMotion: Boolean): Float = if (reduceMotion) 1f else 0f

/** Indica se o ícone de relógio de um dia incompleto deve girar continuamente. */
internal fun shouldAnimateClock(state: DayVisualState, reduceMotion: Boolean): Boolean =
    state == DayVisualState.INCOMPLETE && !reduceMotion

/** Mês inicial do calendário compacto: hoje quando pertence ao período, senão o último mês. */
internal fun initialCompactMonth(start: LocalDate, end: LocalDate, today: LocalDate): YearMonth {
    if (end.isBefore(start)) return YearMonth.from(end)
    return if (!today.isBefore(start) && !today.isAfter(end)) YearMonth.from(today)
    else YearMonth.from(end)
}

/**
 * Meses navegáveis no calendário: cobre todos os meses do período ativo e recua até o
 * mês mais antigo com comprovante salvo (ou avança até o mais recente), em ordem cronológica.
 */
internal fun availableCalendarMonths(
    periodStart: LocalDate,
    periodEnd: LocalDate,
    recordedDateKeys: Collection<String>
): List<YearMonth> {
    val periodMonths = monthsInPeriod(periodStart, periodEnd)
    if (periodMonths.isEmpty()) return emptyList()

    val recordedMonths = recordedDateKeys.mapNotNull { key ->
        WorkStatsCalculator.parseWorkDate(key)?.let(YearMonth::from)
    }
    val firstMonth = recordedMonths.minOrNull()?.takeIf { it.isBefore(periodMonths.first()) }
        ?: periodMonths.first()
    val lastMonth = recordedMonths.maxOrNull()?.takeIf { it.isAfter(periodMonths.last()) }
        ?: periodMonths.last()

    return monthsInPeriod(firstMonth.atDay(1), lastMonth.atDay(1))
}

/** Informa se [month] pertence aos meses tocados pelo período de folha atual. */
internal fun isMonthInPeriod(month: YearMonth, periodStart: LocalDate, periodEnd: LocalDate): Boolean {
    if (periodEnd.isBefore(periodStart)) return false
    return !month.isBefore(YearMonth.from(periodStart)) && !month.isAfter(YearMonth.from(periodEnd))
}

/** Avança ou recua um mês dentro de [availableMonths], respeitando início e fim da lista. */
internal fun stepCalendarMonth(
    current: YearMonth,
    availableMonths: List<YearMonth>,
    delta: Int
): YearMonth {
    if (availableMonths.isEmpty()) return current
    val currentIndex = availableMonths.indexOf(current).takeIf { it >= 0 } ?: when {
        current.isBefore(availableMonths.first()) -> 0
        else -> availableMonths.lastIndex
    }
    return availableMonths[(currentIndex + delta).coerceIn(0, availableMonths.lastIndex)]
}

/** Avança ou recua um mês, mantendo a seleção dentro dos meses tocados pelo período. */
internal fun stepCompactMonth(
    current: YearMonth,
    start: LocalDate,
    end: LocalDate,
    delta: Int
): YearMonth = stepCalendarMonth(current, monthsInPeriod(start, end), delta)

/** Semanas de um mês com domingo na primeira coluna; células vazias são `null`. */
internal fun monthWeeks(month: YearMonth): List<List<LocalDate?>> {
    // DayOfWeek.value vai de 1 (segunda) a 7 (domingo); módulo 7 deixa o domingo na coluna 0.
    val leadingBlanks = month.atDay(1).dayOfWeek.value % DAYS_PER_WEEK
    val monthDays: List<LocalDate?> = List(leadingBlanks) { null } +
        (1..month.lengthOfMonth()).map { month.atDay(it) }
    val trailingBlanks = (DAYS_PER_WEEK - monthDays.size % DAYS_PER_WEEK) % DAYS_PER_WEEK
    return (monthDays + List(trailingBlanks) { null }).chunked(DAYS_PER_WEEK)
}

/** Calendário mensal compacto único com navegação por meses retroativos e relógio animado nos dias incompletos. */
@Composable
fun CompactMonthCalendar(
    month: YearMonth,
    months: List<YearMonth>,
    stats: PeriodStats,
    allDays: Map<String, WorkDayStats>,
    expectedDailyMinutes: Int?,
    periodStart: LocalDate,
    periodEnd: LocalDate,
    reduceMotion: Boolean,
    onSelectDay: (String) -> Unit,
    onMonthChange: (YearMonth) -> Unit,
    modifier: Modifier = Modifier
) {
    val periodMonths = remember(periodStart, periodEnd) { monthsInPeriod(periodStart, periodEnd) }
    val index = months.indexOf(month).takeIf { it >= 0 } ?: months.lastIndex.coerceAtLeast(0)
    val inActivePeriodMonth = isMonthInPeriod(month, periodStart, periodEnd)
    val target = expectedDailyMinutes ?: stats.averageMinutes
    val weeks = remember(month) { monthWeeks(month) }
    val hasIncompleteInMonth = remember(weeks, allDays, periodStart, periodEnd) {
        weeks.flatten().filterNotNull().any { date ->
            val day = allDays[calendarDateFormatter.format(date)]
            val inPeriod = !date.isBefore(periodStart) && !date.isAfter(periodEnd)
            dayVisualState(day, inPeriod || day != null) == DayVisualState.INCOMPLETE
        }
    }
    val clockRotation = if (hasIncompleteInMonth && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "incompleteClock")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = FULL_ROTATION_DEGREES,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = CLOCK_ROTATION_DURATION_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "incompleteClockRotation"
        )
        angle
    } else {
        0f
    }
    val colors = MaterialTheme.colorScheme

    Surface(
        color = colors.surfaceVariant.copy(alpha = 0.55f),
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    enabled = index > 0,
                    onClick = { onMonthChange(stepCalendarMonth(month, months, -1)) },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = "Mês anterior")
                }
                Text(
                    month.format(calendarMonthTitleFormatter).replaceFirstChar { it.uppercaseChar() },
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurfaceVariant
                )
                IconButton(
                    enabled = index < months.lastIndex,
                    onClick = { onMonthChange(stepCalendarMonth(month, months, 1)) },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Próximo mês")
                }
            }
            if (months.size > 1) {
                val subtitle = when {
                    !inActivePeriodMonth ->
                        "Histórico (fora do período atual) · ${index + 1} de ${months.size}"
                    months.size == periodMonths.size ->
                        "Meses do período: " + periodMonths.joinToString(" · ") {
                            it.format(calendarMonthTitleFormatter).replaceFirstChar { first -> first.uppercaseChar() }
                        }
                    else ->
                        "Período atual · ${index + 1} de ${months.size} meses disponíveis"
                }
                Text(
                    text = subtitle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Navegação de meses: $subtitle"
                        },
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                weekdayHeaders.forEach { header ->
                    Text(
                        header,
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
            weeks.forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    week.forEach { date ->
                        if (date == null) {
                            Spacer(Modifier.weight(1f).height(38.dp))
                        } else {
                            CompactHeatDayCell(
                                date = date,
                                day = allDays[calendarDateFormatter.format(date)],
                                inPeriod = !date.isBefore(periodStart) && !date.isAfter(periodEnd),
                                target = target,
                                reduceMotion = reduceMotion,
                                clockRotation = clockRotation,
                                modifier = Modifier.weight(1f),
                                onSelectDay = onSelectDay
                            )
                        }
                    }
                }
            }
            Text(
                "Toque em um dia para ver os comprovantes. Relógio: dia incompleto · Ponto cinza: ocorrência.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompactHeatDayCell(
    date: LocalDate,
    day: WorkDayStats?,
    inPeriod: Boolean,
    target: Int?,
    reduceMotion: Boolean,
    clockRotation: Float,
    modifier: Modifier,
    onSelectDay: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val hasRecord = day != null
    val isInteractive = inPeriod || hasRecord
    val state = dayVisualState(day, isInteractive)
    val minutes = day?.minutes ?: 0
    val level = if (isInteractive) dayHeatLevel(minutes, target) else HeatLevel.NONE
    val fill = when (level) {
        HeatLevel.FULL -> colors.primary
        HeatLevel.MEDIUM -> colors.primary.copy(alpha = 0.55f)
        HeatLevel.LOW -> colors.primary.copy(alpha = 0.22f)
        HeatLevel.NONE -> if (inPeriod) colors.surface else Color.Transparent
    }
    val textColor = when {
        level == HeatLevel.FULL -> colors.onPrimary
        isInteractive -> colors.onSurface
        else -> colors.onSurface.copy(alpha = MUTED_DAY_ALPHA)
    }
    val dateText = calendarDateFormatter.format(date)
    val description = buildList {
        add(dateText)
        when (state) {
            DayVisualState.COMPLETE -> add("saída ${day?.exitTime}")
            DayVisualState.INCOMPLETE -> add(
                "pendência${day?.issues?.takeIf { it.isNotEmpty() }?.let { ": ${dayIssueSummary(it)}" } ?: ""}"
            )
            DayVisualState.NONE -> add(
                when {
                    day != null && day.occurrences.isNotEmpty() -> dayOccurrenceSummary(day.occurrences)
                    inPeriod -> "sem registro"
                    else -> "fora do período"
                }
            )
        }
        if (!inPeriod && hasRecord) add("mês anterior")
        if (day?.exitCrossesMidnight == true) add("dia seguinte")
    }.joinToString(", ")

    Box(
        modifier = modifier
            .height(38.dp)
            .clickable(enabled = isInteractive) { onSelectDay(dateText) }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(fill),
            contentAlignment = Alignment.Center
        ) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = textColor
            )
        }
        if (state == DayVisualState.INCOMPLETE) {
            val iconRotation = if (shouldAnimateClock(state, reduceMotion)) clockRotation else 0f
            Icon(
                Icons.Outlined.Schedule,
                contentDescription = null,
                tint = colors.onSurface.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(2.dp)
                    .size(11.dp)
                    .rotate(iconRotation)
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(colors.error)
            )
        }
        if (day != null && day.occurrences.isNotEmpty()) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 1.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(colors.onSurfaceVariant)
            )
        }
    }
}
