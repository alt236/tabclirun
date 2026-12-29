package uk.co.alt236.tabclirun.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import dev.alt236.tabclirun.libs.config.Command
import dev.alt236.tabclirun.libs.exec.result.CommandOutput

internal sealed interface CommandStatus {
    data object Running : CommandStatus

    data object Stopping : CommandStatus

    data class Cancelled(
        val output: CommandOutput,
    ) : CommandStatus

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
    val controlError: String? = null,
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
        tab.status is CommandStatus.Running || tab.status is CommandStatus.Stopping -> null
        noFormatting -> RenderMode.PlainUnformatted
        tab.uniformTextColor != null -> RenderMode.PlainSingleColor
        else -> RenderMode.Styled
    }
