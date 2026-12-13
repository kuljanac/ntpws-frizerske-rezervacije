. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
Initialize-LocalTools
Start-LocalPostgres
# Backend kreira demo racune pri pokretanju, zato se vijesti s autorom ucitavaju nakon prvog pokretanja.
Invoke-LocalSql -Arguments @('-q', '-f', (Join-Path $script:ProjectRoot 'docs/demo_seed.sql')) | Out-Null
Write-Host 'Demo podaci su ucitani. Postojeci zapisi nisu promijenjeni ni duplicirani.'
