# Otvara interaktivnu psql konzolu baze salon (.\salon.cmd baza), ili baze salon_test uz -Database salon_test.
# Pokreće PostgreSQL ako ne radi. Izlaz iz konzole: \q
param([ValidateSet('salon', 'salon_test')] [string] $Database = 'salon')
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
Initialize-LocalTools
Start-LocalPostgres
Invoke-LocalSql -Database $Database -Arguments @('--pset', 'pager=off')
