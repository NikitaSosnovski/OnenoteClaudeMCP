param([switch]$Replace)
$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$lib = Join-Path $projectRoot 'build\install\OnenoteClaudeMCP\lib'
if (-not (Test-Path -LiteralPath $lib)) { throw 'Build first: .\gradlew.bat installDist' }
$javaPath = (Get-Command java -ErrorAction Stop).Source
$claudeDirectory = Join-Path $env:APPDATA 'Claude'
$configPath = Join-Path $claudeDirectory 'claude_desktop_config.json'
if (Test-Path -LiteralPath $configPath) {
    $config = Get-Content -LiteralPath $configPath -Raw | ConvertFrom-Json
} else { $config = [pscustomobject]@{} }
if ($null -eq $config.mcpServers) { $config | Add-Member -NotePropertyName mcpServers -NotePropertyValue ([pscustomobject]@{}) -Force }
if ($null -ne $config.mcpServers.onenote -and -not $Replace) { throw 'An onenote entry already exists. Inspect it, then rerun with -Replace if appropriate.' }
$entry = [pscustomobject]@{
    command = $javaPath
    args = @('--enable-native-access=ALL-UNNAMED', '-cp', (Join-Path $lib '*'), 'io.github.nikitasosnovski.onenote.MainKt', 'serve-stdio')
}
$config.mcpServers | Add-Member -NotePropertyName onenote -NotePropertyValue $entry -Force
[void][System.IO.Directory]::CreateDirectory($claudeDirectory)
if (Test-Path -LiteralPath $configPath) { Copy-Item -LiteralPath $configPath -Destination ($configPath + '.' + [guid]::NewGuid().ToString('N') + '.bak') }
$json = $config | ConvertTo-Json -Depth 50
[System.IO.File]::WriteAllText($configPath, $json, (New-Object System.Text.UTF8Encoding($false)))
Write-Output "Configured $configPath. Fully quit and restart Claude Desktop."
