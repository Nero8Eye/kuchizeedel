package io.github.nero8eye.kuchizeedel.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nero8eye.kuchizeedel.ui.Nav
import io.github.nero8eye.kuchizeedel.ui.Routes
import io.github.nero8eye.kuchizeedel.ui.components.AppTopBar
import io.github.nero8eye.kuchizeedel.ui.components.OverflowMenu
import io.github.nero8eye.kuchizeedel.ui.components.rememberApp
import io.github.nero8eye.kuchizeedel.ui.components.rememberImportAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun splitTags(tags: String): List<String> = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }

/** Shows a stored recipe photo, loaded off the main thread. */
@Composable
fun RecipePhoto(fileName: String?, modifier: Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val app = rememberApp()
    val bitmap by produceState<ImageBitmap?>(initialValue = null, fileName) {
        value = if (fileName == null) null else withContext(Dispatchers.IO) {
            app.photos.loadBitmap(fileName)?.asImageBitmap()
        }
    }
    val image = bitmap
    if (image != null) {
        Image(bitmap = image, contentDescription = null, contentScale = contentScale, modifier = modifier)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
    }
}

@Composable
fun RecipesScreen(nav: Nav) {
    val app = rememberApp()
    val recipes by app.repository.recipeDao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var search by rememberSaveable { mutableStateOf("") }
    var tagFilter by rememberSaveable { mutableStateOf<String?>(null) }
    val importAction = rememberImportAction()

    val allTags = recipes.flatMap { splitTags(it.tags) }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
    val shown = recipes.filter { r ->
        (search.isBlank() || r.name.contains(search.trim(), ignoreCase = true)) &&
            (tagFilter == null || splitTags(r.tags).any { it.equals(tagFilter, ignoreCase = true) })
    }

    Scaffold(
        topBar = {
            AppTopBar("Rezepte") {
                OverflowMenu(
                    listOf(
                        "Rezept importieren" to importAction,
                        "Artikel" to { nav.to(Routes.ARTICLES) },
                        "Einstellungen" to { nav.to(Routes.SETTINGS) }
                    )
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { nav.to(Routes.recipeEdit(0)) }) {
                Icon(Icons.Filled.Add, contentDescription = "Neues Rezept")
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Rezept suchen") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
            if (allTags.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(allTags) { tag ->
                        FilterChip(
                            selected = tagFilter.equals(tag, ignoreCase = true),
                            onClick = { tagFilter = if (tagFilter.equals(tag, ignoreCase = true)) null else tag },
                            label = { Text(tag) }
                        )
                    }
                }
            }
            if (recipes.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Noch keine Rezepte.\nTippe auf + um eines anzulegen.", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(shown, key = { it.id }) { recipe ->
                        Card(
                            Modifier
                                .fillMaxWidth()
                                .clickable { nav.to(Routes.recipe(recipe.id)) }
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                RecipePhoto(
                                    recipe.photoFile,
                                    Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(recipe.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        listOf("${recipe.baseServings} Pers.", recipe.tags).filter { it.isNotBlank() }
                                            .joinToString(" · "),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }
}
