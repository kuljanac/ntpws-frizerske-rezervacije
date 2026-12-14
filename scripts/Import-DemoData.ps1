# Ponovno učitava demo podatke iz docs/demo_seed.sql u bazu salon (.\salon.cmd demo).
# Postojeće zapise ne mijenja ni ne duplicira.
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
Initialize-LocalTools
Start-LocalPostgres
# Backend kreira demo racune pri pokretanju, zato se vijesti s autorom ucitavaju nakon prvog pokretanja.
Invoke-LocalSql -Arguments @('-q', '-f', (Join-Path $script:ProjectRoot 'docs/demo_seed.sql')) | Out-Null
Write-Host 'Demo podaci su ucitani. Postojeci zapisi nisu promijenjeni ni duplicirani.'
