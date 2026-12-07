package br.com.jean.meuponto.domain

import android.content.Context
import java.time.LocalDate

/**
 * Configuração do período de folha e da jornada esperada.
 *
 * Tudo é opcional: sem configuração, o app assume o mês corrente ([effectiveStart]/[effectiveEnd])
 * e nenhuma jornada diária esperada. [daysOff] existe para não contar feriado/folga como falta.
 */
data class PayrollSettings(
    val periodStart: LocalDate? = null,
    val periodEnd: LocalDate? = null,
    val expectedDailyMinutes: Int? = null,
    val daysOff: Set<LocalDate> = emptySet(),
    /** Intervalo intrajornada pré-assinalado em minutos (ex.: 60) descontado em turnos >6h com 2 batidas. */
    val autoBreakMinutes: Int = 0,
    /** Tolerância diária CLT (Art. 58 §1º) em minutos para apuração de extras e atrasos. */
    val dailyToleranceMinutes: Int = 10,
    /** Prorrogação da hora noturna após 05h para turnos noturnos (Súmula 60 TST). */
    val nightExtensionAfter5am: Boolean = true,
    /** Rótulo opcional do horário contratual de referência exibido no cabeçalho do PDF. */
    val shiftLabel: String = ""
) {
    val isValid: Boolean
        get() = periodStart != null && periodEnd != null && !periodEnd.isBefore(periodStart)

    fun effectiveStart(today: LocalDate = LocalDate.now()): LocalDate =
        periodStart ?: today.withDayOfMonth(1)

    fun effectiveEnd(today: LocalDate = LocalDate.now()): LocalDate =
        periodEnd ?: today.withDayOfMonth(today.lengthOfMonth())
}

object PayrollSettingsStore {
    private const val PREFS = "meu_ponto_preferences"
    private const val KEY_START = "payroll_period_start"
    private const val KEY_END = "payroll_period_end"
    private const val KEY_EXPECTED = "payroll_expected_daily_minutes"
    private const val KEY_DAYS_OFF = "payroll_days_off"
    private const val KEY_AUTO_BREAK = "payroll_auto_break_minutes"
    private const val KEY_TOLERANCE = "payroll_daily_tolerance_minutes"
    private const val KEY_NIGHT_EXT = "payroll_night_extension_after_5am"
    private const val KEY_SHIFT_LABEL = "payroll_shift_label"

    fun load(context: Context): PayrollSettings {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val start = preferences.getString(KEY_START, null)?.toLocalDateOrNull()
        val end = preferences.getString(KEY_END, null)?.toLocalDateOrNull()
        val expected = if (preferences.contains(KEY_EXPECTED)) {
            preferences.getInt(KEY_EXPECTED, 0).takeIf { it > 0 }
        } else {
            null
        }
        val daysOff = preferences.getStringSet(KEY_DAYS_OFF, emptySet())
            .orEmpty()
            .mapNotNull { it.toLocalDateOrNull() }
            .toSet()
        val autoBreak = preferences.getInt(KEY_AUTO_BREAK, 0).coerceIn(0, 180)
        val tolerance = preferences.getInt(KEY_TOLERANCE, 10).coerceIn(0, 60)
        val nightExt = preferences.getBoolean(KEY_NIGHT_EXT, true)
        val shiftLabel = preferences.getString(KEY_SHIFT_LABEL, "").orEmpty()

        return PayrollSettings(
            periodStart = start,
            periodEnd = end,
            expectedDailyMinutes = expected,
            daysOff = daysOff,
            autoBreakMinutes = autoBreak,
            dailyToleranceMinutes = tolerance,
            nightExtensionAfter5am = nightExt,
            shiftLabel = shiftLabel
        )
    }

    fun save(context: Context, settings: PayrollSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (settings.periodStart != null) {
                putString(KEY_START, settings.periodStart.toString())
            } else {
                remove(KEY_START)
            }
            if (settings.periodEnd != null) {
                putString(KEY_END, settings.periodEnd.toString())
            } else {
                remove(KEY_END)
            }
            if (settings.expectedDailyMinutes != null) {
                putInt(KEY_EXPECTED, settings.expectedDailyMinutes)
            } else {
                remove(KEY_EXPECTED)
            }
            putStringSet(KEY_DAYS_OFF, settings.daysOff.map { it.toString() }.toSet())
            putInt(KEY_AUTO_BREAK, settings.autoBreakMinutes.coerceIn(0, 180))
            putInt(KEY_TOLERANCE, settings.dailyToleranceMinutes.coerceIn(0, 60))
            putBoolean(KEY_NIGHT_EXT, settings.nightExtensionAfter5am)
            putString(KEY_SHIFT_LABEL, settings.shiftLabel.trim())
        }.apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            remove(KEY_START)
            remove(KEY_END)
            remove(KEY_EXPECTED)
            remove(KEY_DAYS_OFF)
            remove(KEY_AUTO_BREAK)
            remove(KEY_TOLERANCE)
            remove(KEY_NIGHT_EXT)
            remove(KEY_SHIFT_LABEL)
        }.apply()
    }

    private fun String.toLocalDateOrNull(): LocalDate? =
        runCatching { LocalDate.parse(this) }.getOrNull()
}
