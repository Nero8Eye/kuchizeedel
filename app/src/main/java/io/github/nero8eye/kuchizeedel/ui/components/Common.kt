package io.github.nero8eye.kuchizeedel.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.nero8eye.kuchizeedel.KuchizeedelApp
import io.github.nero8eye.kuchizeedel.data.db.CategoryEntity
import io.github.nero8eye.kuchizeedel.data.transfer.ImportResult
import io.github.nero8eye.kuchizeedel.data.transfer.UnknownFileException
import io.github.nero8eye.kuchizeedel.domain.MeasureUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The application object, for access to the repository and the app-wide scope. */
@Composable
fun rememberApp(): KuchizeedelApp {
    val context = LocalContext.current
    return remember(context) { context.applicationContext as KuchizeedelApp }
}

/** Runs a write in the app-wide IO scope, so it completes even if the screen is left. */
fun KuchizeedelApp.write(block: suspend () -> Unit) {
    appScope.launch { block() }
}

/** Runs work in the app-wide IO scope and hands the result back on the main thread. */
fun <T> KuchizeedelApp.writeThen(block: suspend () -> T, onDone: (T) -> Unit) {
    appScope.launch {
        val result = block()
        withContext(Dispatchers.Main) { onDone(result) }
    }
}

fun toast(context: Context, text: String) {
    Toast.makeText(context, text, Toast.LENGTH_LONG).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                }
            }
        },
        actions = { actions() }
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initial: String = "",
    confirmLabel: String = "Speichern",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    onConfirm(text.trim())
                    onDismiss()
                }
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

/** A button that opens a menu of options; used instead of free text for fixed choices. */
@Composable
fun <T> ChoiceButton(
    label: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(label, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        open = false
                    }
                )
            }
        }
    }
}

@Composable
fun UnitChoice(selected: MeasureUnit, onSelect: (MeasureUnit) -> Unit, modifier: Modifier = Modifier) {
    ChoiceButton(
        label = selected.code,
        options = MeasureUnit.pickerOrder,
        optionLabel = { it.code },
        onSelect = onSelect,
        modifier = modifier
    )
}

@Composable
fun CategoryChoice(
    categories: List<CategoryEntity>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val options: List<CategoryEntity?> = listOf<CategoryEntity?>(null) + categories
    ChoiceButton(
        label = categories.firstOrNull { it.id == selectedId }?.name ?: "Ohne Kategorie",
        options = options,
        optionLabel = { it?.name ?: "Ohne Kategorie" },
        onSelect = { onSelect(it?.id) },
        modifier = modifier
    )
}

/** Amount text field plus unit picker in one row. */
@Composable
fun AmountRow(
    amountText: String,
    onAmountChange: (String) -> Unit,
    unit: MeasureUnit,
    onUnitChange: (MeasureUnit) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier) {
        OutlinedTextField(
            value = amountText,
            onValueChange = onAmountChange,
            label = { Text("Menge") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        UnitChoice(
            selected = unit,
            onSelect = onUnitChange,
            modifier = Modifier
                .width(110.dp)
                .padding(top = 8.dp)
        )
    }
}

/** Opens the share sheet with plain text. */
fun shareText(context: Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, subject))
}

/** Writes [bytes] to a shareable cache file and opens the share sheet for it. */
fun shareFile(context: Context, fileName: String, mimeType: String, bytes: ByteArray) {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, fileName)
    file.writeBytes(bytes)
    val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, fileName))
}

/** Replaces characters that are awkward in file names. */
fun safeFileName(name: String): String =
    name.replace(Regex("[^A-Za-z0-9ÄÖÜäöüéèà _.-]"), "").trim().ifEmpty { "kuchizeedel" }

/**
 * Returns a function that opens the system file picker and imports the chosen list or recipe file.
 * The result is shown in a dialog.
 */
@Composable
fun rememberImportAction(): () -> Unit {
    val app = rememberApp()
    val context = LocalContext.current
    var result by remember { mutableStateOf<ImportResult?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        app.writeThen(
            block = {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw UnknownFileException()
                    app.transfer.importFile(bytes)
                }
            },
            onDone = { outcome ->
                outcome.onSuccess { result = it }
                outcome.onFailure { toast(context, "Import fehlgeschlagen: ${it.message ?: "unbekannter Fehler"}") }
            }
        )
    }
    result?.let { r ->
        AlertDialog(
            onDismissRequest = { result = null },
            title = { Text(if (r.kind == ImportResult.Kind.LIST) "Liste importiert" else "Rezept importiert") },
            text = {
                Column {
                    Text("«${r.name}» mit ${r.itemCount} Einträgen wurde angelegt.")
                    if (r.newArticles.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Neue Artikel:", style = MaterialTheme.typography.labelLarge)
                        Text(r.newArticles.joinToString(", "))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { result = null }) { Text("OK") } }
        )
    }
    return { launcher.launch(arrayOf("*/*")) }
}

/** A three-dot menu in the top bar. */
@Composable
fun OverflowMenu(items: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Mehr")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    open = false
                    action()
                })
            }
        }
    }
}

val WeekdayNames = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")

fun weekdayLabel(day: Int?): String = if (day == null || day !in 1..7) "Ohne Tag" else WeekdayNames[day - 1]
