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
    val uniformTextColor: Color? = null,
    val outputCharacters: Long? = null,
    val chunks: List<AnnotatedString> = listOf(text),
)

internal enum class RenderMode(
    val description: String,
) {
    PlainUnformatted("Plain text (formatting disabled)"),
    PlainSingleColor("Plain text (single color)"),
    Styled("Styled text (color spans)"),
}

internal fun renderMode(
    tab: CommandTabState,
    noFormatting: Boolean,
): RenderMode? =
    when {
        tab.status is CommandStatus.Running -> null
        noFormatting -> RenderMode.PlainUnformatted
        tab.uniformTextColor != null -> RenderMode.PlainSingleColor
        else -> RenderMode.Styled
    }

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
                        val output =
                            buildOutputText(
                                status,
                                tab.command.outputTextColor,
                                tab.command.outputErrorColor,
                                verbose,
                                noFormatting,
                            )
                        tab.copy(
                            status = status,
                            text = output.text,
                            uniformTextColor = uniformTextColor(output.text, noFormatting),
                            outputCharacters = output.outputCharacters,
                            chunks = splitOutputChunks(output.text),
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

internal fun splitOutputChunks(text: AnnotatedString): List<AnnotatedString> {
    val firstSeparator = text.text.indexOf("\n\n")
    if (firstSeparator < 0 || firstSeparator + 2 == text.length) return listOf(text)
    val chunks = mutableListOf<AnnotatedString>()
    val spans = text.spanStyles
    var spanIndex = 0
    var start = 0
    while (true) {
        val separator = text.text.indexOf("\n\n", start)
        val end = if (separator >= 0 && separator + 2 < text.length) separator + 1 else text.length
        val chunk =
            buildAnnotatedString {
                append(text.text, start, end)
                while (spanIndex < spans.size && spans[spanIndex].end <= start) spanIndex++
                var index = spanIndex
                while (index < spans.size && spans[index].start < end) {
                    val span = spans[index]
                    addStyle(span.item, maxOf(span.start, start) - start, minOf(span.end, end) - start)
                    index++
                }
            }
        chunks.add(chunk)
        if (end == text.length) break
        // SelectionContainer inserts a newline when copying between Text components.
        start = end + 1
    }
    return chunks
}

internal fun uniformTextColor(
    text: AnnotatedString,
    noFormatting: Boolean,
): Color? {
    if (noFormatting) return Color.Unspecified
    val spans = text.spanStyles
    if (spans.isEmpty()) return null
    val color = spans.first().item.color
    var end = 0
    for (span in spans) {
        if (span.start != end || span.item != SpanStyle(color = color)) return null
        end = span.end
    }
    return color.takeIf { end == text.length }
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
) = buildOutputText(status, textColor, errorColor, verbose, noFormatting).text

private data class FormattedOutput(
    val text: AnnotatedString,
    val outputCharacters: Long?,
)

private fun buildOutputText(
    status: CommandStatus,
    textColor: Color,
    errorColor: Color,
    verbose: Boolean,
    noFormatting: Boolean,
): FormattedOutput {
    var outputCharacters: Long? = null
    val text =
        buildAnnotatedString {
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
                    outputCharacters = length.toLong()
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
    return FormattedOutput(text, outputCharacters)
}
