# Obavezni testni scenariji iz uputa (tocka 13) nad pokrenutom aplikacijom i stvarnom bazom.
# Ispisuje tablicu s ocekivanim i dobivenim rezultatom; izlazni kod je 1 ako neki scenarij ne prode.
# Pokreće se naredbom .\salon.cmd scenariji dok aplikacija radi; stvara testne zapise s nasumičnim sufiksom.
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
Initialize-LocalTools
$settings = Get-LocalSettings
$base = 'http://localhost:' + $settings.FrontendPort
$api = $base + '/api'
Wait-LocalHttp ($api + '/services')
$script:Results = @()

function Send-Api {
    param([string] $Method = 'GET', [string] $Path, $Body, $Session, [string] $Basic, [switch] $Csrf)
    $headers = @{ 'X-Requested-With' = 'XMLHttpRequest' }
    if ($Basic) { $headers.Authorization = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($Basic)) }
    if ($Csrf -and $Session) {
        $token = $Session.Cookies.GetCookies($base) | Where-Object Name -EQ 'XSRF-TOKEN' | Select-Object -First 1
        if ($token) { $headers['X-XSRF-TOKEN'] = $token.Value }
    }
    $arguments = @{ Uri = $api + $Path; Method = $Method; Headers = $headers; SkipHttpErrorCheck = $true; UseBasicParsing = $true }
    if ($Session) { $arguments.WebSession = $Session }
    if ($null -ne $Body) {
        $arguments.ContentType = 'application/json; charset=utf-8'
        $arguments.Body = [Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 5 -Compress))
    }
    $response = Invoke-WebRequest @arguments
    $json = $null
    if ($response.Content -and $response.Headers['Content-Type'] -match 'json') { $json = $response.Content | ConvertFrom-Json }
    [pscustomobject]@{ Status = [int]$response.StatusCode; Json = $json }
}

function New-BrowserSession {
    # Prvi GET postavlja XSRF-TOKEN kolacic, kao u pregledniku.
    $session = [Microsoft.PowerShell.Commands.WebRequestSession]::new()
    Send-Api -Path '/auth/csrf' -Session $session | Out-Null
    $session
}

function Connect-Account([string] $Email, [string] $Password) {
    $session = New-BrowserSession
    $result = Send-Api -Method POST -Path '/auth/login' -Session $session -Csrf -Body @{ email = $Email; password = $Password }
    if ($result.Status -ne 200) { throw "Prijava $Email nije uspjela (HTTP $($result.Status))." }
    $session
}

function Add-Result([string] $Scenario, [string] $Expected, [string] $Actual, [bool] $Passed) {
    $script:Results += [pscustomobject]@{ Scenario = $Scenario; Expected = $Expected; Actual = $Actual; Passed = $Passed }
}

function Test-Status([string] $Scenario, [int] $Expected, $Result, [string] $Note = '') {
    $actual = "HTTP $($Result.Status)"
    if ($Result.Json.message) { $actual += ' - ' + $Result.Json.message }
    if ($Note) { $actual += ' ' + $Note }
    Add-Result $Scenario "HTTP $Expected" $actual ($Result.Status -eq $Expected)
}

$admin = $settings.AdminEmail + ':' + (Get-PlainPassword $settings.AdminPassword)
$editorEmail = $settings.EditorEmail
$editorPassword = Get-PlainPassword $settings.EditorPassword
$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 8)

# 1-3. Registracija
$email = "test-$suffix@example.test"
Test-Status 'Registracija s valjanim podacima' 201 (Send-Api -Method POST -Path '/auth/register' -Body @{ email = $email; password = 'testna-lozinka-123' })
Test-Status 'Registracija s nevaljanim e-mailom' 400 (Send-Api -Method POST -Path '/auth/register' -Body @{ email = 'nije-email'; password = 'testna-lozinka-123' })
Test-Status 'Registracija s prekratkom lozinkom' 400 (Send-Api -Method POST -Path '/auth/register' -Body @{ email = "x$email"; password = 'kratka' })
Test-Status 'Registracija postojece e-mail adrese' 409 (Send-Api -Method POST -Path '/auth/register' -Body @{ email = $email.ToUpper(); password = 'testna-lozinka-123' })

# 4. Prijava
$customer = New-BrowserSession
Test-Status 'Prijava s pogresnom lozinkom' 401 (Send-Api -Method POST -Path '/auth/login' -Session $customer -Csrf -Body @{ email = $email; password = 'pogresna-lozinka' })
Test-Status 'Prijava bez CSRF tokena' 403 (Send-Api -Method POST -Path '/auth/login' -Session ([Microsoft.PowerShell.Commands.WebRequestSession]::new()) -Body @{ email = $email; password = 'testna-lozinka-123' })
$login = Send-Api -Method POST -Path '/auth/login' -Session $customer -Csrf -Body @{ email = $email; password = 'testna-lozinka-123' }
Test-Status 'Prijava s ispravnom lozinkom' 200 $login "(uloga $($login.Json.role))"

# 5. Administracija bez prijave
Test-Status 'Pristup administraciji bez prijave' 401 (Send-Api -Path '/admin/users')

# 6. Korisnik pokusava promijeniti vlastitu ulogu
$me = Send-Api -Method PUT -Path '/auth/me' -Session $customer -Csrf -Body @{ displayName = 'Test Korisnik'; role = 'ADMIN' }
Add-Result 'Korisnik salje role=ADMIN u vlastitom profilu' 'uloga ostaje CUSTOMER' "HTTP $($me.Status), uloga $($me.Json.role)" ($me.Status -eq 200 -and $me.Json.role -eq 'CUSTOMER')
Test-Status 'Korisnik mijenja ulogu kroz admin API' 403 (Send-Api -Method PUT -Path "/admin/users/$($login.Json.id)/role" -Session $customer -Csrf -Body @{ role = 'ADMIN' })
Test-Status 'API zahtjev bez potrebnih ovlasti (korisnik dodaje kategoriju)' 403 (Send-Api -Method POST -Path '/cms/categories' -Session $customer -Csrf -Body @{ name = "Kategorija $suffix" })

# 7. Zivotni ciklus vijesti (administrator preko HTTP Basic, kao vanjski API klijent)
$categories = (Send-Api -Path '/cms/categories' -Basic $admin).Json
$article = @{ categoryId = $categories[0].id; title = "Testna vijest $suffix"; summary = 'Sazetak testne vijesti'; body = 'Tekst'; bodyHtml = '<p>Tekst <script>alert(1)</script><strong>vijesti</strong></p>' }
$created = Send-Api -Method POST -Path '/cms/articles' -Basic $admin -Body $article
Test-Status 'Stvaranje vijesti (nacrt)' 201 $created
$id = $created.Json.id
Test-Status 'Javni dohvat neobjavljene vijesti' 404 (Send-Api -Path "/news/$id")
$article.title = "Uredena vijest $suffix"
Test-Status 'Uredivanje vijesti' 204 (Send-Api -Method PUT -Path "/cms/articles/$id" -Basic $admin -Body $article)
Test-Status 'Objavljivanje vijesti' 204 (Send-Api -Method PUT -Path "/cms/articles/$id/publication" -Basic $admin -Body @{ published = $true })
$public = Send-Api -Path "/news/$id"
Add-Result 'Javni dohvat objavljene vijesti, HTML sanitiziran' 'HTTP 200, bez <script>' "HTTP $($public.Status), bodyHtml: $($public.Json.bodyHtml)" ($public.Status -eq 200 -and $public.Json.bodyHtml -notmatch 'script')
Test-Status 'Povlacenje vijesti iz javnog prikaza' 204 (Send-Api -Method PUT -Path "/cms/articles/$id/publication" -Basic $admin -Body @{ published = $false })
Test-Status 'Javni dohvat povucene vijesti' 404 (Send-Api -Path "/news/$id")

# 8. Urednik i tuda vijest
$editor = Connect-Account $editorEmail $editorPassword
Test-Status 'Urednik mijenja tudu vijest' 404 (Send-Api -Method PUT -Path "/cms/articles/$id" -Session $editor -Csrf -Body $article) '(tudi zapis se ne otkriva)'
Test-Status 'Urednik pokusava objaviti vijest' 403 (Send-Api -Method PUT -Path "/cms/articles/$id/publication" -Session $editor -Csrf -Body @{ published = $true })
Test-Status 'Brisanje vijesti' 204 (Send-Api -Method DELETE -Path "/cms/articles/$id" -Basic $admin)

# 9. Pretrazivanje bez rezultata i nepostojeci zapis
$search = Send-Api -Path "/news?q=nepostojeci-pojam-$suffix"
Add-Result 'Pretrazivanje bez pronadenih rezultata' 'HTTP 200, 0 vijesti' "HTTP $($search.Status), $($search.Json.items.Count) vijesti" ($search.Status -eq 200 -and $search.Json.items.Count -eq 0)
Test-Status 'Dohvat nepostojeceg zapisa' 404 (Send-Api -Path '/news/999999999')
Test-Status 'Brisanje kategorije koja sadrzi vijesti' 409 (Send-Api -Method DELETE -Path "/cms/categories/$($categories[0].id)" -Basic $admin)

# 10. Nevaljan API zahtjev
Test-Status 'API zahtjev s nevaljanim podacima (rezervacija bez polja)' 400 (Send-Api -Method POST -Path '/bookings' -Body @{ employeeId = 'abc'; customerName = '' })
Test-Status 'Paginacija izvan dopustenog raspona' 400 (Send-Api -Path '/news?size=500')

# 11. Prijenos nedopustene datoteke
$temp = Join-Path ([IO.Path]::GetTempPath()) "salon-$suffix.png"
Set-Content -LiteralPath $temp -Value '<?php echo "nije slika"; ?>' -Encoding ASCII
$draft = Send-Api -Method POST -Path '/cms/articles' -Basic $admin -Body @{ categoryId = $categories[0].id; title = "Slika $suffix"; summary = 'S'; body = 'T' }
try {
    $upload = Invoke-WebRequest -UseBasicParsing -SkipHttpErrorCheck -Method Put -Uri "$api/cms/articles/$($draft.Json.id)/image" -Headers @{
        Authorization = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($admin)) } -Form @{
        file = Get-Item -LiteralPath $temp; altText = 'Opis' }
    Add-Result 'Prijenos nedopustene datoteke (PHP kod s nastavkom .png)' 'HTTP 415' "HTTP $([int]$upload.StatusCode) - $((($upload.Content | ConvertFrom-Json).message))" ([int]$upload.StatusCode -eq 415)
} finally {
    Remove-Item -LiteralPath $temp -ErrorAction SilentlyContinue
    Send-Api -Method DELETE -Path "/cms/articles/$($draft.Json.id)" -Basic $admin | Out-Null
}

# 12. Deaktivacija prekida otvorenu sesiju, odjava zavrsava sesiju
Test-Status 'Deaktivacija racuna (administrator)' 200 (Send-Api -Method PUT -Path "/admin/users/$($login.Json.id)/active" -Basic $admin -Body @{ active = $false })
Test-Status 'Vec otvorena sesija deaktiviranog korisnika' 401 (Send-Api -Path '/auth/me' -Session $customer)
Test-Status 'Prijava deaktiviranog korisnika' 403 (Send-Api -Method POST -Path '/auth/login' -Session (New-BrowserSession) -Csrf -Body @{ email = $email; password = 'testna-lozinka-123' })
Test-Status 'Odjava urednika' 204 (Send-Api -Method POST -Path '/auth/logout' -Session $editor -Csrf)
Test-Status 'Zahtjev nakon odjave' 401 (Send-Api -Path '/cms/articles' -Session $editor)

$script:Results | ForEach-Object {
    $mark = if ($_.Passed) { 'DA' } else { 'NE' }
    '| {0} | {1} | {2} | {3} |' -f $_.Scenario, $_.Expected, $_.Actual, $mark
}
$failed = @($script:Results | Where-Object { -not $_.Passed }).Count
Write-Host ''
Write-Host "Scenarija: $($script:Results.Count), neuspjelih: $failed"
if ($failed -gt 0) { exit 1 }
