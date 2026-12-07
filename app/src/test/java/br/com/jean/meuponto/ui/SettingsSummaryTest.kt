package br.com.jean.meuponto.ui

import br.com.jean.meuponto.domain.PayrollSettings
import br.com.jean.meuponto.domain.ReminderSettings
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsSummaryTest {

    @Test
    fun `formatPayrollSummary usa mes corrente e sem meta por padrao`() {
        val result = formatPayrollSummary(
            settings = PayrollSettings(),
            today = LocalDate.of(2026, 12, 6)
        )
        assertEquals("01/12 a 31/12 · Sem meta diária", result)
    }

    @Test
    fun `formatPayrollSummary exibe periodo personalizado e meta diaria`() {
        val result = formatPayrollSummary(
            settings = PayrollSettings(
                periodStart = LocalDate.of(2026, 11, 5),
                periodEnd = LocalDate.of(2026, 12, 5),
                expectedDailyMinutes = 480
            ),
            today = LocalDate.of(2026, 12, 5)
        )
        assertEquals("05/11 a 05/12 · Meta 8h00/dia", result)
    }

    @Test
    fun `formatReminderSummary indica desativado quando desligado`() {
        assertEquals("Desativado", formatReminderSummary(ReminderSettings(enabled = false, leadMinutes = 30)))
    }

    @Test
    fun `formatReminderSummary mostra antecedencia quando ativo`() {
        assertEquals(
            "Ativo · 30 min antes da entrada",
            formatReminderSummary(ReminderSettings(enabled = true, leadMinutes = 30))
        )
    }
}
