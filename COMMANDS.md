# smART Terminal

Native commands include `help`, `clear`, `reset`, `apps`, `launch NAME`, `search WORDS`, `files`, `ls`, `cd FOLDER`, `cd ..`, `open FILE`, `projects`, `project NAME`, `dashboard`, `battery`, `memory`, `storage`, `system`, `weather`, `ai`, `remote`, `theme obsidian`, `mode auto|mobile|workstation`, `settings`, `home`, and `termux`.

Choose a folder in Files before using file-navigation commands. File navigation uses the selected Storage Access Framework tree. `history` shows recent native commands; the history button recalls them. `alias NAME=COMMAND` saves a one-level alias, `alias` lists aliases, and `unalias NAME` removes one. Built-in names cannot be overridden. Suggestions include installed app names and common Linux executables.

`linux PROGRAM ARGUMENTS` is optional and requires opt-in, setup and confirmation for each invocation. Arguments support literal quoted strings; shell pipes, variable expansion and redirects are not interpreted. The command is sent to Termux as an executable and argument list, not executed by a smART_OS shell. Output is requested on command completion and may not arrive. `termux` opens Termux directly. Commands and integrations require device validation.

`remote` opens saved SSH, RDP and VNC address shortcuts. A compatible client app must be installed; smART_OS passes the address to that app and does not itself implement those protocols. Embedded credentials, query parameters and fragments are rejected.
