package dev.alt236.tabclirun.libs.exec

import dev.alt236.tabclirun.libs.exec.result.CommandOutput
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.StandardWatchEventKinds
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CommandExecutorTest {
    @TempDir
    lateinit var tempDir: File

    @Test
    fun `when cancelled before starting should not launch the command`() {
        // GIVEN
        val marker = File(tempDir, "started")
        val cancellation = CommandCancellation()
        cancellation.cancel()

        // WHEN
        val output = CommandExecutor(verbose = false).executeCommand(fixtureCommand("await \"${marker.absolutePath}\""), cancellation)

        // THEN
        assertFalse(output.isSuccess)
        assertTrue(output.lines.isEmpty())
        assertFalse(marker.exists())
    }

    @Test
    fun `when cancelled should terminate the running command`() {
        // GIVEN
        val marker = File(tempDir, "started")
        val cancellation = CommandCancellation()
        val threads = Executors.newSingleThreadExecutor()
        val watcher = tempDir.toPath().fileSystem.newWatchService()
        tempDir.toPath().register(watcher, StandardWatchEventKinds.ENTRY_CREATE)
        val result =
            threads.submit<CommandOutput> {
                CommandExecutor(verbose = false).executeCommand(fixtureCommand("await \"${marker.absolutePath}\""), cancellation)
            }

        try {
            // WHEN
            if (!marker.exists()) assertNotNull(watcher.poll(10, TimeUnit.SECONDS), "command did not start")
            cancellation.cancel()
            val output = result.get(10, TimeUnit.SECONDS)

            // THEN
            assertTrue(cancellation.isCancelled)
            assertFalse(output.isSuccess)
        } finally {
            cancellation.cancel()
            watcher.close()
            threads.shutdownNow()
        }
    }

    @Test
    fun `when a command writes standard output and succeeds should preserve output and exit status`() {
        // GIVEN
        val command = fixtureCommand("stdout")

        // WHEN
        val result = CommandExecutor(verbose = false).executeCommand(command)

        // THEN
        assertEquals(0, result.exitCode)
        assertTrue(result.isSuccess)
        assertTrue(result.lines.any { it.text == "fixture-stdout" && !it.isError })
    }

    @Test
    fun `when a command writes to both streams should preserve stream classification`() {
        // GIVEN
        val command = fixtureCommand("mixed")

        // WHEN
        val result = CommandExecutor(verbose = false).executeCommand(command)

        // THEN
        assertEquals(0, result.exitCode)
        assertTrue(result.lines.any { it.text == "fixture-stdout" && !it.isError })
        assertTrue(result.lines.any { it.text == "fixture-stderr" && it.isError })
    }

    @Test
    fun `when a command exits nonzero should preserve its exit code and output`() {
        // GIVEN
        val command = fixtureCommand("nonzero")

        // WHEN
        val result = CommandExecutor(verbose = false).executeCommand(command)

        // THEN
        assertEquals(7, result.exitCode)
        assertFalse(result.isSuccess)
        assertTrue(result.lines.any { it.text == "fixture-stdout" && !it.isError })
        assertTrue(result.lines.any { it.text == "fixture-stderr" && it.isError })
    }

    @Test
    fun `when an executable cannot be started should return an error result`() {
        // GIVEN
        val missingExecutable = File(tempDir, "missing executable")

        // WHEN
        val result: CommandOutput =
            CommandExecutor(verbose = false)
                .executeCommand("\"${missingExecutable.absolutePath}\"")

        // THEN
        assertEquals(-1, result.exitCode)
        assertFalse(result.isSuccess)
        assertTrue(result.lines.isNotEmpty())
        assertTrue(result.lines.all { it.isError })
    }

    private fun fixtureCommand(mode: String): String {
        val javaExecutable =
            File(
                System.getProperty("java.home"),
                "bin${File.separator}java${if (System.getProperty("os.name").startsWith("Windows")) ".exe" else ""}",
            )
        val testClasses =
            File(
                CommandExecutorFixture::class.java.protectionDomain.codeSource.location
                    .toURI(),
            )
        return "\"${javaExecutable.absolutePath}\" -cp \"${testClasses.absolutePath}\" " +
            "${CommandExecutorFixture::class.java.name} $mode"
    }
}
