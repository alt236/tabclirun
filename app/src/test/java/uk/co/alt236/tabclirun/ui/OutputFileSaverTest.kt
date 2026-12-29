package uk.co.alt236.tabclirun.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

@OptIn(ExperimentalCoroutinesApi::class)
class OutputFileSaverTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `when saving output should write complete UTF-8 text`() =
        runTest {
            // GIVEN
            val path = directory.resolve("output.txt")
            val text = "first\n\u03bb\nlast\n"
            val saver = OutputFileSaver(StandardTestDispatcher(testScheduler))

            // WHEN
            saver.save(path, text)

            // THEN
            assertEquals(text, Files.readString(path))
        }

    @Test
    fun `when destination is a directory should report the failure`() {
        // GIVEN
        val saver = OutputFileSaver(kotlinx.coroutines.Dispatchers.IO)

        // WHEN / THEN
        assertThrows(java.io.IOException::class.java) {
            kotlinx.coroutines.runBlocking { saver.save(directory, "output") }
        }
    }

    @Test
    fun `when destination exists should not replace it without confirmation`() {
        // GIVEN
        val path = directory.resolve("existing.txt")
        Files.writeString(path, "original")
        val saver = OutputFileSaver(kotlinx.coroutines.Dispatchers.IO)

        // WHEN
        assertThrows(java.nio.file.FileAlreadyExistsException::class.java) {
            kotlinx.coroutines.runBlocking { saver.save(path, "replacement") }
        }

        // THEN
        assertEquals("original", Files.readString(path))
        kotlinx.coroutines.runBlocking { saver.save(path, "replacement", replaceExisting = true) }
        assertEquals("replacement", Files.readString(path))
    }
}
