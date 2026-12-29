package dev.alt236.tabclirun.libs.exec

import java.io.IOException

internal class CommandCancelledBeforeStart : IOException("Command cancelled before start")

class CommandCancellation {
    private val lock = Any()
    private var process: Process? = null

    @Volatile
    var isCancelled: Boolean = false
        private set

    fun cancel() {
        val current =
            synchronized(lock) {
                isCancelled = true
                process
            }
        if (current != null) terminate(current)
    }

    internal fun launch(start: () -> Process): Process =
        synchronized(lock) {
            if (isCancelled) throw CommandCancelledBeforeStart()
            start().also { process = it }
        }

    private fun terminate(process: Process) {
        try {
            process.descendants().use { descendants ->
                descendants.toList().asReversed().forEach { child ->
                    if (child.isAlive && !child.destroyForcibly() && child.isAlive) {
                        throw IllegalStateException("Could not stop child process ${child.pid()}")
                    }
                }
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
