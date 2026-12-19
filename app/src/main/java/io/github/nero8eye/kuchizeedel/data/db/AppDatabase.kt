package io.github.nero8eye.kuchizeedel.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CategoryEntity::class,
        ShoppingListEntity::class,
        ArticleEntity::class,
        ListEntryEntity::class,
        EntrySourceEntity::class,
        RecipeEntity::class,
        RecipeIngredientEntity::class,
        StockEntity::class,
        MealPlanItemEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun listDao(): ListDao
    abstract fun articleDao(): ArticleDao
    abstract fun recipeDao(): RecipeDao
    abstract fun stockDao(): StockDao
    abstract fun mealPlanDao(): MealPlanDao

    companion object {
        val DEFAULT_CATEGORIES = listOf(
            "Obst & Gemüse",
            "Brot & Backwaren",
            "Milchprodukte & Eier",
            "Fleisch & Fisch",
            "Teigwaren, Reis & Getreide",
            "Vorrat & Konserven",
            "Gewürze & Saucen",
            "Süsses & Snacks",
            "Getränke",
            "Tiefkühl",
            "Haushalt & Drogerie",
            "Sonstiges"
        )

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "kuchizeedel.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        DEFAULT_CATEGORIES.forEachIndexed { index, name ->
                            db.execSQL(
                                "INSERT INTO category (name, sortOrder) VALUES (?, ?)",
                                arrayOf<Any>(name, index + 1)
                            )
                        }
                    }
                })
                .build()
    }
}
