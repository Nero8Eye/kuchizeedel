package io.github.nero8eye.kuchizeedel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nero8eye.kuchizeedel.data.db.MealPlanRow
import io.github.nero8eye.kuchizeedel.data.db.RecipeEntity
import io.github.nero8eye.kuchizeedel.data.settings.AppSettings
import io.github.nero8eye.kuchizeedel.ui.Nav
import io.github.nero8eye.kuchizeedel.ui.Routes
import io.github.nero8eye.kuchizeedel.ui.components.AppTopBar
import io.github.nero8eye.kuchizeedel.ui.components.OverflowMenu
import io.github.nero8eye.kuchizeedel.ui.components.WeekdayNames
import io.github.nero8eye.kuchizeedel.ui.components.rememberApp
import io.github.nero8eye.kuchizeedel.ui.components.weekdayLabel
import io.github.nero8eye.kuchizeedel.ui.components.write

@Composable
fun MealPlanScreen(nav: Nav, settings: AppSettings) {
    val app = rememberApp()
    val repo = app.repository
    val rows by repo.mealPlanDao.observeRows().collectAsStateWithLifecycle(initialValue = emptyList())
    val recipes by repo.recipeDao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MealPlanRow?>(null) }
    val pendingCount = rows.count { !it.item.transferred && !it.item.cooked }

    Scaffold(
        topBar = {
            AppTopBar("Wochenplan") {
                OverflowMenu(
                    listOf(
                        "Gekochte entfernen" to { app.write { repo.deleteCookedPlanItems() } },
                        "Einstellungen" to { nav.to(Routes.SETTINGS) }
                    )
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Rezept einplanen")
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (pendingCount > 0) {
                Button(
                    onClick = { nav.to(Routes.checkPlan()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) { Text("Alles auf Liste ($pendingCount Rezepte)") }
            }
            if (rows.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Noch nichts geplant.\nTippe auf + oder plane ein Rezept aus dem Rezeptbuch ein.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            } else {
                LazyColumn {
                    rows.groupBy { it.item.dayOfWeek }.forEach { (day, group) ->
                        item(key = "day_$day") { SectionHeader(weekdayLabel(day)) }
                        items(group, key = { it.item.id }) { row ->
                            PlanItem(
                                row = row,
                                stockEnabled = settings.stockEnabled,
                                onOpen = { nav.to(Routes.recipe(row.item.recipeId)) },
                                onEdit = { editing = row },
                                onCooked = { app.write { repo.cookPlanItem(row.item.id) } },
                                onDelete = { app.write { repo.deletePlanItem(row.item.id) } }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }

    if (adding) {
        AddToPlanDialog(
            recipes = recipes,
            onConfirm = { recipe, servings, day -> app.write { repo.addToPlan(recipe.id, servings, day) } },
            onDismiss = { adding = false }
        )
    }

    editing?.let { row ->
        PlanItemEditDialog(
            row = row,
            onConfirm = { servings, day ->
                app.write { repo.updatePlanItem(row.item.copy(servings = servings, dayOfWeek = day)) }
            },
            onDismiss = { editing = null }
        )
    }
}

@Composable
private fun PlanItem(
    row: MealPlanRow,
    stockEnabled: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onCooked: () -> Unit,
    onDelete: () -> Unit
) {
    val status = when {
        row.item.cooked -> "Gekocht"
        row.item.transferred -> "Auf der Liste"
        else -> "Noch nicht auf der Liste"
    }
    Column {
        ListItem(
            headlineContent = {
                Text(
                    row.recipeName,
                    textDecoration = if (row.item.cooked) TextDecoration.LineThrough else null
                )
            },
            supportingContent = { Text("${row.item.servings} Personen · $status") },
            trailingContent = {
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    if (!row.item.cooked) {
                        TextButton(onClick = onCooked) { Text(if (stockEnabled) "Gekocht" else "Erledigt") }
                    }
                    IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Entfernen") }
                }
            },
            modifier = Modifier.clickable(onClick = onOpen)
        )
        TextButton(onClick = onEdit, modifier = Modifier.padding(start = 8.dp)) { Text("Personen oder Tag ändern") }
    }
}

@Composable
private fun ServingsAndDay(
    servings: Int,
    onServings: (Int) -> Unit,
    day: Int?,
    onDay: (Int?) -> Unit
) {
    ServingsStepper(servings, onServings)
    Spacer(Modifier.height(8.dp))
    Text("Tag", style = MaterialTheme.typography.labelLarge)
    val days: List<Int?> = listOf<Int?>(null) + (1..7).toList()
    days.forEach { d ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onDay(d) }
        ) {
            RadioButton(selected = day == d, onClick = { onDay(d) })
            Text(if (d == null) "Ohne Tag" else WeekdayNames[d - 1])
        }
    }
}

@Composable
private fun AddToPlanDialog(
    recipes: List<RecipeEntity>,
    onConfirm: (RecipeEntity, Int, Int?) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableStateOf<RecipeEntity?>(null) }
    var servings by remember { mutableIntStateOf(4) }
    var day by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (selected == null) "Rezept wählen" else selected!!.name) },
        text = {
            val chosen = selected
            if (chosen == null) {
                if (recipes.isEmpty()) {
                    Text("Es gibt noch keine Rezepte.")
                } else {
                    LazyColumn(Modifier.heightIn(max = 400.dp)) {
                        items(recipes, key = { it.id }) { r ->
                            Text(
                                r.name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selected = r
                                        servings = r.baseServings
                                    }
                                    .padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            } else {
                Column(
                    Modifier
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    ServingsAndDay(servings, { servings = it }, day, { day = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected != null,
                onClick = {
                    selected?.let { onConfirm(it, servings, day) }
                    onDismiss()
                }
            ) { Text("Einplanen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

@Composable
private fun PlanItemEditDialog(row: MealPlanRow, onConfirm: (Int, Int?) -> Unit, onDismiss: () -> Unit) {
    var servings by remember { mutableIntStateOf(row.item.servings) }
    var day by remember { mutableStateOf(row.item.dayOfWeek) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.recipeName) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ServingsAndDay(servings, { servings = it }, day, { day = it })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(servings, day)
                onDismiss()
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}
