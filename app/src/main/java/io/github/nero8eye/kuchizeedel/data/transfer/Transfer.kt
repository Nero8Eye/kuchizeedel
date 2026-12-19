package io.github.nero8eye.kuchizeedel.data.transfer

import androidx.room.withTransaction
import io.github.nero8eye.kuchizeedel.data.PhotoStore
import io.github.nero8eye.kuchizeedel.data.Repository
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
import io.github.nero8eye.kuchizeedel.domain.AmountFormatter
import io.github.nero8eye.kuchizeedel.domain.MeasureUnit
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** What an import created, for the confirmation shown to the user. */
data class ImportResult(
    val kind: Kind,
    val name: String,
    val itemCount: Int,
    val newArticles: List<String>
) {
    enum class Kind { LIST, RECIPE }
}

class UnknownFileException : Exception("Unbekanntes Dateiformat")

/** Export, import and full backup. Lists are JSON files, recipes and backups are ZIP files. */
class Transfer(
    private val db: AppDatabase,
    private val repo: Repository,
    private val photos: PhotoStore
) {

    // ---------- Shopping lists ----------

    suspend fun exportList(listId: Long): String {
        val list = repo.listDao.getList(listId) ?: error("Liste nicht gefunden")
        val entries = JSONArray()
        for (row in repo.listDao.entries(listId)) {
            entries.put(
                JSONObject()
                    .put("article", row.articleName)
                    .put("category", row.categoryName ?: JSONObject.NULL)
                    .put("scope", if (row.articleOwnerListId == null) "global" else "local")
                    .put("quantity", row.entry.amountBase)
                    .put("unit", row.entry.unit)
                    .put("note", row.entry.note)
                    .put("checked", row.entry.checked)
                    .put("sources", JSONArray(repo.listDao.sourcesFor(row.entry.id)))
            )
        }
        return JSONObject()
            .put("format", LIST_FORMAT)
            .put("version", 1)
            .put("name", list.name)
            .put("color", list.color)
            .put("entries", entries)
            .toString(2)
    }

    suspend fun exportListAsText(listId: Long, rounding: Boolean): String {
        val list = repo.listDao.getList(listId) ?: return ""
        val lines = repo.listDao.entries(listId).filter { !it.entry.checked }.map { row ->
            val unit = MeasureUnit.fromCode(row.entry.unit) ?: MeasureUnit.PIECE
            val amount = AmountFormatter.format(row.entry.amountBase, unit, rounding)
            val note = if (row.entry.note.isNotBlank()) " (${row.entry.note})" else ""
            "☐ ${row.articleName}${if (amount.isNotEmpty()) " $amount" else ""}$note"
        }
        return (listOf(list.name, "") + lines).joinToString("\n")
    }

    private suspend fun importList(json: JSONObject): ImportResult = db.withTransaction {
        val name = json.optString("name", "Importierte Liste")
        val color = json.optLong("color", Repository.DEFAULT_LIST_COLOR)
        val listId = repo.createList(name, color)
        val created = mutableListOf<String>()
        val entries = json.optJSONArray("entries") ?: JSONArray()
        for (i in 0 until entries.length()) {
            val e = entries.getJSONObject(i)
            val articleName = e.optString("article").trim()
            if (articleName.isEmpty()) continue
            val unit = MeasureUnit.fromCode(e.optString("unit"))?.base ?: MeasureUnit.PIECE
            val categoryName = if (e.isNull("category")) null else e.optString("category")
            val categoryId = categoryName?.let { repo.ensureCategory(it) }
            // Global names are linked to existing global articles; everything else lands local in the new list.
            val article = (if (e.optString("scope") == "global") repo.articleDao.findGlobal(articleName) else null)
                ?: repo.articleDao.findLocal(articleName, listId)
                ?: run {
                    created += articleName
                    val id = repo.articleDao.insert(
                        ArticleEntity(
                            name = articleName,
                            defaultUnit = unit.code,
                            categoryId = categoryId,
                            ownerListId = listId
                        )
                    )
                    repo.articleDao.get(id)!!
                }
            val sources = e.optJSONArray("sources")?.let { arr -> (0 until arr.length()).map { arr.getString(it) } }
                ?: emptyList()
            val entryId = repo.listDao.insertEntry(
                ListEntryEntity(
                    listId = listId,
                    articleId = article.id,
                    amountBase = e.optDouble("quantity", 0.0).let { if (it.isNaN()) 0.0 else it },
                    unit = unit.code,
                    note = e.optString("note", ""),
                    checked = e.optBoolean("checked", false),
                    createdAt = System.currentTimeMillis()
                )
            )
            repo.listDao.insertSources(sources.map { EntrySourceEntity(entryId, it) })
        }
        ImportResult(ImportResult.Kind.LIST, repo.listDao.getList(listId)?.name ?: name, entries.length(), created)
    }

    // ---------- Recipes ----------

    suspend fun exportRecipe(recipeId: Long): ByteArray {
        val recipe = repo.recipeDao.get(recipeId) ?: error("Rezept nicht gefunden")
        val ingredients = JSONArray()
        for (row in repo.recipeDao.ingredients(recipeId)) {
            ingredients.put(
                JSONObject()
                    .put("article", row.articleName)
                    .put("category", row.categoryName ?: JSONObject.NULL)
                    .put("quantity", row.ingredient.amountBase)
                    .put("unit", row.ingredient.unit)
                    .put("optional", row.ingredient.optional)
            )
        }
        val json = JSONObject()
            .put("format", RECIPE_FORMAT)
            .put("version", 1)
            .put("name", recipe.name)
            .put("baseServings", recipe.baseServings)
            .put("steps", recipe.steps)
            .put("notes", recipe.notes)
            .put("tags", recipe.tags)
            .put("ingredients", ingredients)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(RECIPE_JSON))
            zip.write(json.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            val photo = recipe.photoFile?.let { photos.file(it) }
            if (photo != null && photo.exists()) {
                zip.putNextEntry(ZipEntry(RECIPE_PHOTO))
                photo.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private suspend fun importRecipe(json: JSONObject, photo: ByteArray?): ImportResult {
        val created = mutableListOf<String>()
        val recipeId = db.withTransaction {
            var name = json.optString("name", "Importiertes Rezept").trim().ifEmpty { "Importiertes Rezept" }
            if (repo.recipeDao.countByName(name) > 0) {
                var i = 2
                while (repo.recipeDao.countByName("$name ($i)") > 0) i++
                name = "$name ($i)"
            }
            val photoName = photo?.let { photos.importBytes(it) }
            val id = repo.recipeDao.insert(
                RecipeEntity(
                    name = name,
                    baseServings = json.optInt("baseServings", 4).coerceAtLeast(1),
                    steps = json.optString("steps", ""),
                    notes = json.optString("notes", ""),
                    tags = json.optString("tags", ""),
                    photoFile = photoName
                )
            )
            val arr = json.optJSONArray("ingredients") ?: JSONArray()
            val rows = mutableListOf<RecipeIngredientEntity>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val articleName = o.optString("article").trim()
                if (articleName.isEmpty()) continue
                val unit = MeasureUnit.fromCode(o.optString("unit"))?.base ?: MeasureUnit.PIECE
                if (repo.articleDao.findGlobal(articleName) == null) created += articleName
                val category = if (o.isNull("category")) null else o.optString("category")
                val article = repo.ensureGlobalArticle(articleName, unit, category)
                rows += RecipeIngredientEntity(
                    recipeId = id,
                    articleId = article.id,
                    amountBase = o.optDouble("quantity", 0.0).let { if (it.isNaN()) 0.0 else it },
                    unit = unit.code,
                    optional = o.optBoolean("optional", false),
                    sortOrder = i
                )
            }
            repo.recipeDao.insertIngredients(rows)
            id
        }
        val recipe = repo.recipeDao.get(recipeId)
        return ImportResult(ImportResult.Kind.RECIPE, recipe?.name ?: "", json.optJSONArray("ingredients")?.length() ?: 0, created)
    }

    // ---------- Import entry point ----------

    /** Imports a list file (JSON) or a recipe file (ZIP). Backups are restored separately. */
    suspend fun importFile(bytes: ByteArray): ImportResult {
        if (isZip(bytes)) {
            val files = readZip(bytes)
            val recipeJson = files[RECIPE_JSON] ?: throw UnknownFileException()
            val json = JSONObject(String(recipeJson, Charsets.UTF_8))
            if (json.optString("format") != RECIPE_FORMAT) throw UnknownFileException()
            return importRecipe(json, files[RECIPE_PHOTO])
        }
        val json = runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrNull() ?: throw UnknownFileException()
        if (json.optString("format") != LIST_FORMAT) throw UnknownFileException()
        return importList(json)
    }

    // ---------- Full backup ----------

    suspend fun writeBackup(out: OutputStream) {
        val categories = JSONArray().also { arr ->
            repo.categoryDao.all().forEach {
                arr.put(JSONObject().put("id", it.id).put("name", it.name).put("sortOrder", it.sortOrder))
            }
        }
        val lists = JSONArray().also { arr ->
            repo.listDao.allLists().forEach {
                arr.put(
                    JSONObject().put("id", it.id).put("name", it.name).put("color", it.color)
                        .put("createdAt", it.createdAt)
                )
            }
        }
        val articles = JSONArray().also { arr ->
            repo.articleDao.all().forEach {
                arr.put(
                    JSONObject().put("id", it.id).put("name", it.name).put("defaultUnit", it.defaultUnit)
                        .put("categoryId", it.categoryId ?: JSONObject.NULL)
                        .put("ownerListId", it.ownerListId ?: JSONObject.NULL)
                        .put("stockMode", it.stockMode.name)
                )
            }
        }
        val entries = JSONArray().also { arr ->
            repo.listDao.allEntries().forEach {
                arr.put(
                    JSONObject().put("id", it.id).put("listId", it.listId).put("articleId", it.articleId)
                        .put("amountBase", it.amountBase).put("unit", it.unit).put("note", it.note)
                        .put("checked", it.checked).put("stockedBase", it.stockedBase)
                        .put("createdAt", it.createdAt)
                )
            }
        }
        val sources = JSONArray().also { arr ->
            repo.listDao.allSources().forEach {
                arr.put(JSONObject().put("entryId", it.entryId).put("recipeName", it.recipeName))
            }
        }
        val recipes = JSONArray().also { arr ->
            repo.recipeDao.all().forEach {
                arr.put(
                    JSONObject().put("id", it.id).put("name", it.name).put("baseServings", it.baseServings)
                        .put("steps", it.steps).put("notes", it.notes).put("tags", it.tags)
                        .put("photoFile", it.photoFile ?: JSONObject.NULL)
                )
            }
        }
        val ingredients = JSONArray().also { arr ->
            repo.recipeDao.allIngredients().forEach {
                arr.put(
                    JSONObject().put("id", it.id).put("recipeId", it.recipeId).put("articleId", it.articleId)
                        .put("amountBase", it.amountBase).put("unit", it.unit).put("optional", it.optional)
                        .put("sortOrder", it.sortOrder)
                )
            }
        }
        val stock = JSONArray().also { arr ->
            repo.stockDao.all().forEach {
                arr.put(
                    JSONObject().put("articleId", it.articleId).put("unit", it.unit)
                        .put("amountBase", it.amountBase).put("updatedAt", it.updatedAt)
                )
            }
        }
        val plan = JSONArray().also { arr ->
            repo.mealPlanDao.all().forEach {
                arr.put(
                    JSONObject().put("id", it.id).put("recipeId", it.recipeId).put("servings", it.servings)
                        .put("dayOfWeek", it.dayOfWeek ?: JSONObject.NULL).put("transferred", it.transferred)
                        .put("cooked", it.cooked)
                )
            }
        }
        val json = JSONObject()
            .put("format", BACKUP_FORMAT)
            .put("version", 1)
            .put("createdAt", System.currentTimeMillis())
            .put("categories", categories)
            .put("lists", lists)
            .put("articles", articles)
            .put("entries", entries)
            .put("sources", sources)
            .put("recipes", recipes)
            .put("ingredients", ingredients)
            .put("stock", stock)
            .put("mealPlan", plan)

        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BACKUP_JSON))
            zip.write(json.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            photos.directory.listFiles()?.forEach { file ->
                zip.putNextEntry(ZipEntry("$PHOTO_DIR${file.name}"))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Replaces all app data with the content of a backup. The file is fully parsed before anything is deleted. */
    suspend fun restoreBackup(input: InputStream) {
        val files = readZip(input.readBytes())
        val raw = files[BACKUP_JSON] ?: throw UnknownFileException()
        val json = JSONObject(String(raw, Charsets.UTF_8))
        if (json.optString("format") != BACKUP_FORMAT) throw UnknownFileException()

        val categories = json.objects("categories").map {
            CategoryEntity(it.getLong("id"), it.getString("name"), it.getInt("sortOrder"))
        }
        val lists = json.objects("lists").map {
            ShoppingListEntity(it.getLong("id"), it.getString("name"), it.getLong("color"), it.getLong("createdAt"))
        }
        val articles = json.objects("articles").map {
            ArticleEntity(
                id = it.getLong("id"),
                name = it.getString("name"),
                defaultUnit = it.getString("defaultUnit"),
                categoryId = it.optLongOrNull("categoryId"),
                ownerListId = it.optLongOrNull("ownerListId"),
                stockMode = runCatching { StockMode.valueOf(it.getString("stockMode")) }.getOrDefault(StockMode.ASK)
            )
        }
        val entries = json.objects("entries").map {
            ListEntryEntity(
                id = it.getLong("id"),
                listId = it.getLong("listId"),
                articleId = it.getLong("articleId"),
                amountBase = it.getDouble("amountBase"),
                unit = it.getString("unit"),
                note = it.optString("note", ""),
                checked = it.optBoolean("checked", false),
                stockedBase = it.optDouble("stockedBase", 0.0),
                createdAt = it.optLong("createdAt", 0L)
            )
        }
        val sources = json.objects("sources").map { EntrySourceEntity(it.getLong("entryId"), it.getString("recipeName")) }
        val recipes = json.objects("recipes").map {
            RecipeEntity(
                id = it.getLong("id"),
                name = it.getString("name"),
                baseServings = it.getInt("baseServings"),
                steps = it.optString("steps", ""),
                notes = it.optString("notes", ""),
                tags = it.optString("tags", ""),
                photoFile = if (it.isNull("photoFile")) null else it.getString("photoFile")
            )
        }
        val ingredients = json.objects("ingredients").map {
            RecipeIngredientEntity(
                id = it.getLong("id"),
                recipeId = it.getLong("recipeId"),
                articleId = it.getLong("articleId"),
                amountBase = it.getDouble("amountBase"),
                unit = it.getString("unit"),
                optional = it.optBoolean("optional", false),
                sortOrder = it.optInt("sortOrder", 0)
            )
        }
        val stock = json.objects("stock").map {
            StockEntity(it.getLong("articleId"), it.getString("unit"), it.getDouble("amountBase"), it.optLong("updatedAt", 0L))
        }
        val plan = json.objects("mealPlan").map {
            MealPlanItemEntity(
                id = it.getLong("id"),
                recipeId = it.getLong("recipeId"),
                servings = it.getInt("servings"),
                dayOfWeek = if (it.isNull("dayOfWeek")) null else it.getInt("dayOfWeek"),
                transferred = it.optBoolean("transferred", false),
                cooked = it.optBoolean("cooked", false)
            )
        }

        db.clearAllTables()
        db.withTransaction {
            repo.categoryDao.insertAll(categories)
            repo.listDao.insertLists(lists)
            repo.articleDao.insertAll(articles)
            repo.listDao.insertEntries(entries)
            repo.listDao.insertSources(sources)
            repo.recipeDao.insertAll(recipes)
            repo.recipeDao.insertIngredientsWithIds(ingredients)
            repo.stockDao.insertAll(stock)
            repo.mealPlanDao.insertAll(plan)
        }

        photos.directory.listFiles()?.forEach { it.delete() }
        for ((path, bytes) in files) {
            if (path.startsWith(PHOTO_DIR) && path.length > PHOTO_DIR.length) {
                val name = path.removePrefix(PHOTO_DIR)
                if (!name.contains('/') && !name.contains("..")) photos.file(name).writeBytes(bytes)
            }
        }
    }

    // ---------- Helpers ----------

    private fun isZip(bytes: ByteArray) = bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    private fun readZip(bytes: ByteArray): Map<String, ByteArray> {
        val result = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) result[entry.name] = zip.readBytes()
                entry = zip.nextEntry
            }
        }
        return result
    }

    private fun JSONObject.objects(key: String): List<JSONObject> {
        val arr = optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    private fun JSONObject.optLongOrNull(key: String): Long? = if (isNull(key)) null else optLong(key)

    companion object {
        const val LIST_FORMAT = "kuchizeedel-list"
        const val RECIPE_FORMAT = "kuchizeedel-recipe"
        const val BACKUP_FORMAT = "kuchizeedel-backup"
        const val RECIPE_JSON = "recipe.json"
        const val RECIPE_PHOTO = "photo.jpg"
        const val BACKUP_JSON = "backup.json"
        const val PHOTO_DIR = "photos/"
    }
}
