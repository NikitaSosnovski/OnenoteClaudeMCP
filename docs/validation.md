# Version 0.2.0 validation

The local desktop backend was exercised against a real Windows OneNote installation through the packaged application's MCP stdio interface, using a separate local test notebook.

Passed:

- MCP initialization, discovery of all eight tools, structured validation errors and clean stdout.
- Notebook and section discovery; section-group listing.
- Ordinary note creation, read-back, Unicode, links, native tables and title search.
- PDF attachment-only creation: the PDF stored by OneNote matched the generated PDF bytes.
- Printout-only creation: all three PDF pages were stored as images marked as printouts.
- Combined mode: one PDF attachment and all three printout images, with correct title and object counts.
- Exact RGB pixel comparison of all three stored printout images against rendering the stored PDF at 144 DPI.
- Repeating a completed request returned the original result without another page.
- Inspection of a OneNote-exported PDF confirmed the attachment icon and printout layout. OneNote repaginates its continuous canvas when exporting; exported page count need not equal the attached PDF's page count.
- Claude configuration helper preserved unrelated settings, made backups, rejected accidental replacement and supported explicit replacement.

The offline Gradle suite covers hierarchy filtering/pagination, XML parsing, content extraction, native-table conversion, all PDF modes, write recovery state, PDF generation and a real-process stdio exchange. It does not require or modify OneNote.

An early live test exposed that HTML tables embedded directly inside `one:T` are rejected by OneNote even though the surrounding XML validates. Tables now use native OneNote `Table`/`Row`/`Cell` structures, with regression coverage. The failed diagnostic page was moved to the isolated test notebook's recycle bin.

Limits: no exhaustive test of every possible notebook, protected section, font, formatting combination, document size, synchronization state, or future OneNote version is claimed. Claude's own UI must load the configured server after restart; the MCP protocol and OneNote operations were tested independently of the Claude chat UI.
