package io.github.nero8eye.kuchizeedel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nero8eye.kuchizeedel.data.db.ArticleEntity
import io.github.nero8eye.kuchizeedel.data.db.ArticleRow
import io.github.nero8eye.kuchizeedel.data.db.CategoryEntity
import io.github.nero8eye.kuchizeedel.data.db.StockMode
import io.github.nero8eye.kuchizeedel.data.settings.AppSettings
import io.github.nero8eye.kuchizeedel.domain.MeasureUnit
import io.github.nero8eye.kuchizeedel.ui.Nav
import io.github.nero8eye.kuchizeedel.ui.components.AppTopBar
import io.github.nero8eye.kuchizeedel.ui.components.CategoryChoice
import io.github.nero8eye.kuchizeedel.ui.components.ChoiceButton
import io.github.nero8eye.kuchizeedel.ui.components.UnitChoice
import io.github.nero8eye.kuchizeedel.ui.components.rememberApp
import io.github.nero8eye.kuchizeedel.ui.components.toast
import io.github.nero8eye.kuchizeedel.ui.components.write
import io.github.nero8eye.kuchizeedel.ui.components.writeThen

fun stockModeLabel(mode: StockMode): String = when (mode) {
    StockMode.ASK -> "Beim Abhaken fragen"
    StockMode.ALWAYS -> "Immer einbuchen"
    StockMode.NEVER -> "Nie einbuchen"
}

@Composable
fun ArticlesScreen(nav: Nav, settings: AppSettings) {
    val app = rememberApp()
    val context = LocalContext.current
    val repo = app.repository
    val global by repo.articleDao.observeGlobal().collectAsStateWithLifecycle(initialValue = emptyList())
    val local by repo.articleDao.observeLocal().collectAsStateWithLifecycle(initialValue = emptyList())
    val categories by repo.categoryDao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<ArticleEntity?>(null) }
    var creating by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { AppTopBar("Artikel", onBack = nav::back) },
        floatingActionButton = {
            if (tab == 0) {
                FloatingActionButton(onClick = { creating = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "Neuer globaler Artikel")
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Global (${global.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Lokal (${local.size})") })
            }
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Suchen") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            )
            val rows = (if (tab == 0) global else local)
                .filter { search.isBlank() || it.article.name.contains(search.trim(), ignoreCase = true) }
            LazyColumn {
                if (tab == 0) {
                    items(rows, key = { it.article.id }) { row -> ArticleListItem(row) { editing = row.article } }
                } else {
                    rows.groupBy { it.listName ?: "" }.forEach { (listName, group) ->
                        item(key = "list_$listName") { SectionHeader(listName) }
                        items(group, key = { it.article.id }) { row -> ArticleListItem(row) { editing = row.article } }
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    editing?.let { article ->
        ArticleEditDialog(
            title = "Artikel bearbeiten",
            initial = article,
            categories = categories,
            showStockMode = settings.stockEnabled,
            onSave = { updated ->
                app.writeThen({ repo.updateArticle(updated) }) { ok ->
                    if (!ok) toast(context, "Ein Artikel mit diesem Namen existiert bereits.")
                }
            },
            onDelete = {
                app.writeThen({ repo.deleteArticle(article.id) }) { blockers ->
                    if (blockers.isNotEmpty()) {
                        toast(context, "Wird noch verwendet in: ${blockers.joinToString(", ")}")
                    }
                }
            },
            onPromote = if (article.ownerListId != null) {
                { app.write { repo.promoteToGlobal(article.id) } }
            } else {
                null
            },
            onDismiss = { editing = null }
        )
    }

    if (creating) {
        ArticleEditDialog(
            title = "Neuer globaler Artikel",
            initial = ArticleEntity(name = "", defaultUnit = MeasureUnit.PIECE.code, categoryId = null, ownerListId = null),
            categories = categories,
            showStockMode = settings.stockEnabled,
            onSave = { a ->
                app.writeThen({
                    repo.createArticle(a.name, a.categoryId, MeasureUnit.fromCode(a.defaultUnit) ?: MeasureUnit.PIECE, null)
                        ?.also { id -> repo.articleDao.get(id)?.let { repo.updateArticle(it.copy(stockMode = a.stockMode)) } }
                }) { id ->
                    if (id == null) toast(context, "Ein Artikel mit diesem Namen existiert bereits.")
                }
            },
            onDelete = null,
            onPromote = null,
            onDismiss = { creating = false }
        )
    }
}

@Composable
private fun ArticleListItem(row: ArticleRow, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(row.article.name) },
        supportingContent = {
            Text(
                listOfNotNull(row.categoryName ?: "Ohne Kategorie", row.article.defaultUnit).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
fun ArticleEditDialog(
    title: String,
    initial: ArticleEntity,
    categories: List<CategoryEntity>,
    showStockMode: Boolean,
    onSave: (ArticleEntity) -> Unit,
    onDelete: (() -> Unit)?,
    onPromote: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var categoryId by remember { mutableStateOf(initial.categoryId) }
    var unit by remember { mutableStateOf(MeasureUnit.fromCode(initial.defaultUnit) ?: MeasureUnit.PIECE) }
    var stockMode by remember { mutableStateOf(initial.stockMode) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text("Kategorie", style = MaterialTheme.typography.labelMedium)
                CategoryChoice(categories, categoryId, { categoryId = it }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Text("Standard-Einheit", style = MaterialTheme.typography.labelMedium)
                UnitChoice(unit, { unit = it }, Modifier.fillMaxWidth())
                if (showStockMode) {
                    Spacer(Modifier.height(12.dp))
                    Text("Vorrat", style = MaterialTheme.typography.labelMedium)
                    ChoiceButton(
                        label = stockModeLabel(stockMode),
                        options = StockMode.entries.toList(),
                        optionLabel = ::stockModeLabel,
                        onSelect = { stockMode = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (onDelete != null || onPromote != null) {
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.Row {
                        if (onDelete != null) {
                            TextButton(onClick = {
                                onDelete()
                                onDismiss()
                            }) { Text("Löschen") }
                        }
                        if (onPromote != null) {
                            TextButton(onClick = {
                                onPromote()
                                onDismiss()
                            }) { Text("Global machen") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            categoryId = categoryId,
                            defaultUnit = unit.code,
                            stockMode = stockMode
                        )
                    )
                    onDismiss()
                }
            ) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}
