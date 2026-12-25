package dev.alt236.tabclirun.libs.config

import com.google.gson.JsonSyntaxException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.awt.Color
import java.io.FileNotFoundException
import java.nio.file.Files
import java.nio.file.Path

class ConfigParserTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `when settings contain global defaults and command overrides should apply resolved settings`() {
        // GIVEN
        val settingsFile =
            writeSettings(
                """
                {
                  "globalSettings": {
                    "normalTextColor": "#112233",
                    "errorTextColor": "#223344",
                    "consoleColor": "#334455",
                    "disableAutoScroll": true
                  },
                  "commands": [
                    {
                      "name": "list",
                      "command": "ls {param.target}",
                      "normalTextColor": "#abcdef",
                      "disableAutoScroll": false
                    },
                    {
                      "command": "pwd"
                    }
                  ]
                }
                """.trimIndent(),
            )

        // WHEN
        val commands = ConfigParser().parse(settingsFile.toFile(), "/tmp/target")

        // THEN
        assertEquals(2, commands.size)
        assertEquals("list", commands[0].name)
        assertEquals("ls /tmp/target", commands[0].command)
        assertEquals(Color.decode("#abcdef"), commands[0].textColor)
        assertEquals(Color.decode("#223344"), commands[0].errorColor)
        assertEquals(Color.decode("#334455"), commands[0].backgroundColor)
        assertFalse(commands[0].isDisableAutoScroll)

        assertEquals("pwd", commands[1].name)
        assertEquals("pwd", commands[1].command)
        assertEquals(Color.decode("#112233"), commands[1].textColor)
        assertTrue(commands[1].isDisableAutoScroll)
    }

    @Test
    fun `when commands have duplicate names should reject the settings`() {
        // GIVEN
        val settingsFile =
            writeSettings(
                """
                {
                  "globalSettings": {},
                  "commands": [
                    {"name": "duplicate", "command": "first"},
                    {"name": "duplicate", "command": "second"}
                  ]
                }
                """.trimIndent(),
            )

        // WHEN
        val exception =
            assertThrows(IllegalArgumentException::class.java) {
                ConfigParser().parse(settingsFile.toFile(), "")
            }

        // THEN
        assertTrue(exception.message!!.contains("duplicate"))
    }

    @Test
    fun `when global settings are missing should reject the settings`() {
        // GIVEN
        val settingsFile = writeSettings("""{"commands": []}""")

        // WHEN
        val exception =
            assertThrows(IllegalArgumentException::class.java) {
                ConfigParser().parse(settingsFile.toFile(), "")
            }

        // THEN
        assertEquals("Global settings missing from file", exception.message)
    }

    @Test
    fun `when a command string is missing should reject the command`() {
        // GIVEN
        val settingsFile =
            writeSettings(
                """
                {
                  "globalSettings": {},
                  "commands": [{"name": "missing command"}]
                }
                """.trimIndent(),
            )

        // WHEN
        val exception =
            assertThrows(IllegalArgumentException::class.java) {
                ConfigParser().parse(settingsFile.toFile(), "")
            }

        // THEN
        assertEquals("Command cannot be null!", exception.message)
    }

    @Test
    fun `when commands are missing should reject the settings clearly`() {
        // GIVEN
        val settingsFile = writeSettings("""{"globalSettings": {}}""")

        // WHEN
        val exception =
            assertThrows(IllegalArgumentException::class.java) {
                ConfigParser().parse(settingsFile.toFile(), "")
            }

        // THEN
        assertEquals("Commands missing from file", exception.message)
    }

    @Test
    fun `when settings JSON is malformed should reject the file`() {
        // GIVEN
        val settingsFile = writeSettings("""{"globalSettings": """)

        // WHEN / THEN
        assertThrows(JsonSyntaxException::class.java) {
            ConfigParser().parse(settingsFile.toFile(), "")
        }
    }

    @Test
    fun `when the settings file does not exist should include the file error`() {
        // GIVEN
        val missingFile = tempDir.resolve("missing.json").toFile()

        // WHEN
        val exception =
            assertThrows(IllegalStateException::class.java) {
                ConfigParser().parse(missingFile, "")
            }

        // THEN
        assertInstanceOf(FileNotFoundException::class.java, exception.cause)
    }

    @Test
    fun `when a color is invalid should reject the settings`() {
        // GIVEN
        val settingsFile =
            writeSettings(
                """
                {
                  "globalSettings": {"normalTextColor": "not-a-color"},
                  "commands": [{"command": "pwd"}]
                }
                """.trimIndent(),
            )

        // WHEN / THEN
        assertThrows(NumberFormatException::class.java) {
            ConfigParser().parse(settingsFile.toFile(), "")
        }
    }

    private fun writeSettings(contents: String): Path {
        val file = Files.createTempFile(tempDir, "settings", ".json")
        return Files.writeString(file, contents)
    }
}
