# Architecture

Claude Desktop → MCP over stdio → Kotlin services → JSON over stdin/stdout → Windows PowerShell STA process → OneNote COM.

Packages:

- `desktop`: allowlisted COM calls and secure namespace-aware XML parsing.
- `onenote`: direct-child hierarchy listing, page text extraction, pagination and publishing.
- `documents`: sanitized Markdown → HTML → PDF, PDFBox rasterization, OneNote page XML.
- `operations`: SQLite request fingerprints, allocated page IDs and completed results.
- `mcp`: eight official Kotlin SDK tools and protocol lifecycle.

## Desktop bridge

Each operation runs the bundled script in a short-lived STA Windows PowerShell process. Arguments are JSON data on stdin; no request content is interpolated into shell commands. Calls time out after 90 seconds and bound the captured output. PowerShell/COM errors are summarized without exposing full page XML. XML parsing disables DTDs/external entities.

The bridge supports hierarchy reads, page reads, page allocation, content updates and links. A notebook/section creation helper is available only through an explicit CLI command. No delete operation or arbitrary script execution tool is exposed.

## Publishing

1. Validate Markdown and prepare artifacts before any OneNote write.
2. Reserve a request ID and fingerprint in `desktop-operations.db`.
3. Allocate a blank page and immediately persist its ID.
4. Update the new page's title/text, PDF attachment and/or image printouts.
5. Read the page back to compare title, attachment count and image count; compare attachment bytes when the cached file is available.
6. Persist the result. Verified creations delete temporary artifacts; uncertain/unverified operations retain them.

Printouts use one 144-DPI PNG per PDF page, `isPrintOut=true`, page ordering and explicit vertical positioning. The original PDF is separately embedded using `InsertedFile`. This avoids printer drivers, UI automation and PDF-reader dependencies. Images do not form a refreshable native source-document printout association.

No write is automatically retried. A failure between remote page allocation and local recording can still have an unknown page ID; exactly-once semantics are not claimed. Known allocated IDs are included in partial-creation errors. Completed requests return the original result.

## Next improvements

- A recovery command for inspecting and reconciling pending operations.
- Better rich-text/table conversion for ordinary notes and optional math rendering.
- Full-text indexing with explicit notebook scope.
- Optional Windows CI runner with an opt-in OneNote installation; regular CI remains offline and portable.

Microsoft Graph and its authentication dependencies have been removed. This release intentionally targets local Windows desktop use.
