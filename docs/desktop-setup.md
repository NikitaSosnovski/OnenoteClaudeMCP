# Local OneNote setup

Requirements:

- Windows with the full OneNote desktop application installed (the version with File/Options).
- Your notebooks opened in that application. Sign in to OneNote if the notebooks are cloud-hosted.
- Java 21 or newer, plus built-in Windows PowerShell 5.1.
- Run under your normal Windows user, not as an elevated service or a different account.

No Entra tenant, app registration, API permissions, client ID or client secret is required.

Build and check connectivity:

```powershell
.\gradlew.bat build installDist
.\build\install\OnenoteClaudeMCP\bin\OnenoteClaudeMCP.bat status
```

Expected: `OneNote desktop connected. Open notebooks: ...`.

For an isolated test notebook, choose a local folder and run:

```powershell
.\build\install\OnenoteClaudeMCP\bin\OnenoteClaudeMCP.bat setup-test-notebook "C:\YourChosenFolder\Claude MCP Test"
```

This explicitly creates/opens that notebook and a section named `MCP Tests`. It prints the section ID. It does not make it a cloud-synced notebook. The command is not an MCP tool, so Claude cannot create arbitrary notebooks through it.

The bridge uses `OneNote.Application`, `GetHierarchy`, `GetPageContent`, `CreateNewPage` and `UpdatePageContent` with the OneNote 2013 XML schema. The bundled script receives JSON via stdin; supplied note content is never evaluated as PowerShell code. It does not change execution policy. If your organization blocks local scripts or desktop automation, follow its approved process rather than bypassing policy.

## Migrating from version 0.1

- Remove Microsoft client/tenant settings from your configuration if desired; they are ignored.
- `login`/`logout` now explain that sign-in is handled inside OneNote.
- Existing Graph operation records are left alone; desktop writes use `desktop-operations.db`.
- Old Graph token caches are not read. This migration does not revoke Microsoft consent or delete credentials automatically.
- Rebuild and restart Claude so it loads only the new packaged libraries.

References:

- https://learn.microsoft.com/en-us/office/client-developer/onenote/application-interface-onenote
- https://learn.microsoft.com/en-us/office/client-developer/onenote/enumerations-onenote-developer-reference
