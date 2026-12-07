package br.com.jean.meuponto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Termos de Uso e Aviso Legal exibidos no primeiro acesso (e acessíveis em Configurações).
 *
 * Deixa explícito que o app é ferramenta particular de conferência pessoal (não substitui REP
 * oficial), que o OCR local pode exigir revisão e que nenhum dado pessoal sai do aparelho.
 */
@Composable
fun TermsOfUseDialog(
    isFirstLaunch: Boolean,
    onAccept: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isFirstLaunch) onAccept() },
        title = {
            Text(
                text = "Termos de uso e privacidade",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "1. Conferência pessoal (não é REP oficial)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "O Meu Ponto organiza seus comprovantes para conferência particular. Ele não substitui o Registro Eletrônico de Ponto (REP) oficial do empregador nem possui certificação da Portaria MTP nº 671/2021.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "2. Revisão do OCR e cálculos",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "A leitura automática (OCR) roda localmente no aparelho e pode errar dígitos em papéis térmicos. Revise sempre datas, horários e totais antes de usar os relatórios.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "3. Privacidade e LGPD (100% local)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Suas fotos, textos de comprovantes e ocorrências (como atestados) ficam apenas no seu aparelho, sem servidor próprio, sem anúncios e sem rastreamento. Backups ou PDFs exportados ficam sob sua responsabilidade — recomendamos usar senha no backup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onAccept) {
                Text(if (isFirstLaunch) "Entendi e concordo" else "Fechar")
            }
        }
    )
}
