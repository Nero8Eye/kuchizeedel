package io.github.nero8eye.kuchizeedel.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerTest {

    private val milk = 1L
    private val potatoes = 2L

    private val roesti = PlannedRecipe(
        recipeName = "Rösti",
        baseServings = 2,
        servings = 4,
        ingredients = listOf(
            IngredientInput(potatoes, "Kartoffeln", 500.0, MeasureUnit.G, optional = false),
            IngredientInput(milk, "Milch", 150.0, MeasureUnit.ML, optional = false)
        )
    )

    private val zopf = PlannedRecipe(
        recipeName = "Zopf",
        baseServings = 1,
        servings = 1,
        ingredients = listOf(IngredientInput(milk, "Milch", 500.0, MeasureUnit.ML, optional = false))
    )

    @Test
    fun mergesSameArticleAcrossRecipes() {
        val lines = Planner.aggregate(listOf(roesti, zopf))
        val milkLine = lines.single { it.articleId == milk }
        assertEquals(800.0, milkLine.requiredBase, 1e-9)
        assertEquals(listOf("Rösti", "Zopf"), milkLine.sources)
        assertEquals(1000.0, lines.single { it.articleId == potatoes }.requiredBase, 1e-9)
    }

    @Test
    fun subtractsWhatIsAtHome() {
        val lines = Planner.aggregate(listOf(roesti, zopf))
        val keys = lines.map { it.articleId to it.unit }.toSet()
        val states = mapOf(
            (milk to MeasureUnit.ML) to HaveState.HavePart(100.0),
            (potatoes to MeasureUnit.G) to HaveState.HaveAll
        )
        val missing = Planner.toMissing(lines, states, keys)
        assertEquals(1, missing.size)
        assertEquals(700.0, missing.single().missingBase, 1e-9)
    }

    @Test
    fun prefillsFromStock() {
        assertEquals(HaveState.NeedAll, Planner.prefill(300.0, 0.0))
        assertEquals(HaveState.HaveAll, Planner.prefill(300.0, 500.0))
        assertTrue(Planner.prefill(300.0, 100.0) is HaveState.HavePart)
    }
}
