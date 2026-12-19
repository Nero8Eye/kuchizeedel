package io.github.nero8eye.kuchizeedel.data

import androidx.room.withTransaction
import io.github.nero8eye.kuchizeedel.data.db.AppDatabase
import io.github.nero8eye.kuchizeedel.data.db.ArticleEntity
import io.github.nero8eye.kuchizeedel.data.db.CategoryEntity
import io.github.nero8eye.kuchizeedel.data.db.EntrySourceEntity
import io.github.nero8eye.kuchizeedel.data.db.ListEntryEntity
import io.github.nero8eye.kuchizeedel.data.db.MealPlanItemEntity
import io.github.nero8eye.kuchizeedel.data.db.RecipeEntity
import io.github.nero8eye.kuchizeedel.data.db.RecipeIngredientEntity
import io.github.nero8eye.kuchizeedel.data.db.ShoppingListEntity
import io.github.nero8eye.kuchizeedel.data.db.StockEntity
import io.github.nero8eye.kuchizeedel.data.db.StockMode
import io.github.nero8eye.kuchizeedel.data.settings.SettingsRepository
import io.github.nero8eye.kuchizeedel.domain.AggregatedLine
import io.github.nero8eye.kuchizeedel.domain.HaveState
import io.github.nero8eye.kuchizeedel.domain.IngredientInput
import io.github.nero8eye.kuchizeedel.domain.MeasureUnit
import io.github.nero8eye.kuchizeedel.domain.MissingLine
import io.github.nero8eye.kuchizeedel.domain.PlannedRecipe
import io.github.nero8eye.kuchizeedel.domain.Planner
import io.github.nero8eye.kuchizeedel.domain.QuickAddParser
import kotlin.math.max

/** A pending question whether a checked-off entry should be booked into the stock. */
data class StockPrompt(val entryId: Long, val articleId: Long, val articleName: String)

enum class StockAnswer { YES, NO, ALWAYS, NEVER }

/** An ingredient as edited in the recipe form, before it is resolved to an article. */
data class IngredientDraft(
    val articleName: String,
    val amount: Double?,
    val unit: MeasureUnit,
    val optional: Boolean
)

/** A line of the check screen together with its suggested answer. */
data class CheckLine(val line: AggregatedLine, val prefill: HaveState)

/** Single entry point for all reads and writes of app data. */
class Repository(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    val photos: PhotoStore
) {
    val categoryDao = db.categoryDao()
    val listDao = db.listDao()
    val articleDao = db.articleDao()
    val recipeDao = db.recipeDao()
    val stockDao = db.stockDao()
    val mealPlanDao = db.mealPlanDao()

    private fun now() = System.currentTimeMillis()

    // ---------- Lists ----------

    suspend fun createList(name: String, color: Long): Long =
        listDao.insertList(ShoppingListEntity(name = uniqueListName(name), color = color, createdAt = now()))

    suspend fun updateList(list: ShoppingListEntity) = listDao.updateList(list)

    suspend fun deleteList(list: ShoppingListEntity) = listDao.deleteList(list)

    suspend fun uniqueListName(name: String): String {
        val base = name.trim().ifEmpty { "Liste" }
        if (listDao.countByName(base) == 0) return base
        var i = 2
        while (listDao.countByName("$base ($i)") > 0) i++
        return "$base ($i)"
    }

    /**
     * Adds a line typed into the quick-add field, e.g. "500 g Mehl".
     * Existing articles are reused (local before global); unknown names become new articles.
     */
    suspend fun quickAdd(listId: Long, text: String, asLocal: Boolean) {
        val parsed = QuickAddParser.parse(text)
        if (parsed.name.isBlank()) return
        db.withTransaction {
            val article = articleDao.findLocal(parsed.name, listId)
                ?: articleDao.findGlobal(parsed.name)
                ?: run {
                    val unitCode = (parsed.unit ?: MeasureUnit.PIECE).code
                    val id = articleDao.insert(
                        ArticleEntity(
                            name = parsed.name.trim(),
                            defaultUnit = unitCode,
                            categoryId = null,
                            ownerListId = if (asLocal) listId else null
                        )
                    )
                    articleDao.get(id)!!
                }
            val unit = parsed.unit ?: MeasureUnit.fromCode(article.defaultUnit) ?: MeasureUnit.PIECE
            val amountBase = parsed.amount?.let { unit.toBase(it) } ?: 0.0
            mergeIntoList(listId, article.id, unit.base, amountBase, emptyList())
        }
    }

    /** Adds an amount to the open entry of the same article and unit group, or creates a new entry. */
    suspend fun mergeIntoList(
        listId: Long,
        articleId: Long,
        baseUnit: MeasureUnit,
        amountBase: Double,
        sources: List<String>
    ) {
        val existing = listDao.findOpenEntry(listId, articleId, baseUnit.code)
        val entryId = if (existing != null) {
            listDao.updateEntry(existing.copy(amountBase = existing.amountBase + amountBase))
            existing.id
        } else {
            listDao.insertEntry(
                ListEntryEntity(
                    listId = listId,
                    articleId = articleId,
                    amountBase = amountBase,
                    unit = baseUnit.code,
                    createdAt = now()
                )
            )
        }
        if (sources.isNotEmpty()) {
            listDao.insertSources(sources.map { EntrySourceEntity(entryId, it) })
        }
    }

    suspend fun updateEntry(entryId: Long, amountBase: Double, unit: MeasureUnit, note: String) {
        val entry = listDao.getEntry(entryId) ?: return
        listDao.updateEntry(entry.copy(amountBase = amountBase, unit = unit.base.code, note = note.trim()))
    }

    suspend fun deleteEntry(entryId: Long) = listDao.deleteEntry(entryId)

    suspend fun clearChecked(listId: Long) = listDao.deleteChecked(listId)

    /**
     * Checks or unchecks an entry and applies the stock rules.
     * Returns a prompt when the user has to decide whether to book the entry into the stock.
     */
    suspend fun setChecked(entryId: Long, checked: Boolean): StockPrompt? {
        val entry = listDao.getEntry(entryId) ?: return null
        val stockEnabled = settings.current().stockEnabled
        if (!checked) {
            if (entry.stockedBase > 0.0) addStock(entry.articleId, entry.unit, -entry.stockedBase)
            listDao.updateEntry(entry.copy(checked = false, stockedBase = 0.0))
            return null
        }
        listDao.updateEntry(entry.copy(checked = true))
        if (!stockEnabled || entry.amountBase <= 0.0) return null
        val article = articleDao.get(entry.articleId) ?: return null
        return when (article.stockMode) {
            StockMode.ALWAYS -> {
                bookEntryIntoStock(entryId)
                null
            }
            StockMode.NEVER -> null
            StockMode.ASK -> StockPrompt(entryId, article.id, article.name)
        }
    }

    suspend fun answerStockPrompt(prompt: StockPrompt, answer: StockAnswer) {
        val article = articleDao.get(prompt.articleId) ?: return
        when (answer) {
            StockAnswer.YES -> bookEntryIntoStock(prompt.entryId)
            StockAnswer.NO -> Unit
            StockAnswer.ALWAYS -> {
                articleDao.update(article.copy(stockMode = StockMode.ALWAYS))
                bookEntryIntoStock(prompt.entryId)
            }
            StockAnswer.NEVER -> articleDao.update(article.copy(stockMode = StockMode.NEVER))
        }
    }

    private suspend fun bookEntryIntoStock(entryId: Long) {
        val entry = listDao.getEntry(entryId) ?: return
        if (!entry.checked || entry.stockedBase > 0.0 || entry.amountBase <= 0.0) return
        addStock(entry.articleId, entry.unit, entry.amountBase)
        listDao.updateEntry(entry.copy(stockedBase = entry.amountBase))
    }

    // ---------- Articles ----------

    /** Creates an article; returns null when an article of that name already exists in the same scope. */
    suspend fun createArticle(
        name: String,
        categoryId: Long?,
        defaultUnit: MeasureUnit,
        ownerListId: Long?
    ): Long? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val existing = if (ownerListId == null) articleDao.findGlobal(clean) else articleDao.findLocal(clean, ownerListId)
        if (existing != null) return null
        return articleDao.insert(
            ArticleEntity(
                name = clean,
                defaultUnit = defaultUnit.code,
                categoryId = categoryId,
                ownerListId = ownerListId
            )
        )
    }

    /** Saves changes to an article; returns false when the new name collides with another article. */
    suspend fun updateArticle(article: ArticleEntity): Boolean {
        val clean = article.name.trim()
        if (clean.isEmpty()) return false
        val other = if (article.ownerListId == null) {
            articleDao.findGlobal(clean)
        } else {
            articleDao.findLocal(clean, article.ownerListId)
        }
        if (other != null && other.id != article.id) return false
        articleDao.update(article.copy(name = clean))
        return true
    }

    /** Deletes an article unless recipes use it; returns the names of the blocking recipes. */
    suspend fun deleteArticle(articleId: Long): List<String> {
        val users = articleDao.recipesUsing(articleId)
        if (users.isEmpty()) articleDao.delete(articleId)
        return users
    }

    /** Makes a local article global, merging it into an existing global article of the same name. */
    suspend fun promoteToGlobal(articleId: Long) {
        db.withTransaction {
            val local = articleDao.get(articleId) ?: return@withTransaction
            if (local.ownerListId == null) return@withTransaction
            val global = articleDao.findGlobal(local.name)
            if (global == null) {
                articleDao.update(local.copy(ownerListId = null))
            } else {
                listDao.moveEntriesToArticle(local.id, global.id)
                for (s in stockDao.all().filter { it.articleId == local.id }) {
                    addStock(global.id, s.unit, s.amountBase)
                }
                articleDao.delete(local.id)
            }
        }
    }

    /** Returns the global article of that name, creating it when needed. */
    suspend fun ensureGlobalArticle(name: String, unit: MeasureUnit, categoryName: String? = null): ArticleEntity {
        articleDao.findGlobal(name.trim())?.let { return it }
        val categoryId = categoryName?.let { ensureCategory(it) }
        val id = articleDao.insert(
            ArticleEntity(name = name.trim(), defaultUnit = unit.code, categoryId = categoryId, ownerListId = null)
        )
        return articleDao.get(id)!!
    }

    // ---------- Categories ----------

    suspend fun ensureCategory(name: String): Long? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        categoryDao.findByName(clean)?.let { return it.id }
        return categoryDao.insert(CategoryEntity(name = clean, sortOrder = categoryDao.maxSort() + 1))
    }

    suspend fun addCategory(name: String) {
        ensureCategory(name)
    }

    suspend fun renameCategory(category: CategoryEntity, name: String) {
        if (name.isBlank()) return
        categoryDao.update(category.copy(name = name.trim()))
    }

    suspend fun deleteCategory(category: CategoryEntity) = categoryDao.delete(category)

    /** Moves a category one place up (-1) or down (+1) and renumbers all categories. */
    suspend fun moveCategory(category: CategoryEntity, direction: Int) {
        val all = categoryDao.all().toMutableList()
        val index = all.indexOfFirst { it.id == category.id }
        val target = index + direction
        if (index < 0 || target !in all.indices) return
        val item = all.removeAt(index)
        all.add(target, item)
        categoryDao.updateAll(all.mapIndexed { i, c -> c.copy(sortOrder = i + 1) })
    }

    // ---------- Recipes ----------

    /** Saves a recipe with its ingredients; unknown ingredient names become global articles. */
    suspend fun saveRecipe(recipe: RecipeEntity, ingredients: List<IngredientDraft>): Long =
        db.withTransaction {
            val id = if (recipe.id == 0L) recipeDao.insert(recipe) else {
                recipeDao.update(recipe)
                recipe.id
            }
            recipeDao.deleteIngredients(id)
            val rows = ingredients.filter { it.articleName.isNotBlank() }.mapIndexed { index, draft ->
                val article = ensureGlobalArticle(draft.articleName, draft.unit)
                RecipeIngredientEntity(
                    recipeId = id,
                    articleId = article.id,
                    amountBase = draft.amount?.let { draft.unit.toBase(it) } ?: 0.0,
                    unit = draft.unit.base.code,
                    optional = draft.optional,
                    sortOrder = index
                )
            }
            recipeDao.insertIngredients(rows)
            id
        }

    suspend fun deleteRecipe(recipeId: Long) {
        val recipe = recipeDao.get(recipeId) ?: return
        recipeDao.delete(recipeId)
        photos.delete(recipe.photoFile)
    }

    suspend fun plannedRecipe(recipeId: Long, servings: Int): PlannedRecipe? {
        val recipe = recipeDao.get(recipeId) ?: return null
        val ingredients = recipeDao.ingredients(recipeId).map {
            IngredientInput(
                articleId = it.ingredient.articleId,
                articleName = it.articleName,
                amountBase = it.ingredient.amountBase,
                unit = MeasureUnit.fromCode(it.ingredient.unit) ?: MeasureUnit.PIECE,
                optional = it.ingredient.optional
            )
        }
        return PlannedRecipe(recipe.name, recipe.baseServings, servings, ingredients)
    }

    /** Removes the scaled amounts of a cooked recipe from the stock. */
    suspend fun cookRecipe(recipeId: Long, servings: Int) {
        val planned = plannedRecipe(recipeId, servings) ?: return
        for (line in Planner.aggregate(listOf(planned))) {
            addStock(line.articleId, line.unit.code, -line.requiredBase)
        }
    }

    // ---------- Meal plan ----------

    suspend fun addToPlan(recipeId: Long, servings: Int, dayOfWeek: Int?) {
        mealPlanDao.insert(MealPlanItemEntity(recipeId = recipeId, servings = servings, dayOfWeek = dayOfWeek))
    }

    suspend fun updatePlanItem(item: MealPlanItemEntity) = mealPlanDao.update(item)

    suspend fun deletePlanItem(id: Long) = mealPlanDao.delete(id)

    suspend fun deleteCookedPlanItems() = mealPlanDao.deleteCooked()

    suspend fun cookPlanItem(id: Long) {
        val item = mealPlanDao.get(id) ?: return
        if (item.cooked) return
        if (settings.current().stockEnabled) cookRecipe(item.recipeId, item.servings)
        mealPlanDao.update(item.copy(cooked = true))
    }

    /** All plan items that are neither on a list yet nor cooked, ready for the check screen. */
    suspend fun pendingPlan(): Pair<List<Long>, List<PlannedRecipe>> {
        val items = mealPlanDao.pending()
        val planned = items.mapNotNull { plannedRecipe(it.recipeId, it.servings) }
        return items.map { it.id } to planned
    }

    suspend fun markTransferred(ids: List<Long>) {
        if (ids.isNotEmpty()) mealPlanDao.markTransferred(ids)
    }

    // ---------- Check screen ----------

    suspend fun buildCheckLines(recipes: List<PlannedRecipe>): List<CheckLine> {
        val stockEnabled = settings.current().stockEnabled
        return Planner.aggregate(recipes).map { line ->
            val stock = if (stockEnabled) stockDao.get(line.articleId, line.unit.code)?.amountBase ?: 0.0 else 0.0
            CheckLine(line, Planner.prefill(line.requiredBase, stock))
        }
    }

    /** Writes the missing lines onto a list (an existing one, or a new one named [newListName]). */
    suspend fun applyToList(targetListId: Long?, newListName: String?, missing: List<MissingLine>): Long =
        db.withTransaction {
            val listId = targetListId ?: createList(newListName ?: "Einkauf", DEFAULT_LIST_COLOR)
            for (m in missing) mergeIntoList(listId, m.articleId, m.unit, m.missingBase, m.sources)
            listId
        }

    // ---------- Stock ----------

    suspend fun addStock(articleId: Long, unitCode: String, deltaBase: Double) {
        val current = stockDao.get(articleId, unitCode)?.amountBase ?: 0.0
        setStock(articleId, unitCode, max(0.0, current + deltaBase))
    }

    suspend fun setStock(articleId: Long, unitCode: String, amountBase: Double) {
        if (amountBase <= 1e-9) {
            stockDao.delete(articleId, unitCode)
        } else {
            stockDao.upsert(StockEntity(articleId, unitCode, amountBase, now()))
        }
    }

    companion object {
        const val DEFAULT_LIST_COLOR = 0xFFB5452BL
    }
}
