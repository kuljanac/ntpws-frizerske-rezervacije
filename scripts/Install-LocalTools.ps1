# Preuzima prijenosne alate u %LOCALAPPDATA%\SalonRezervacije\tools: PostgreSQL 17 (s pgAdminom), Javu 17,
# Maven 3.9.11, Node.js 24 i PowerShell 7, uz provjeru kontrolnog zbroja svake arhive.
# Već preuzete alate preskače. Poziva ga Setup-Local.ps1, pa ga nije potrebno pokretati zasebno.
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
New-Item -ItemType Directory -Force $script:ToolsRoot | Out-Null
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

function Install-Archive([string] $Name, [string] $Url, [string] $ExpectedHash, [string] $Algorithm = 'SHA256',
                         [string] $Destination = $script:ToolsRoot) {
    $archive = Join-Path $script:ToolsRoot ($Name + '.zip')
    Invoke-WebRequest -UseBasicParsing -Uri $Url -OutFile $archive
    if ((Get-FileHash -LiteralPath $archive -Algorithm $Algorithm).Hash -ne $ExpectedHash) {
        throw "Neispravan kontrolni zbroj za $Name."
    }
    New-Item -ItemType Directory -Force $Destination | Out-Null
    & tar.exe -xf $archive -C $Destination
    if ($LASTEXITCODE -ne 0) { throw "Raspakiravanje nije uspjelo za $Name." }
}

if (!(Test-Path (Join-Path $script:ToolsRoot 'pgsql/bin/psql.exe'))) {
    $url = 'https://get.enterprisedb.com/postgresql/postgresql-17.12-2-windows-x64-binaries.zip'
    $hash = [regex]::Match([string](Invoke-WebRequest -UseBasicParsing ($url + '.sha256')).Content,
        '[a-fA-F0-9]{64}').Value
    Install-Archive 'postgresql' $url $hash
}

if (!(Get-ChildItem -Path (Join-Path $script:ToolsRoot 'jdk-17*/bin/javac.exe') -ErrorAction SilentlyContinue)) {
    $jdk = (Invoke-RestMethod 'https://api.adoptium.net/v3/assets/latest/17/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse')[0].binary.package
    Install-Archive 'java17' $jdk.link $jdk.checksum
}

if (!(Test-Path (Join-Path $script:ToolsRoot 'apache-maven-3.9.11/bin/mvn.cmd'))) {
    $url = 'https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.11/apache-maven-3.9.11-bin.zip'
    $hash = [regex]::Match([string](Invoke-WebRequest -UseBasicParsing ($url + '.sha512')).Content,
        '[a-fA-F0-9]{128}').Value
    Install-Archive 'maven' $url $hash 'SHA512'
}

if (!(Test-Path (Join-Path $script:ToolsRoot 'node-v24.22.3-win-x64/node.exe'))) {
    $url = 'https://nodejs.org/dist/v24.22.3/'
    $hashes = [string](Invoke-WebRequest -UseBasicParsing ($url + 'SHASUMS256.txt')).Content
    $hash = [regex]::Match($hashes, '(?m)^([a-fA-F0-9]{64})\s+node-v24\.22\.3-win-x64\.zip\s*$').Groups[1].Value
    Install-Archive 'node' ($url + 'node-v24.22.3-win-x64.zip') $hash
}
if (!(Test-Path (Join-Path $script:ToolsRoot 'powershell/pwsh.exe'))) {
    $release = Invoke-RestMethod 'https://api.github.com/repos/PowerShell/PowerShell/releases/tags/v7.7.0'
    $package = $release.assets | Where-Object name -EQ 'PowerShell-7.7.0-win-x64.zip'
    $hash = $package.digest -replace '^sha256:', ''
    Install-Archive 'powershell' $package.browser_download_url $hash 'SHA256' (Join-Path $script:ToolsRoot 'powershell')
}
Initialize-LocalTools
Write-Host "Alati su pripremljeni u $script:ToolsRoot."
