package io.github.nero8eye.kuchizeedel.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.ceil

/** Families of units. Amounts are only converted within a group. */
enum class UnitGroup { WEIGHT, VOLUME, PIECE, TABLESPOON, TEASPOON, PINCH }

/**
 * Every unit the app knows. [factor] converts an amount in this unit into the base unit of its group.
 * The base unit of each group is the one with factor 1.0.
 */
enum class MeasureUnit(val code: String, val group: UnitGroup, val factor: Double) {
    MG("mg", UnitGroup.WEIGHT, 0.001),
    G("g", UnitGroup.WEIGHT, 1.0),
    KG("kg", UnitGroup.WEIGHT, 1000.0),
    ML("ml", UnitGroup.VOLUME, 1.0),
    CL("cl", UnitGroup.VOLUME, 10.0),
    DL("dl", UnitGroup.VOLUME, 100.0),
    L("l", UnitGroup.VOLUME, 1000.0),
    PIECE("Stk", UnitGroup.PIECE, 1.0),
    TBSP("EL", UnitGroup.TABLESPOON, 1.0),
    TSP("TL", UnitGroup.TEASPOON, 1.0),
    PINCH("Prise", UnitGroup.PINCH, 1.0);

    /** The unit amounts of this group are stored in. */
    val base: MeasureUnit get() = baseOf(group)

    fun toBase(amount: Double): Double = amount * factor

    fun fromBase(amountBase: Double): Double = amountBase / factor

    companion object {
        fun baseOf(group: UnitGroup): MeasureUnit = when (group) {
            UnitGroup.WEIGHT -> G
            UnitGroup.VOLUME -> ML
            UnitGroup.PIECE -> PIECE
            UnitGroup.TABLESPOON -> TBSP
            UnitGroup.TEASPOON -> TSP
            UnitGroup.PINCH -> PINCH
        }

        /** Resolves a stored or typed unit code, case-insensitively, including common spellings. */
        fun fromCode(code: String?): MeasureUnit? {
            if (code == null) return null
            val c = code.trim().lowercase(Locale.ROOT).removeSuffix(".")
            return when (c) {
                "mg" -> MG
                "g", "gr", "gramm" -> G
                "kg", "kilo" -> KG
                "ml" -> ML
                "cl" -> CL
                "dl" -> DL
                "l", "liter" -> L
                "stk", "stück", "stueck", "st" -> PIECE
                "el", "essl", "esslöffel" -> TBSP
                "tl", "teel", "teelöffel" -> TSP
                "prise", "prisen" -> PINCH
                else -> null
            }
        }

        /** Units offered in pickers, in a sensible order. */
        val pickerOrder: List<MeasureUnit> = listOf(PIECE, G, KG, MG, ML, DL, CL, L, TBSP, TSP, PINCH)
    }
}

/** Formats and rounds amounts that are kept in base units. */
object AmountFormatter {

    /**
     * Rounds an amount in base units for display.
     * Pieces are always rounded up; everything else only when [rounding] is enabled.
     */
    fun round(amountBase: Double, unit: MeasureUnit, rounding: Boolean): Double {
        if (amountBase <= 0.0) return 0.0
        return when (unit.group) {
            UnitGroup.PIECE -> ceilTo(amountBase, 1.0)
            UnitGroup.WEIGHT, UnitGroup.VOLUME -> if (!rounding) amountBase else when {
                amountBase < 10.0 -> ceilTo(amountBase, 1.0)
                amountBase < 100.0 -> ceilTo(amountBase, 5.0)
                else -> ceilTo(amountBase, 10.0)
            }
            UnitGroup.TABLESPOON, UnitGroup.TEASPOON -> if (rounding) ceilTo(amountBase, 0.5) else amountBase
            UnitGroup.PINCH -> if (rounding) ceilTo(amountBase, 1.0) else amountBase
        }
    }

    /** Picks the unit an amount in base units reads best in. */
    fun displayUnit(amountBase: Double, baseUnit: MeasureUnit): MeasureUnit = when (baseUnit.group) {
        UnitGroup.WEIGHT -> when {
            amountBase >= 1000.0 -> MeasureUnit.KG
            amountBase > 0.0 && amountBase < 1.0 -> MeasureUnit.MG
            else -> MeasureUnit.G
        }
        UnitGroup.VOLUME -> when {
            amountBase >= 1000.0 -> MeasureUnit.L
            amountBase >= 100.0 -> MeasureUnit.DL
            else -> MeasureUnit.ML
        }
        else -> baseUnit
    }

    /** Returns e.g. "8 dl" or "1,5 kg"; an empty string when there is no amount. */
    fun format(
        amountBase: Double,
        baseUnit: MeasureUnit,
        rounding: Boolean,
        locale: Locale = Locale.getDefault()
    ): String {
        if (amountBase <= 0.0) return ""
        val rounded = round(amountBase, baseUnit.base, rounding)
        val unit = displayUnit(rounded, baseUnit.base)
        return "${formatNumber(unit.fromBase(rounded), locale)} ${unit.code}"
    }

    /** Formats a number with at most two decimals, trailing zeros removed. */
    fun formatNumber(value: Double, locale: Locale = Locale.getDefault()): String {
        val df = DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(locale))
        df.roundingMode = RoundingMode.HALF_UP
        return df.format(value)
    }

    /** Parses a number typed with either a comma or a dot as decimal separator. */
    fun parseNumber(text: String): Double? {
        val cleaned = text.trim().replace("'", "").replace(',', '.')
        if (cleaned.isEmpty()) return null
        return cleaned.toBigDecimalOrNull()?.toDouble()
    }

    private fun ceilTo(value: Double, step: Double): Double {
        // Work in BigDecimal so that 0.30000000000000004 does not round up to the next step.
        val v = BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP).toDouble()
        return ceil(v / step - 1e-9) * step
    }
}

/** Result of parsing a quick-add line such as "500 g Mehl" or "3 Eier". */
data class QuickAddInput(val amount: Double?, val unit: MeasureUnit?, val name: String)

object QuickAddParser {
    private val pattern = Regex("""^\s*(\d+(?:[.,]\d+)?)\s*([A-Za-zÄÖÜäöü.]+)?\s+(.+)$""")

    fun parse(text: String): QuickAddInput {
        val trimmed = text.trim()
        val match = pattern.matchEntire(trimmed) ?: return QuickAddInput(null, null, trimmed)
        val amount = AmountFormatter.parseNumber(match.groupValues[1])
        val unitToken = match.groupValues[2]
        val rest = match.groupValues[3].trim()
        val unit = MeasureUnit.fromCode(unitToken)
        return if (unit != null) {
            QuickAddInput(amount, unit, rest)
        } else {
            // The token after the number was not a unit, so it is part of the name ("3 Eier").
            val name = listOf(unitToken, rest).filter { it.isNotBlank() }.joinToString(" ")
            QuickAddInput(amount, null, name)
        }
    }
}
