package io.github.nero8eye.kuchizeedel.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nero8eye.kuchizeedel.data.IngredientDraft
import io.github.nero8eye.kuchizeedel.data.db.RecipeEntity
import io.github.nero8eye.kuchizeedel.domain.AmountFormatter
import io.github.nero8eye.kuchizeedel.domain.MeasureUnit
import io.github.nero8eye.kuchizeedel.ui.Nav
import io.github.nero8eye.kuchizeedel.ui.Routes
import io.github.nero8eye.kuchizeedel.ui.components.AppTopBar
import io.github.nero8eye.kuchizeedel.ui.components.UnitChoice
import io.github.nero8eye.kuchizeedel.ui.components.rememberApp
import io.github.nero8eye.kuchizeedel.ui.components.toast
import io.github.nero8eye.kuchizeedel.ui.components.writeThen
import java.io.File

/** Editable state of one ingredient row. */
private class IngredientState(name: String, amountText: String, unit: MeasureUnit, optional: Boolean) {
    var name by mutableStateOf(name)
    var amountText by mutableStateOf(amountText)
    var unit by mutableStateOf(unit)
    var optional by mutableStateOf(optional)
}

@Composable
fun RecipeEditScreen(nav: Nav, recipeId: Long) {
    val app = rememberApp()
    val context = LocalContext.current
    val repo = app.repository
    val globalArticles by repo.articleDao.observeGlobalArticles().collectAsStateWithLifecycle(initialValue = emptyList())

    var loaded by remember { mutableStateOf(recipeId == 0L) }
    var name by remember { mutableStateOf("") }
    var servingsText by remember { mutableStateOf("4") }
    var steps by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var originalPhoto by remember { mutableStateOf<String?>(null) }
    var photo by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    val ingredients = remember { mutableStateListOf<IngredientState>() }

    var newName by remember { mutableStateOf("") }
    var newAmount by remember { mutableStateOf("") }
    var newUnit by remember { mutableStateOf(MeasureUnit.G) }

    LaunchedEffect(recipeId) {
        if (recipeId == 0L) return@LaunchedEffect
        val recipe = repo.recipeDao.get(recipeId) ?: return@LaunchedEffect
        val rows = repo.recipeDao.ingredients(recipeId)
        name = recipe.name
        servingsText = recipe.baseServings.toString()
        steps = recipe.steps
        notes = recipe.notes
        tags = recipe.tags
        originalPhoto = recipe.photoFile
        photo = recipe.photoFile
        ingredients.clear()
        rows.forEach { row ->
            val base = MeasureUnit.fromCode(row.ingredient.unit) ?: MeasureUnit.PIECE
            val unit = AmountFormatter.displayUnit(row.ingredient.amountBase, base)
            val amountText = if (row.ingredient.amountBase > 0) {
                AmountFormatter.formatNumber(unit.fromBase(row.ingredient.amountBase))
            } else {
                ""
            }
            ingredients += IngredientState(row.articleName, amountText, unit, row.ingredient.optional)
        }
        loaded = true
    }

    // A photo picked during editing but never saved is removed again when the screen closes.
    val currentPhoto by rememberUpdatedState(photo)
    val currentOriginal by rememberUpdatedState(originalPhoto)
    val currentSaved by rememberUpdatedState(saved)
    DisposableEffect(Unit) {
        onDispose {
            val p = currentPhoto
            if (!currentSaved && p != null && p != currentOriginal) app.photos.delete(p)
        }
    }

    fun replacePhoto(newFile: String) {
        val previous = photo
        if (previous != null && previous != originalPhoto) app.photos.delete(previous)
        photo = newFile
    }

    fun importPhoto(uri: Uri, cleanup: File? = null) {
        app.writeThen({ runCatching { app.photos.importFromUri(uri) }.also { cleanup?.delete() } }) { result ->
            result.onSuccess { replacePhoto(it) }
            result.onFailure { toast(context, "Foto konnte nicht geladen werden.") }
        }
    }

    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importPhoto(uri)
    }
    var cameraFile by remember { mutableStateOf<File?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = cameraFile
        if (success && file != null) {
            importPhoto(Uri.fromFile(file), cleanup = file)
        } else {
            file?.delete()
        }
        cameraFile = null
    }

    fun addNewIngredient() {
        if (newName.isBlank()) return
        ingredients += IngredientState(newName.trim(), newAmount, newUnit, false)
        newName = ""
        newAmount = ""
    }

    fun save() {
        if (name.isBlank()) {
            toast(context, "Bitte einen Namen eingeben.")
            return
        }
        if (newName.isNotBlank()) addNewIngredient()
        val servings = servingsText.trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
        val oldPhoto = originalPhoto
        val entity = RecipeEntity(
            id = recipeId,
            name = name.trim(),
            baseServings = servings,
            steps = steps.trim(),
            notes = notes.trim(),
            tags = tags.trim(),
            photoFile = photo
        )
        val drafts = ingredients.map {
            IngredientDraft(it.name, AmountFormatter.parseNumber(it.amountText), it.unit, it.optional)
        }
        saved = true
        app.writeThen({
            val id = repo.saveRecipe(entity, drafts)
            if (oldPhoto != null && oldPhoto != entity.photoFile) app.photos.delete(oldPhoto)
            id
        }) { id ->
            if (recipeId == 0L) nav.replace(Routes.recipe(id)) else nav.back()
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(if (recipeId == 0L) "Neues Rezept" else "Rezept bearbeiten", onBack = nav::back) {
                TextButton(onClick = { save() }, enabled = loaded) { Text("Speichern") }
            }
        }
    ) { padding ->
        if (!loaded) return@Scaffold
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = servingsText,
                onValueChange = { servingsText = it.filter(Char::isDigit) },
                label = { Text("Rezept für Personen") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(200.dp)
            )

            Spacer(Modifier.height(16.dp))
            Text("Foto", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            if (photo != null) {
                RecipePhoto(
                    photo,
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    pickLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Galerie") }
                OutlinedButton(onClick = {
                    val file = app.photos.newCameraFile()
                    cameraFile = file
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    cameraLauncher.launch(uri)
                }) { Text("Kamera") }
                if (photo != null) {
                    TextButton(onClick = {
                        val p = photo
                        if (p != null && p != originalPhoto) app.photos.delete(p)
                        photo = null
                    }) { Text("Entfernen") }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))
            Text("Zutaten", style = MaterialTheme.typography.titleMedium)
            Text(
                "Menge für die oben angegebene Personenzahl.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))

            ingredients.forEachIndexed { index, ing ->
                Column(Modifier.padding(vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ing.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = { ingredients.removeAt(index) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Zutat entfernen")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = ing.amountText,
                            onValueChange = { ing.amountText = it },
                            label = { Text("Menge") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        UnitChoice(ing.unit, { ing.unit = it }, Modifier.width(100.dp))
                        Spacer(Modifier.width(4.dp))
                        Checkbox(checked = ing.optional, onCheckedChange = { ing.optional = it })
                        Text("optional", style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
            }

            Spacer(Modifier.height(12.dp))
            Text("Zutat hinzufügen", style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Artikel") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (newName.length >= 2) {
                globalArticles
                    .filter { it.name.contains(newName.trim(), ignoreCase = true) && !it.name.equals(newName.trim(), true) }
                    .take(5)
                    .forEach { article ->
                        Text(
                            article.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    newName = article.name
                                    newUnit = MeasureUnit.fromCode(article.defaultUnit) ?: newUnit
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newAmount,
                    onValueChange = { newAmount = it },
                    label = { Text("Menge") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                UnitChoice(newUnit, { newUnit = it }, Modifier.width(100.dp))
                IconButton(onClick = { addNewIngredient() }) {
                    Icon(Icons.Filled.Add, contentDescription = "Zutat hinzufügen")
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = steps,
                onValueChange = { steps = it },
                label = { Text("Zubereitung") },
                minLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notizen") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = tags,
                onValueChange = { tags = it },
                label = { Text("Tags, durch Komma getrennt") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(48.dp))
        }
    }
}
