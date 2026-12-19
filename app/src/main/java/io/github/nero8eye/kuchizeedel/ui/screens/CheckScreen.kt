package io.github.nero8eye.kuchizeedel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nero8eye.kuchizeedel.data.CheckLine
import io.github.nero8eye.kuchizeedel.data.db.ShoppingListEntity
import io.github.nero8eye.kuchizeedel.data.settings.AppSettings
import io.github.nero8eye.kuchizeedel.domain.AmountFormatter
import io.github.nero8eye.kuchizeedel.domain.HaveState
import io.github.nero8eye.kuchizeedel.domain.MeasureUnit
import io.github.nero8eye.kuchizeedel.domain.Planner
import io.github.nero8eye.kuchizeedel.ui.Nav
import io.github.nero8eye.kuchizeedel.ui.Routes
import io.github.nero8eye.kuchizeedel.ui.components.AmountRow
import io.github.nero8eye.kuchizeedel.ui.components.AppTopBar
import io.github.nero8eye.kuchizeedel.ui.components.ChoiceButton
import io.github.nero8eye.kuchizeedel.ui.components.rememberApp
import io.github.nero8eye.kuchizeedel.ui.components.toast
import io.github.nero8eye.kuchizeedel.ui.components.writeThen

private enum class Answer { NEED_ALL, HAVE_ALL, HAVE_PART }

/** Editable answer for one aggregated line. */
private class LineState(val check: CheckLine) {
    var selected by mutableStateOf(!check.line.optionalOnly)
    var answer by mutableStateOf(
        when (check.prefill) {
            HaveState.NeedAll -> Answer.NEED_ALL
            HaveState.HaveAll -> Answer.HAVE_ALL
            is HaveState.HavePart -> Answer.HAVE_PART
        }
    )
    var partUnit by mutableStateOf(
        AmountFormatter.displayUnit(
            (check.prefill as? HaveState.HavePart)?.haveBase ?: check.line.requiredBase,
            check.line.unit
        )
    )
    var partText by mutableStateOf(
        (check.prefill as? HaveState.HavePart)?.let { AmountFormatter.formatNumber(partUnit.fromBase(it.haveBase)) } ?: ""
    )

    val key get() = check.line.articleId to check.line.unit

    fun haveState(): HaveState = when (answer) {
        Answer.NEED_ALL -> HaveState.NeedAll
        Answer.HAVE_ALL -> HaveState.HaveAll
        Answer.HAVE_PART -> {
            val amount = AmountFormatter.parseNumber(partText) ?: 0.0
            val unit = if (partUnit.group == check.line.unit.group) partUnit else check.line.unit
            HaveState.HavePart(unit.toBase(amount))
        }
    }
}

/** Target for the result: an existing list, or a new one. */
private sealed interface Target {
    data class Existing(val list: ShoppingListEntity) : Target
    data object New : Target
}

@Composable
fun CheckScreen(nav: Nav, settings: AppSettings, mode: String, recipeId: Long, servings: Int) {
    val app = rememberApp()
    val context = LocalContext.current
    val repo = app.repository
    val lists by repo.listDao.observeLists().collectAsStateWithLifecycle(initialValue = emptyList())

    var lines by remember { mutableStateOf<List<LineState>?>(null) }
    var planIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var defaultName by remember { mutableStateOf("Einkauf") }
    var target by remember { mutableStateOf<Target?>(null) }
    var newListName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(mode, recipeId, servings) {
        if (mode == "plan") {
            val (ids, planned) = repo.pendingPlan()
            planIds = ids
            defaultName = "Wocheneinkauf"
            lines = repo.buildCheckLines(planned).map { LineState(it) }
        } else {
            val planned = repo.plannedRecipe(recipeId, servings)
            defaultName = planned?.recipeName ?: "Einkauf"
            lines = repo.buildCheckLines(listOfNotNull(planned)).map { LineState(it) }
        }
        newListName = defaultName
    }

    val effectiveTarget = target ?: lists.firstOrNull()?.let { Target.Existing(it) } ?: Target.New
    val current = lines

    Scaffold(
        topBar = { AppTopBar(if (mode == "plan") "Wochenplan auf Liste" else "Auf Liste setzen", onBack = nav::back) },
        bottomBar = {
            if (current != null) {
                Surface(tonalElevation = 6.dp) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Ziel-Liste", style = MaterialTheme.typography.labelLarge)
                        val options: List<Target> = lists.map { Target.Existing(it) } + Target.New
                        ChoiceButton(
                            label = when (effectiveTarget) {
                                is Target.Existing -> effectiveTarget.list.name
                                Target.New -> "Neue Liste"
                            },
                            options = options,
                            optionLabel = {
                                when (it) {
                                    is Target.Existing -> it.list.name
                                    Target.New -> "Neue Liste"
                                }
                            },
                            onSelect = { target = it },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (effectiveTarget == Target.New) {
                            OutlinedTextField(
                                value = newListName,
                                onValueChange = { newListName = it },
                                label = { Text("Name der neuen Liste") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        val missing = Planner.toMissing(
                            current.map { it.check.line },
                            current.associate { it.key to it.haveState() },
                            current.filter { it.selected }.map { it.key }.toSet()
                        )
                        Button(
                            enabled = !busy && missing.isNotEmpty(),
                            onClick = {
                                busy = true
                                val targetId = (effectiveTarget as? Target.Existing)?.list?.id
                                val name = newListName.ifBlank { defaultName }
                                app.writeThen({
                                    val listId = repo.applyToList(targetId, name, missing)
                                    repo.markTransferred(planIds)
                                    listId
                                }) { listId ->
                                    toast(context, "${missing.size} Artikel auf die Liste gesetzt.")
                                    nav.replace(Routes.list(listId))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (missing.isEmpty()) "Nichts zu kaufen" else "${missing.size} Artikel auf die Liste")
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (current == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        if (current.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) { Text("Keine Zutaten vorhanden.", style = MaterialTheme.typography.bodyLarge) }
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding)) {
            items(current, key = { "${it.check.line.articleId}_${it.check.line.unit.code}" }) { state ->
                CheckLineItem(state, settings.roundingEnabled)
                HorizontalDivider()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckLineItem(state: LineState, rounding: Boolean) {
    val line = state.check.line
    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = state.selected, onCheckedChange = { state.selected = it })
            Column(Modifier.weight(1f)) {
                Text(line.articleName, style = MaterialTheme.typography.bodyLarge)
                Text(
                    line.sources.joinToString(", ") + if (line.optionalOnly) " · optional" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                AmountFormatter.format(line.requiredBase, line.unit, rounding).ifEmpty { "–" },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(end = 8.dp)
            )
        }
        if (state.selected) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 48.dp)
            ) {
                FilterChip(
                    selected = state.answer == Answer.NEED_ALL,
                    onClick = { state.answer = Answer.NEED_ALL },
                    label = { Text("Brauche alles") }
                )
                FilterChip(
                    selected = state.answer == Answer.HAVE_ALL,
                    onClick = { state.answer = Answer.HAVE_ALL },
                    label = { Text("Habe alles") }
                )
                FilterChip(
                    selected = state.answer == Answer.HAVE_PART,
                    onClick = { state.answer = Answer.HAVE_PART },
                    label = { Text("Teilweise") }
                )
            }
            if (state.answer == Answer.HAVE_PART) {
                AmountRow(
                    amountText = state.partText,
                    onAmountChange = { state.partText = it },
                    unit = state.partUnit,
                    onUnitChange = { if (it.group == line.unit.group) state.partUnit = it },
                    modifier = Modifier.padding(start = 48.dp, end = 8.dp)
                )
                Text(
                    "Vorhanden – nur Einheiten derselben Art (${MeasureUnit.baseOf(line.unit.group).code}) möglich",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 48.dp)
                )
            }
        }
    }
}
