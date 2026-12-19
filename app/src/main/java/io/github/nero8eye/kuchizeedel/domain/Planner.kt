package io.github.nero8eye.kuchizeedel.domain

import kotlin.math.max

/** One ingredient of a recipe, with its amount in base units for the recipe's base servings. */
data class IngredientInput(
    val articleId: Long,
    val articleName: String,
    val amountBase: Double,
    val unit: MeasureUnit,
    val optional: Boolean
)

/** A recipe chosen for cooking, scaled to [servings]. */
data class PlannedRecipe(
    val recipeName: String,
    val baseServings: Int,
    val servings: Int,
    val ingredients: List<IngredientInput>
)

/** All demand for one article in one unit group, summed across recipes. */
data class AggregatedLine(
    val articleId: Long,
    val articleName: String,
    val unit: MeasureUnit,
    val requiredBase: Double,
    val sources: List<String>,
    val optionalOnly: Boolean
)

/** What the user says they already have of a line. */
sealed interface HaveState {
    data object NeedAll : HaveState
    data object HaveAll : HaveState
    data class HavePart(val haveBase: Double) : HaveState
}

/** A line that still has to be bought. */
data class MissingLine(
    val articleId: Long,
    val unit: MeasureUnit,
    val missingBase: Double,
    val sources: List<String>
)

object Planner {

    /** Scales every recipe and merges equal articles of the same unit group into one line. */
    fun aggregate(recipes: List<PlannedRecipe>): List<AggregatedLine> {
        data class Acc(
            val name: String,
            var required: Double,
            val sources: LinkedHashSet<String>,
            var optionalOnly: Boolean
        )

        val acc = LinkedHashMap<Pair<Long, MeasureUnit>, Acc>()
        for (recipe in recipes) {
            val factor = scaleFactor(recipe.baseServings, recipe.servings)
            for (ing in recipe.ingredients) {
                val base = ing.unit.base
                val key = ing.articleId to base
                val amount = ing.amountBase * factor
                val entry = acc.getOrPut(key) { Acc(ing.articleName, 0.0, LinkedHashSet(), true) }
                entry.required += amount
                entry.sources += recipe.recipeName
                if (!ing.optional) entry.optionalOnly = false
            }
        }
        return acc.map { (key, a) ->
            AggregatedLine(key.first, a.name, key.second, a.required, a.sources.toList(), a.optionalOnly)
        }.sortedBy { it.articleName.lowercase() }
    }

    /** Factor to scale a recipe written for [baseServings] people to [servings] people. */
    fun scaleFactor(baseServings: Int, servings: Int): Double =
        if (baseServings <= 0) 1.0 else servings.toDouble() / baseServings.toDouble()

    /** Initial answer for a line, derived from the stock on hand. */
    fun prefill(requiredBase: Double, stockBase: Double): HaveState = when {
        stockBase <= 0.0 -> HaveState.NeedAll
        requiredBase <= 0.0 || stockBase >= requiredBase -> HaveState.HaveAll
        else -> HaveState.HavePart(stockBase)
    }

    /** The amount still to buy; never negative. */
    fun missing(requiredBase: Double, state: HaveState): Double = when (state) {
        HaveState.NeedAll -> requiredBase
        HaveState.HaveAll -> 0.0
        is HaveState.HavePart -> max(0.0, requiredBase - state.haveBase)
    }

    /**
     * Turns the checked lines into what goes on the shopping list.
     * Lines that are fully covered or deselected are dropped.
     */
    fun toMissing(
        lines: List<AggregatedLine>,
        states: Map<Pair<Long, MeasureUnit>, HaveState>,
        selected: Set<Pair<Long, MeasureUnit>>
    ): List<MissingLine> = lines.mapNotNull { line ->
        val key = line.articleId to line.unit
        if (key !in selected) return@mapNotNull null
        val miss = missing(line.requiredBase, states[key] ?: HaveState.NeedAll)
        if (miss <= 1e-9) null else MissingLine(line.articleId, line.unit, miss, line.sources)
    }
}
