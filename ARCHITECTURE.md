# Architecture

- `MainActivity.kt`: HOME activity, lifecycle, app discovery, Compose mobile/workstation shells, dock, local terminal wiring and preferences.
- `Design.kt`: initial Obsidian visual tokens and reserved theme identifiers.
- `terminal`: native parser, command registry and optional Termux RUN_COMMAND bridge. Native commands use a structured registry, with clear and reset handled as terminal session actions.
- `workspace`: Room entities and DAO for spaces and links, with Compose management UI. Notes, links, artwork and document-tree references are local.
- `files`: Storage Access Framework browser and copy/move helper. Copy creates a destination first; move removes the source only after copying completes. Provider errors are surfaced; cleanup of failed partial copies depends on the provider. A basic copy/move test passed against the API 35 emulator's system storage provider; other providers and operations still need coverage.
- `dashboard`: independently configured mobile/workstation modules, a shared note, and manually requested weather.
- `remote`: local SSH/RDP/VNC address shortcuts that hand off to a compatible installed client. Credentials are not accepted in saved addresses; smART_OS does not implement these protocols.
- `assistant`: optional AI application shortcut and OpenAI-compatible/Ollama-compatible HTTP client, with encrypted credential storage.

WindowManager fold features and available window width select the layout. Vertical separating folds divide navigation and content around the hinge; for a horizontal separating fold the shell uses the larger pane. Full independent layout editing and hinge validation remain outstanding. DataStore stores settings; Room stores structured spaces. New canvas imports are copied into app-private storage; workspace links and older provider URIs can still be revoked by their providers. No unrestricted storage permission is requested.

A broader module split, ViewModel-backed orchestration, provider integration tests, robust hinge-pane geometry, and full accessibility and performance validation are still needed before treating this as a release.
