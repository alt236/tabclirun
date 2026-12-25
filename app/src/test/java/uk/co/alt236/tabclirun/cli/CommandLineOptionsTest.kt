package uk.co.alt236.tabclirun.cli

import org.apache.commons.cli.DefaultParser
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import uk.co.alt236.tabclirun.resources.Strings

class CommandLineOptionsTest {
    @Test
    fun `when no formatting flag is present should enable no formatting`() {
        // GIVEN
        val options = OptionsBuilder(Strings()).compileOptions()

        // WHEN
        val parsed = DefaultParser().parse(options, arrayOf("--settings", "settings.json", "--target", ".", "--no-formatting"))

        // THEN
        assertTrue(CommandLineOptions(parsed).isNoFormatting)
    }

    @Test
    fun `when no formatting flag is absent should preserve formatting`() {
        // GIVEN
        val options = OptionsBuilder(Strings()).compileOptions()

        // WHEN
        val parsed = DefaultParser().parse(options, arrayOf("--settings", "settings.json", "--target", "."))

        // THEN
        assertFalse(CommandLineOptions(parsed).isNoFormatting)
    }
}
