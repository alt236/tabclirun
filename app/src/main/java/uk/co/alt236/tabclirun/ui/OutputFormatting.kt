package uk.co.alt236.tabclirun.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import dev.alt236.tabclirun.libs.config.Command
import java.awt.Color as AwtColor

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

internal data class FormattedOutput(
    val text: AnnotatedString,
    val outputCharacters: Long?,
)

internal class OutputTextFormatter {
    fun format(
        status: CommandStatus,
        textColor: Color,
        errorColor: Color,
        verbose: Boolean,
        noFormatting: Boolean = false,
    ): FormattedOutput {
        var outputCharacters: Long? = null
        val text =
            buildAnnotatedString {
                when (status) {
                    CommandStatus.Running, CommandStatus.Stopping -> Unit
                    is CommandStatus.Failed -> {
                        if (!noFormatting) pushStyle(SpanStyle(color = errorColor))
                        append(status.message)
                        if (!noFormatting) pop()
                    }
                    is CommandStatus.Completed, is CommandStatus.Cancelled -> {
                        val result =
                            when (status) {
                                is CommandStatus.Completed -> status.output
                                is CommandStatus.Cancelled -> status.output
                            }
                        var currentColor: Color? = null
                        result.lines.forEach { line ->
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
                            append("Command: '${result.command}'\n")
                            append("Lines  : ${result.lines.size}\n")
                            append("Exit   : ${result.exitCode}\n")
                            append("TIME-EXEC: ${result.executionDuration}\n")
                            if (!noFormatting) pop()
                        }
                    }
                }
            }
        return FormattedOutput(text, outputCharacters)
    }
}
