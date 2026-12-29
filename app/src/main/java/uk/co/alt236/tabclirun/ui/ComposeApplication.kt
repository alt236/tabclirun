@file:Suppress("ktlint:standard:function-naming")

package uk.co.alt236.tabclirun.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.AlertDialog
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LocalContentColor
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.ScrollableTabRow
import androidx.compose.material.Tab
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.alt236.tabclirun.libs.config.Command
import dev.alt236.tabclirun.libs.exec.CommandExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.IOException

object ComposeApplication {
    @JvmStatic
    fun show(
        commands: List<Command>,
        verbose: Boolean,
        noFormatting: Boolean,
    ) = application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "TabCliRun",
            state = rememberWindowState(width = 1000.dp, height = 700.dp),
        ) {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                val saver = remember { OutputFileSaver(Dispatchers.IO) }
                var pendingSave by remember { mutableStateOf<Pair<File, String>?>(null) }
                var saveError by remember { mutableStateOf<String?>(null) }

                fun save(
                    file: File,
                    text: String,
                    replaceExisting: Boolean = false,
                ) {
                    scope.launch {
                        try {
                            saver.save(file.toPath(), text, replaceExisting)
                        } catch (e: IOException) {
                            saveError = e.message ?: e.javaClass.simpleName
                        } catch (e: SecurityException) {
                            saveError = e.message ?: e.javaClass.simpleName
                        }
                    }
                }

                val controller =
                    remember(commands, verbose, noFormatting) {
                        val executor = CommandExecutor(verbose)
                        CommandTabs(commands, scope, Dispatchers.IO, verbose, noFormatting, Dispatchers.Default) { command, cancellation ->
                            executor.executeCommand(command, cancellation)
                        }
                    }
                val tabs by controller.tabs.collectAsState()
                LaunchedEffect(controller) { controller.start() }
                DisposableEffect(controller) { onDispose { controller.close() } }
                CommandWindow(tabs, noFormatting, controller::cancel, controller::rerun) { text ->
                    try {
                        val dialog = FileDialog(window, "Save output", FileDialog.SAVE)
                        try {
                            dialog.isVisible = true
                            val name = dialog.file
                            val directory = dialog.directory
                            if (name != null) {
                                if (directory == null) {
                                    saveError = "No destination directory was selected."
                                } else {
                                    val file = File(directory, name)
                                    if (file.exists()) pendingSave = file to text else save(file, text)
                                }
                            }
                        } finally {
                            dialog.dispose()
                        }
                    } catch (e: SecurityException) {
                        saveError = e.message ?: e.javaClass.simpleName
                    }
                }
                pendingSave?.let { (file, text) ->
                    AlertDialog(
                        onDismissRequest = { pendingSave = null },
                        title = { Text("Replace existing file?") },
                        text = { Text("The file ${file.name} already exists.") },
                        confirmButton = {
                            TextButton(onClick = {
                                pendingSave = null
                                save(file, text, replaceExisting = true)
                            }) { Text("Replace") }
                        },
                        dismissButton = { TextButton(onClick = { pendingSave = null }) { Text("Cancel") } },
                    )
                }
                saveError?.let { error ->
                    AlertDialog(
                        onDismissRequest = { saveError = null },
                        title = { Text("Could not save output") },
                        text = { Text(error) },
                        confirmButton = { TextButton(onClick = { saveError = null }) { Text("Close") } },
                    )
                }
            }
        }
    }
}

@Composable
internal fun CommandWindow(
    tabs: List<CommandTabState>,
    noFormatting: Boolean,
    onCancel: (Int) -> Unit,
    onRerun: (Int) -> Unit,
    onSaveOutput: (String) -> Unit,
) {
    var selected by remember { mutableIntStateOf(0) }
    var outputTextSize by remember { mutableIntStateOf(16) }
    if (tabs.isEmpty()) {
        Text("No commands configured", modifier = Modifier.padding(16.dp))
        return
    }
    val scrollStates =
        tabs.map { tab ->
            val vertical = rememberLazyListState()
            val horizontal = rememberScrollState()
            val initialized = remember(tab.command) { mutableStateOf(false) }
            Triple(vertical, horizontal, initialized)
        }
    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = selected) {
            tabs.forEachIndexed { index, tab ->
                Tab(selected = selected == index, onClick = { selected = index }) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusIcon(tab.status)
                        Text(tabTitle(tab))
                    }
                }
            }
        }
        val (verticalScroll, horizontalScroll, initialized) = scrollStates[selected]
        CommandContent(
            tabs[selected],
            verticalScroll,
            horizontalScroll,
            initialized,
            noFormatting,
            onCancel = { onCancel(selected) },
            onRerun = { onRerun(selected) },
            outputTextSize = outputTextSize,
            onTextSizeChange = { outputTextSize = it },
            onSaveOutput = onSaveOutput,
        )
    }
}

internal fun tabTitle(tab: CommandTabState): String =
    when (val status = tab.status) {
        is CommandStatus.Completed -> "${tab.command.name} (${status.output.lines.size})"
        is CommandStatus.Cancelled -> "${tab.command.name} (${status.output.lines.size})"
        else -> tab.command.name
    }

@Composable
private fun StatusIcon(status: CommandStatus) {
    when (status) {
        CommandStatus.Running, CommandStatus.Stopping ->
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp).semantics { contentDescription = "Running" },
                color = LocalContentColor.current,
                strokeWidth = 2.dp,
            )
        is CommandStatus.Completed -> {
            val success = status.output.isSuccess
            Icon(
                imageVector = if (success) Icons.Default.Check else Icons.Default.Close,
                contentDescription = if (success) "Succeeded" else "Failed",
                modifier = Modifier.size(18.dp),
            )
        }
        is CommandStatus.Failed ->
            Icon(Icons.Default.Close, contentDescription = "Failed", modifier = Modifier.size(18.dp))
        is CommandStatus.Cancelled ->
            Icon(Icons.Default.Close, contentDescription = "Cancelled", modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CommandContent(
    tab: CommandTabState,
    verticalScroll: LazyListState,
    horizontalScroll: ScrollState,
    initialized: MutableState<Boolean>,
    noFormatting: Boolean,
    onCancel: () -> Unit,
    onRerun: () -> Unit,
    outputTextSize: Int,
    onTextSizeChange: (Int) -> Unit,
    onSaveOutput: (String) -> Unit,
) {
    val command = tab.command
    val isBusy = tab.status is CommandStatus.Running || tab.status is CommandStatus.Stopping
    var showInfo by remember(command) { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var query by remember(command) { mutableStateOf("") }
    var request by remember(command, tab.text, query) { mutableStateOf(0 to true) }
    var match by remember(command, tab.text, query) { mutableStateOf<OutputMatch?>(null) }
    var searchFinished by remember(command, tab.text, query) { mutableStateOf(false) }
    var matchLayout by remember(command, tab.text, query, match) { mutableStateOf<TextLayoutResult?>(null) }
    LaunchedEffect(command, tab.text, query, request) {
        searchFinished = false
        match =
            kotlinx.coroutines.withContext(Dispatchers.Default) {
                OutputSearch().find(tab.text.text, tab.chunks, query, request.first, request.second)
            }
        searchFinished = true
    }
    LaunchedEffect(match, verticalScroll) {
        match?.let { verticalScroll.scrollToItem(it.chunkIndex) }
    }
    LaunchedEffect(match, matchLayout) {
        val current = match
        val layout = matchLayout
        if (current != null && layout != null && layout.layoutInput.text.isNotEmpty()) {
            val offset = current.chunkOffset.coerceIn(0, layout.layoutInput.text.length - 1)
            val position = layout.getBoundingBox(offset)
            verticalScroll.scrollToItem(current.chunkIndex, position.top.toInt())
            horizontalScroll.scrollTo(position.left.toInt())
        }
    }
    LaunchedEffect(tab.status, verticalScroll, query, searchFinished, match) {
        if (tab.status is CommandStatus.Running) {
            initialized.value = false
        } else if (tab.status !is CommandStatus.Stopping && !initialized.value && (query.isEmpty() || searchFinished)) {
            if (match != null) {
                initialized.value = true
                return@LaunchedEffect
            }
            if (!command.isDisableAutoScroll) {
                snapshotFlow { verticalScroll.layoutInfo.totalItemsCount }.first { it == tab.chunks.size }
                val lastIndex = tab.chunks.lastIndex
                verticalScroll.scrollToItem(lastIndex)
                val lastSize =
                    verticalScroll.layoutInfo.visibleItemsInfo
                        .lastOrNull { it.index == lastIndex }
                        ?.size ?: 0
                verticalScroll.scrollToItem(lastIndex, lastSize)
            } else {
                verticalScroll.scrollToItem(0)
                horizontalScroll.scrollTo(0)
            }
            initialized.value = true
        }
    }
    val textColor = if (noFormatting) Color.Unspecified else command.outputTextColor
    val background =
        if (noFormatting) {
            Modifier
        } else {
            Modifier.background(command.backgroundColor?.toComposeColor() ?: Color(0xFF202124))
        }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SelectionContainer(Modifier.weight(1f)) {
                Text(command.command, modifier = Modifier.fillMaxWidth().padding(8.dp), fontFamily = FontFamily.Monospace)
            }
            IconButton(onClick = { showInfo = true }) {
                Icon(Icons.Default.Info, contentDescription = "Output information")
            }
            when (tab.status) {
                CommandStatus.Running -> TextButton(onClick = onCancel) { Text("Cancel") }
                CommandStatus.Stopping -> TextButton(onClick = {}, enabled = false) { Text("Stopping") }
                else -> TextButton(onClick = onRerun) { Text("Rerun") }
            }
            TextButton(
                onClick = { onTextSizeChange(outputTextSize - 2) },
                enabled = outputTextSize > 8,
                modifier = Modifier.semantics { contentDescription = "Decrease output text size" },
            ) {
                Text("-")
            }
            Text("$outputTextSize sp")
            TextButton(
                onClick = { onTextSizeChange(outputTextSize + 2) },
                enabled = outputTextSize < 32,
                modifier = Modifier.semantics { contentDescription = "Increase output text size" },
            ) {
                Text("+")
            }
            TextButton(
                onClick = { onSaveOutput(tab.text.text) },
                enabled = !isBusy,
            ) {
                Text("Save")
            }
            TextButton(
                onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(StringSelection(tab.text.text))) } },
                enabled = !isBusy,
            ) {
                Text("Copy all")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search output") },
                singleLine = true,
                enabled = !isBusy,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            if (!isBusy && query.isNotEmpty() && searchFinished && match == null) Text("No matches")
            TextButton(
                onClick = { match?.let { request = it.offset - 1 to false } },
                enabled = !isBusy && match != null,
            ) { Text("Previous") }
            TextButton(
                onClick = { match?.let { request = it.offset + 1 to true } },
                enabled = !isBusy && match != null,
            ) { Text("Next") }
        }
        Box(
            Modifier
                .fillMaxSize()
                .then(background)
                .horizontalScroll(horizontalScroll)
                .padding(8.dp),
        ) {
            SelectionContainer {
                LazyColumn(state = verticalScroll, modifier = Modifier.testTag("output-list")) {
                    val uniformColor = tab.uniformTextColor
                    itemsIndexed(tab.chunks) { index, chunk ->
                        val current = match?.takeIf { it.chunkIndex == index }
                        if (current != null) {
                            val highlighted =
                                buildAnnotatedString {
                                    append(chunk)
                                    if (current.length > 0) {
                                        addStyle(
                                            SpanStyle(color = Color.Black, background = Color.Yellow),
                                            current.chunkOffset,
                                            current.chunkOffset + current.length,
                                        )
                                    }
                                }
                            Text(
                                highlighted,
                                color = uniformColor ?: textColor,
                                fontFamily = FontFamily.Monospace,
                                fontSize = outputTextSize.sp,
                                softWrap = false,
                                onTextLayout = { matchLayout = it },
                            )
                        } else if (uniformColor != null) {
                            Text(
                                chunk.text,
                                color = uniformColor,
                                fontFamily = FontFamily.Monospace,
                                fontSize = outputTextSize.sp,
                                softWrap = false,
                            )
                        } else {
                            Text(
                                chunk,
                                color = textColor,
                                fontFamily = FontFamily.Monospace,
                                fontSize = outputTextSize.sp,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
    if (showInfo) {
        OutputInfoDialog(tab, noFormatting, onDismiss = { showInfo = false })
    }
    var showControlError by remember(tab.controlError) { mutableStateOf(tab.controlError != null) }
    if (showControlError && tab.controlError != null) {
        AlertDialog(
            onDismissRequest = { showControlError = false },
            title = { Text("Could not stop command") },
            text = { Text(tab.controlError) },
            confirmButton = { TextButton(onClick = { showControlError = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun OutputInfoDialog(
    tab: CommandTabState,
    noFormatting: Boolean,
    onDismiss: () -> Unit,
) {
    val lineCount =
        when (val status = tab.status) {
            is CommandStatus.Completed -> status.output.lines.size
            is CommandStatus.Cancelled -> status.output.lines.size
            else -> null
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Output information: ${tab.command.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Render mode: ${renderMode(tab, noFormatting)?.description ?: "Not available"}")
                Text("Lines: ${lineCount ?: "Not available"}")
                Text("Characters: ${tab.outputCharacters ?: "Not available"}")
                Text(
                    "Chunks: ${
                        if (tab.status is CommandStatus.Running || tab.status is CommandStatus.Stopping) {
                            "Not available"
                        } else {
                            tab.chunks.size
                        }
                    }",
                )
                Text("Character count includes displayed line breaks, excludes verbose details, and uses UTF-16 code units.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
