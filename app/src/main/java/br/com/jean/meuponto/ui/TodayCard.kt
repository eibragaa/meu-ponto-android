package br.com.jean.meuponto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.jean.meuponto.domain.PunchChoice
import br.com.jean.meuponto.domain.TodayShiftState
import br.com.jean.meuponto.domain.TodayShiftStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayCard(
    status: TodayShiftStatus,
    hasHistory: Boolean = false,
    onRegisterPunch: (PunchChoice) -> Unit,
    onOpenOptions: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val today = LocalDate.now()
    val localePtBr = Locale("pt", "BR")
    val dayOfWeek = today.format(DateTimeFormatter.ofPattern("EEEE", localePtBr))
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(localePtBr) else it.toString() }
    val formattedDate = today.format(DateTimeFormatter.ofPattern("d 'de' MMMM", localePtBr))

    val cardBg = when (status.state) {
        TodayShiftState.IN_PROGRESS -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        TodayShiftState.ON_BREAK -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.40f)
        TodayShiftState.COMPLETED -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        TodayShiftState.NO_RECORD -> MaterialTheme.colorScheme.surface
    }

    val borderColor = when (status.state) {
        TodayShiftState.IN_PROGRESS -> MaterialTheme.colorScheme.primary
        TodayShiftState.ON_BREAK -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
        TodayShiftState.COMPLETED -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        TodayShiftState.NO_RECORD -> MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header do Card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "HOJE • $dayOfWeek",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Badge de Status
                when (status.state) {
                    TodayShiftState.IN_PROGRESS -> {
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                                Text(
                                    text = if (status.isNightShift) "TURNO NOTURNO" else "EM TURNO",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    TodayShiftState.ON_BREAK -> {
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "EM INTERVALO",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    TodayShiftState.COMPLETED -> {
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = if (status.hasMissingEntry) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            contentColor = if (status.hasMissingEntry) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(
                                    text = when {
                                        status.hasMissingEntry -> "FALTA ENTRADA"
                                        status.isNightShift -> "TURNO NOTURNO"
                                        else -> "FINALIZADO"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    TodayShiftState.NO_RECORD -> {
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = if (status.hasPendingReview) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (status.hasPendingReview) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        ) {
                            Text(
                                text = if (status.hasPendingReview) "REVISÃO PENDENTE" else "SEM REGISTRO",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Corpo com Métricas de Hoje
            when (status.state) {
                TodayShiftState.IN_PROGRESS -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = if (status.isNightShift) "Entrada ontem às" else "Entrada registrada às",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = status.entryTime.orEmpty(),
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (status.estimatedExitTime != null) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Previsão de saída (8h)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = status.estimatedExitTime,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    TodayPunchActionRow(
                        onOpenOptions = onOpenOptions,
                        primaryButton = { buttonModifier ->
                            Button(
                                onClick = { onRegisterPunch(PunchChoice.EXIT) },
                                modifier = buttonModifier,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (status.isNightShift) "Bater Saída do Turno Noturno" else "Bater Saída",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    )
                }

                TodayShiftState.ON_BREAK -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Saída para almoço às",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = status.breakStartTime.orEmpty(),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            if (status.suggestedReturnTime != null) {
                                Text(
                                    text = "Volta sugerida (1h): ${status.suggestedReturnTime}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (status.estimatedExitTime != null) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Previsão final (8h)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "~${status.estimatedExitTime}",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val workedHours = status.minutesWorked / 60
                                val workedMins = status.minutesWorked % 60
                                Text(
                                    text = "Trabalhado: ${workedHours}h ${workedMins}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    TodayPunchActionRow(
                        onOpenOptions = onOpenOptions,
                        primaryButton = { buttonModifier ->
                            Button(
                                onClick = { onRegisterPunch(PunchChoice.ENTRY) },
                                modifier = buttonModifier,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                            ) {
                                Icon(Icons.Outlined.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Bater Volta do Almoço", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }

                TodayShiftState.COMPLETED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (status.hasMissingEntry) {
                            Column {
                                Text(
                                    text = "Saída registrada às",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = status.exitTime.orEmpty(),
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Pendência",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "Falta entrada",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        } else {
                            Column {
                                Text(
                                    text = if (status.isNightShift && status.nightShiftStartDay != null) {
                                        "Turno de ${status.nightShiftStartDay} encerrado"
                                    } else {
                                        "Total trabalhado hoje"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val hours = status.minutesWorked / 60
                                val mins = status.minutesWorked % 60
                                val timeStr = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
                                Text(
                                    text = timeStr,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Jornada",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${status.entryTime.orEmpty()} → ${status.exitTime.orEmpty()}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    TodayPunchActionRow(
                        onOpenOptions = onOpenOptions,
                        primaryButton = { buttonModifier ->
                            OutlinedButton(
                                onClick = { onRegisterPunch(PunchChoice.ENTRY) },
                                modifier = buttonModifier,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Registrar Novo Ponto")
                            }
                        }
                    )
                }

                TodayShiftState.NO_RECORD -> {
                    Text(
                        text = when {
                            status.hasPendingReview -> "Você tem comprovante de hoje aguardando definição de entrada ou saída."
                            hasHistory -> "Nenhum ponto registrado hoje. Seus registros anteriores continuam salvos."
                            else -> "Sua jornada ainda não começou. Registre seu comprovante para iniciar o acompanhamento diário."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    TodayPunchActionRow(
                        onOpenOptions = onOpenOptions,
                        primaryButton = { buttonModifier ->
                            Button(
                                onClick = { onRegisterPunch(PunchChoice.ENTRY) },
                                modifier = buttonModifier,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (hasHistory) "Registrar ponto de hoje" else "Iniciar Jornada", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayPunchActionRow(
    onOpenOptions: (() -> Unit)?,
    primaryButton: @Composable (Modifier) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        primaryButton(Modifier.weight(1f))
        if (onOpenOptions != null) {
            FilledTonalIconButton(
                onClick = onOpenOptions,
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(14.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Icon(
                    Icons.Outlined.FolderOpen,
                    contentDescription = "Escolher da galeria ou registrar manualmente"
                )
            }
        }
    }
}
