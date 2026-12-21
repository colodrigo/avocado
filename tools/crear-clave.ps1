# Creates the key that signs the public versions of Avocado. Run it once, in a terminal:
#   powershell -ExecutionPolicy Bypass -File tools\crear-clave.ps1
# It asks for a password twice. Nobody else sees it: it stays in keystore.properties, on this PC only (not on GitHub).
# Keep a copy of the key file AND the password somewhere safe (a USB stick, your cloud): if either is lost,
# no update of the app can ever be installed over the old one.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$props = Join-Path $root 'keystore.properties'
$jks = Join-Path $HOME 'avocado-firma.jks'
if (Test-Path $props) { Write-Host "Ya hay una clave: $props. No la piso."; exit 1 }
if (Test-Path $jks) { Write-Host "Ya existe $jks. No la piso."; exit 1 }
$keytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\keytool.exe' } else { 'keytool' }
if (-not (Get-Command $keytool -ErrorAction SilentlyContinue)) { Write-Host 'No encuentro keytool: instala un JDK o pon JAVA_HOME.'; exit 1 }

function Read-Plain($text) {
    $s = Read-Host $text -AsSecureString
    [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))
}
$a = Read-Plain 'Contraseña de la clave (6 caracteres o más)'
$b = Read-Plain 'Repítela'
if ($a -ne $b) { Write-Host 'No coinciden. No se ha creado nada.'; exit 1 }
if ($a.Length -lt 6) { Write-Host 'Muy corta: al menos 6 caracteres.'; exit 1 }

& $keytool -genkeypair -v -keystore $jks -storetype PKCS12 -alias avocado -keyalg RSA -keysize 4096 -validity 10000 `
    -dname 'CN=Avocado' -storepass $a -keypass $a | Out-Null
if ($LASTEXITCODE -ne 0) { Write-Host 'keytool ha fallado.'; exit 1 }

$p = $a -replace '\\', '\\'  # a backslash is written twice in a .properties file
$path = $jks -replace '\\', '/'
@"
storeFile=$path
storePassword=$p
keyAlias=avocado
keyPassword=$p
"@ | Set-Content -Encoding ascii $props

Write-Host ''
Write-Host "Clave creada: $jks"
Write-Host 'Guarda ahora una copia de ese archivo y de la contraseña en otro sitio.'
& $keytool -list -v -keystore $jks -storepass $a | Select-String 'SHA256:'
