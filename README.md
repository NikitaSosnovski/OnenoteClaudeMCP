# OnenoteClaudeMCP

Kotlin/JVM MCP server connecting Claude Desktop to Microsoft OneNote. Developed with IntelliJ IDEA; targets Java 21 or newer.

Claude supplies document content through a tool call. This application renders the PDF locally and sends it to OneNote. It does not require a separate Claude API key or access to Claude's generated-file sandbox.

## Status

Initial implementation, with offline automated tests. Live Microsoft sign-in, notebook permissions, and PDF printout rendering must be validated using your own account before relying on it. No real notebook is modified by the automated test suite.

Implemented:

- Microsoft browser sign-in and Windows DPAPI-protected token persistence.
- Notebook, nested section-group, section and page discovery with pagination.
- Page text reading with continuation, links, table separators and attachment labels.
- Explicitly scoped page-title search.
- New Markdown note pages.
- Markdown-to-PDF generation, plus new pages with attachment, printout, or both.
- Durable write-request records: completed requests return their original result; uncertain requests are blocked.
- Local PDF preview command, packaged launcher, and GitHub Actions build.

Not yet implemented: remote HTTP hosting, full-text indexing, OCR, attachment-content reading, editing existing pages, automatic reconciliation of uncertain writes, and automatic printout verification. Printouts are images, not editable OneNote text.

## Open in IntelliJ

1. Clone this repository with IntelliJ's Git clone action (or open your existing checkout).
2. Open the repository root containing `settings.gradle.kts`.
3. Use JDK 21 or newer as both the project SDK and Gradle JVM. IntelliJ can download a JDK.
4. Import/sync the Gradle project. No globally installed Gradle is required.
5. Run the Gradle `build` task, or use the commands below in IntelliJ's terminal.

```powershell
.\gradlew.bat build installDist
.\build\install\OnenoteClaudeMCP\bin\OnenoteClaudeMCP.bat --help
.\build\install\OnenoteClaudeMCP\bin\OnenoteClaudeMCP.bat render-pdf examples/study-guide.md build/study-guide.pdf
```

The renderer refuses to overwrite an existing PDF. Choose another output name when repeating the command.

The Gradle build and offline tests also run on Linux. Persistent sign-in in this version is Windows-only.

## Configure Microsoft and Claude

1. Follow [Microsoft setup](docs/microsoft-setup.md) to register your application.
2. Copy `config.example.properties` to `config.local.properties` and fill in your client ID.
3. Run the packaged application with `login`.
4. Follow [Claude Desktop setup](docs/claude-desktop-setup.md).

```powershell
Copy-Item config.example.properties config.local.properties
# Edit config.local.properties before signing in.
.\build\install\OnenoteClaudeMCP\bin\OnenoteClaudeMCP.bat login
.\build\install\OnenoteClaudeMCP\bin\OnenoteClaudeMCP.bat status
```

For debugging in IntelliJ, create a Kotlin/Application run configuration for `io.github.nikitasosnovski.onenote.MainKt`, select the main source-set classpath, use the repository root as the working directory, and set program arguments to `login`, `status`, or `render-pdf examples/study-guide.md build/preview.pdf`. `serve-stdio` waits for an MCP client, so an idle console is expected.

## Tools

| Tool | Required arguments | Optional arguments |
| --- | --- | --- |
| `list_notebooks` | None | `cursor` |
| `list_section_groups` | `parent_type`, `parent_id` | `cursor` |
| `list_sections` | `parent_type`, `parent_id` | `cursor` |
| `list_pages` | `section_id` | `cursor` |
| `get_page` | `page_id` | `offset` (integer) |
| `search_pages` | `section_id`, `query` | `cursor` |
| `create_note_page` | `section_id`, `title`, `markdown`, `request_id` | None |
| `create_pdf_page` | `section_id`, `title`, `markdown`, `request_id` | `mode` |

`parent_type` is `notebooks` or `sectionGroups`. PDF `mode` is `attachment`, `printout`, or `both` (default). Search filters titles in one batch at a time: follow `next_cursor` until absent, including after an empty batch. Page bodies are returned in chunks of up to 24,000 characters.

Write request IDs must contain 8–100 letters, digits, underscores or hyphens. Reuse the same ID only with identical input. If a request's outcome is uncertain, inspect OneNote before issuing a new request ID; do not blindly retry with a new ID. This version conservatively blocks the original ID even after a known rejected write.

## Configuration and local data

| Environment variable | Purpose |
| --- | --- |
| `ONENOTE_CONFIG` | Absolute configuration-file path; default `config.local.properties` in working directory |
| `MICROSOFT_CLIENT_ID` | Entra application client ID; overrides properties file |
| `MICROSOFT_TENANT_ID` | Tenant UUID, `common`, or `consumers`; default `common` |
| `ONENOTE_DATA_DIR` | Runtime data directory; Windows default `%LOCALAPPDATA%\OnenoteClaudeMCP` |
| `PDF_FONT_PATH` | Optional TTF font; defaults to Windows Arial when available |

Runtime data includes the DPAPI-encrypted MSAL token cache and an SQLite database of operation fingerprints and created-page metadata. Document bodies and generated PDFs are not persisted by MCP publishing. These runtime files and local configuration are ignored by Git. DPAPI is tied to your Windows user. `logout` removes the local cache, not Microsoft consent; revoke that separately in Microsoft account settings if needed.

Stop Claude's server before `login` or `logout`. One server process at a time is allowed per data directory.

## Current limits

- Maximum input: 200,000 characters and a 200-character title.
- Complete upload limited conservatively to 3,900,000 bytes, below Graph's documented 4 MB limit.
- Printouts have a conservative application limit of 20 PDF pages; this does not guarantee Microsoft will render every page. Attachment-only mode has no page-count cap.
- No network/local-file resources from supplied Markdown. Images and raw HTML are not rendered.
- Font coverage depends on the configured font. Complex mathematics, emoji, diagrams and advanced typography are not guaranteed.
- Attachment and printout reference the same PDF multipart part; verify this combination in your notebook during setup.
- Creation returns `verification_status: not_verified`. Check the attachment and all printout pages manually. Long-PDF printout limits still require live testing.
- Remote notebooks inaccessible through Microsoft Graph, including unsynced local-only notebooks, are outside this integration.

See [architecture and next milestones](docs/architecture.md).
