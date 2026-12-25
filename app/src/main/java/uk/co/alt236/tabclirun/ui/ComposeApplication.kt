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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.LocalContentColor
import androidx.compose.material.MaterialTheme
import androidx.compose.material.ScrollableTabRow
import androidx.compose.material.Tab
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.alt236.tabclirun.libs.config.Command
import dev.alt236.tabclirun.libs.exec.CommandExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest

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
                val controller =
                    remember(commands, verbose, noFormatting) {
                        val executor = CommandExecutor(verbose)
                        CommandTabs(commands, scope, Dispatchers.IO, verbose, noFormatting, executor::executeCommand)
                    }
                val tabs by controller.tabs.collectAsState()
                LaunchedEffect(controller) { controller.start() }
                CommandWindow(tabs, noFormatting)
            }
        }
    }
}

@Composable
private fun CommandWindow(
    tabs: List<CommandTabState>,
    noFormatting: Boolean,
) {
    var selected by remember { mutableIntStateOf(0) }
    if (tabs.isEmpty()) {
        Text("No commands configured", modifier = Modifier.padding(16.dp))
        return
    }
    val scrollStates =
        tabs.map { tab ->
            val vertical = rememberScrollState()
            val horizontal = rememberScrollState()
            LaunchedEffect(tab.command.name, tab.status) {
                if (!tab.command.isDisableAutoScroll && tab.status !is CommandStatus.Running) {
                    snapshotFlow { vertical.maxValue }.collectLatest { max -> vertical.scrollTo(max) }
                } else {
                    vertical.scrollTo(0)
                }
            }
            vertical to horizontal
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
        val (verticalScroll, horizontalScroll) = scrollStates[selected]
        CommandContent(tabs[selected], verticalScroll, horizontalScroll, noFormatting)
    }
}

internal fun tabTitle(tab: CommandTabState): String =
    when (val status = tab.status) {
        is CommandStatus.Completed -> "${tab.command.name} (${status.output.lines.size})"
        else -> tab.command.name
    }

@Composable
private fun StatusIcon(status: CommandStatus) {
    when (status) {
        CommandStatus.Running ->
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
    }
}

@Composable
private fun CommandContent(
    tab: CommandTabState,
    verticalScroll: ScrollState,
    horizontalScroll: ScrollState,
    noFormatting: Boolean,
) {
    val command = tab.command
    val textColor = if (noFormatting) Color.Unspecified else command.outputTextColor
    val background =
        if (noFormatting) {
            Modifier
        } else {
            Modifier.background(command.backgroundColor?.toComposeColor() ?: Color(0xFF202124))
        }
    Column(Modifier.fillMaxSize()) {
        SelectionContainer {
            Text(command.command, modifier = Modifier.fillMaxWidth().padding(8.dp), fontFamily = FontFamily.Monospace)
        }
        Box(
            Modifier
                .fillMaxSize()
                .then(background)
                .verticalScroll(verticalScroll)
                .horizontalScroll(horizontalScroll)
                .padding(8.dp),
        ) {
            SelectionContainer {
                Text(tab.text, color = textColor, fontFamily = FontFamily.Monospace, softWrap = false)
            }
        }
    }
}
