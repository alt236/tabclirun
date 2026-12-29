package uk.co.alt236.tabclirun.ui

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

internal class OutputFileSaver(
    private val dispatcher: CoroutineDispatcher,
) {
    suspend fun save(
        path: Path,
        text: String,
        replaceExisting: Boolean = false,
    ) = withContext(dispatcher) {
        if (replaceExisting) {
            Files.writeString(path, text, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
        } else {
            Files.writeString(path, text, StandardOpenOption.CREATE_NEW)
        }
        Unit
    }
}
