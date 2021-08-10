package io.sireto.cardano_cli.utils

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow

object MathUtils {
    fun BigDecimal.truncDecimal(deciDigits: Int = 0 ): BigDecimal {
        return this.setScale(deciDigits, RoundingMode.HALF_EVEN)
    }

    fun BigDecimal.toAda(): BigDecimal{
        return (this * BigDecimal(10.0.pow(-6))).truncDecimal()
    }
}