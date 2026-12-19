package io.github.nero8eye.kuchizeedel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nero8eye.kuchizeedel.data.db.CategoryEntity
import io.github.nero8eye.kuchizeedel.ui.Nav
import io.github.nero8eye.kuchizeedel.ui.components.AppTopBar
import io.github.nero8eye.kuchizeedel.ui.components.ConfirmDialog
import io.github.nero8eye.kuchizeedel.ui.components.TextInputDialog
import io.github.nero8eye.kuchizeedel.ui.components.rememberApp
import io.github.nero8eye.kuchizeedel.ui.components.write

@Composable
fun CategoriesScreen(nav: Nav) {
    val app = rememberApp()
    val repo = app.repository
    val categories by repo.categoryDao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<CategoryEntity?>(null) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }

    Scaffold(
        topBar = { AppTopBar("Kategorien", onBack = nav::back) },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Neue Kategorie")
            }
        }
    ) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            itemsIndexed(categories, key = { _, c -> c.id }) { index, category ->
                ListItem(
                    headlineContent = { Text(category.name) },
                    trailingContent = {
                        Row {
                            IconButton(
                                enabled = index > 0,
                                onClick = { app.write { repo.moveCategory(category, -1) } }
                            ) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Nach oben") }
                            IconButton(
                                enabled = index < categories.lastIndex,
                                onClick = { app.write { repo.moveCategory(category, 1) } }
                            ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Nach unten") }
                            IconButton(onClick = { deleting = category }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Löschen")
                            }
                        }
                    },
                    modifier = Modifier.clickable { renaming = category }
                )
            }
        }
    }

    if (creating) {
        TextInputDialog(
            title = "Neue Kategorie",
            label = "Name",
            onConfirm = { name -> app.write { repo.addCategory(name) } },
            onDismiss = { creating = false }
        )
    }
    renaming?.let { category ->
        TextInputDialog(
            title = "Kategorie umbenennen",
            label = "Name",
            initial = category.name,
            onConfirm = { name -> app.write { repo.renameCategory(category, name) } },
            onDismiss = { renaming = null }
        )
    }
    deleting?.let { category ->
        ConfirmDialog(
            title = "Kategorie löschen?",
            text = "Artikel in «${category.name}» bleiben erhalten und stehen danach ohne Kategorie da.",
            confirmLabel = "Löschen",
            onConfirm = { app.write { repo.deleteCategory(category) } },
            onDismiss = { deleting = null }
        )
    }
}
