package dev.alt236.tabclirun.libs.exec

import dev.alt236.tabclirun.libs.exec.result.CommandOutput
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class CommandExecutorTest {
    @TempDir
    lateinit var tempDir: File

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
