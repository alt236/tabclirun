# Tab CLI Run

Allows the execution of a number of cli commands present the results in a tabbed interface

- The commands are given as an array in a json file.
- Each command can have different UI settings (std out/err colours and background).
- The commands are executed in different threads.
- A target can be passed as an argument.

## Limitations
- Currently the commands will need to complete before the UI is updated
- There is not way to interact with a command in a tab
- The commands are being displayed in a DUMB terminal.

## Usage
Get the latest release here: [https://github.com/alt236/tabclirun/releases]()

```
usage: tabclirun.jar -s <arg> -t <arg>
version: 1.0.0
Execute a number of CLI commands in a tabbed interface.

 -s,--settings <arg>   The configuration file for the commands to display
                       in each tab.
 -t,--target <arg>     A target for the commands. Use '{param.target}' in
                       the command syntax as a placeholder.

Sample usage:

 * tabclirun.jar --settings ~/tmp/settings.json --target ~/tmp/a_file

Source code: https://github.com/alt236/tabclirun
Please report issues at https://github.com/alt236/tabclirun/issues
```

Pass `--no-formatting` to display output without configured text or background
colors. The command text and output remain monospaced.
Use the information button next to a command to see its render mode and output
size. Character counts include displayed line breaks, exclude verbose details,
and are measured in UTF-16 code units.
Output is rendered in virtualized sections separated by blank lines; sections
longer than 5,000 lines are split further. Selection is limited to loaded
sections; use **Copy all** to copy the complete displayed output, including
verbose details or an error message.
Use **Cancel** to stop a running command and **Rerun** to execute a finished
command again. Cancellation forcibly terminates the command and attempts to
terminate its current child processes; processes that detach or spawn
concurrently may survive. Any output collected before cancellation is retained.
Search scans the complete output, including unloaded sections. Use Previous and
Next to navigate case-insensitive matches; navigation wraps at either end.
Use **Save** to write the complete displayed output to a UTF-8 text file.
Use the minus and plus buttons to change the output text size for all tabs
during the current session.

## Sample settings file

```
{
  "globalSettings": {
    "normalTextColor": "#000ff0",
    "errorTextColor": "#0000ff",
    "consoleColor": "#ffffff",
    "disableAutoScroll": true
  },
  "commands": [
    {
      "name": "Dir listing",
      "command": "ls -all \"{param.target}\"",
      "normalTextColor": "#00ff00",
      "errorTextColor": "#ff0000",
      "consoleColor": "#000000"
    },
    {
      "name": "Free space",
      "command": "df"
    },
    {
      "command": "mount",
      "disableAutoScroll": false
    }
  ]
}
```

## Build Instructions

Build the executable JAR with Gradle:

```sh
./gradlew clean test shadowJar
```

The JAR is written to `app/build/libs/tabclirun-1.1.0-SNAPSHOT-all.jar`.
The Compose Desktop JAR contains native libraries for the operating system and
architecture used to build it; build separately for each target platform.

Check Kotlin formatting with `./gradlew ktlintCheck`. Run `./gradlew ktlintFormat`
to automatically fix supported formatting issues.

## Versions

* 1.0.0: First release

## Links

* Github: [https://github.com/alt236/tabclirun]()
* Bug reports: [https://github.com/alt236/tabclirun/issues]()
* Releases: [https://github.com/alt236/tabclirun/releases]()

## Credits

* Author: [Alexandros Schillings](https://github.com/alt236).
* Icon: Terminal Icon by [paomedia](http://www.iconarchive.com/show/small-n-flat-icons-by-paomedia/terminal-icon.html)


The code in this project is licensed under the [Apache Software License 2.0](LICENSE).

## License
Copyright (c) 2018-present, Alexandros Schillings.

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.