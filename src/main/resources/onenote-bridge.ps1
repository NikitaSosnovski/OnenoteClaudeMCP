# JSON-only stdin/stdout bridge. Caller data is never evaluated as PowerShell code.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Console]::InputEncoding = New-Object System.Text.UTF8Encoding($false)
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)
$oneNote = $null
try {
    $request = [Console]::In.ReadToEnd() | ConvertFrom-Json
    $oneNote = New-Object -ComObject OneNote.Application
    $value = ''
    switch ($request.action) {
        'hierarchy' { $oneNote.GetHierarchy([string]$request.id, [int]$request.scope, [ref]$value, 2) }
        'page' { $oneNote.GetPageContent([string]$request.id, [ref]$value, 0, 2) }
        'create' { $oneNote.CreateNewPage([string]$request.id, [ref]$value, 1) } # npsBlankPageWithTitle
        'update' { $oneNote.UpdatePageContent([string]$request.xml, [DateTime]::FromOADate(0), 2, $false) }
        'link' { $oneNote.GetHyperlinkToObject([string]$request.id, '', [ref]$value) }
        # CLI-only action; never exposed as an MCP tool.
        'testNotebook' {
            $notebookId = ''
            $oneNote.OpenHierarchy([string]$request.path, '', [ref]$notebookId, 1) # cftNotebook
            $oneNote.OpenHierarchy('MCP Tests.one', $notebookId, [ref]$value, 3) # cftSection
        }
        default { throw 'Unsupported desktop action.' }
    }
    [Console]::Out.WriteLine((@{ ok = $true; value = $value } | ConvertTo-Json -Compress -Depth 5))
} catch {
    $exception = $_.Exception
    while ($null -ne $exception.InnerException) { $exception = $exception.InnerException }
    [Console]::Out.WriteLine((@{ ok = $false; code = ('0x{0:X8}' -f $exception.HResult); message = 'OneNote desktop operation failed. Open OneNote, unlock the target section, and check its availability.' } | ConvertTo-Json -Compress))
    exit 1
} finally {
    if ($null -ne $oneNote) { [void][System.Runtime.InteropServices.Marshal]::ReleaseComObject($oneNote) }
}
