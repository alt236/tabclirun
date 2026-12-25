package uk.co.alt236.tabclirun.ui

import androidx.compose.ui.graphics.Color
import dev.alt236.tabclirun.libs.config.Command
import dev.alt236.tabclirun.libs.exec.result.CommandOutput
import dev.alt236.tabclirun.libs.exec.result.Line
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
                CommandTabs(listOf(first, second), this, dispatcher) {
                    if (it == "one") firstOutput else secondOutput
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
                CommandTabs(listOf(command("bad", "bad"), command("good", "good")), this, dispatcher) {
                    if (it == "bad") error("failed to start")
                    output(it, 0)
                }

            // WHEN
            tabs.start()
            advanceUntilIdle()

            // THEN
            assertEquals(CommandStatus.Failed("failed to start"), tabs.tabs.value[0].status)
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
            assertInstanceOf(CommandStatus.Completed::class.java, tabs.tabs.value[1].status)
        }

    @Test
    fun `when started twice should reject a second run`() =
        runTest {
            // GIVEN
            val tabs = CommandTabs(emptyList(), this, StandardTestDispatcher(testScheduler)) { output(it, 0) }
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
        val text = outputText(CommandStatus.Completed(result), Color.Green, Color.Red, false)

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
        val text = outputText(CommandStatus.Completed(output("example", 0, lines)), Color.Green, Color.Red, false)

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
                ) { result }

            // WHEN
            tabs.start()
            advanceUntilIdle()
            val tab = tabs.tabs.value.single()

            // THEN
            assertEquals(CommandStatus.Completed(result), tab.status)
            assertEquals(outputText(tab.status, Color.Green, Color.Red, true).text, tab.text.text)
            assertTrue(tab.text.spanStyles.isEmpty())
        }

    @Test
    fun `when formatting is disabled should display errors without spans`() {
        // GIVEN
        val status = CommandStatus.Failed("failed to start")

        // WHEN
        val text = outputText(status, Color.Green, Color.Red, false, noFormatting = true)

        // THEN
        assertEquals("failed to start", text.text)
        assertTrue(text.spanStyles.isEmpty())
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
            val tabs = CommandTabs(listOf(command), this, dispatcher, verbose = true) { output(it, 0, lines) }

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
