param([ValidateSet('salon', 'salon_test')] [string] $Database = 'salon')
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
Initialize-LocalTools
Start-LocalPostgres
Invoke-LocalSql -Database $Database -Arguments @('--pset', 'pager=off')
