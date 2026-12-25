package com.example.orthodoxapp.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * Exact monetary arithmetic and minor-unit (cent/santim) conversion helpers.
 * Avoids floating-point Double rounding drift in financial calculations.
 */
object MoneyUtils {
    private val MINOR_UNIT_SCALE = BigDecimal(100)

    fun parseExactOrNull(raw: String?): BigDecimal? {
        if (raw.isNullOrBlank()) return null
        return try {
            val cleaned = raw.trim().replace(",", "")
            val bd = BigDecimal(cleaned)
            if (bd.scale() > 2) null else bd
        } catch (_: NumberFormatException) {
            null
        }
    }

    fun toMinorUnits(amount: BigDecimal): Long =
        amount.multiply(MINOR_UNIT_SCALE)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()

    fun toMinorUnitsOrNull(raw: String?): Long? {
        val bd = parseExactOrNull(raw) ?: return null
        if (bd <= BigDecimal.ZERO) return null
        return toMinorUnits(bd)
    }

    fun fromMinorUnits(minorUnits: Long): BigDecimal =
        BigDecimal.valueOf(minorUnits).divide(MINOR_UNIT_SCALE, 2, RoundingMode.HALF_UP)

    fun convertExact(amount: BigDecimal, rateToTarget: BigDecimal): BigDecimal =
        amount.multiply(rateToTarget).setScale(2, RoundingMode.HALF_UP)

    fun sumExact(values: Iterable<BigDecimal>): BigDecimal =
        values.fold(BigDecimal.ZERO) { acc, item -> acc.add(item) }.setScale(2, RoundingMode.HALF_UP)

    inline fun <T> Iterable<T>.sumBigDecimal(selector: (T) -> BigDecimal): BigDecimal {
        var acc = BigDecimal.ZERO
        for (item in this) {
            acc = acc.add(selector(item))
        }
        return acc.setScale(2, RoundingMode.HALF_UP)
    }

    private val TRANSACTION_REF_REGEX = Regex("^(REC|EXP|TLB|BNK|TXN|REF)-\\d{8}-\\d{6}$")

    fun generateRealisticReference(prefix: String): String {
        val datePart = java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(java.util.Date())
        val randomPart = kotlin.random.Random.nextInt(100000, 1000000)
        return "${prefix.uppercase()}-$datePart-$randomPart"
    }

    fun normalizeTransactionReferenceOrNull(raw: String?): String? {
        val trimmed = raw?.trim()?.uppercase() ?: return null
        return trimmed.takeIf { TRANSACTION_REF_REGEX.matches(it) }
    }

    fun formatBigDecimal(amount: BigDecimal, currency: String = "ETB"): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val formatted = formatter.format(amount.setScale(2, RoundingMode.HALF_UP))
        return if (currency.isBlank()) formatted else "$currency $formatted"
    }

    fun formatMinorUnits(minorUnits: Long, currency: String = "ETB"): String =
        formatBigDecimal(fromMinorUnits(minorUnits), currency)
}
