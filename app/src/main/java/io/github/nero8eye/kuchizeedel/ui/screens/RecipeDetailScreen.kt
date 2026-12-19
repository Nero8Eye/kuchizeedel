package io.github.nero8eye.kuchizeedel.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nero8eye.kuchizeedel.data.settings.AppSettings
import io.github.nero8eye.kuchizeedel.domain.AmountFormatter
import io.github.nero8eye.kuchizeedel.domain.MeasureUnit
import io.github.nero8eye.kuchizeedel.domain.Planner
import io.github.nero8eye.kuchizeedel.ui.Nav
import io.github.nero8eye.kuchizeedel.ui.Routes
import io.github.nero8eye.kuchizeedel.ui.components.AppTopBar
import io.github.nero8eye.kuchizeedel.ui.components.ConfirmDialog
import io.github.nero8eye.kuchizeedel.ui.components.OverflowMenu
import io.github.nero8eye.kuchizeedel.ui.components.WeekdayNames
import io.github.nero8eye.kuchizeedel.ui.components.rememberApp
import io.github.nero8eye.kuchizeedel.ui.components.safeFileName
import io.github.nero8eye.kuchizeedel.ui.components.shareFile
import io.github.nero8eye.kuchizeedel.ui.components.toast
import io.github.nero8eye.kuchizeedel.ui.components.write
import io.github.nero8eye.kuchizeedel.ui.components.writeThen

@Composable
fun ServingsStepper(servings: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton(onClick = { if (servings > 1) onChange(servings - 1) }) {
            Text("−", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            "$servings Personen",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        FilledTonalButton(onClick = { onChange(servings + 1) }) {
            Icon(Icons.Filled.Add, contentDescription = "Mehr Personen")
        }
    }
}

@Composable
fun RecipeDetailScreen(nav: Nav, settings: AppSettings, recipeId: Long) {
    val app = rememberApp()
    val context = LocalContext.current
    val repo = app.repository
    val recipe by repo.recipeDao.observe(recipeId).collectAsStateWithLifecycle(initialValue = null)
    val ingredients by repo.recipeDao.observeIngredients(recipeId).collectAsStateWithLifecycle(initialValue = emptyList())
    var servings by rememberSaveable { mutableIntStateOf(0) }
    var showPlanDialog by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    LaunchedEffect(recipe?.id) {
        val r = recipe
        if (servings == 0 && r != null) servings = r.baseServings
    }

    val current = recipe
    Scaffold(
        topBar = {
            AppTopBar(current?.name ?: "", onBack = nav::back) {
                OverflowMenu(
                    listOf(
                        "Bearbeiten" to { nav.to(Routes.recipeEdit(recipeId)) },
                        "Als Datei teilen" to {
                            app.writeThen({ app.transfer.exportRecipe(recipeId) }) { bytes ->
                                shareFile(
                                    context,
                                    "${safeFileName(current?.name ?: "rezept")}.kuchirezept",
                                    "application/zip",
                                    bytes
                                )
                            }
                        },
                        "Löschen" to { showDelete = true }
                    )
                )
            }
        }
    ) { padding ->
        if (current == null) return@Scaffold
        val factor = Planner.scaleFactor(current.baseServings, servings.coerceAtLeast(1))
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            if (current.photoFile != null) {
                RecipePhoto(
                    current.photoFile,
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                )
            }
            Column(Modifier.padding(16.dp)) {
                ServingsStepper(servings.coerceAtLeast(1)) { servings = it }
                Text(
                    "Rezept für ${current.baseServings} Personen",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { nav.to(Routes.checkRecipe(recipeId, servings.coerceAtLeast(1))) }) {
                        Text("Auf Liste")
                    }
                    FilledTonalButton(onClick = { showPlanDialog = true }) { Text("In Wochenplan") }
                }
                if (settings.stockEnabled) {
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = {
                        app.writeThen({ repo.cookRecipe(recipeId, servings.coerceAtLeast(1)) }) {
                            toast(context, "Zutaten aus dem Vorrat ausgebucht.")
                        }
                    }) { Text("Gekocht") }
                }

                Spacer(Modifier.height(16.dp))
                Text("Zutaten", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                ingredients.forEach { row ->
                    val unit = MeasureUnit.fromCode(row.ingredient.unit) ?: MeasureUnit.PIECE
                    val amount = AmountFormatter.format(row.ingredient.amountBase * factor, unit, settings.roundingEnabled)
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text(
                            amount.ifEmpty { "–" },
                            modifier = Modifier.width(96.dp),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            row.articleName + if (row.ingredient.optional) " (optional)" else "",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }

                if (current.steps.isNotBlank()) {
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(16.dp))
                    Text("Zubereitung", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(current.steps, style = MaterialTheme.typography.bodyLarge)
                }
                if (current.notes.isNotBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Text("Notizen", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(current.notes, style = MaterialTheme.typography.bodyMedium)
                }
                if (current.tags.isNotBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Tags: ${splitTags(current.tags).joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    if (showPlanDialog) {
        DayPickerDialog(
            onConfirm = { day ->
                app.writeThen({ repo.addToPlan(recipeId, servings.coerceAtLeast(1), day) }) {
                    toast(context, "Zum Wochenplan hinzugefügt.")
                }
            },
            onDismiss = { showPlanDialog = false }
        )
    }

    if (showDelete) {
        ConfirmDialog(
            title = "Rezept löschen?",
            text = "«${current?.name ?: ""}» wird gelöscht, auch aus dem Wochenplan.",
            confirmLabel = "Löschen",
            onConfirm = {
                app.write { repo.deleteRecipe(recipeId) }
                nav.back()
            },
            onDismiss = { showDelete = false }
        )
    }
}

/** Lets the user pick a weekday or no day at all. */
@Composable
fun DayPickerDialog(onConfirm: (Int?) -> Unit, onDismiss: () -> Unit) {
    var day by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Für welchen Tag?") },
        text = {
            Column {
                DayOption("Ohne Tag", day == null) { day = null }
                WeekdayNames.forEachIndexed { index, name ->
                    DayOption(name, day == index + 1) { day = index + 1 }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(day)
                onDismiss()
            }) { Text("Hinzufügen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

@Composable
private fun DayOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}
