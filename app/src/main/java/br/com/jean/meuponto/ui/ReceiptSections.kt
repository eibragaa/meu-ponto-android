package br.com.jean.meuponto.ui

import br.com.jean.meuponto.data.Receipt
import br.com.jean.meuponto.domain.DayIssue
import br.com.jean.meuponto.domain.DayPunchStatus
import br.com.jean.meuponto.domain.dayPunchStatusFromJourneys
import br.com.jean.meuponto.domain.DayOccurrence
import br.com.jean.meuponto.domain.Journey
import br.com.jean.meuponto.domain.REVIEW_DATE_KEY
import br.com.jean.meuponto.domain.WorkDayStats

/**
 * Agrupamento da lista de comprovantes em meses, dias e grupos de filtro.
 */

internal const val FILTER_ALL = "all"
internal const val GROUP_MODE_MONTH = "month"

internal data class FilterOption(val key: String, val label: String)

internal val filters = listOf(
    FilterOption(FILTER_ALL, "Todos"),
    FilterOption("today", "Hoje"),
    FilterOption("time", "Com horário"),
    FilterOption("review", "Revisar")
)

internal val groupModes = listOf(
    FilterOption(GROUP_MODE_MONTH, "Mês"),
    FilterOption("day", "Dia"),
    FilterOption("week", "Semana"),
    FilterOption("none", "Lista")
)

/**
 * Estado de expansão da visão "Mês" ao focar um dia específico (ex.: vindo do calendário de Insights).
 *
 * [expandedMonths] contém apenas o mês do dia selecionado (`yyyy-MM`), e [collapsedDays] contém
 * todas as chaves de dia presentes nos comprovantes exceto [targetDate], mantendo só o dia alvo aberto.
 */
internal data class MonthFocusState(
    val expandedMonths: Set<String>,
    val collapsedDays: Set<String>
)

/**
 * Calcula quais meses ficam expandidos e quais dias ficam recolhidos ao focar [targetDate] (`dd/MM/yyyy`).
 */
internal fun focusDayInMonthView(targetDate: String, receipts: List<Receipt>): MonthFocusState {
    val allDayKeys = receipts.map { it.workDate.ifBlank { REVIEW_DATE_KEY } }.toSet()
    return MonthFocusState(
        expandedMonths = setOf(monthKey(targetDate)),
        collapsedDays = allDayKeys - targetDate
    )
}

internal data class ReceiptGroup(val title: String, val receipts: List<Receipt>)

/** Jornada pronta para a lista: a [Journey] e os comprovantes que ela junta, na ordem entrada -> saída. */
internal data class JourneyItem(val journey: Journey, val receipts: List<Receipt>)

internal data class DaySection(
    val key: String,
    val title: String,
    /** Jornadas que começam neste dia. Vazio no dia que só tem a saída de um turno noturno. */
    val journeys: List<JourneyItem>,
    val minutes: Int,
    val receiptCount: Int,
    val issues: List<DayIssue>,
    val occurrences: List<DayOccurrence> = emptyList(),
    /** Dia da entrada do turno cuja saída cai neste dia. A UI avisa quando [journeys] está vazio. */
    val shiftStartDay: String? = null,
    /** Comprovantes de saída de turno noturno neste dia, para exibição quando o dia de entrada está fora do filtro. */
    val carryReceipts: List<Receipt> = emptyList(),
    /** Status de completude de batidas, para o badge da lista. */
    val punchStatus: DayPunchStatus = DayPunchStatus.COMPLETE
) {
    val pending: Boolean get() = issues.isNotEmpty()
}

internal data class MonthSection(
    val key: String,
    val title: String,
    val days: List<DaySection>,
    val receiptCount: Int,
    val minutes: Int
)

/**
 * Converte a lista plana de comprovantes em seções mês -> dia -> jornada para a lista da tela inicial.
 *
 * [journeysByDay] deve vir de `WorkStatsCalculator.journeys` sobre os mesmos [receipts]. Como cada
 * comprovante está em exatamente uma jornada, nenhum comprovante some da lista. Quem fica no dia da
 * saída de um turno noturno aparece com o dia sem jornada própria e recebe [DaySection.shiftStartDay].
 *
 * Ordenação: o grupo de data desconhecida ([REVIEW_DATE_KEY]) vem primeiro, para o usuário ver o
 * que precisa corrigir; o resto em ordem decrescente (mais recente no topo).
 */
internal fun nightShiftStartByExitId(journeysByDay: Map<String, List<Journey>>): Map<Long, String> =
    journeysByDay.flatMap { (day, journeys) ->
        journeys.filter { it.crossesMidnight }.mapNotNull { journey -> journey.exitReceiptId?.let { it to day } }
    }.toMap()

internal fun buildMonthSections(
    receipts: List<Receipt>,
    dayStats: Map<String, WorkDayStats>,
    journeysByDay: Map<String, List<Journey>>
): List<MonthSection> {
    val receiptsById = receipts.associateBy { it.id }
    val shiftStartByExitId = nightShiftStartByExitId(journeysByDay)
    return receipts
        .groupBy { monthKey(it.workDate) }
        .map { (key, items) ->
            val days = items
                .groupBy { it.workDate.ifBlank { REVIEW_DATE_KEY } }
                .map { (dayKey, dayReceipts) ->
                    val dayStat = dayStats[dayKey]
                    val dayJourneys = journeysByDay[dayKey].orEmpty()
                    val startDay = dayReceipts.firstNotNullOfOrNull { shiftStartByExitId[it.id] }
                    DaySection(
                        key = dayKey,
                        title = dayTitle(dayKey),
                        journeys = dayJourneys.map { journey ->
                            JourneyItem(journey, journey.receiptIds.mapNotNull { receiptsById[it] })
                        },
                        shiftStartDay = startDay,
                        carryReceipts = if (dayJourneys.isEmpty() && startDay != null) {
                            dayReceipts.filter { shiftStartByExitId[it.id] != null }
                        } else {
                            emptyList()
                        },
                        minutes = dayStat?.minutes ?: 0,
                        receiptCount = dayStat?.receiptCount ?: dayReceipts.size,
                        issues = dayStat?.issues
                            ?: if (dayReceipts.any { it.needsReview }) {
                                listOf(DayIssue.MARKED_FOR_REVIEW)
                            } else {
                                emptyList()
                            },
                        occurrences = dayStat?.occurrences.orEmpty(),
                        punchStatus = dayPunchStatusFromJourneys(dayJourneys, dayReceipts)
                    )
                }
                .sortedWith(
                    compareBy<DaySection> { if (it.key == REVIEW_DATE_KEY) 0 else 1 }
                        .thenByDescending { it.key }
                )
            MonthSection(
                key = key,
                title = monthTitle(key),
                days = days,
                receiptCount = items.size,
                minutes = days.sumOf { it.minutes }
            )
        }
        .sortedWith(
            compareBy<MonthSection> { if (it.key == REVIEW_DATE_KEY) 0 else 1 }
                .thenByDescending { it.key }
        )
}

/**
 * Agrupa comprovantes por dia, semana ou lista única, conforme o modo escolhido em "Organizar".
 *
 * `mode` é texto porque vem direto dos chips da UI; qualquer valor desconhecido cai em lista única.
 */
internal fun groupReceipts(receipts: List<Receipt>, mode: String): List<ReceiptGroup> {
    if (mode == "none") return listOf(ReceiptGroup("", receipts))
    return receipts.groupBy { receipt ->
        when (mode) {
            "day" -> receipt.workDate.ifBlank { "Data pendente" }
            "week" -> weekLabel(receipt.workDate)
            else -> ""
        }
    }.map { (title, items) -> ReceiptGroup(title, items) }
}
