package br.com.jean.meuponto.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.jean.meuponto.domain.PayrollSettings
import br.com.jean.meuponto.domain.ReminderSettings
import br.com.jean.meuponto.domain.formatMinutes
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val settingsDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")

private const val PIX_DONATION_KEY = "772543f5-92aa-4471-b1d7-b24544ed1b99"
private const val PIX_DONATION_PAYLOAD =
    "00020126580014br.gov.bcb.pix0136772543f5-92aa-4471-b1d7-b24544ed1b995204000053039865802BR5910Jean Braga6006Brasil62120508MEUPONTO630404F3"

private fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap {
    val matrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    for (x in 0 until sizePx) {
        for (y in 0 until sizePx) {
            bitmap.setPixel(x, y, if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE)
        }
    }
    return bitmap
}

internal fun formatPayrollSummary(
    settings: PayrollSettings,
    today: LocalDate = LocalDate.now()
): String {
    val start = settings.effectiveStart(today).format(settingsDateFormatter)
    val end = settings.effectiveEnd(today).format(settingsDateFormatter)
    val goal = settings.expectedDailyMinutes?.let { "Meta ${formatMinutes(it)}/dia" } ?: "Sem meta diária"
    return "$start a $end · $goal"
}

internal fun formatReminderSummary(settings: ReminderSettings): String =
    if (settings.enabled) {
        "Ativo · ${settings.leadMinutes} min antes da entrada"
    } else {
        "Desativado"
    }

/**
 * Menu central de configurações e utilitários do app.
 *
 * Agrupa aparência (tema), período de folha, lembrete de ponto, backup e informações de versão
 * em um único ponto de entrada na barra superior direita.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    isDarkTheme: Boolean,
    payrollSettings: PayrollSettings,
    reminderSettings: ReminderSettings,
    currentVersion: String,
    onToggleTheme: () -> Unit,
    onOpenPayroll: () -> Unit,
    onOpenReminder: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenTerms: () -> Unit = {},
    onRequestDeleteAllData: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var showDonateDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Configurações",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Aparência, jornada, backup e atualizações",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            SettingsToggleRow(
                icon = if (isDarkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                title = "Tema escuro",
                subtitle = if (isDarkTheme) "Ativado" else "Desativado",
                checked = isDarkTheme,
                onToggle = onToggleTheme
            )

            SettingsActionRow(
                icon = Icons.Outlined.Tune,
                title = "Período de folha e jornada",
                subtitle = formatPayrollSummary(payrollSettings),
                onClick = onOpenPayroll
            )

            SettingsActionRow(
                icon = Icons.Outlined.Schedule,
                title = "Lembrete de ponto",
                subtitle = formatReminderSummary(reminderSettings),
                onClick = onOpenReminder
            )

            SettingsActionRow(
                icon = Icons.Outlined.CloudOff,
                title = "Backup e restauração",
                subtitle = "Criar ou restaurar arquivo protegido por senha",
                onClick = onOpenBackup
            )

            SettingsActionRow(
                icon = Icons.Outlined.Info,
                title = "Sobre e atualizações",
                subtitle = "Versão $currentVersion · Privacidade e checagem",
                onClick = onOpenAbout
            )

            SettingsActionRow(
                icon = Icons.Outlined.Description,
                title = "Termos de uso e aviso legal",
                subtitle = "Conferência pessoal, limites do OCR e LGPD",
                onClick = onOpenTerms
            )

            SettingsActionRow(
                icon = Icons.Outlined.FavoriteBorder,
                title = "Apoiar o projeto",
                subtitle = "Contribua via Pix para manter o app livre e sem anúncios",
                onClick = { showDonateDialog = true }
            )

            SettingsActionRow(
                icon = Icons.Outlined.DeleteOutline,
                title = "Apagar todos os dados",
                subtitle = "Remove comprovantes, fotos e ajustes deste aparelho",
                destructive = true,
                onClick = onRequestDeleteAllData
            )
        }
    }

    if (showDonateDialog) {
        DonatePixDialog(onDismiss = { showDonateDialog = false })
    }
}

@Composable
private fun DonatePixDialog(onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val qrBitmap = remember { generateQrBitmap(PIX_DONATION_PAYLOAD) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.FavoriteBorder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Apoiar o Meu Ponto") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "O Meu Ponto é gratuito, de código aberto (GPL-3.0) e sem anúncios. Se ele te ajuda no dia a dia, você pode apoiar via Pix:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "QR Code Pix para apoiar o Meu Ponto",
                        modifier = Modifier
                            .size(180.dp)
                            .padding(8.dp)
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = PIX_DONATION_KEY,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(12.dp)
                    )
                }
                if (copied) {
                    Text(
                        text = "Chave Pix copiada.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    clipboard.setText(AnnotatedString(PIX_DONATION_KEY))
                    copied = true
                }
            ) {
                Text("Copiar chave Pix")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar")
            }
        }
    )
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = { onToggle() })
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
