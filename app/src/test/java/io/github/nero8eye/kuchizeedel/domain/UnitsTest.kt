package io.github.nero8eye.kuchizeedel.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class UnitsTest {

    private val de = Locale.GERMANY

    @Test
    fun convertsToBase() {
        assertEquals(1500.0, MeasureUnit.KG.toBase(1.5), 1e-9)
        assertEquals(300.0, MeasureUnit.DL.toBase(3.0), 1e-9)
        assertEquals(0.5, MeasureUnit.MG.toBase(500.0), 1e-9)
    }

    @Test
    fun picksReadableDisplayUnit() {
        assertEquals("8 dl", AmountFormatter.format(800.0, MeasureUnit.ML, rounding = false, locale = de))
        assertEquals("1,5 kg", AmountFormatter.format(1500.0, MeasureUnit.G, rounding = false, locale = de))
        assertEquals("50 ml", AmountFormatter.format(50.0, MeasureUnit.ML, rounding = false, locale = de))
        assertEquals("1,2 l", AmountFormatter.format(1200.0, MeasureUnit.ML, rounding = false, locale = de))
    }

    @Test
    fun roundsOnlyWhenEnabled() {
        assertEquals(240.0, AmountFormatter.round(233.0, MeasureUnit.G, rounding = true), 1e-9)
        assertEquals(233.0, AmountFormatter.round(233.0, MeasureUnit.G, rounding = false), 1e-9)
        assertEquals(45.0, AmountFormatter.round(42.0, MeasureUnit.G, rounding = true), 1e-9)
        assertEquals(1.5, AmountFormatter.round(1.2, MeasureUnit.TBSP, rounding = true), 1e-9)
    }

    @Test
    fun alwaysRoundsPiecesUp() {
        assertEquals(3.0, AmountFormatter.round(2.3, MeasureUnit.PIECE, rounding = false), 1e-9)
        assertEquals(2.0, AmountFormatter.round(2.0, MeasureUnit.PIECE, rounding = true), 1e-9)
    }

    @Test
    fun parsesQuickAdd() {
        assertEquals(QuickAddInput(500.0, MeasureUnit.G, "Mehl"), QuickAddParser.parse("500 g Mehl"))
        assertEquals(QuickAddInput(3.0, null, "Eier"), QuickAddParser.parse("3 Eier"))
        assertEquals(QuickAddInput(1.5, MeasureUnit.L, "Milch"), QuickAddParser.parse("1,5l Milch"))
        assertEquals(QuickAddInput(null, null, "Brot"), QuickAddParser.parse("Brot"))
    }

    @Test
    fun resolvesUnitCodes() {
        assertEquals(MeasureUnit.TBSP, MeasureUnit.fromCode("EL"))
        assertEquals(MeasureUnit.PIECE, MeasureUnit.fromCode("Stk."))
        assertNull(MeasureUnit.fromCode("Tasse"))
    }
}
