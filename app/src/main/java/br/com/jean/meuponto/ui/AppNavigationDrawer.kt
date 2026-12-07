package br.com.jean.meuponto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Menu lateral (sanduíche) à esquerda com acesso direto às funcionalidades do app.
 *
 * Separa claramente o que é ação/feature do produto (aqui) do que é ajuste/configuração
 * (no menu de engrenagem à direita).
 */
@Composable
fun AppNavigationDrawerContent(
    currentVersion: String,
    totalReceipts: Int,
    pendingReceipts: Int,
    brandMark: @Composable () -> Unit,
    onRegisterScanner: () -> Unit,
    onManualPunch: () -> Unit,
    onImportGallery: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPending: () -> Unit,
    onOpenInsights: () -> Unit,
    onExportTimesheet: () -> Unit,
    onExportCsv: () -> Unit = {},
    onOpenSettings: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.background,
        drawerContentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.width(304.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                brandMark()
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Meu Ponto",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "v$currentVersion",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(6.dp))

            DrawerSectionLabel("Registrar")
            DrawerFeatureItem(
                icon = Icons.Outlined.CameraAlt,
                label = "Escanear comprovante",
                onClick = onRegisterScanner
            )
            DrawerFeatureItem(
                icon = Icons.Outlined.Edit,
                label = "Lançamento manual",
                onClick = onManualPunch
            )
            DrawerFeatureItem(
                icon = Icons.Outlined.FolderOpen,
                label = "Importar da galeria",
                onClick = onImportGallery
            )

            Spacer(Modifier.height(8.dp))
            DrawerSectionLabel("Jornada e relatórios")
            DrawerFeatureItem(
                icon = Icons.Outlined.CalendarMonth,
                label = "Histórico completo",
                badge = totalReceipts.takeIf { it > 0 }?.toString(),
                onClick = onOpenHistory
            )
            DrawerFeatureItem(
                icon = Icons.Outlined.ErrorOutline,
                label = "Pendentes de revisão",
                badge = pendingReceipts.takeIf { it > 0 }?.toString(),
                badgeHighlight = pendingReceipts > 0,
                onClick = onOpenPending
            )
            DrawerFeatureItem(
                icon = Icons.Outlined.AutoAwesome,
                label = "Insights do período",
                onClick = onOpenInsights
            )
            DrawerFeatureItem(
                icon = Icons.Outlined.Share,
                label = "Espelho de Ponto (PDF)",
                onClick = onExportTimesheet
            )
            DrawerFeatureItem(
                icon = Icons.Outlined.Description,
                label = "Exportar planilha (CSV)",
                onClick = onExportCsv
            )

            Spacer(Modifier.weight(1f, fill = true))
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(6.dp))

            DrawerFeatureItem(
                icon = Icons.Outlined.Settings,
                label = "Configurações",
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun DrawerSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun DrawerFeatureItem(
    icon: ImageVector,
    label: String,
    badge: String? = null,
    badgeHighlight: Boolean = false,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (badgeHighlight) Coral else MaterialTheme.colorScheme.primary
            )
        },
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground
            )
        },
        badge = badge?.let { count ->
            {
                Surface(
                    color = if (badgeHighlight) {
                        Coral.copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = count,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (badgeHighlight) Coral else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        },
        selected = false,
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = NavigationDrawerItemDefaults.colors(
            unselectedContainerColor = Color.Transparent
        )
    )
}
