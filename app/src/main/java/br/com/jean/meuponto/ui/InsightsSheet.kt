package br.com.jean.meuponto.ui

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.jean.meuponto.R
import br.com.jean.meuponto.domain.CltPeriodSummary
import br.com.jean.meuponto.domain.PeriodStats
import br.com.jean.meuponto.domain.WorkDayStats
import br.com.jean.meuponto.domain.formatMinutes
import br.com.jean.meuponto.domain.formatSignedMinutes
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val insightDateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/** Duração da animação de entrada da folha de Insights, em milissegundos. */
private const val SHEET_ENTER_DURATION_MS = 200

/**
 * Resumo do período de folha: grade do mês, total, média, pendências, projeção e comparação com o período anterior.
 *
 * Recebe [PeriodStats] já calculado — a tela não recalcula nada e não acessa o banco. Quando o
 * período é inválido, `stats.days` vem vazio e a folha mostra só o aviso, sem números enganosos.
 *
 * [onSelectDay] recebe a data `dd/MM/yyyy` do dia tocado na grade. [expectedDailyMinutes] é a meta
 * diária usada na escala de cor da grade; quando `null`, a grade usa [PeriodStats.averageMinutes] como
 * referência. Os dois parâmetros têm valor padrão, então quem não os passa (ex.: `MainActivity`) não muda.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsSheet(
    stats: PeriodStats,
    allDays: Map<String, WorkDayStats> = stats.days,
    onSelectDay: (String) -> Unit = {},
    expectedDailyMinutes: Int? = null,
    cltSummary: CltPeriodSummary? = null,
    onOpenReminder: (() -> Unit)? = null,
    onExportTimesheet: (() -> Unit)? = null,
    onExportCsv: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val reduceMotion = remember { !ValueAnimator.areAnimatorsEnabled() }
    val sheetEnter = if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(animationSpec = tween(durationMillis = SHEET_ENTER_DURATION_MS)) +
            slideInVertically(
                animationSpec = tween(durationMillis = SHEET_ENTER_DURATION_MS, easing = FastOutSlowInEasing),
                initialOffsetY = { it / 12 }
            )
    }
    var compactMonthKey by rememberSaveable(stats.periodStart, stats.periodEnd) {
        mutableStateOf(initialCompactMonth(stats.periodStart, stats.periodEnd, LocalDate.now()).toString())
    }
    val compactMonth = YearMonth.parse(compactMonthKey)
    val calendarMonths = remember(stats.periodStart, stats.periodEnd, allDays) {
        availableCalendarMonths(stats.periodStart, stats.periodEnd, allDays.keys)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.background) {
        AnimatedVisibility(
            visible = true,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            enter = sheetEnter
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        "Insights do período",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        "${stats.periodStart.format(insightDateFormatter)} a ${stats.periodEnd.format(insightDateFormatter)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            InsightCard(
                icon = Icons.Outlined.Schedule,
                title = "Horas trabalhadas",
                value = formatMinutes(stats.totalMinutes),
                detail = "Média de ${formatMinutes(stats.averageMinutes)} por dia com registro"
            )
            InsightCard(
                icon = Icons.Outlined.CalendarMonth,
                title = "Fechamento",
                value = when {
                    LocalDate.now().isAfter(stats.periodEnd) -> "Período encerrado"
                    stats.daysRemaining == 0 -> "Fecha hoje"
                    else -> "Faltam ${stats.daysRemaining} dias"
                },
                detail = "Projeção até o fim: ${formatMinutes(stats.projectedMinutes)}"
            )
            InsightCard(
                icon = Icons.Outlined.CheckCircle,
                title = "Dias com registro",
                value = stats.daysWithRecords.toString(),
                detail = "${stats.completeDays} completos · ${stats.incompleteDays} incompletos"
            )
            InsightCard(
                icon = Icons.Outlined.ErrorOutline,
                title = "Pendências",
                value = stats.pendingReceipts.toString(),
                detail = "${stats.missingWorkdays} dias úteis sem registro no período"
            )

            val previous = stats.previousTotalMinutes
            if (previous != null) {
                val difference = stats.totalMinutes - previous
                InsightCard(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Comparação com período anterior",
                    value = formatSignedMinutes(difference),
                    detail = "Anterior: ${formatMinutes(previous)} · Atual: ${formatMinutes(stats.totalMinutes)}"
                )
            }

            stats.expectedBalanceMinutes?.let { balance ->
                InsightCard(
                    icon = Icons.Outlined.Schedule,
                    title = "Saldo contra jornada esperada",
                    value = formatSignedMinutes(balance),
                    detail = if (balance >= 0) "Você está acima da jornada esperada." else "Horas a compensar no período."
                )
            }

            if (cltSummary != null && cltSummary.totalNightClockMinutes > 0) {
                InsightCard(
                    icon = Icons.Outlined.Schedule,
                    title = "Adicional noturno (22h–05h)",
                    value = formatMinutes(cltSummary.totalNightClockMinutes),
                    detail = "Redução noturna (52m30s): +${formatMinutes(cltSummary.totalNightReductionMinutes)}"
                )
            }

            if (cltSummary != null && (cltSummary.totalOvertimeMinutes > 0 || cltSummary.totalShortfallMinutes > 0)) {
                InsightCard(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "H. Extras e faltas (com tolerância)",
                    value = "+${formatMinutes(cltSummary.totalOvertimeMinutes)}",
                    detail = "Faltas/atrasos no período: ${formatMinutes(cltSummary.totalShortfallMinutes)}"
                )
            }

            if (calendarMonths.isNotEmpty()) {
                CompactMonthCalendar(
                    month = compactMonth,
                    months = calendarMonths,
                    stats = stats,
                    allDays = allDays,
                    expectedDailyMinutes = expectedDailyMinutes,
                    periodStart = stats.periodStart,
                    periodEnd = stats.periodEnd,
                    reduceMotion = reduceMotion,
                    onSelectDay = onSelectDay,
                    onMonthChange = { compactMonthKey = it.toString() }
                )
            }

            if (onExportTimesheet != null) {
                Button(
                    onClick = onExportTimesheet,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(
                        Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Espelho de Ponto (PDF)")
                }
                Text(
                    "Tabela A4 de conferência pessoal com todos os dias do período, extras, atrasos e adicional noturno.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (onExportCsv != null) {
                OutlinedButton(
                    onClick = onExportCsv,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(
                        Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Exportar planilha (CSV / Excel)")
                }
            }

            if (onOpenReminder != null) {
                OutlinedButton(
                    onClick = onOpenReminder,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(
                        Icons.Outlined.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.insights_reminder_action))
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Os insights são calculados apenas com os comprovantes salvos neste aparelho. " +
                        "Registros incompletos não entram na soma de horas.",
                    Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun InsightCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String,
    detail: String
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
