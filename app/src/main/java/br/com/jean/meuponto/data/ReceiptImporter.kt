package br.com.jean.meuponto.data


import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import br.com.jean.meuponto.domain.PunchChoice
import br.com.jean.meuponto.domain.WorkStatsCalculator
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Importação de comprovante: cópia para armazenamento privado e OCR local (Tesseract FOSS).
 */

/**
 * Copia a imagem escolhida para `filesDir/receipts` com nome próprio.
 *
 * O app nunca guarda a `Uri` original porque permissões de SAF expiram; o nome é baseado em
 * `currentTimeMillis` e não no nome de origem (que pode vir com path traversal).
 */
internal fun copyToPrivateStorage(context: Context, uri: Uri): File {
    val dir = File(context.filesDir, "receipts").apply { mkdirs() }
    val file = File(dir, "comprovante_${System.currentTimeMillis()}_${UUID.randomUUID()}.jpg")
    context.contentResolver.openInputStream(uri).use { input -> file.outputStream().use { output -> input?.copyTo(output) ?: error("Arquivo vazio") } }
    return file
}

private fun ensureTessData(context: Context): File {
    val baseDir = File(context.filesDir, "tesseract")
    val tessDataDir = File(baseDir, "tessdata").apply { mkdirs() }
    val trainedData = File(tessDataDir, "por.traineddata")
    if (!trainedData.exists() || trainedData.length() == 0L) {
        context.assets.open("tessdata/por.traineddata").use { input ->
            trainedData.outputStream().use { output -> input.copyTo(output) }
        }
    }
    return baseDir
}

/**
 * Roda o OCR local (Tesseract, 100% off-line e livre) sobre a imagem e grava o comprovante.
 *
 * A extração e consolidação moram em [WorkStatsCalculator.resolveOcrReceipt]:
 * - data: primeira ocorrência de `dd/MM/yyyy` válida; se não houver data mas houver horário válido,
 *   assume a data de hoje para não travar o fluxo de cadastro em 3 cliques;
 * - horários: `HH:mm` em ordem de leitura (com tipo imediato quando [preferredPunch] foi escolhido).
 *
 * O que não for reconhecido, ou o que não tiver tipo, fica com `needsReview = true` para o usuário
 * corrigir na UI. A mensagem devolvida é o texto do snackbar — por isso descreve o que faltou, não
 * "erro".
 */
internal suspend fun recognizeAndSave(
    context: Context,
    dao: ReceiptDao,
    file: File,
    preferredPunch: PunchChoice? = null,
    isNightHabit: Boolean = false
): String {
    val text = withContext(Dispatchers.IO) {
        val tessBaseDir = ensureTessData(context)
        val bitmapOptions = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, bitmapOptions)
            ?: return@withContext ""
        val tess = TessBaseAPI()
        try {
            if (!tess.init(tessBaseDir.absolutePath, "por")) {
                return@withContext ""
            }
            tess.setImage(bitmap)
            tess.utF8Text.orEmpty()
        } finally {
            tess.recycle()
            bitmap.recycle()
        }
    }
    val resolved = WorkStatsCalculator.resolveOcrReceipt(
        recognizedText = text,
        preferredPunch = preferredPunch,
        isNightHabit = isNightHabit
    )

    dao.insert(
        Receipt(
            capturedAt = System.currentTimeMillis(),
            workDate = resolved.workDate,
            workTime = resolved.workTime,
            imagePath = file.absolutePath,
            recognizedText = text,
            entryTime = resolved.entryTime,
            exitTime = resolved.exitTime,
            needsReview = resolved.needsReview
        )
    )

    return when {
        resolved.dateNeedsConfirmation ->
            "Comprovante salvo — a data lida difere da data da captura. Revise antes de usar."
        resolved.workDate.isBlank() && resolved.workTime.isBlank() ->
            "Comprovante salvo — revise data e horário."
        resolved.workTime.isBlank() ->
            "Comprovante salvo — revise o horário."
        resolved.workDate.isBlank() ->
            "Comprovante salvo — revise a data."
        resolved.needsReview && resolved.usedTodayFallback ->
            "Comprovante salvo com a data de hoje — confirme a data e o tipo na revisão."
        resolved.needsReview ->
            "Comprovante salvo — diga se o horário é entrada ou saída."
        resolved.usedTodayFallback ->
            "Comprovante salvo com a data de hoje (${resolved.workDate})."
        else ->
            "Comprovante salvo — confira a data ${resolved.workDate}."
    }
}

/** Miniatura para a lista: reduz por 4 na decodificação, o suficiente para 56dp sem estourar memória. */
internal fun decodePreview(path: String): Bitmap? {
    val options = BitmapFactory.Options().apply { inSampleSize = 4 }
    return BitmapFactory.decodeFile(path, options)
}
