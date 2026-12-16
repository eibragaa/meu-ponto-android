package br.com.jean.meuponto.domain

import br.com.jean.meuponto.data.Receipt
import java.time.LocalDate

/** Quantidade padrão de dias recentes exibidos no bloco de breve histórico da Home. */
const val RECENT_HISTORY_DEFAULT_LIMIT = 3

/** Resumo compacto de um dia para exibição no breve histórico da Home. */
data class RecentHistoryItem(
    /** Chave da data no formato `dd/MM/yyyy`. */
    val dayKey: String,
    /** Primeira entrada registrada no dia (`HH:mm`), ou `null` quando não há entrada. */
    val entryTime: String?,
    /** Última saída registrada no dia (`HH:mm`), ou `null` quando não há saída. */
    val exitTime: String?,
    /** Total de minutos trabalhados creditados ao dia. */
    val minutes: Int,
    /** Indica se alguma jornada do dia cruza meia-noite ou se o dia carrega saída de turno noturno. */
    val isNightShift: Boolean,
    /** Indica se há pendência (batida sem par, revisão pendente ou sem tipo) no dia. */
    val hasPending: Boolean,
    /** Rótulo de ocorrência (ex.: folga, atestado) quando o dia possui ocorrência sem horas. */
    val occurrenceLabel: String? = null,
    /** Quando o dia contém apenas a saída de um turno iniciado na véspera, guarda a data de início (`dd/MM/yyyy`). */
    val carryFromDay: String? = null,
    /** Horário extraído pelo OCR quando o comprovante ainda aguarda definição de entrada ou saída. */
    val unclassifiedTime: String? = null
)

/** Resumo do breve histórico exibido na Home limpa. */
data class RecentHistorySummary(
    val items: List<RecentHistoryItem>,
    /** Total de comprovantes que exigem revisão ou classificação, segundo [WorkStatsCalculator.receiptsNeedingReview]. */
    val pendingCount: Int,
    /** Quantidade total de dias com data válida no histórico completo. */
    val totalDaysCount: Int
)

/**
 * Monta o recorte do breve histórico da Home sem duplicar regras de pareamento ou revisão.
 *
 * Regras:
 * - Pendências usam a mesma fonte única de [WorkStatsCalculator.receiptsNeedingReview].
 * - Os dias listados são ordenados por data real decrescente (mais recente primeiro), limitados a [limit].
 * - Dias que contêm apenas a saída pós-meia-noite de um turno iniciado na véspera preservam [RecentHistoryItem.carryFromDay].
 */
fun buildRecentHistory(
    receipts: List<Receipt>,
    dayStats: Map<String, WorkDayStats>,
    journeysByDay: Map<String, List<Journey>>,
    limit: Int = RECENT_HISTORY_DEFAULT_LIMIT
): RecentHistorySummary {
    val pendingCount = WorkStatsCalculator.receiptsNeedingReview(receipts).size
    if (receipts.isEmpty() || limit <= 0) {
        return RecentHistorySummary(items = emptyList(), pendingCount = pendingCount, totalDaysCount = 0)
    }

    val shiftStartByExitId: Map<Long, String> = journeysByDay.flatMap { (day, journeys) ->
        journeys.filter { it.crossesMidnight }.mapNotNull { journey -> journey.exitReceiptId?.let { it to day } }
    }.toMap()

    val receiptsByValidDay: List<Pair<String, Pair<LocalDate, List<Receipt>>>> = receipts
        .groupBy { it.workDate.trim() }
        .mapNotNull { (dayKey, dayReceipts) ->
            val parsed = WorkStatsCalculator.parseWorkDate(dayKey) ?: return@mapNotNull null
            dayKey to (parsed to dayReceipts)
        }
        .sortedByDescending { it.second.first }

    val items = receiptsByValidDay.take(limit).map { (dayKey, pair) ->
        val dayReceipts = pair.second
        val journeys = journeysByDay[dayKey].orEmpty()
        val stat = dayStats[dayKey]
        val carryFromDay = if (journeys.isEmpty()) {
            dayReceipts.firstNotNullOfOrNull { shiftStartByExitId[it.id] }
        } else {
            null
        }
        val entryTime = journeys.firstNotNullOfOrNull { it.entryTime }
        val exitTime = journeys.lastOrNull { it.exitTime != null }?.exitTime
        val unclassifiedTime = dayReceipts.firstOrNull {
            it.entryTime == null && it.exitTime == null && it.unclassifiedTime.isNotBlank()
        }?.unclassifiedTime
        val occurrences = stat?.occurrences.orEmpty()
        val occurrenceLabel = occurrences.takeIf { it.isNotEmpty() }?.let(::dayOccurrenceSummary)
        val hasPending = stat?.issues?.isNotEmpty() == true || dayReceipts.any { it.needsReview }

        RecentHistoryItem(
            dayKey = dayKey,
            entryTime = entryTime,
            exitTime = exitTime,
            minutes = stat?.minutes ?: 0,
            isNightShift = journeys.any { it.crossesMidnight } || carryFromDay != null,
            hasPending = hasPending,
            occurrenceLabel = occurrenceLabel,
            carryFromDay = carryFromDay,
            unclassifiedTime = unclassifiedTime
        )
    }

    return RecentHistorySummary(
        items = items,
        pendingCount = pendingCount,
        totalDaysCount = receiptsByValidDay.size
    )
}
