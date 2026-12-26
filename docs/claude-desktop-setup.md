# Claude Desktop setup and acceptance tests

Build, then verify desktop access:

```powershell
.\gradlew.bat installDist
.\build\install\OnenoteClaudeMCP\bin\OnenoteClaudeMCP.bat status
powershell.exe -NoProfile -File scripts/configure-claude.ps1
```

The setup script resolves your actual Java executable and packaged classpath, backs up existing settings, and adds `mcpServers.onenote` to `%APPDATA%\Claude\claude_desktop_config.json`. Other entries are preserved. If an `onenote` entry already exists, inspect it and use `-Replace` only when you want to replace that entry.

Fully quit Claude Desktop (including the tray process), then reopen it. Eight OneNote tools should appear. Try them in a normal chat and your Project chat. Tool access does not synchronize notes into Project knowledge.

The equivalent configuration is:

```json
{
  "mcpServers": {
    "onenote": {
      "command": "C:\\Path\\To\\Java\\bin\\java.exe",
      "args": [
        "--enable-native-access=ALL-UNNAMED",
        "-cp",
        "C:\\Path\\To\\OnenoteClaudeMCP\\build\\install\\OnenoteClaudeMCP\\lib\\*",
        "io.github.nikitasosnovski.onenote.MainKt",
        "serve-stdio"
      ]
    }
  }
}
```

Do not use Gradle as Claude's server launcher. The packaged app reserves stdout for MCP and redirects library banners/logging to stderr.

## Live tests

Use a dedicated test section, such as `Claude MCP Test / MCP Tests`:

1. Ask Claude to list notebooks, section groups, sections and pages.
2. Ask it to create a small text note containing a heading, list, table, link and Unicode text, then read it back.
3. Search for that page by title.
4. Create a short PDF in each mode: `attachment`, `printout`, and `both`. Use distinct request IDs.
5. Open the PDFs and inspect the printouts. Check the returned verification fields.
6. Repeat the same completed write with identical input and request ID. It must return the original page without creating another.

The Gradle test suite uses fake backends and never writes to real notebooks. Live tests are an explicit separate step.

## Troubleshooting

- **No tools:** verify Java and packaged library paths, then fully restart Claude.
- **COM unavailable:** install/open full OneNote desktop under the same Windows user.
- **Desktop operation failed:** open/unlock the target section and check the error code. Protected or unavailable notebooks may not be readable through automation.
- **Helper failed:** check Windows PowerShell availability and your organization's script policy. No policy is automatically changed.
- **Another server running:** stop the existing server/Claude instance that owns this data directory.
- **Uncertain creation:** inspect the reported page ID. Content update can fail after a blank page is created. The original request ID remains blocked to prevent duplicates.
- **Unverified result:** the page was created but metadata verification failed. Inspect it before retrying or cleaning retained artifacts.
