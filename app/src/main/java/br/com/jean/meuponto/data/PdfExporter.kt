package br.com.jean.meuponto.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.FileProvider
import br.com.jean.meuponto.domain.CltDayRow
import br.com.jean.meuponto.domain.CltPeriodSummary
import br.com.jean.meuponto.domain.CltTimesheetCalculator
import br.com.jean.meuponto.domain.DayOccurrence
import br.com.jean.meuponto.domain.Journey
import br.com.jean.meuponto.domain.PayrollSettings
import br.com.jean.meuponto.domain.WorkStatsCalculator
import br.com.jean.meuponto.domain.formatMinutes
import br.com.jean.meuponto.domain.journeys
import br.com.jean.meuponto.domain.receiptTimeLabel
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * Exportação de comprovantes e relatórios em PDF para compartilhamento e entrega ao RH.
 */

/**
 * Monta um PDF com os canhotos/comprovantes (uma página por comprovante, ou grade de 2 por página)
 * e abre o compartilhamento.
 *
 * Registros manuais sem foto são desenhados como cartões digitais vetoriais próprios, sem falhas.
 */
internal fun shareAsPdf(context: Context, receipts: List<Receipt>) {
    if (receipts.isEmpty()) return
    try {
        val pdf = PdfDocument()
        if (receipts.size == 1) {
            val receipt = receipts.first()
            val bitmap = decodePdfBitmap(receipt.imagePath) ?: createManualReceiptBitmap(receipt)
            val footerHeight = 96
            val pageInfo = PdfDocument.PageInfo.Builder(
                bitmap.width.coerceAtLeast(1),
                bitmap.height.coerceAtLeast(1) + footerHeight,
                1
            ).create()
            val page = pdf.startPage(pageInfo)
            page.canvas.drawColor(android.graphics.Color.WHITE)
            page.canvas.drawBitmap(bitmap, 0f, 0f, null)
            drawPdfReceiptInfo(
                canvas = page.canvas,
                receipt = receipt,
                left = 24f,
                baseline = bitmap.height + 34f,
                textSize = 24f,
                includeFooter = true
            )
            pdf.finishPage(page)
            bitmap.recycle()
        } else {
            val pageWidth = 1200f
            val pageHeight = 1697f
            val margin = 36f
            val gap = 24f
            val slotHeight = (pageHeight - (margin * 2) - gap) / 2f
            val infoHeight = 48f
            receipts.chunked(2).forEachIndexed { pageIndex, pageReceipts ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth.toInt(), pageHeight.toInt(), pageIndex + 1).create()
                val page = pdf.startPage(pageInfo)
                page.canvas.drawColor(android.graphics.Color.WHITE)
                pageReceipts.forEachIndexed { slotIndex, receipt ->
                    val bitmap = decodePdfBitmap(receipt.imagePath) ?: createManualReceiptBitmap(receipt)
                    val top = margin + (slotIndex * (slotHeight + gap))
                    val target = fitBitmapRect(bitmap, margin, top, pageWidth - margin, top + slotHeight - infoHeight)
                    page.canvas.drawBitmap(bitmap, null, target, null)
                    drawPdfReceiptInfo(
                        canvas = page.canvas,
                        receipt = receipt,
                        left = margin,
                        baseline = top + slotHeight - 18f,
                        textSize = 20f,
                        includeFooter = false
                    )
                    bitmap.recycle()
                }
                pdf.finishPage(page)
            }
        }
        val outDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val fileName = if (receipts.size == 1) {
            "comprovante_${receipts.first().workDate.replace('/', '-')}.pdf"
        } else {
            "canhotos_meu-ponto_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}.pdf"
        }
        val outFile = File(outDir, fileName)
        try {
            outFile.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        dispatchPdfShare(context, outFile, if (receipts.size == 1) "Compartilhar comprovante" else "Compartilhar canhotos")
    } catch (error: Exception) {
        Toast.makeText(context, "Falha ao gerar PDF de canhotos", Toast.LENGTH_LONG).show()
    }
}

/**
 * Gera e compartilha o Espelho de Conferência Pessoal em tabela padrão A4 (grade completa do período).
 *
 * Contém todos os dias do período (inclusive folgas/fins de semana), colunas de Entrada/Saída,
 * Líquido, H. Extras, Faltas/Atrasos e Observações, quadro de totalizadores no rodapé (incluindo
 * Adicional Noturno e Hora Noturna Reduzida 52m30s) e aviso legal de conferência particular.
 */
internal fun shareTimesheetPdf(
    context: Context,
    receipts: List<Receipt>,
    payrollSettings: PayrollSettings? = null
) {
    if (receipts.isEmpty()) return
    try {
        val effectiveSettings = payrollSettings ?: PayrollSettings()
        val summary = CltTimesheetCalculator.buildPeriodSummary(receipts, effectiveSettings)
        val pdf = PdfDocument()
        val pageWidth = 1200
        val pageHeight = 1697
        val marginX = 48f
        val marginY = 44f
        val contentWidth = pageWidth - (marginX * 2)

        val dateFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val periodStartStr = summary.periodStart.format(dateFmt)
        val periodEndStr = summary.periodEnd.format(dateFmt)

        val rowsPerPage = 31
        val chunks = if (summary.rows.isEmpty()) listOf(emptyList()) else summary.rows.chunked(rowsPerPage)
        val totalPages = chunks.size

        chunks.forEachIndexed { pageIndex, pageRows ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(android.graphics.Color.WHITE)

            var currentY = marginY

            if (pageIndex == 0) {
                currentY = drawTimesheetHeader(
                    canvas = canvas,
                    left = marginX,
                    top = currentY,
                    width = contentWidth,
                    periodStart = periodStartStr,
                    periodEnd = periodEndStr,
                    summary = summary,
                    settings = effectiveSettings
                )
            } else {
                val miniHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.DKGRAY
                    textSize = 18f
                    typeface = Typeface.create("sans-serif", Typeface.BOLD)
                }
                canvas.drawText("MEU PONTO • ESPELHO DE CONFERÊNCIA PESSOAL (Continuação)", marginX, currentY + 22f, miniHeaderPaint)
                currentY += 38f
            }

            currentY = drawTimesheetTable(
                canvas = canvas,
                left = marginX,
                top = currentY,
                width = contentWidth,
                rows = pageRows
            )

            if (pageIndex == totalPages - 1) {
                drawTimesheetFooter(
                    canvas = canvas,
                    left = marginX,
                    bottom = pageHeight - marginY,
                    width = contentWidth,
                    summary = summary
                )
            }

            val pageNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.GRAY
                textSize = 13f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("Página ${pageIndex + 1} de $totalPages", pageWidth - marginX, pageHeight - 18f, pageNumPaint)

            pdf.finishPage(page)
        }

        val outDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val fileName = "espelho_conferencia_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}.pdf"
        val outFile = File(outDir, fileName)
        try {
            outFile.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }

        dispatchFileShare(context, outFile, "application/pdf", "Compartilhar Espelho de Conferência")
    } catch (error: Exception) {
        Toast.makeText(context, "Falha ao gerar espelho de conferência", Toast.LENGTH_LONG).show()
    }
}

/**
 * Exporta o espelho CLT do período em CSV (compatível com Excel / Google Sheets).
 */
internal fun shareTimesheetCsv(
    context: Context,
    receipts: List<Receipt>,
    payrollSettings: PayrollSettings? = null
) {
    if (receipts.isEmpty()) return
    try {
        val summary = CltTimesheetCalculator.buildPeriodSummary(receipts, payrollSettings ?: PayrollSettings())
        val dowFmt = DateTimeFormatter.ofPattern("EEE", Locale.forLanguageTag("pt-BR"))
        val sb = StringBuilder()
        sb.append('\uFEFF') // BOM UTF-8 para abrir com acentos no Excel
        sb.appendLine("Data;Dia;Entrada 1;Saida 1;Entrada 2;Saida 2;Liquido;H. Extras;Faltas/Atrasos;Horas Noturnas;Reducao Noturna (52m30s);Observacoes")
        summary.rows.forEach { row ->
            val dow = row.date.format(dowFmt).replace(".", "").replaceFirstChar { it.uppercase() }
            val e1 = row.punches.getOrNull(0).orEmpty()
            val s1 = row.punches.getOrNull(1).orEmpty()
            val e2 = row.punches.getOrNull(2).orEmpty()
            val s2 = row.punches.getOrNull(3).orEmpty()
            val net = if (row.netMinutes > 0) formatMinutes(row.netMinutes) else ""
            val ot = if (row.overtimeMinutes > 0) formatMinutes(row.overtimeMinutes) else ""
            val sh = if (row.shortfallMinutes > 0) formatMinutes(row.shortfallMinutes) else ""
            val night = if (row.nightClockMinutes > 0) formatMinutes(row.nightClockMinutes) else ""
            val red = if (row.nightReductionMinutes > 0) formatMinutes(row.nightReductionMinutes) else ""
            val obs = row.note.replace(";", ",")
            sb.appendLine("${row.dateText};$dow;$e1;$s1;$e2;$s2;$net;$ot;$sh;$night;$red;$obs")
        }
        sb.appendLine()
        sb.appendLine("TOTAL;;;;;;${formatMinutes(summary.totalNetMinutes)};${formatMinutes(summary.totalOvertimeMinutes)};${formatMinutes(summary.totalShortfallMinutes)};${formatMinutes(summary.totalNightClockMinutes)};${formatMinutes(summary.totalNightReductionMinutes)};Conferencia pessoal - nao substitui REP oficial")

        val outDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val fileName = "espelho_conferencia_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}.csv"
        val outFile = File(outDir, fileName)
        outFile.writeText(sb.toString(), Charsets.UTF_8)
        dispatchFileShare(context, outFile, "text/csv", "Exportar Espelho (CSV)")
    } catch (error: Exception) {
        Toast.makeText(context, "Falha ao exportar CSV", Toast.LENGTH_LONG).show()
    }
}

private fun drawTimesheetHeader(
    canvas: Canvas,
    left: Float,
    top: Float,
    width: Float,
    periodStart: String,
    periodEnd: String,
    summary: CltPeriodSummary,
    settings: PayrollSettings
): Float {
    val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(248, 250, 252)
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(203, 213, 225)
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 26f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(13, 140, 70)
        textSize = 15f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(100, 116, 139)
        textSize = 14f
    }
    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 15f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }

    val hasShiftLabel = settings.shiftLabel.isNotBlank()
    val headerHeight = if (hasShiftLabel) 154f else 132f
    val rect = RectF(left, top, left + width, top + headerHeight)
    canvas.drawRoundRect(rect, 14f, 14f, boxPaint)
    canvas.drawRoundRect(rect, 14f, 14f, borderPaint)

    canvas.drawText("MEU PONTO • CONFERÊNCIA PESSOAL DE JORNADA", left + 22f, top + 30f, brandPaint)
    canvas.drawText("Espelho de Conferência • Folha Mensal", left + 22f, top + 62f, titlePaint)

    var metaY = top + 98f
    canvas.drawText("Período:", left + 22f, metaY, labelPaint)
    canvas.drawText("$periodStart a $periodEnd", left + 82f, metaY, valuePaint)

    canvas.drawText("Dias trabalhados:", left + 330f, metaY, labelPaint)
    canvas.drawText("${summary.daysWithWork} dias", left + 450f, metaY, valuePaint)

    canvas.drawText("Total líquido:", left + 560f, metaY, labelPaint)
    canvas.drawText(formatMinutes(summary.totalNetMinutes), left + 655f, metaY, valuePaint)

    if (settings.autoBreakMinutes > 0) {
        canvas.drawText("Int. auto:", left + 785f, metaY, labelPaint)
        canvas.drawText("${settings.autoBreakMinutes} min", left + 850f, metaY, valuePaint)
    }

    if (hasShiftLabel) {
        metaY += 28f
        canvas.drawText("Turno de referência:", left + 22f, metaY, labelPaint)
        canvas.drawText(settings.shiftLabel.take(65), left + 162f, metaY, valuePaint)
    }

    return top + headerHeight + 14f
}

private fun drawTimesheetTable(
    canvas: Canvas,
    left: Float,
    top: Float,
    width: Float,
    rows: List<CltDayRow>
): Float {
    val colWidths = floatArrayOf(112f, 92f, 92f, 92f, 92f, 100f, 96f, 110f, width - 786f)
    val rowHeight = 32f

    val headerBgPaint = Paint().apply { color = android.graphics.Color.rgb(241, 245, 249) }
    val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(51, 65, 85)
        textSize = 14f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    val gridPaint = Paint().apply {
        color = android.graphics.Color.rgb(226, 232, 240)
        strokeWidth = 1.1f
    }
    val cellTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(30, 41, 59)
        textSize = 14f
    }
    val cellBoldTextPaint = Paint(cellTextPaint).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }

    canvas.drawRect(left, top, left + width, top + rowHeight, headerBgPaint)
    canvas.drawLine(left, top + rowHeight, left + width, top + rowHeight, gridPaint)

    val headers = arrayOf("Dia", "Entr. 1", "Saída 1", "Entr. 2", "Saída 2", "Líquido", "H. Extras", "Faltas/Atr.", "Observações")
    var colX = left
    headers.forEachIndexed { i, title ->
        canvas.drawText(title, colX + 8f, top + 21f, headerTextPaint)
        colX += colWidths[i]
    }

    var currentY = top + rowHeight
    val shortDayFmt = DateTimeFormatter.ofPattern("dd", Locale.forLanguageTag("pt-BR"))
    val dowFmt = DateTimeFormatter.ofPattern("EEE", Locale.forLanguageTag("pt-BR"))

    rows.forEachIndexed { rowIndex, row ->
        val dayNum = row.date.format(shortDayFmt)
        val dow = row.date.format(dowFmt).replace(".", "").replaceFirstChar { it.uppercase() }
        val dayLabel = "$dayNum $dow"

        val e1 = row.punches.getOrNull(0) ?: ""
        val s1 = row.punches.getOrNull(1) ?: ""
        val e2 = row.punches.getOrNull(2) ?: ""
        val s2 = row.punches.getOrNull(3) ?: ""
        val netStr = if (row.netMinutes > 0) formatMinutes(row.netMinutes) else ""
        val otStr = if (row.overtimeMinutes > 0) formatMinutes(row.overtimeMinutes) else ""
        val shStr = if (row.shortfallMinutes > 0) formatMinutes(row.shortfallMinutes) else ""

        if (rowIndex % 2 == 1) {
            val zebraPaint = Paint().apply { color = android.graphics.Color.rgb(248, 250, 252) }
            canvas.drawRect(left, currentY, left + width, currentY + rowHeight, zebraPaint)
        }
        canvas.drawLine(left, currentY + rowHeight, left + width, currentY + rowHeight, gridPaint)

        var cellX = left
        val values = arrayOf(dayLabel, e1, s1, e2, s2, netStr, otStr, shStr, row.note.take(28))
        values.forEachIndexed { colIdx, text ->
            if (text.isNotEmpty()) {
                val paint = if (colIdx == 0 || colIdx == 5) cellBoldTextPaint else cellTextPaint
                canvas.drawText(text, cellX + 8f, currentY + 21f, paint)
            }
            cellX += colWidths[colIdx]
        }

        currentY += rowHeight
    }

    return currentY + 14f
}

private fun drawTimesheetFooter(
    canvas: Canvas,
    left: Float,
    bottom: Float,
    width: Float,
    summary: CltPeriodSummary
) {
    val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(248, 250, 252)
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(203, 213, 225)
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(71, 85, 105)
        textSize = 14f
    }
    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 15f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(100, 116, 139)
        textSize = 13f
        textAlign = Paint.Align.CENTER
    }

    val boxTop = bottom - 150f
    val boxHeight = 82f
    val rect = RectF(left, boxTop, left + width, boxTop + boxHeight)
    canvas.drawRoundRect(rect, 12f, 12f, boxPaint)
    canvas.drawRoundRect(rect, 12f, 12f, borderPaint)

    val row1Y = boxTop + 30f
    val row2Y = boxTop + 60f
    canvas.drawText("Total líquido:", left + 20f, row1Y, labelPaint)
    canvas.drawText(formatMinutes(summary.totalNetMinutes), left + 125f, row1Y, valuePaint)

    canvas.drawText("H. Extras:", left + 280f, row1Y, labelPaint)
    canvas.drawText(formatMinutes(summary.totalOvertimeMinutes), left + 358f, row1Y, valuePaint)

    canvas.drawText("Faltas/Atrasos:", left + 510f, row1Y, labelPaint)
    canvas.drawText(formatMinutes(summary.totalShortfallMinutes), left + 628f, row1Y, valuePaint)

    canvas.drawText("Horas Noturnas (22h–05h):", left + 20f, row2Y, labelPaint)
    canvas.drawText(formatMinutes(summary.totalNightClockMinutes), left + 205f, row2Y, valuePaint)

    canvas.drawText("Redução Noturna (52m30s):", left + 360f, row2Y, labelPaint)
    canvas.drawText(formatMinutes(summary.totalNightReductionMinutes), left + 555f, row2Y, valuePaint)

    val centerX = left + width / 2f
    canvas.drawText(
        "Documento particular para conferência pessoal — não substitui o REP oficial do empregador (Portaria MTP nº 671/2021).",
        centerX,
        bottom - 36f,
        notePaint
    )
    canvas.drawText(
        "Gerado localmente pelo aplicativo Meu Ponto sem assinatura digital ICP-Brasil. Revise sempre as batidas lidas por OCR.",
        centerX,
        bottom - 18f,
        notePaint
    )
}

private fun createManualReceiptBitmap(receipt: Receipt): Bitmap {
    val width = 720
    val height = 440
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)

    val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(248, 250, 252)
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = android.graphics.Color.rgb(203, 213, 225)
    }
    val rect = RectF(16f, 16f, width - 16f, height - 16f)
    canvas.drawRoundRect(rect, 20f, 20f, cardBgPaint)
    canvas.drawRoundRect(rect, 20f, 20f, borderPaint)

    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(13, 140, 70)
        textSize = 18f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 28f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(51, 65, 85)
        textSize = 22f
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val labelBoldPaint = Paint(textPaint).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }

    canvas.drawText("MEU PONTO • REGISTRO MANUAL", 44f, 68f, badgePaint)
    canvas.drawText("Comprovante Digital de Ponto", 44f, 115f, titlePaint)

    canvas.drawText("Data de registro:", 44f, 180f, textPaint)
    canvas.drawText(receipt.workDate.ifBlank { "Hoje" }, 250f, 180f, labelBoldPaint)

    canvas.drawText("Horário de ponto:", 44f, 230f, textPaint)
    canvas.drawText(receiptTimeLabel(receipt), 250f, 230f, labelBoldPaint)

    val duration = WorkStatsCalculator.durationMinutes(receipt)
    if (duration != null) {
        canvas.drawText("Tempo apurado:", 44f, 280f, textPaint)
        canvas.drawText(formatMinutes(duration), 250f, 280f, labelBoldPaint)
    }

    val note = receipt.recognizedText.ifBlank { "Registro inserido sem captura fotográfica." }
    canvas.drawText(note.take(55), 44f, 350f, textPaint)

    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(148, 163, 184)
        textSize = 15f
    }
    canvas.drawText("Registro particular para conferência — não substitui o REP oficial (Portaria 671).", 44f, 395f, footerPaint)

    return bitmap
}

private fun dispatchPdfShare(context: Context, file: File, title: String) {
    dispatchFileShare(context, file, "application/pdf", title)
}

private fun dispatchFileShare(context: Context, file: File, mimeType: String, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(android.content.Intent.createChooser(intent, title))
}

private fun drawPdfReceiptInfo(
    canvas: Canvas,
    receipt: Receipt,
    left: Float,
    baseline: Float,
    textSize: Float,
    includeFooter: Boolean
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.DKGRAY
        this.textSize = textSize
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val duration = WorkStatsCalculator.durationMinutes(receipt)?.let { " · ${formatMinutes(it)}" }.orEmpty()
    val review = if (receipt.needsReview) " · Revisar" else ""
    canvas.drawText(
        "${receipt.workDate.ifBlank { "Data pendente" }} · ${receiptTimeLabel(receipt)}$duration$review",
        left,
        baseline,
        paint
    )
    if (includeFooter) {
        paint.textSize = textSize * .78f
        paint.color = android.graphics.Color.GRAY
        canvas.drawText("Meu Ponto · arquivo local", left, baseline + textSize + 10f, paint)
    }
}

private fun fitBitmapRect(bitmap: Bitmap, left: Float, top: Float, right: Float, bottom: Float): RectF {
    val scale = minOf((right - left) / bitmap.width, (bottom - top) / bitmap.height)
    val width = bitmap.width * scale
    val height = bitmap.height * scale
    val offsetX = left + ((right - left) - width) / 2f
    val offsetY = top + ((bottom - top) - height) / 2f
    return RectF(offsetX, offsetY, offsetX + width, offsetY + height)
}

private fun decodePdfBitmap(path: String): Bitmap? {
    if (path.isBlank()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 2200 || bounds.outHeight / sample > 2200) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}
