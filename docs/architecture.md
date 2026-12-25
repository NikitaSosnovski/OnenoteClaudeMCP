# Architecture and next milestones

The application has one Gradle module with boundaries enforced through packages:

- `config`: environment/properties settings.
- `auth`: MSAL4J delegated sign-in and DPAPI-backed token persistence.
- `graph`: authenticated HTTP, bounded read retries and validated continuation URLs.
- `onenote`: page reading and publishing orchestration.
- `documents`: sanitized Markdown, HTML/PDF rendering and multipart encoding.
- `operations`: durable request reservation and completed-result storage.
- `mcp`: official Kotlin SDK tool definitions and stdio transport.

## Read flow

Claude tool → NoteReader → GraphClient → Microsoft Graph → HTML-to-text conversion → bounded MCP response.

Image/attachment contents are not read. Note content is labeled as untrusted source material. Page-title search filters one metadata batch at a time, so a zero-match batch is not necessarily the end of search.

## Write flow

Claude content → validate and render → reserve request ID → Graph POST → record result → return page links.

For PDF creation, the Presentation HTML references the PDF binary part using `object` for attachment and `img data-render-src` for printout. The complete multipart body is measured before sending. The service does not fetch arbitrary assets, URLs or local files from model-supplied content.

Only read operations retry throttling/service-unavailable responses. A write may succeed remotely despite a local timeout, so pending reservations block subsequent attempts. This does not claim exactly-once delivery. Automatic reconciliation and administrative recovery tooling remain future work. Completed requests can be replayed while the local operation database exists.

## Next milestones

1. Complete real-account acceptance tests, particularly the same-part PDF attachment/printout combination and long-PDF behavior.
2. Add page-content verification after publishing and a recoverable status/reconciliation command.
3. Extend the real-process stdio integration test with successful Graph mocks and broader PDF visual regression samples.
4. Improve typography, optional embedded font distribution, and mathematical notation if needed.
5. Add full-text search with explicit indexing/refresh scope.
6. Add remote Streamable HTTP transport with separate Claude-to-server authorization and server-side Microsoft delegated sign-in.

No remote endpoint is exposed by this release. The CLI does not require an Anthropic API key. Existing Claude Projects are a client-side workflow to verify, not a separate server API.
