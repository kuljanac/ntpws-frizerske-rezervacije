# Otvara pgAdmin iz lokalnih alata (.\salon.cmd pgadmin) s vlastitom mapom postavki i, ako ga još nema,
# dodaje server "Atelje (lokalno)" ograničen na bazu salon. Lozinku baze kopira u međuspremnik.
# Pokreće PostgreSQL ako ne radi.
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
Initialize-LocalTools
$settings = Get-LocalSettings
Start-LocalPostgres

$pgAdmin = Join-Path $script:ToolsRoot 'pgsql/pgAdmin 4'
$runtime = Join-Path $pgAdmin 'runtime/pgAdmin4.exe'
$python = Join-Path $pgAdmin 'python/python.exe'
$name = 'Atelje (lokalno)'
if (!(Test-Path -LiteralPath $runtime)) { throw 'pgAdmin nije pronadjen u lokalnim alatima. Pokrenite .\salon.cmd pripremi.' }

# Vlastita mapa postavki: projektni pgAdmin ne dira postavke pgAdmina instaliranog na racunalu.
$userAppData = $env:APPDATA
$env:APPDATA = Join-Path $script:LocalRoot 'pgadmin'
try {
    New-Item -ItemType Directory -Force $env:APPDATA | Out-Null
    $current = Join-Path $env:APPDATA 'servers-current.json'
    $servers = Join-Path $env:APPDATA 'servers.json'
    function Test-ServerKnown {
        if (Test-Path -LiteralPath $current) { Remove-Item -LiteralPath $current }
        & $python setup.py dump-servers $current | Out-Null
        (Test-Path -LiteralPath $current) -and
            @((Get-Content -Raw -LiteralPath $current | ConvertFrom-Json).Servers.PSObject.Properties.Value.Name) -contains $name
    }
    Push-Location (Join-Path $pgAdmin 'web')
    try {
        # load-servers ne radi nista dok pgAdmin nema vlastitu bazu postavki.
        if (!(Test-Path -LiteralPath (Join-Path $env:APPDATA 'pgAdmin/pgadmin4.db'))) { & $python setup.py setup-db *> $null }
        if (!(Test-ServerKnown)) {
            ConvertTo-Json -Depth 5 -InputObject @{ Servers = @{ '1' = [ordered]@{
                Name = $name
                Group = 'Servers'
                Host = '127.0.0.1'
                Port = $settings.DatabasePort
                MaintenanceDB = 'salon'
                Username = $settings.DatabaseUser
                DBRestrictionType = 'databases'
                DBRestriction = 'salon'
                ConnectionParameters = @{ sslmode = 'prefer'; connect_timeout = 10 }
            } } } | Set-Content -Encoding UTF8 -LiteralPath $servers
            & $python setup.py load-servers $servers | Out-Null
            if (!(Test-ServerKnown)) { throw 'Server baze nije dodan u pgAdmin.' }
        }
    } finally {
        Pop-Location
    }
    # Drugi primjerak ne moze dijeliti mapu predmemorije s prvim i samo ispisuje pogreske, pa se ne pokrece.
    $fullRuntime = [IO.Path]::GetFullPath($runtime)
    $open = @(Get-Process -Name pgAdmin4 -ErrorAction SilentlyContinue | Where-Object { $_.Path -eq $fullRuntime }).Count -gt 0
    if (!$open) {
        New-Item -ItemType Directory -Force $script:LogRoot | Out-Null
        # Ispis pgAdmina ide u log, a ne u prozor iz kojeg je pokrenut.
        Start-Process -FilePath $runtime -RedirectStandardOutput (Join-Path $script:LogRoot 'pgadmin.log') `
            -RedirectStandardError (Join-Path $script:LogRoot 'pgadmin.err')
    }
} finally {
    $env:APPDATA = $userAppData
}

Set-Clipboard -Value (Get-PlainPassword $settings.DatabasePassword)
if ($open) { Write-Host "pgAdmin je vec otvoren: server '$name', baza salon, korisnik $($settings.DatabaseUser)." }
else { Write-Host "pgAdmin se otvara: server '$name', baza salon, korisnik $($settings.DatabaseUser)." }
Write-Host 'Lozinka baze je kopirana u medjuspremnik. Zalijepite je kod prvog spajanja (po zelji oznacite Save password).'
