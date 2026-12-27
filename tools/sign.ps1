# Signing is a local operation. The key is never given to the CI runner.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$InputApk,
    [Parameter(Mandatory)][string]$OutputApk,
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$Signer = "$env:ANDROID_HOME\build-tools\37.0.0\lib\apksigner.jar",
    [switch]$CreateKey
)
$ErrorActionPreference = "Stop"
if (-not $IsWindows) { throw "Use PowerShell 7 for Windows." }
$vault = Join-Path (Split-Path $PSScriptRoot -Parent) ".signing"
$key = Join-Path $vault "cilan.p12"
$auth = Join-Path $vault "password.dpapi"
$java = Join-Path $JavaHome "bin\java.exe"
$keytool = Join-Path $JavaHome "bin\keytool.exe"
foreach ($file in @($InputApk,$Signer,$java,$keytool)) {
    if (-not (Test-Path -LiteralPath $file -PathType Leaf)) { throw "Missing file $file" }
}
if (Test-Path -LiteralPath $OutputApk) { throw "Choose a new output name." }
try {
    if ($CreateKey) {
        if ((Test-Path -LiteralPath $key) -or (Test-Path -LiteralPath $auth)) { throw "Signing data already exists." }
        New-Item -ItemType Directory -Path $vault -Force | Out-Null
        $env:CILAN_STORE_PASS = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
        ConvertTo-SecureString $env:CILAN_STORE_PASS -AsPlainText -Force |
            ConvertFrom-SecureString | Set-Content -LiteralPath $auth
        & $keytool -genkeypair -alias cilan -keyalg RSA -keysize 3072 -validity 11000 -storetype PKCS12 -keystore $key -storepass:env CILAN_STORE_PASS -dname "CN=Cilan Android"
        if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
    } else {
        $saved = Get-Content -LiteralPath $auth | ConvertTo-SecureString
        $env:CILAN_STORE_PASS = [Net.NetworkCredential]::new("",$saved).Password
    }
    & $java --enable-native-access=ALL-UNNAMED -jar $Signer sign --ks $key --ks-key-alias cilan --ks-pass env:CILAN_STORE_PASS --out $OutputApk $InputApk
    if ($LASTEXITCODE -ne 0) { throw "Signing failed" }
    & $java --enable-native-access=ALL-UNNAMED -jar $Signer verify --verbose --print-certs $OutputApk
    if ($LASTEXITCODE -ne 0) { throw "Signature verification failed" }
    Get-FileHash -Algorithm SHA256 -LiteralPath $OutputApk
} finally {
    [Environment]::SetEnvironmentVariable("CILAN_STORE_PASS",$null,"Process")
}
