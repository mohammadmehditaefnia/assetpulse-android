package com.assetpulse.app

import com.assetpulse.app.domain.CalculationEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class CalculationEngineTest {

    @Test
    fun gold18kIntrinsicFormula_matchesSpecification() {
        val goldOzUsd = 2650.0
        val usdToman = 70_000.0
        val expected = (goldOzUsd * usdToman) / 41.4713
        assertEquals(expected, CalculationEngine.calculate18kGoldIntrinsicToman(goldOzUsd, usdToman), 0.01)
    }

    @Test
    fun silver999And925Formulas_matchSpecification() {
        val silverOzUsd = 31.5
        val usdToman = 70_000.0
        val expected999 = (silverOzUsd * usdToman) / 31.1035
        val expected925 = (silverOzUsd * usdToman) / 33.6254
        assertEquals(expected999, CalculationEngine.calculateSilver999Toman(silverOzUsd, usdToman), 0.01)
        assertEquals(expected925, CalculationEngine.calculateSilver925Toman(silverOzUsd, usdToman), 0.01)
    }

    @Test
    fun copperAndIronConversions_convertLbAndTonToKgToman() {
        val usdToman = 70_000.0
        val copperLb = 4.20
        val ironTon = 105.0
        val expectedCopperKg = copperLb * 2.20462262 * usdToman
        val expectedIronKg = (ironTon / 1000.0) * usdToman
        assertEquals(expectedCopperKg, CalculationEngine.calculateCopperPerKgToman(copperLb, usdToman), 0.01)
        assertEquals(expectedIronKg, CalculationEngine.calculateIronPerKgToman(ironTon, usdToman), 0.01)
    }
}
