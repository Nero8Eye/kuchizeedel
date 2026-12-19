package io.github.nero8eye.kuchizeedel.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int
)

@Entity(tableName = "shopping_list")
data class ShoppingListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Long,
    val createdAt: Long
)

/** How checking off an article on a list affects the stock. */
enum class StockMode { ASK, ALWAYS, NEVER }

/**
 * An article. [ownerListId] null means the article is global; otherwise it is local to that list.
 * [defaultUnit] holds a [io.github.nero8eye.kuchizeedel.domain.MeasureUnit] code.
 */
@Entity(
    tableName = "article",
    foreignKeys = [
        ForeignKey(
            entity = ShoppingListEntity::class,
            parentColumns = ["id"],
            childColumns = ["ownerListId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("ownerListId"), Index("categoryId"), Index("name")]
)
data class ArticleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val defaultUnit: String,
    val categoryId: Long?,
    val ownerListId: Long?,
    val stockMode: StockMode = StockMode.ASK
)

/**
 * A line on a shopping list. [amountBase] is in the base unit [unit] of its group; 0 means no amount.
 * [stockedBase] remembers how much was booked into the stock when the line was checked off.
 */
@Entity(
    tableName = "list_entry",
    foreignKeys = [
        ForeignKey(
            entity = ShoppingListEntity::class,
            parentColumns = ["id"],
            childColumns = ["listId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("listId"), Index("articleId")]
)
data class ListEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val listId: Long,
    val articleId: Long,
    val amountBase: Double,
    val unit: String,
    val note: String = "",
    val checked: Boolean = false,
    val stockedBase: Double = 0.0,
    val createdAt: Long
)

/** Names of the recipes a list entry was calculated from. */
@Entity(
    tableName = "entry_source",
    primaryKeys = ["entryId", "recipeName"],
    foreignKeys = [
        ForeignKey(
            entity = ListEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class EntrySourceEntity(
    val entryId: Long,
    val recipeName: String
)

@Entity(tableName = "recipe")
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val baseServings: Int,
    val steps: String = "",
    val notes: String = "",
    val tags: String = "",
    val photoFile: String? = null
)

/** An ingredient; always refers to a global article. [amountBase] is for the recipe's base servings. */
@Entity(
    tableName = "recipe_ingredient",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("recipeId"), Index("articleId")]
)
data class RecipeIngredientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val articleId: Long,
    val amountBase: Double,
    val unit: String,
    val optional: Boolean = false,
    val sortOrder: Int = 0
)

/** Stock of one article in the base unit of one unit group. */
@Entity(
    tableName = "stock",
    primaryKeys = ["articleId", "unit"],
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class StockEntity(
    val articleId: Long,
    val unit: String,
    val amountBase: Double,
    val updatedAt: Long
)

/** A recipe in the weekly plan. [dayOfWeek] is 1 (Monday) to 7, or null for no day. */
@Entity(
    tableName = "meal_plan_item",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("recipeId")]
)
data class MealPlanItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val servings: Int,
    val dayOfWeek: Int?,
    val transferred: Boolean = false,
    val cooked: Boolean = false
)
