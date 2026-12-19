package io.github.nero8eye.kuchizeedel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nero8eye.kuchizeedel.data.StockAnswer
import io.github.nero8eye.kuchizeedel.data.StockPrompt
import io.github.nero8eye.kuchizeedel.data.db.EntryRow
import io.github.nero8eye.kuchizeedel.data.settings.AppSettings
import io.github.nero8eye.kuchizeedel.domain.AmountFormatter
import io.github.nero8eye.kuchizeedel.domain.MeasureUnit
import io.github.nero8eye.kuchizeedel.domain.QuickAddParser
import io.github.nero8eye.kuchizeedel.ui.Nav
import io.github.nero8eye.kuchizeedel.ui.components.AmountRow
import io.github.nero8eye.kuchizeedel.ui.components.AppTopBar
import io.github.nero8eye.kuchizeedel.ui.components.ConfirmDialog
import io.github.nero8eye.kuchizeedel.ui.components.OverflowMenu
import io.github.nero8eye.kuchizeedel.ui.components.rememberApp
import io.github.nero8eye.kuchizeedel.ui.components.safeFileName
import io.github.nero8eye.kuchizeedel.ui.components.shareFile
import io.github.nero8eye.kuchizeedel.ui.components.shareText
import io.github.nero8eye.kuchizeedel.ui.components.write
import io.github.nero8eye.kuchizeedel.ui.components.writeThen

@Composable
fun ListDetailScreen(nav: Nav, settings: AppSettings, listId: Long) {
    val app = rememberApp()
    val context = LocalContext.current
    val repo = app.repository
    val list by repo.listDao.observeList(listId).collectAsStateWithLifecycle(initialValue = null)
    val entries by repo.listDao.observeEntries(listId).collectAsStateWithLifecycle(initialValue = emptyList())
    val articles by repo.articleDao.observeAvailableFor(listId).collectAsStateWithLifecycle(initialValue = emptyList())

    var quickText by rememberSaveable { mutableStateOf("") }
    var asLocal by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<EntryRow?>(null) }
    var prompt by remember { mutableStateOf<StockPrompt?>(null) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    fun submit(text: String) {
        if (text.isBlank()) return
        app.write { repo.quickAdd(listId, text, asLocal) }
        quickText = ""
    }

    val parsed = QuickAddParser.parse(quickText)
    val suggestions = if (parsed.name.length >= 2) {
        val needle = parsed.name.lowercase()
        articles.filter { it.name.lowercase().contains(needle) && !it.name.equals(parsed.name, ignoreCase = true) }
            .sortedWith(compareBy({ it.ownerListId == null }, { !it.name.lowercase().startsWith(needle) }, { it.name }))
            .take(5)
    } else {
        emptyList()
    }

    Scaffold(
        topBar = {
            AppTopBar(title = list?.name ?: "", onBack = nav::back) {
                OverflowMenu(
                    listOf(
                        "Abgehakte entfernen" to { app.write { repo.clearChecked(listId) } },
                        "Als Text teilen" to {
                            app.writeThen({ app.transfer.exportListAsText(listId, settings.roundingEnabled) }) {
                                shareText(context, list?.name ?: "Einkaufsliste", it)
                            }
                        },
                        "Als Datei teilen" to {
                            app.writeThen({ app.transfer.exportList(listId) }) { json ->
                                shareFile(
                                    context,
                                    "${safeFileName(list?.name ?: "liste")}.kuchizeedel",
                                    "application/json",
                                    json.toByteArray(Charsets.UTF_8)
                                )
                            }
                        },
                        "Bearbeiten" to { showRename = true },
                        "Liste löschen" to { showDelete = true }
                    )
                )
            }
        },
        bottomBar = {
            prompt?.let { p ->
                StockPromptBar(p) { answer ->
                    app.write { repo.answerStockPrompt(p, answer) }
                    prompt = null
                }
            }
        }
    ) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = quickText,
                            onValueChange = { quickText = it },
                            label = { Text("Hinzufügen, z. B. 500 g Mehl") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit(quickText) }),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { submit(quickText) }) {
                            Icon(Icons.Filled.Add, contentDescription = "Hinzufügen")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = asLocal,
                            onClick = { asLocal = !asLocal },
                            label = { Text("Neue Artikel nur für diese Liste") }
                        )
                    }
                    suggestions.forEach { article ->
                        val prefix = quickText.substringBefore(parsed.name, missingDelimiterValue = "")
                        Text(
                            text = article.name + if (article.ownerListId != null) "  · nur diese Liste" else "",
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { submit("$prefix${article.name}") }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            val open = entries.filter { !it.entry.checked }
            val done = entries.filter { it.entry.checked }

            open.groupBy { it.categoryName ?: "Ohne Kategorie" }.forEach { (category, rows) ->
                item(key = "cat_$category") { SectionHeader(category) }
                items(rows, key = { it.entry.id }) { row ->
                    EntryItem(row, settings.roundingEnabled, onCheck = { checked ->
                        app.writeThen({ repo.setChecked(row.entry.id, checked) }) { p -> prompt = p }
                    }, onClick = { editing = row })
                }
            }
            if (done.isNotEmpty()) {
                item(key = "done_header") { SectionHeader("Erledigt") }
                items(done, key = { it.entry.id }) { row ->
                    EntryItem(row, settings.roundingEnabled, onCheck = { checked ->
                        app.writeThen({ repo.setChecked(row.entry.id, checked) }) { p -> prompt = p }
                    }, onClick = { editing = row })
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }

    editing?.let { row ->
        EntryEditDialog(
            row = row,
            onSave = { amountBase, unit, note -> app.write { repo.updateEntry(row.entry.id, amountBase, unit, note) } },
            onDelete = { app.write { repo.deleteEntry(row.entry.id) } },
            onPromote = { app.write { repo.promoteToGlobal(row.entry.articleId) } },
            onDismiss = { editing = null }
        )
    }

    if (showRename) {
        list?.let { current ->
            ListEditDialog(
                title = "Liste bearbeiten",
                initial = current,
                onConfirm = { name, color -> app.write { repo.updateList(current.copy(name = name, color = color)) } },
                onDismiss = { showRename = false }
            )
        }
    }

    if (showDelete) {
        list?.let { current ->
            ConfirmDialog(
                title = "Liste löschen?",
                text = "«${current.name}» und alle Einträge sowie die lokalen Artikel dieser Liste werden gelöscht.",
                confirmLabel = "Löschen",
                onConfirm = {
                    app.write { repo.deleteList(current) }
                    nav.back()
                },
                onDismiss = { showDelete = false }
            )
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun EntryItem(row: EntryRow, rounding: Boolean, onCheck: (Boolean) -> Unit, onClick: () -> Unit) {
    val unit = MeasureUnit.fromCode(row.entry.unit) ?: MeasureUnit.PIECE
    val amount = AmountFormatter.format(row.entry.amountBase, unit, rounding)
    val checked = row.entry.checked
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheck)
        Column(Modifier.weight(1f)) {
            Text(
                row.articleName,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (checked) TextDecoration.LineThrough else null,
                color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )
            val details = listOfNotNull(
                row.entry.note.takeIf { it.isNotBlank() },
                row.sources?.takeIf { it.isNotBlank() }
            )
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (amount.isNotEmpty()) {
            Text(amount, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 8.dp))
        }
    }
}

@Composable
private fun StockPromptBar(prompt: StockPrompt, onAnswer: (StockAnswer) -> Unit) {
    Surface(tonalElevation = 6.dp, shadowElevation = 6.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("«${prompt.articleName}» in den Vorrat einbuchen?", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onAnswer(StockAnswer.YES) }) { Text("Ja") }
                TextButton(onClick = { onAnswer(StockAnswer.NO) }) { Text("Nein") }
                TextButton(onClick = { onAnswer(StockAnswer.ALWAYS) }) { Text("Immer") }
                TextButton(onClick = { onAnswer(StockAnswer.NEVER) }) { Text("Nie") }
            }
        }
    }
}

@Composable
private fun EntryEditDialog(
    row: EntryRow,
    onSave: (Double, MeasureUnit, String) -> Unit,
    onDelete: () -> Unit,
    onPromote: () -> Unit,
    onDismiss: () -> Unit
) {
    val baseUnit = MeasureUnit.fromCode(row.entry.unit) ?: MeasureUnit.PIECE
    val initialUnit = AmountFormatter.displayUnit(row.entry.amountBase, baseUnit)
    var unit by remember { mutableStateOf(initialUnit) }
    var amountText by remember {
        mutableStateOf(
            if (row.entry.amountBase > 0) AmountFormatter.formatNumber(initialUnit.fromBase(row.entry.amountBase)) else ""
        )
    }
    var note by remember { mutableStateOf(row.entry.note) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.articleName) },
        text = {
            Column {
                AmountRow(amountText, { amountText = it }, unit, { unit = it })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Notiz") },
                    modifier = Modifier.fillMaxWidth()
                )
                row.sources?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(8.dp))
                    Text("Aus: $it", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Row {
                    TextButton(onClick = {
                        onDelete()
                        onDismiss()
                    }) { Text("Löschen") }
                    Spacer(Modifier.width(8.dp))
                    if (row.articleOwnerListId != null) {
                        TextButton(onClick = {
                            onPromote()
                            onDismiss()
                        }) { Text("Global machen") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = AmountFormatter.parseNumber(amountText)
                onSave(amount?.let { unit.toBase(it) } ?: 0.0, unit, note)
                onDismiss()
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}
