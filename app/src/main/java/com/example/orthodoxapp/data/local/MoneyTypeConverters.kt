package com.example.orthodoxapp.data.local

import androidx.room.TypeConverter
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Room TypeConverters for exact monetary BigDecimal storage as normalized decimal TEXT.
 */
class MoneyTypeConverters {
    @TypeConverter
    fun fromBigDecimal(value: BigDecimal?): String? =
        value?.setScale(2, RoundingMode.HALF_UP)?.toPlainString()

    @TypeConverter
    fun toBigDecimal(value: String?): BigDecimal? =
        value?.takeIf { it.isNotBlank() }?.let { BigDecimal(it).setScale(2, RoundingMode.HALF_UP) }
}
