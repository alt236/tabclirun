package uk.co.alt236.tabclirun.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import dev.alt236.tabclirun.libs.config.Command
import dev.alt236.tabclirun.libs.exec.result.CommandOutput
import dev.alt236.tabclirun.libs.exec.result.Line
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration

@OptIn(ExperimentalCoroutinesApi::class)
class CommandTabsTest {
    private val chunkSplitter = OutputChunkSplitter()
    private val formatter = OutputTextFormatter()

    @Test
    fun `when command is cancelled and rerun should preserve output then start a fresh execution`() =
        runTest {
            // GIVEN
            val completion = CompletableDeferred<CommandOutput>()
            var executions = 0
            val tabs =
                CommandTabs(listOf(command("Example", "example")), this, StandardTestDispatcher(testScheduler)) { _, _ ->
                    executions++
                    if (executions == 1) completion.await() else output("example", 0, listOf(Line("new", false)))
                }
            tabs.start()
            runCurrent()

            // WHEN
            tabs.cancel(0)
            assertEquals(
                CommandStatus.Stopping,
                tabs.tabs.value
                    .single()
                    .status,
            )
            runCurrent()
            val partial = output("example", 1, listOf(Line("partial", false)))
            completion.complete(partial)
            runCurrent()

            // THEN
            assertEquals(
                CommandStatus.Cancelled(partial),
                tabs.tabs.value
                    .single()
                    .status,
            )
            assertEquals(
                "partial\n",
                tabs.tabs.value
                    .single()
                    .text.text,
            )
            tabs.rerun(0)
            assertEquals(
                CommandStatus.Running,
                tabs.tabs.value
                    .single()
                    .status,
            )
            assertEquals(
                "",
                tabs.tabs.value
                    .single()
                    .text.text,
            )
            advanceUntilIdle()
            assertEquals(
                "new\n",
                tabs.tabs.value
                    .single()
                    .text.text,
            )
            assertEquals(2, executions)
            tabs.close()
            runCurrent()
        }

    @Test
    fun `when output contains blank lines should preserve text through selection boundaries`() {
        // GIVEN
        val samples = listOf("", "single", "first\n\nsecond\n", "\n\nstart", "a\n\n\n\nb", "end\n\n")

        // WHEN / THEN
        samples.forEach { original ->
            val chunks = chunkSplitter.split(AnnotatedString(original))
            assertEquals(original, chunks.joinToString("\n") { it.text })
        }
        assertEquals(
            listOf("first\n", "second\n", "third"),
            chunkSplitter.split(AnnotatedString("first\n\nsecond\n\nthird")).map { it.text },
        )
    }

    @Test
    fun `when colors cross chunk boundaries should preserve clipped spans`() {
        // GIVEN
        val lines = listOf(Line("one", false), Line("", false), Line("err", true), Line("", true), Line("end", false))
        val text = formatter.format(CommandStatus.Completed(output("example", 0, lines)), Color.Green, Color.Red, false).text

        // WHEN
        val chunks = chunkSplitter.split(text)

        // THEN
        assertEquals(listOf("one\n", "err\n", "end\n"), chunks.map { it.text })
        assertEquals(
            listOf(Color.Green, Color.Red, Color.Green),
            chunks.map {
                it.spanStyles
                    .single()
                    .item.color
            },
        )
        assertTrue(chunks.all { it.spanStyles.single().start == 0 && it.spanStyles.single().end == it.length })
    }

    @Test
    fun `when output has no internal blank line should reuse the original text`() {
        // GIVEN
        val text = AnnotatedString("one\ntwo\n")

        // WHEN
        val chunks = chunkSplitter.split(text)

        // THEN
        assertSame(text, chunks.single())
    }

    @Test
    fun `when a section exceeds the limit should split at 5000 lines without losing text`() {
        // GIVEN
        val samples = listOf(4_999 to 1, 5_000 to 1, 5_001 to 2, 10_000 to 2, 10_001 to 3, 500_000 to 100)

        // WHEN / THEN
        samples.forEach { (lineCount, expectedChunks) ->
            val original = "line\n".repeat(lineCount)
            val chunks = chunkSplitter.split(AnnotatedString(original))
            assertEquals(expectedChunks, chunks.size, "line count: $lineCount")
            assertEquals(original, chunks.joinToString("\n") { it.text })
            assertTrue(chunks.all { it.text.count { char -> char == '\n' } <= 5_000 })
            assertEquals(List(lineCount) { "line" }, chunks.joinToString("\n") { it.text }.trimEnd('\n').split('\n'))
        }
    }

    @Test
    fun `when limit splits adjacent to a blank line should retain section boundary and colors`() {
        // GIVEN
        val lines =
            List(5_001) { Line("out", false) } +
                listOf(Line("", false)) +
                List(5_001) { Line("error", true) }
        val text = formatter.format(CommandStatus.Completed(output("example", 1, lines)), Color.Green, Color.Red, false).text

        // WHEN
        val chunks = chunkSplitter.split(text)

        // THEN
        assertEquals(4, chunks.size)
        assertEquals(text.text, chunks.joinToString("\n") { it.text })
        assertEquals(
            listOf(Color.Green, Color.Green, Color.Red, Color.Red),
            chunks.map {
                it.spanStyles
                    .single()
                    .item.color
            },
        )
        assertTrue(chunks.all { it.text.count { char -> char == '\n' } <= 5_000 })
    }

    @Test
    fun `when several oversized sections have blank lines should preserve every boundary`() {
        // GIVEN
        val section = "line\n".repeat(12_000)
        val original = section + "\n" + section + "\nlast"

        // WHEN
        val chunks = chunkSplitter.split(AnnotatedString(original))

        // THEN
        assertEquals(7, chunks.size)
        assertEquals(original, chunks.joinToString("\n") { it.text })
        assertEquals("last", chunks.last().text)
    }

    @Test
    fun `when chunk ends at limit without trailing newline should not add an empty chunk`() {
        // GIVEN
        val text = AnnotatedString("line\n".repeat(4_999) + "last")

        // WHEN
        val chunks = chunkSplitter.split(text)

        // THEN
        assertSame(text, chunks.single())
    }

    @Test
    fun `when output completes should cache chunks and preserve formatting disabled`() =
        runTest {
            // GIVEN
            val lines = listOf(Line("one", false), Line("", false), Line("two", true))
            val tabs =
                CommandTabs(
                    listOf(command("example", "example")),
                    this,
                    StandardTestDispatcher(testScheduler),
                    noFormatting = true,
                ) { command, _ -> output(command, 0, lines) }

            // WHEN
            tabs.start()
            advanceUntilIdle()
            val tab = tabs.tabs.value.single()

            // THEN
            assertEquals(listOf("one\n", "two\n"), tab.chunks.map { it.text })
            assertEquals(tab.text.text, tab.chunks.joinToString("\n") { it.text })
            assertTrue(tab.chunks.all { it.spanStyles.isEmpty() })
        }

    @Test
    fun `when a command completes should show its output line count in the tab title`() {
        // GIVEN
        val command = command("example", "example")
        val success = output("example", 0, listOf(Line("out", false), Line("err", true)))
        val failed = output("example", 1)

        // WHEN / THEN
        assertEquals("example (2)", tabTitle(CommandTabState(command, CommandStatus.Completed(success))))
        assertEquals("example (0)", tabTitle(CommandTabState(command, CommandStatus.Completed(failed))))
    }

    @Test
    fun `when output is unavailable should show the tab title without a line count`() {
        // GIVEN
        val command = command("example", "example")

        // WHEN / THEN
        assertEquals("example", tabTitle(CommandTabState(command, CommandStatus.Running)))
        assertEquals("example", tabTitle(CommandTabState(command, CommandStatus.Failed("error"))))
    }

    @Test
    fun `when commands complete should update the matching tabs independently`() =
        runTest {
            // GIVEN
            val first = command("first", "one")
            val second = command("second", "two")
            val firstOutput = output("one", 0)
            val secondOutput = output("two", 7)
            val dispatcher = StandardTestDispatcher(testScheduler)
            val tabs =
                CommandTabs(listOf(first, second), this, dispatcher) { command, _ ->
                    if (command == "one") firstOutput else secondOutput
                }

            // WHEN
            tabs.start()

            // THEN
            assertEquals(listOf(CommandStatus.Running, CommandStatus.Running), tabs.tabs.value.map { it.status })
            advanceUntilIdle()
            assertEquals(CommandStatus.Completed(firstOutput), tabs.tabs.value[0].status)
            assertEquals(CommandStatus.Completed(secondOutput), tabs.tabs.value[1].status)
            assertFalse((tabs.tabs.value[1].status as CommandStatus.Completed).output.isSuccess)
        }

    @Test
    fun `when an executor fails should display the failure without stopping other commands`() =
        runTest {
            // GIVEN
            val dispatcher = StandardTestDispatcher(testScheduler)
            val tabs =
                CommandTabs(listOf(command("bad", "bad"), command("good", "good")), this, dispatcher) { command, _ ->
                    if (command == "bad") error("failed to start")
                    output(command, 0)
                }

            // WHEN
            tabs.start()
            advanceUntilIdle()

            // THEN
            assertEquals(CommandStatus.Failed("failed to start"), tabs.tabs.value[0].status)
            assertEquals(null, tabs.tabs.value[0].outputCharacters)
            assertEquals(
                "failed to start",
                tabs.tabs.value[0]
                    .text.text,
            )
            assertEquals(
                Color(0xFFE94F64),
                tabs.tabs.value[0]
                    .text.spanStyles
                    .single()
                    .item.color,
            )
            assertEquals(Color(0xFFE94F64), tabs.tabs.value[0].uniformTextColor)
            assertInstanceOf(CommandStatus.Completed::class.java, tabs.tabs.value[1].status)
        }

    @Test
    fun `when started twice should reject a second run`() =
        runTest {
            // GIVEN
            val tabs = CommandTabs(emptyList(), this, StandardTestDispatcher(testScheduler)) { command, _ -> output(command, 0) }
            tabs.start()

            // WHEN / THEN
            assertThrows(IllegalStateException::class.java) { tabs.start() }
            runCurrent()
        }

    @Test
    fun `when output contains both streams should preserve text order and colors`() {
        // GIVEN
        val result =
            output("example", 0, listOf(Line("out", false), Line("err", true)))

        // WHEN
        val text = formatter.format(CommandStatus.Completed(result), Color.Green, Color.Red, false).text

        // THEN
        assertEquals("out\nerr\n", text.text)
        assertEquals(Color.Green, text.spanStyles[0].item.color)
        assertEquals(0, text.spanStyles[0].start)
        assertEquals(4, text.spanStyles[0].end)
        assertEquals(Color.Red, text.spanStyles[1].item.color)
        assertEquals(4, text.spanStyles[1].start)
        assertEquals(8, text.spanStyles[1].end)
    }

    @Test
    fun `when output has many adjacent lines should group consecutive colors`() {
        // GIVEN
        val lines = List(10_000) { Line("out", false) } + listOf(Line("err", true), Line("err2", true), Line("out", false))

        // WHEN
        val text = formatter.format(CommandStatus.Completed(output("example", 0, lines)), Color.Green, Color.Red, false).text

        // THEN
        assertEquals("out\n".repeat(10_000) + "err\nerr2\nout\n", text.text)
        assertEquals(listOf(Color.Green, Color.Red, Color.Green), text.spanStyles.map { it.item.color })
        assertEquals(listOf(0, 40_000, 40_009), text.spanStyles.map { it.start })
        assertEquals(listOf(40_000, 40_009, 40_013), text.spanStyles.map { it.end })
    }

    @Test
    fun `when formatting is disabled should preserve output and verbose details without spans`() =
        runTest {
            // GIVEN
            val lines = listOf(Line("out", false), Line("err", true))
            val result = output("example", 2, lines)
            val tabs =
                CommandTabs(
                    listOf(command("example", "example")),
                    this,
                    StandardTestDispatcher(testScheduler),
                    verbose = true,
                    noFormatting = true,
                ) { _, _ -> result }

            // WHEN
            tabs.start()
            advanceUntilIdle()
            val tab = tabs.tabs.value.single()

            // THEN
            assertEquals(CommandStatus.Completed(result), tab.status)
            assertEquals(formatter.format(tab.status, Color.Green, Color.Red, true).text.text, tab.text.text)
            assertTrue(tab.text.spanStyles.isEmpty())
            assertEquals(Color.Unspecified, tab.uniformTextColor)
            assertEquals(8L, tab.outputCharacters)
            assertEquals(RenderMode.PlainUnformatted, renderMode(tab, true))
        }

    @Test
    fun `when output uses one color should select plain text rendering`() =
        runTest {
            // GIVEN
            val configured =
                Command
                    .Builder()
                    .withName("example")
                    .withCommand("example")
                    .withTextColor(java.awt.Color.GREEN)
                    .withErrorColor(java.awt.Color.RED)
                    .build()
            val tabs =
                CommandTabs(listOf(configured), this, StandardTestDispatcher(testScheduler), verbose = true) { command, _ ->
                    output(command, 0, List(500_000) { Line("out", false) })
                }

            // WHEN
            tabs.start()
            advanceUntilIdle()
            val tab = tabs.tabs.value.single()

            // THEN
            assertEquals(Color.Green, tab.uniformTextColor)
            assertEquals(RenderMode.PlainSingleColor, renderMode(tab, false))
            assertEquals(2_000_000L, tab.outputCharacters)
            assertTrue(tab.text.text.startsWith("out\n".repeat(10)))
            assertTrue(tab.text.text.contains("Lines  : 500000\n"))
        }

    @Test
    fun `when error output has no verbose details should use error color for plain text`() {
        // GIVEN
        val status = CommandStatus.Completed(output("example", 1, listOf(Line("error", true))))

        // WHEN
        val text = formatter.format(status, Color.Green, Color.Red, false).text

        // THEN
        assertEquals(Color.Red, uniformTextColor(text, false))
        assertEquals("error\n", text.text)
    }

    @Test
    fun `when verbose details differ from error output color should retain spans`() {
        // GIVEN
        val status = CommandStatus.Completed(output("example", 1, listOf(Line("error", true))))

        // WHEN
        val text = formatter.format(status, Color.Green, Color.Red, true).text

        // THEN
        assertEquals(null, uniformTextColor(text, false))
        assertEquals(listOf(Color.Red, Color.Green), text.spanStyles.map { it.item.color })
    }

    @Test
    fun `when both streams have the same configured color should select plain text rendering`() {
        // GIVEN
        val status = CommandStatus.Completed(output("example", 0, listOf(Line("out", false), Line("err", true))))

        // WHEN
        val text = formatter.format(status, Color.Green, Color.Green, false).text

        // THEN
        assertEquals(Color.Green, uniformTextColor(text, false))
        assertEquals("out\nerr\n", text.text)
    }

    @Test
    fun `when formatting is disabled should display errors without spans`() {
        // GIVEN
        val status = CommandStatus.Failed("failed to start")

        // WHEN
        val text = formatter.format(status, Color.Green, Color.Red, false, noFormatting = true).text

        // THEN
        assertEquals("failed to start", text.text)
        assertTrue(text.spanStyles.isEmpty())
    }

    @Test
    fun `when output has unicode and empty lines should count displayed UTF-16 units without verbose details`() =
        runTest {
            // GIVEN
            val lines = listOf(Line("a\uD83D\uDE00", false), Line("", true), Line("z", true))
            val tabs =
                CommandTabs(
                    listOf(command("example", "example")),
                    this,
                    StandardTestDispatcher(testScheduler),
                    verbose = true,
                ) { command, _ ->
                    output(command, 1, lines)
                }

            // WHEN
            tabs.start()
            advanceUntilIdle()
            val tab = tabs.tabs.value.single()

            // THEN
            assertEquals(7L, tab.outputCharacters)
            assertEquals(3, (tab.status as CommandStatus.Completed).output.lines.size)
            assertEquals(RenderMode.Styled, renderMode(tab, false))
        }

    @Test
    fun `when output is empty or unavailable should report the correct statistics`() =
        runTest {
            // GIVEN
            val tabs =
                CommandTabs(listOf(command("empty", "empty")), this, StandardTestDispatcher(testScheduler)) { command, _ ->
                    output(command, 0)
                }

            // WHEN
            val running = tabs.tabs.value.single()
            tabs.start()
            advanceUntilIdle()
            val completed = tabs.tabs.value.single()

            // THEN
            assertEquals(null, running.outputCharacters)
            assertEquals(null, renderMode(running, false))
            assertEquals(0L, completed.outputCharacters)
            assertEquals(RenderMode.Styled, renderMode(completed, false))
        }

    @Test
    fun `when a command completes should format and cache output on the injected dispatcher`() =
        runTest {
            // GIVEN
            var inDispatcher = false
            var linesRead = 0
            val delegate = StandardTestDispatcher(testScheduler)
            val dispatcher =
                object : CoroutineDispatcher() {
                    override fun dispatch(
                        context: CoroutineContext,
                        block: Runnable,
                    ) {
                        delegate.dispatch(context) {
                            inDispatcher = true
                            try {
                                block.run()
                            } finally {
                                inDispatcher = false
                            }
                        }
                    }
                }
            val lines =
                object : AbstractList<Line>() {
                    override val size = 2

                    override fun get(index: Int): Line {
                        assertTrue(inDispatcher, "Output must be formatted on the injected dispatcher")
                        linesRead++
                        return if (index == 0) Line("out", false) else Line("err", true)
                    }
                }
            val command =
                Command
                    .Builder()
                    .withName("example")
                    .withCommand("example")
                    .withTextColor(java.awt.Color.GREEN)
                    .withErrorColor(java.awt.Color.RED)
                    .build()
            val tabs = CommandTabs(listOf(command), this, dispatcher, verbose = true) { command, _ -> output(command, 0, lines) }

            // WHEN
            tabs.start()
            advanceUntilIdle()
            val cached =
                tabs.tabs.value
                    .single()
                    .text
            val readsAfterFormatting = linesRead

            // THEN
            assertTrue(cached.text.startsWith("out\nerr\n---------------\n"))
            assertTrue(cached.text.contains("Lines  : 2\nExit   : 0\n"))
            assertEquals(listOf(Color.Green, Color.Red, Color.Green), cached.spanStyles.map { it.item.color })
            assertEquals(
                null,
                tabs.tabs.value
                    .single()
                    .uniformTextColor,
            )
            assertSame(
                cached,
                tabs.tabs.value
                    .single()
                    .text,
            )
            assertEquals(2, readsAfterFormatting)
            assertEquals(readsAfterFormatting, linesRead)
        }

    private fun command(
        name: String,
        command: String,
    ): Command =
        Command
            .Builder()
            .withName(name)
            .withCommand(command)
            .build()

    private fun output(
        command: String,
        exitCode: Int,
        lines: List<Line> = emptyList(),
    ) = CommandOutput(command, Duration.ZERO, exitCode, lines)
}
