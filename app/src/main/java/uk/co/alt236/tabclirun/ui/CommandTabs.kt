package uk.co.alt236.tabclirun.ui

import dev.alt236.tabclirun.libs.config.Command
import dev.alt236.tabclirun.libs.exec.result.CommandOutput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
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
    private val execute: (String) -> CommandOutput,
) {
    private val mutableTabs = MutableStateFlow(commands.map { CommandTabState(it) })
    val tabs = mutableTabs.asStateFlow()
    private var started = false
    private val formatter = OutputTextFormatter()
    private val chunkSplitter = OutputChunkSplitter()

    fun start() {
        check(!started) { "Commands already started" }
        started = true
        tabs.value.forEachIndexed { index, tab ->
            scope.launch {
                val updatedTab =
                    withContext(dispatcher) {
                        val status =
                            try {
                                CommandStatus.Completed(execute(tab.command.command))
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
                mutableTabs.update { current ->
                    current.mapIndexed { i, currentTab ->
                        if (i == index) updatedTab else currentTab
                    }
                }
            }
        }
    }
}
