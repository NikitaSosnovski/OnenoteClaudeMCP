# Microsoft account setup

This application uses Microsoft Graph v1.0 and delegated permissions. A user signs in; no client secret or app-only credentials are used.

1. Open Microsoft Entra admin center and create an **App registration**.
2. Choose supported account types to match your OneNote account. For personal and organizational use, choose organizational directories plus personal Microsoft accounts. A school/work tenant may restrict registration or consent; ask its administrator if blocked.
3. Record the **Application (client) ID**.
4. Under Authentication, add a **Mobile and desktop applications** platform with `http://localhost` as a redirect URI. This is the system-browser loopback redirect used by MSAL4J.
5. Under API permissions, add Microsoft Graph **delegated** `Notes.Read` and `Notes.Create`. Obtain user/admin consent as required by your organization.
6. Put the client ID in `config.local.properties` or `MICROSOFT_CLIENT_ID`. Set the tenant to `consumers` for personal-only registration, your tenant UUID for single-tenant registration, or `common` for a suitable multi-account registration.
7. Build with `gradlew.bat installDist`, stop any running MCP server, and run the packaged application's `login` command from the repository root.
8. Complete Microsoft sign-in in your browser. The command prints the signed-in account, never a token.

Do not add a client secret. The original connection-guide example using only a client ID and secret is not sufficient for OneNote's delegated access.

`status` reports local cache presence only; it is not an online validity check. The first Graph call verifies actual access. If silent renewal fails, stop Claude's server and run `login` again. Only one signed-in account is retained; signing in replaces cached accounts.

## Live acceptance checks

Use a dedicated test section:

1. List notebooks, sections and pages.
2. Read a known page containing headings, a table and a link.
3. Create a short ordinary note.
4. Create a two-page PDF using `attachment`, then `printout`, then `both` with distinct request IDs.
5. Open each page in OneNote. Download/open the attachment and count printout pages.
6. Repeat a completed tool call with identical input and request ID; check it returns the original page.

These checks intentionally create pages. No live test is run automatically by Gradle or CI.

References:

- https://learn.microsoft.com/en-us/graph/api/resources/onenote-api-overview
- https://learn.microsoft.com/en-us/graph/api/section-post-pages
- https://learn.microsoft.com/en-us/entra/msal/java/getting-started/acquiring-tokens
- https://learn.microsoft.com/en-us/graph/onenote-images-files
