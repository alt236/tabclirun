package uk.co.alt236.tabclirun.ui

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import dev.alt236.tabclirun.libs.config.Command
import dev.alt236.tabclirun.libs.exec.result.CommandOutput
import dev.alt236.tabclirun.libs.exec.result.Line
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import kotlin.time.Duration

@OptIn(ExperimentalTestApi::class)
class CommandWindowUiTest {
    @Test
    fun `when using command controls should invoke the selected tab actions`() =
        runDesktopComposeUiTest {
            // GIVEN
            val completed = completedTab("First", disableAutoScroll = true)
            val tab = mutableStateOf(CommandTabState(completed.command))
            var cancelled = -1
            var rerun = -1
            setContent {
                MaterialTheme {
                    CommandWindow(listOf(tab.value), noFormatting = false, onCancel = { cancelled = it }, onRerun = { rerun = it })
                }
            }

            // WHEN
            onNodeWithText("Cancel").performClick()
            runOnIdle { tab.value = completed }
            onNodeWithText("Rerun").performClick()

            // THEN
            assertEquals(0, cancelled)
            assertEquals(0, rerun)
        }

    @Test
    fun `when switching tabs should preserve each output scroll position`() =
        runDesktopComposeUiTest {
            // GIVEN
            val first = completedTab("First", disableAutoScroll = true)
            val second = completedTab("Second", disableAutoScroll = true)
            setContent { MaterialTheme { CommandWindow(listOf(first, second), noFormatting = false, {}, {}) } }

            onNodeWithText("First section 0").assertIsDisplayed()
            onNodeWithText("First section 99").assertDoesNotExist()

            // WHEN
            onNodeWithTag("output-list").performScrollToIndex(30)
            onNodeWithText("First section 30").assertIsDisplayed()
            onNodeWithText("Second (100)").performClick()
            onNodeWithTag("output-list").performScrollToIndex(60)
            onNodeWithText("Second section 60").assertIsDisplayed()
            onNodeWithText("First (100)").performClick()

            // THEN
            onNodeWithText("First section 30").assertIsDisplayed()
            onNodeWithText("Second (100)").performClick()
            onNodeWithText("Second section 60").assertIsDisplayed()
        }

    @Test
    fun `when auto scroll is enabled should display the end of the output`() =
        runDesktopComposeUiTest {
            // GIVEN
            val tab = completedTab("First", disableAutoScroll = false)

            // WHEN
            setContent { MaterialTheme { CommandWindow(listOf(tab), noFormatting = false, {}, {}) } }

            // THEN
            onNodeWithText("First section 99").assertIsDisplayed()
        }

    @Test
    fun `when copy all is clicked should copy complete output including unloaded sections`() =
        runDesktopComposeUiTest {
            // GIVEN
            val tab = completedTab("First", disableAutoScroll = true)
            val clipboard = FakeClipboard()
            setContent {
                CompositionLocalProvider(LocalClipboard provides clipboard) {
                    MaterialTheme { CommandWindow(listOf(tab), noFormatting = false, {}, {}) }
                }
            }

            // WHEN
            onNodeWithText("Copy all").performClick()
            waitForIdle()

            // THEN
            assertEquals(tab.text.text, clipboard.text())
        }

    @Test
    fun `when selecting visible sections should copy the selected text across sections`() =
        runDesktopComposeUiTest {
            // GIVEN
            val tab = completedTab("First", disableAutoScroll = true)
            val clipboard = FakeClipboard()
            setContent {
                CompositionLocalProvider(LocalClipboard provides clipboard) {
                    MaterialTheme { CommandWindow(listOf(tab), noFormatting = false, {}, {}) }
                }
            }

            // WHEN
            onNodeWithTag("output-list").performMouseInput {
                moveTo(Offset(1f, 10f))
                press()
                moveTo(Offset(250f, 30f))
                release()
            }
            onNodeWithTag("output-list").performKeyInput {
                keyDown(Key.CtrlLeft)
                pressKey(Key.C)
                keyUp(Key.CtrlLeft)
            }
            waitForIdle()

            // THEN
            assertEquals("First section 0\nFirst section 1", clipboard.text())
        }

    private fun completedTab(
        name: String,
        disableAutoScroll: Boolean,
    ): CommandTabState {
        val command =
            Command
                .Builder()
                .withName(name)
                .withCommand("example")
                .withDisableAutoScroll(disableAutoScroll)
                .build()
        val lines = List(100) { Line("$name section $it", false) }
        val status = CommandStatus.Completed(CommandOutput("example", Duration.ZERO, 0, lines))
        val formatted = OutputTextFormatter().format(status, Color.White, Color.Red, false).text
        val chunks =
            lines.map { line ->
                androidx.compose.ui.text
                    .AnnotatedString(line.text)
            }
        return CommandTabState(command, status, formatted, Color.White, chunks = chunks)
    }

    private class FakeClipboard : Clipboard {
        override val nativeClipboard: Any = Any()
        private var entry: ClipEntry? = null

        override suspend fun getClipEntry(): ClipEntry? = entry

        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            entry = clipEntry
        }

        fun text(): String? = (entry?.nativeClipEntry as? Transferable)?.getTransferData(DataFlavor.stringFlavor) as? String
    }
}
