package dev.alt236.tabclirun.libs.exec

import dev.alt236.tabclirun.libs.exec.result.CommandOutput
import org.apache.commons.exec.CommandLine
import org.apache.commons.exec.DefaultExecutor
import org.apache.commons.exec.PumpStreamHandler
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.measureTime

class CommandExecutor(
    private val verbose: Boolean,
) {
    @JvmOverloads
    fun executeCommand(
        command: String,
        cancellation: CommandCancellation = CommandCancellation(),
    ): CommandOutput {
        val collector = OutputCollector()

        @Suppress("DEPRECATION")
        val executor =
            object : DefaultExecutor() {
                override fun launch(
                    command: CommandLine,
                    env: Map<String, String>?,
                    workingDirectory: Path,
                ): Process = cancellation.launch { super.launch(command, env, workingDirectory) }
            }
        executor.streamHandler = PumpStreamHandler(collector.outStream, collector.errStream)

        val commandline = CommandLine.parse(command)
        val runner = CommandRunner()

        if (verbose) {
            println("START : '$command'")
        }

        val elapsed: Duration =
            measureTime {
                runner.run(executor, collector, commandline)
            }

        if (verbose) {
            println("END   : '$command' --> Time: $elapsed <--")
        }

        val internalResult = runner.result

        return CommandOutput(
            command = command,
            executionDuration = elapsed,
            exitCode = internalResult.exitCode,
            lines = internalResult.lines,
        )
    }
}
