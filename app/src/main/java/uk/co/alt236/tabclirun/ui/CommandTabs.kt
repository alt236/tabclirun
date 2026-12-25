package uk.co.alt236.tabclirun.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import dev.alt236.tabclirun.libs.config.Command
import dev.alt236.tabclirun.libs.exec.result.CommandOutput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Color as AwtColor

internal sealed interface CommandStatus {
    data object Running : CommandStatus

    data class Completed(
        val output: CommandOutput,
    ) : CommandStatus

    data class Failed(
        val message: String,
    ) : CommandStatus
}

internal data class CommandTabState(
    val command: Command,
    val status: CommandStatus = CommandStatus.Running,
    val text: AnnotatedString = AnnotatedString(""),
)

internal class CommandTabs(
    commands: List<Command>,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val verbose: Boolean = false,
    private val noFormatting: Boolean = false,
    private val execute: (String) -> CommandOutput,
) {
    private val mutableTabs = MutableStateFlow(commands.map { CommandTabState(it) })
    val tabs = mutableTabs.asStateFlow()
    private var started = false

    fun start() {
        check(!started) { "Commands already started" }
        started = true
        tabs.value.forEachIndexed { index, tab ->
            scope.launch {
                val updatedTab =
                    withContext(dispatcher) {
                        val status =
                            try {
                                CommandStatus.Completed(execute(tab.command.command))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                e.printStackTrace()
                                CommandStatus.Failed(e.message ?: e.javaClass.name)
                            }
                        tab.copy(
                            status = status,
                            text =
                                outputText(
                                    status,
                                    tab.command.outputTextColor,
                                    tab.command.outputErrorColor,
                                    verbose,
                                    noFormatting,
                                ),
                        )
                    }
                mutableTabs.update { current ->
                    current.mapIndexed { i, currentTab ->
                        if (i == index) updatedTab else currentTab
                    }
                }
            }
        }
    }
}

internal val Command.outputTextColor: Color
    get() = textColor?.toComposeColor() ?: Color.White

internal val Command.outputErrorColor: Color
    get() = errorColor?.toComposeColor() ?: Color(0xFFE94F64)

internal fun AwtColor.toComposeColor(): Color = Color(red, green, blue, alpha)

internal fun outputText(
    status: CommandStatus,
    textColor: Color,
    errorColor: Color,
    verbose: Boolean,
    noFormatting: Boolean = false,
) = buildAnnotatedString {
    when (status) {
        CommandStatus.Running -> Unit
        is CommandStatus.Failed -> {
            if (!noFormatting) pushStyle(SpanStyle(color = errorColor))
            append(status.message)
            if (!noFormatting) pop()
        }
        is CommandStatus.Completed -> {
            var currentColor: Color? = null
            status.output.lines.forEach { line ->
                val color = if (line.isError) errorColor else textColor
                if (!noFormatting && color != currentColor) {
                    if (currentColor != null) pop()
                    pushStyle(SpanStyle(color = color))
                    currentColor = color
                }
                append(line.text)
                append('\n')
            }
            if (currentColor != null) pop()
            if (verbose) {
                if (!noFormatting) pushStyle(SpanStyle(color = textColor))
                append("---------------\n")
                append("Command: '${status.output.command}'\n")
                append("Lines  : ${status.output.lines.size}\n")
                append("Exit   : ${status.output.exitCode}\n")
                append("TIME-EXEC: ${status.output.executionDuration}\n")
                if (!noFormatting) pop()
            }
        }
    }
}
