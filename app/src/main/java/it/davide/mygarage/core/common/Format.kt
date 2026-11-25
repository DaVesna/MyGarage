package it.davide.mygarage.core.common

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Formati italiani usati in tutta l'app. */
object Format {
    val locale: Locale = Locale.ITALY

    // Crearlo costa: nelle liste lunghe si formatta una riga per importo. Non è thread-safe, quindi uno per thread.
    private val currency = ThreadLocal.withInitial { NumberFormat.getCurrencyInstance(locale) }

    private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", locale)
    private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    private val month = DateTimeFormatter.ofPattern("MMMM", locale)
    private val monthShort = DateTimeFormatter.ofPattern("MMM", locale)
    private val weekdayDayMonth = DateTimeFormatter.ofPattern("EEEE d MMMM", locale)

    /** Il raggruppamento è scritto a mano: alcune versioni di ICU non mettono il punto sotto le 5 cifre. */
    fun integer(value: Long): String {
        val digits = abs(value).toString()
        val grouped = digits.reversed().chunked(3).joinToString(".").reversed()
        return if (value < 0) "-$grouped" else grouped
    }

    fun integer(value: Int): String = integer(value.toLong())

    fun km(value: Int): String = "${integer(value)} km"

    fun km(value: Long): String = "${integer(value)} km"

    fun money(cents: Long): String =
        currency.get()!!.format(BigDecimal.valueOf(cents, 2))

    /** Prezzo unitario in millesimi: "1,849 €". */
    fun unitPrice(milli: Long): String = "${decimal(milli / 1000.0, 3)} €"

    fun decimal(value: Double, decimals: Int, trimZeros: Boolean = false): String {
        val bd = BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP)
        val plain = (if (trimZeros) bd.stripTrailingZeros() else bd).toPlainString()
        val negative = plain.startsWith("-")
        val parts = plain.removePrefix("-").split('.')
        val int = integer(parts[0].toLong())
        val text = if (parts.size > 1) "$int,${parts[1]}" else int
        return if (negative) "-$text" else text
    }

    /** Quantità in millesimi senza zeri inutili: 12340 → "12,34". */
    fun quantity(milli: Long): String = decimal(milli / 1000.0, 3, trimZeros = true)

    fun date(date: LocalDate): String = date.format(dayMonthYear)

    /** Giorno e mese; aggiunge l'anno quando non è quello corrente. */
    fun dateShort(date: LocalDate, today: LocalDate): String =
        if (date.year == today.year) date.format(dayMonth) else date.format(dayMonthYear)

    fun monthYear(date: LocalDate): String = date.format(monthYear)

    fun monthName(date: LocalDate): String = date.format(month)

    fun monthShort(date: LocalDate): String = date.format(monthShort)

    fun weekday(date: LocalDate): String = date.format(weekdayDayMonth)
}

/** Lettura dei valori scritti dall'utente. Restituiscono null se il testo non è valido. */
object Parse {
    fun km(text: String): Int? = text.filter { it.isDigit() }.takeIf { it.isNotEmpty() && it.length <= 7 }?.toIntOrNull()

    /** Importo in centesimi: accetta "45", "45,5", "1.234,50", "45.50". */
    fun cents(text: String): Long? = scaled(text, 2)

    /** Quantità o prezzo unitario in millesimi. */
    fun milli(text: String): Long? = scaled(text, 3)

    private fun scaled(text: String, decimals: Int): Long? {
        val clean = text.trim().replace(" ", "").replace("€", "")
        if (clean.isEmpty()) return null
        val normalized = when {
            ',' in clean -> clean.replace(".", "").replace(',', '.')
            // Un solo punto seguito da esattamente 3 cifre è ambiguo: con 3 decimali vale come decimale.
            clean.count { it == '.' } > 1 -> clean.replace(".", "")
            clean.count { it == '.' } == 1 && decimals == 2 && clean.substringAfter('.').length == 3 -> clean.replace(".", "")
            else -> clean
        }
        val value = normalized.toBigDecimalOrNull() ?: return null
        if (value.signum() < 0) return null
        return value.setScale(decimals, RoundingMode.HALF_UP).movePointRight(decimals).toLong()
    }

    /** Testo per un campo di input: 4550 centesimi → "45,50". */
    fun centsToInput(cents: Long?): String =
        cents?.let { BigDecimal.valueOf(it, 2).toPlainString().replace('.', ',') } ?: ""

    fun milliToInput(milli: Long?, minDecimals: Int = 0): String = milli?.let {
        var bd = BigDecimal.valueOf(it, 3).stripTrailingZeros()
        if (bd.scale() < minDecimals) bd = bd.setScale(minDecimals)
        bd.toPlainString().replace('.', ',')
    } ?: ""
}
