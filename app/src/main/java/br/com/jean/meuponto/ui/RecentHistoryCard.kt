package br.com.jean.meuponto.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.jean.meuponto.domain.RecentHistoryItem
import br.com.jean.meuponto.domain.RecentHistorySummary
import br.com.jean.meuponto.domain.formatMinutes

/**
 * Bloco compacto de histórico recente para a Home limpa.
 *
 * Exibe aviso clicável de pendências quando existir, os últimos dias registrados
 * e o atalho "Ver tudo" para abrir o histórico completo.
 */
@Composable
fun RecentHistoryCard(
    summary: RecentHistorySummary,
    onSelectDay: (String) -> Unit,
    onOpenPending: () -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.16f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.History,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Histórico recente",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface
                    )
                }
                TextButton(onClick = onOpenAll) {
                    Text("Ver tudo", fontWeight = FontWeight.SemiBold)
                }
            }

            if (summary.pendingCount > 0) {
                val pendingLabel = if (summary.pendingCount == 1) {
                    "1 comprovante pendente de revisão"
                } else {
                    "${summary.pendingCount} comprovantes pendentes de revisão"
                }
                Surface(
                    onClick = onOpenPending,
                    shape = RoundedCornerShape(14.dp),
                    color = colors.errorContainer.copy(alpha = 0.65f),
                    contentColor = colors.onErrorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = pendingLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (summary.items.isEmpty()) {
                Text(
                    text = "Toque em Ver tudo para revisar os comprovantes sem data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    summary.items.forEachIndexed { index, item ->
                        RecentHistoryRow(
                            item = item,
                            onClick = { onSelectDay(item.dayKey) }
                        )
                        if (index < summary.items.lastIndex) {
                            HorizontalDivider(
                                color = colors.outlineVariant.copy(alpha = 0.45f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentHistoryRow(
    item: RecentHistoryItem,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val detailText = when {
        item.carryFromDay != null -> "Saída do turno iniciado em ${item.carryFromDay}"
        item.entryTime != null && item.exitTime != null -> "${item.entryTime} → ${item.exitTime}"
        item.entryTime != null -> "Entrada às ${item.entryTime}"
        item.exitTime != null -> "Saída às ${item.exitTime}"
        item.occurrenceLabel != null -> item.occurrenceLabel
        item.unclassifiedTime != null -> "Horário ${item.unclassifiedTime} · definir entrada/saída"
        else -> "Sem horário identificado"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = dayTitle(item.dayKey),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.isNightShift) {
                    Icon(
                        Icons.Outlined.NightsStay,
                        contentDescription = "Turno noturno",
                        tint = colors.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = detailText,
                style = MaterialTheme.typography.bodySmall,
                color = if (item.hasPending) colors.error else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        if (item.minutes > 0) {
            Text(
                text = formatMinutes(item.minutes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.primary
            )
        } else if (item.hasPending) {
            Surface(
                shape = RoundedCornerShape(100.dp),
                color = colors.errorContainer,
                contentColor = colors.onErrorContainer
            ) {
                Text(
                    text = "Pendente",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Outlined.ChevronRight,
            contentDescription = "Abrir dia ${item.dayKey}",
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}
