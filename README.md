# OnenoteClaudeMCP

Kotlin/JVM MCP server for **the local OneNote desktop application on Windows**. Develop in IntelliJ and connect it to Claude Desktop.

**No Microsoft app registration, Graph API, client ID, client secret, or separate MCP sign-in is required.** Sign in to OneNote normally and open the notebooks you want to use.

## Features

- Browse open notebooks, nested section groups, sections and pages.
- Read text, links and tables; paginate large pages and title searches.
- Create ordinary note pages from Markdown.
- Generate PDFs locally and create pages with **attachment**, **printout**, or **both**.
- Render every PDF page into a PNG image marked as a printout in OneNote.
- Read back newly created pages to check title, attachment and image counts. Compare cached attachment bytes when available.
- Track write request IDs to prevent blind duplicate creation after failures.

The app uses a small, bundled Windows PowerShell COM bridge. Kotlin owns the MCP server, document rendering, XML construction, limits, and operation tracking. No screen clicking or printer/PDF-reader installation is required.

## Open in IntelliJ

1. Clone/open this repository's root (`settings.gradle.kts`).
2. Select JDK 21 or newer for the project SDK and Gradle JVM.
3. Let Gradle sync, then run:

```powershell
.\gradlew.bat build installDist
.\build\install\OnenoteClaudeMCP\bin\OnenoteClaudeMCP.bat status
```

`status` performs a real, read-only desktop call and reports how many notebooks are open.

To configure Claude Desktop automatically, preserving existing settings and backing them up:

```powershell
powershell.exe -NoProfile -File scripts/configure-claude.ps1
```

Fully quit and restart Claude Desktop afterward. See [desktop prerequisites](docs/desktop-setup.md) and [Claude setup/testing](docs/claude-desktop-setup.md).

## Try it

> List my OneNote notebooks and find my test section. Read its sample note.

> Create a PDF study guide from that note and save it as a new page in my test section with both attachment and printout. Return the page link.

All creations require an explicit section ID. The tools do not update or delete existing pages.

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

`parent_type`: `notebooks` or `sectionGroups`. `mode`: `attachment`, `printout`, or `both` (default). Search matches page titles only; follow `next_cursor` even if the current batch has no matches. Reading labels images, handwriting and attachments but does not transcribe them.

## Configuration

No configuration file is needed by default. `config.example.properties` contains an optional font setting.

| Environment variable | Purpose |
| --- | --- |
| `ONENOTE_CONFIG` | Optional properties-file path |
| `ONENOTE_DATA_DIR` | Runtime data; default `%LOCALAPPDATA%\OnenoteClaudeMCP` |
| `PDF_FONT_PATH` | Optional TTF font; Windows Arial is used when available |

Runtime data includes `desktop-operations.db`, a process lock, short-lived helper scripts, and document artifacts. Verified creations remove their temporary files. Failed/unverified writes retain artifacts for inspection. The app has access to the notebooks open to your Windows user; it does not enforce per-notebook access controls. Old Graph settings are ignored and old token caches are never read.

## Limits and reliability

- Windows desktop integration only; not OneNote web or the retired OneNote for Windows 10 application. Linux CI runs offline tests.
- At most 200,000 input characters, a 200-character title, a 20 MB PDF, 20 printout pages and 60 MB of rendered images.
- Printouts are rasterized at 144 DPI and inserted as page images. They are not editable text or linked objects that refresh when the attachment changes.
- Supplied Markdown cannot load arbitrary local/network assets. Complex math, diagrams and unsupported font glyphs need additional rendering work.
- `structure_verified` checks metadata/counts, not visual layout or cloud synchronization. `attachment_bytes_verified` reports whether the stored PDF was compared successfully.
- Reuse a request ID only for identical input. If a write is uncertain, inspect OneNote before using a new ID. If a blank/partial page was allocated, the error includes its ID. Never automatically retry uncertain writes.
- Pagination reflects the current desktop hierarchy, not an immutable snapshot.

See [architecture](docs/architecture.md) for implementation details.
