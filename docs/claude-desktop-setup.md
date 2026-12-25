# Claude Desktop setup (Windows)

Build the application and finish Microsoft sign-in first:

```powershell
.\gradlew.bat installDist
.\build\install\OnenoteClaudeMCP\bin\OnenoteClaudeMCP.bat login
```

Edit `%APPDATA%\Claude\claude_desktop_config.json`, preserving existing server entries. Add an entry like the following, replacing every example path with your actual Java and repository paths:

```json
{
  "mcpServers": {
    "onenote": {
      "command": "C:\\Program Files\\Java\\jdk-21\\bin\\java.exe",
      "args": [
        "--enable-native-access=ALL-UNNAMED",
        "-Dorg.slf4j.simpleLogger.logFile=System.err",
        "-cp",
        "C:\\projects\\OnenoteClaudeMCP\\build\\install\\OnenoteClaudeMCP\\lib\\*",
        "io.github.nikitasosnovski.onenote.MainKt",
        "serve-stdio"
      ],
      "env": {
        "ONENOTE_CONFIG": "C:\\projects\\OnenoteClaudeMCP\\config.local.properties"
      }
    }
  }
}
```

`java -cp` avoids shell quoting and batch-launcher differences. The wildcard must point to the packaged `lib` directory, not the source tree. Use an absolute configuration path because Claude's working directory may differ from your terminal's.

Fully quit Claude Desktop, including its tray process, and restart it. Check that the eight tools are available. Test a normal chat and a chat inside your actual Project; tool access does not automatically synchronize content into Project knowledge.

Suggested first prompt:

> List my OneNote notebooks and their sections. Do not create a page yet.

Then:

> Read the selected notes and create a short study-guide PDF as a new page in my test section, with both the PDF attachment and printout. Return the page link.

Use Claude's tool controls to manage write-tool permissions. The application never guesses a destination section; creation requires a section ID.

## Troubleshooting

- **No tools:** check the Java path, packaged `lib` directory, and Claude's MCP logs.
- **Not signed in:** stop the server and run `login` using the same Windows account and data directory.
- **Another server running:** stop the previous Claude/server process; do not delete the lock while it is active.
- **Permission denied:** check delegated consent and notebook accessibility.
- **Creation uncertain:** inspect the destination section before making another request. The operation database blocks blind retries.
- **Printout incomplete:** check the PDF and record the page count; this first version does not automatically repair partial rendering.

Do not launch the server through `gradlew run` in Claude: Gradle build messages would share the protocol's stdout. The packaged application reserves stdout for MCP and directs logging to stderr.
