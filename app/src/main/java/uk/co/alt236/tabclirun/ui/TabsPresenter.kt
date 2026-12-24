package uk.co.alt236.tabclirun.ui

import dev.alt236.tabclirun.libs.config.Command
import dev.alt236.tabclirun.libs.exec.CommandExecutor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uk.co.alt236.tabclirun.resources.Resources

class TabsPresenter
    @JvmOverloads
    constructor(
        private val resources: Resources,
        private val verbose: Boolean,
        private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + dispatcher)
        private var presenting = false

        fun present(commandList: List<Command>) {
            check(!presenting) { "Already presenting!" }
            presenting = true

            val view = View(resources, verbose)
            view.display()

            commandList.forEach(view::addTab)
            executeCommands(view, commandList)
        }

        private fun executeCommands(
            view: View,
            commands: List<Command>,
        ) {
            val executor = CommandExecutor(verbose)

            commands.forEach { command ->
                scope.launch {
                    val commandOutput = executor.executeCommand(command.command)
                    view.setTabData(command.name, commandOutput)
                }
            }
        }
    }
