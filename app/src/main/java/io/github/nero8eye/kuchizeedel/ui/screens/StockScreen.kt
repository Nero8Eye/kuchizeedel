package io.github.nero8eye.kuchizeedel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nero8eye.kuchizeedel.data.db.ArticleEntity
import io.github.nero8eye.kuchizeedel.data.db.StockRow
import io.github.nero8eye.kuchizeedel.data.settings.AppSettings
import io.github.nero8eye.kuchizeedel.domain.AmountFormatter
import io.github.nero8eye.kuchizeedel.domain.MeasureUnit
import io.github.nero8eye.kuchizeedel.ui.Nav
import io.github.nero8eye.kuchizeedel.ui.Routes
import io.github.nero8eye.kuchizeedel.ui.components.AmountRow
import io.github.nero8eye.kuchizeedel.ui.components.AppTopBar
import io.github.nero8eye.kuchizeedel.ui.components.OverflowMenu
import io.github.nero8eye.kuchizeedel.ui.components.rememberApp
import io.github.nero8eye.kuchizeedel.ui.components.write

@Composable
fun StockScreen(nav: Nav, settings: AppSettings) {
    val app = rememberApp()
    val repo = app.repository
    val rows by repo.stockDao.observeRows().collectAsStateWithLifecycle(initialValue = emptyList())
    val articles by repo.articleDao.observeGlobalArticles().collectAsStateWithLifecycle(initialValue = emptyList())
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<StockRow?>(null) }
    var adding by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            AppTopBar("Vorrat") {
                OverflowMenu(
                    listOf(
                        "Artikel" to { nav.to(Routes.ARTICLES) },
                        "Einstellungen" to { nav.to(Routes.SETTINGS) }
                    )
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Vorrat erfassen")
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Im Vorrat suchen") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            )
            val shown = rows.filter { search.isBlank() || it.articleName.contains(search.trim(), ignoreCase = true) }
            if (rows.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Der Vorrat ist leer.\nAbgehakte Einkäufe landen hier, wenn du sie einbuchst.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            } else {
                LazyColumn {
                    shown.groupBy { it.categoryName ?: "Ohne Kategorie" }.forEach { (category, group) ->
                        item(key = "cat_$category") { SectionHeader(category) }
                        items(group, key = { "${it.stock.articleId}_${it.stock.unit}" }) { row ->
                            val unit = MeasureUnit.fromCode(row.stock.unit) ?: MeasureUnit.PIECE
                            ListItem(
                                headlineContent = { Text(row.articleName) },
                                trailingContent = {
                                    Text(
                                        AmountFormatter.format(row.stock.amountBase, unit, settings.roundingEnabled),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                },
                                modifier = Modifier.clickable { editing = row }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }

    editing?.let { row ->
        val base = MeasureUnit.fromCode(row.stock.unit) ?: MeasureUnit.PIECE
        StockAmountDialog(
            title = row.articleName,
            initialBase = row.stock.amountBase,
            baseUnit = base,
            onConfirm = { amountBase -> app.write { repo.setStock(row.stock.articleId, base.code, amountBase) } },
            onDelete = { app.write { repo.setStock(row.stock.articleId, base.code, 0.0) } },
            onDismiss = { editing = null }
        )
    }

    if (adding) {
        AddStockDialog(
            articles = articles,
            onConfirm = { article, amountBase, unit ->
                app.write { repo.addStock(article.id, unit.base.code, amountBase) }
            },
            onDismiss = { adding = false }
        )
    }
}

@Composable
private fun StockAmountDialog(
    title: String,
    initialBase: Double,
    baseUnit: MeasureUnit,
    onConfirm: (Double) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val initialUnit = AmountFormatter.displayUnit(initialBase, baseUnit)
    var unit by remember { mutableStateOf(initialUnit) }
    var text by remember { mutableStateOf(AmountFormatter.formatNumber(initialUnit.fromBase(initialBase))) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                AmountRow(text, { text = it }, unit, { if (it.group == baseUnit.group) unit = it })
                TextButton(onClick = {
                    onDelete()
                    onDismiss()
                }) { Text("Aus dem Vorrat entfernen") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(unit.toBase(AmountFormatter.parseNumber(text) ?: 0.0))
                onDismiss()
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

@Composable
private fun AddStockDialog(
    articles: List<ArticleEntity>,
    onConfirm: (ArticleEntity, Double, MeasureUnit) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var article by remember { mutableStateOf<ArticleEntity?>(null) }
    var text by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(MeasureUnit.PIECE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vorrat erfassen") },
        text = {
            Column {
                val chosen = article
                if (chosen == null) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Artikel suchen") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    articles.filter { query.isNotBlank() && it.name.contains(query.trim(), ignoreCase = true) }
                        .take(6)
                        .forEach { a ->
                            Text(
                                a.name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        article = a
                                        unit = MeasureUnit.fromCode(a.defaultUnit) ?: MeasureUnit.PIECE
                                    }
                                    .padding(vertical = 10.dp)
                            )
                        }
                } else {
                    Text(chosen.name, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    AmountRow(text, { text = it }, unit, { unit = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = article != null && AmountFormatter.parseNumber(text) != null,
                onClick = {
                    val a = article
                    val amount = AmountFormatter.parseNumber(text)
                    if (a != null && amount != null) onConfirm(a, unit.toBase(amount), unit)
                    onDismiss()
                }
            ) { Text("Hinzufügen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}
