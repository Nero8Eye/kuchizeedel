package io.github.nero8eye.kuchizeedel.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class ListSummary(
    @Embedded val list: ShoppingListEntity,
    val openCount: Int
)

data class EntryRow(
    @Embedded val entry: ListEntryEntity,
    val articleName: String,
    val articleOwnerListId: Long?,
    val stockMode: StockMode,
    val categoryName: String?,
    val categorySort: Int?,
    val sources: String?
)

data class ArticleRow(
    @Embedded val article: ArticleEntity,
    val categoryName: String?,
    val listName: String?
)

data class IngredientRow(
    @Embedded val ingredient: RecipeIngredientEntity,
    val articleName: String,
    val categoryName: String?
)

data class StockRow(
    @Embedded val stock: StockEntity,
    val articleName: String,
    val categoryName: String?,
    val categorySort: Int?
)

data class MealPlanRow(
    @Embedded val item: MealPlanItemEntity,
    val recipeName: String,
    val baseServings: Int
)

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category ORDER BY sortOrder, name COLLATE NOCASE")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category ORDER BY sortOrder")
    suspend fun all(): List<CategoryEntity>

    @Query("SELECT * FROM category WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): CategoryEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM category")
    suspend fun maxSort(): Int

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Update
    suspend fun updateAll(categories: List<CategoryEntity>)

    @Delete
    suspend fun delete(category: CategoryEntity)
}

@Dao
interface ListDao {
    @Query(
        """
        SELECT l.*, (SELECT COUNT(*) FROM list_entry e WHERE e.listId = l.id AND e.checked = 0) AS openCount
        FROM shopping_list l ORDER BY l.createdAt
        """
    )
    fun observeSummaries(): Flow<List<ListSummary>>

    @Query("SELECT * FROM shopping_list ORDER BY createdAt")
    fun observeLists(): Flow<List<ShoppingListEntity>>

    @Query("SELECT * FROM shopping_list ORDER BY createdAt")
    suspend fun allLists(): List<ShoppingListEntity>

    @Query("SELECT * FROM shopping_list WHERE id = :id")
    fun observeList(id: Long): Flow<ShoppingListEntity?>

    @Query("SELECT * FROM shopping_list WHERE id = :id")
    suspend fun getList(id: Long): ShoppingListEntity?

    @Query("SELECT COUNT(*) FROM shopping_list WHERE name = :name COLLATE NOCASE")
    suspend fun countByName(name: String): Int

    @Insert
    suspend fun insertList(list: ShoppingListEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLists(lists: List<ShoppingListEntity>)

    @Update
    suspend fun updateList(list: ShoppingListEntity)

    @Delete
    suspend fun deleteList(list: ShoppingListEntity)

    @Query(
        """
        SELECT e.*, a.name AS articleName, a.ownerListId AS articleOwnerListId, a.stockMode AS stockMode,
               c.name AS categoryName, c.sortOrder AS categorySort,
               (SELECT GROUP_CONCAT(s.recipeName, ', ') FROM entry_source s WHERE s.entryId = e.id) AS sources
        FROM list_entry e
        JOIN article a ON a.id = e.articleId
        LEFT JOIN category c ON c.id = a.categoryId
        WHERE e.listId = :listId
        ORDER BY e.checked, COALESCE(c.sortOrder, 9999), a.name COLLATE NOCASE
        """
    )
    fun observeEntries(listId: Long): Flow<List<EntryRow>>

    @Query(
        """
        SELECT e.*, a.name AS articleName, a.ownerListId AS articleOwnerListId, a.stockMode AS stockMode,
               c.name AS categoryName, c.sortOrder AS categorySort,
               (SELECT GROUP_CONCAT(s.recipeName, ', ') FROM entry_source s WHERE s.entryId = e.id) AS sources
        FROM list_entry e
        JOIN article a ON a.id = e.articleId
        LEFT JOIN category c ON c.id = a.categoryId
        WHERE e.listId = :listId
        ORDER BY e.checked, COALESCE(c.sortOrder, 9999), a.name COLLATE NOCASE
        """
    )
    suspend fun entries(listId: Long): List<EntryRow>

    @Query("SELECT * FROM list_entry WHERE id = :id")
    suspend fun getEntry(id: Long): ListEntryEntity?

    @Query(
        "SELECT * FROM list_entry WHERE listId = :listId AND articleId = :articleId AND unit = :unit AND checked = 0 LIMIT 1"
    )
    suspend fun findOpenEntry(listId: Long, articleId: Long, unit: String): ListEntryEntity?

    @Query("SELECT * FROM list_entry")
    suspend fun allEntries(): List<ListEntryEntity>

    @Insert
    suspend fun insertEntry(entry: ListEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<ListEntryEntity>)

    @Update
    suspend fun updateEntry(entry: ListEntryEntity)

    @Query("DELETE FROM list_entry WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Query("DELETE FROM list_entry WHERE listId = :listId AND checked = 1")
    suspend fun deleteChecked(listId: Long)

    @Query("UPDATE list_entry SET articleId = :toArticleId WHERE articleId = :fromArticleId")
    suspend fun moveEntriesToArticle(fromArticleId: Long, toArticleId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSource(source: EntrySourceEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSources(sources: List<EntrySourceEntity>)

    @Query("SELECT recipeName FROM entry_source WHERE entryId = :entryId")
    suspend fun sourcesFor(entryId: Long): List<String>

    @Query("SELECT * FROM entry_source")
    suspend fun allSources(): List<EntrySourceEntity>
}

@Dao
interface ArticleDao {
    @Query(
        """
        SELECT a.*, c.name AS categoryName, NULL AS listName
        FROM article a LEFT JOIN category c ON c.id = a.categoryId
        WHERE a.ownerListId IS NULL
        ORDER BY a.name COLLATE NOCASE
        """
    )
    fun observeGlobal(): Flow<List<ArticleRow>>

    @Query(
        """
        SELECT a.*, c.name AS categoryName, l.name AS listName
        FROM article a
        LEFT JOIN category c ON c.id = a.categoryId
        JOIN shopping_list l ON l.id = a.ownerListId
        ORDER BY l.createdAt, a.name COLLATE NOCASE
        """
    )
    fun observeLocal(): Flow<List<ArticleRow>>

    @Query(
        "SELECT * FROM article WHERE ownerListId IS NULL OR ownerListId = :listId ORDER BY name COLLATE NOCASE"
    )
    fun observeAvailableFor(listId: Long): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM article WHERE ownerListId IS NULL ORDER BY name COLLATE NOCASE")
    fun observeGlobalArticles(): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM article WHERE id = :id")
    suspend fun get(id: Long): ArticleEntity?

    @Query("SELECT * FROM article WHERE ownerListId IS NULL AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findGlobal(name: String): ArticleEntity?

    @Query("SELECT * FROM article WHERE ownerListId = :listId AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findLocal(name: String, listId: Long): ArticleEntity?

    @Query(
        """
        SELECT DISTINCT r.name FROM recipe_ingredient i JOIN recipe r ON r.id = i.recipeId
        WHERE i.articleId = :articleId ORDER BY r.name COLLATE NOCASE
        """
    )
    suspend fun recipesUsing(articleId: Long): List<String>

    @Query("SELECT * FROM article")
    suspend fun all(): List<ArticleEntity>

    @Insert
    suspend fun insert(article: ArticleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(articles: List<ArticleEntity>)

    @Update
    suspend fun update(article: ArticleEntity)

    @Query("DELETE FROM article WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface RecipeDao {
    @Query("SELECT * FROM recipe ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<RecipeEntity>>

    @Query("SELECT * FROM recipe WHERE id = :id")
    fun observe(id: Long): Flow<RecipeEntity?>

    @Query("SELECT * FROM recipe WHERE id = :id")
    suspend fun get(id: Long): RecipeEntity?

    @Query("SELECT COUNT(*) FROM recipe WHERE name = :name COLLATE NOCASE")
    suspend fun countByName(name: String): Int

    @Query("SELECT * FROM recipe")
    suspend fun all(): List<RecipeEntity>

    @Insert
    suspend fun insert(recipe: RecipeEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(recipes: List<RecipeEntity>)

    @Update
    suspend fun update(recipe: RecipeEntity)

    @Query("DELETE FROM recipe WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        """
        SELECT i.*, a.name AS articleName, c.name AS categoryName
        FROM recipe_ingredient i
        JOIN article a ON a.id = i.articleId
        LEFT JOIN category c ON c.id = a.categoryId
        WHERE i.recipeId = :recipeId
        ORDER BY i.sortOrder
        """
    )
    fun observeIngredients(recipeId: Long): Flow<List<IngredientRow>>

    @Query(
        """
        SELECT i.*, a.name AS articleName, c.name AS categoryName
        FROM recipe_ingredient i
        JOIN article a ON a.id = i.articleId
        LEFT JOIN category c ON c.id = a.categoryId
        WHERE i.recipeId = :recipeId
        ORDER BY i.sortOrder
        """
    )
    suspend fun ingredients(recipeId: Long): List<IngredientRow>

    @Query("SELECT * FROM recipe_ingredient")
    suspend fun allIngredients(): List<RecipeIngredientEntity>

    @Insert
    suspend fun insertIngredients(ingredients: List<RecipeIngredientEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIngredientsWithIds(ingredients: List<RecipeIngredientEntity>)

    @Query("DELETE FROM recipe_ingredient WHERE recipeId = :recipeId")
    suspend fun deleteIngredients(recipeId: Long)

    @Query("UPDATE recipe_ingredient SET articleId = :toArticleId WHERE articleId = :fromArticleId")
    suspend fun moveIngredientsToArticle(fromArticleId: Long, toArticleId: Long)
}

@Dao
interface StockDao {
    @Query(
        """
        SELECT s.*, a.name AS articleName, c.name AS categoryName, c.sortOrder AS categorySort
        FROM stock s
        JOIN article a ON a.id = s.articleId
        LEFT JOIN category c ON c.id = a.categoryId
        WHERE s.amountBase > 0
        ORDER BY COALESCE(c.sortOrder, 9999), a.name COLLATE NOCASE
        """
    )
    fun observeRows(): Flow<List<StockRow>>

    @Query("SELECT * FROM stock WHERE articleId = :articleId AND unit = :unit")
    suspend fun get(articleId: Long, unit: String): StockEntity?

    @Query("SELECT * FROM stock")
    suspend fun all(): List<StockEntity>

    @Upsert
    suspend fun upsert(stock: StockEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(stock: List<StockEntity>)

    @Query("DELETE FROM stock WHERE articleId = :articleId AND unit = :unit")
    suspend fun delete(articleId: Long, unit: String)
}

@Dao
interface MealPlanDao {
    @Query(
        """
        SELECT m.*, r.name AS recipeName, r.baseServings AS baseServings
        FROM meal_plan_item m JOIN recipe r ON r.id = m.recipeId
        ORDER BY COALESCE(m.dayOfWeek, 0), m.id
        """
    )
    fun observeRows(): Flow<List<MealPlanRow>>

    @Query("SELECT * FROM meal_plan_item WHERE id = :id")
    suspend fun get(id: Long): MealPlanItemEntity?

    @Query("SELECT * FROM meal_plan_item WHERE transferred = 0 AND cooked = 0")
    suspend fun pending(): List<MealPlanItemEntity>

    @Query("SELECT * FROM meal_plan_item")
    suspend fun all(): List<MealPlanItemEntity>

    @Insert
    suspend fun insert(item: MealPlanItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MealPlanItemEntity>)

    @Update
    suspend fun update(item: MealPlanItemEntity)

    @Query("DELETE FROM meal_plan_item WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM meal_plan_item WHERE cooked = 1")
    suspend fun deleteCooked()

    @Query("UPDATE meal_plan_item SET transferred = 1 WHERE id IN (:ids)")
    suspend fun markTransferred(ids: List<Long>)
}
