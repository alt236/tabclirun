package uk.co.alt236.tabclirun.ui

import dev.alt236.tabclirun.libs.config.Command
import dev.alt236.tabclirun.libs.exec.CommandCancellation
import dev.alt236.tabclirun.libs.exec.result.CommandOutput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class CommandTabs(
    commands: List<Command>,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val verbose: Boolean = false,
    private val noFormatting: Boolean = false,
    private val controlDispatcher: CoroutineDispatcher = dispatcher,
    private val execute: suspend (String, CommandCancellation) -> CommandOutput,
) {
    private val mutableTabs = MutableStateFlow(commands.map { CommandTabState(it) })
    val tabs = mutableTabs.asStateFlow()
    private var started = false
    private val formatter = OutputTextFormatter()
    private val chunkSplitter = OutputChunkSplitter()
    private val cancellations = MutableList<CommandCancellation?>(commands.size) { null }
    private val cleanupScope = CoroutineScope(SupervisorJob() + controlDispatcher)

    fun start() {
        check(!started) { "Commands already started" }
        started = true
        tabs.value.indices.forEach { run(it) }
    }

    fun rerun(index: Int) {
        check(started)
        if (tabs.value[index].status is CommandStatus.Running || tabs.value[index].status is CommandStatus.Stopping) return
        run(index)
    }

    fun cancel(index: Int) {
        val cancellation = cancellations[index] ?: return
        if (tabs.value[index].status !is CommandStatus.Running) return
        update(index) { it.copy(status = CommandStatus.Stopping, controlError = null) }
        scope.launch {
            try {
                withContext(controlDispatcher) { cancellation.cancel() }
            } catch (e: SecurityException) {
                update(index) {
                    if (cancellations[index] === cancellation && it.status is CommandStatus.Stopping) {
                        it.copy(status = CommandStatus.Running, controlError = e.message ?: e.javaClass.name)
                    } else {
                        it
                    }
                }
            } catch (e: IllegalStateException) {
                update(index) {
                    if (cancellations[index] === cancellation && it.status is CommandStatus.Stopping) {
                        it.copy(status = CommandStatus.Running, controlError = e.message ?: e.javaClass.name)
                    } else {
                        it
                    }
                }
            }
        }
    }

    fun close() {
        val active = cancellations.filterNotNull()
        cleanupScope.launch {
            try {
                active.forEach { cancellation ->
                    try {
                        cancellation.cancel()
                    } catch (e: SecurityException) {
                        e.printStackTrace()
                    } catch (e: IllegalStateException) {
                        e.printStackTrace()
                    }
                }
            } finally {
                cleanupScope.cancel()
            }
        }
    }

    private fun update(
        index: Int,
        transform: (CommandTabState) -> CommandTabState,
    ) {
        mutableTabs.update { current ->
            current.mapIndexed { i, tab -> if (i == index) transform(tab) else tab }
        }
    }

    private fun run(index: Int) {
        val tab = CommandTabState(tabs.value[index].command)
        val cancellation = CommandCancellation()
        cancellations[index] = cancellation
        update(index) { tab }
        scope.launch {
            val updatedTab =
                withContext(dispatcher) {
                    val status =
                        try {
                            val result = execute(tab.command.command, cancellation)
                            if (cancellation.isCancelled) CommandStatus.Cancelled(result) else CommandStatus.Completed(result)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            e.printStackTrace()
                            CommandStatus.Failed(e.message ?: e.javaClass.name)
                        }
                    val output =
                        formatter.format(
                            status,
                            tab.command.outputTextColor,
                            tab.command.outputErrorColor,
                            verbose,
                            noFormatting,
                        )
                    tab.copy(
                        status = status,
                        text = output.text,
                        uniformTextColor = uniformTextColor(output.text, noFormatting),
                        outputCharacters = output.outputCharacters,
                        chunks = chunkSplitter.split(output.text),
                    )
                }
            if (cancellations[index] === cancellation) update(index) { updatedTab }
        }
    }
}
