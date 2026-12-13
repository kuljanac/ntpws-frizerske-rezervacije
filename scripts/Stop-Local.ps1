. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
Initialize-LocalTools
foreach ($name in @('frontend', 'backend')) {
    foreach ($record in @(Read-LocalProcesses | Where-Object Name -EQ $name)) {
        $process = Get-ManagedProcess $record
        if ($process) { Stop-Process -Id $process.Id }
    }
}
ConvertTo-Json -InputObject @() | Set-Content -Encoding UTF8 -LiteralPath $script:StateFile
& (Join-Path $script:PgBin 'pg_ctl.exe') -D $script:Cluster status *> $null
if ($LASTEXITCODE -eq 0) {
    & (Join-Path $script:PgBin 'pg_ctl.exe') -D $script:Cluster -m fast -w stop
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL nije zaustavljen.' }
}
Write-Host 'Lokalni posluzitelji su zaustavljeni. Podaci su spremljeni.'
