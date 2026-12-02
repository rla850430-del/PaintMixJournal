param(
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$BuildToolsVersion = "36.0.0"
)
$ErrorActionPreference = "Stop"
if (!$Sdk) { $Sdk = Join-Path $env:LOCALAPPDATA "Android\Sdk" }
if (!$JavaHome) { $JavaHome = "C:\Program Files\Android\Android Studio\jbr" }
$tools = Join-Path $Sdk "build-tools\$BuildToolsVersion"
$platform = Join-Path $Sdk "platforms\android-34\android.jar"
$javac = Join-Path $JavaHome "bin\javac.exe"
$keytool = Join-Path $JavaHome "bin\keytool.exe"
$aapt = Join-Path $tools "aapt2.exe"
$d8 = Join-Path $tools "d8.bat"
$zipalign = Join-Path $tools "zipalign.exe"
$signer = Join-Path $tools "apksigner.bat"
foreach ($required in @($platform,$javac,$keytool,$aapt,$d8,$zipalign,$signer)) {
    if (!(Test-Path -LiteralPath $required)) { throw "Required build file not found: $required" }
}
$env:JAVA_HOME = $JavaHome
function Invoke-BuildTool([string]$Executable, [string[]]$Arguments) {
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Build step failed: $Executable ($LASTEXITCODE)" }
}
$build = Join-Path $PSScriptRoot ("build-" + [guid]::NewGuid().ToString("N"))
$classes = Join-Path $build "classes"
$dex = Join-Path $build "dex"
New-Item -ItemType Directory -Path $classes,$dex -Force | Out-Null
$base = Join-Path $build "base.apk"
$aligned = Join-Path $build "aligned.apk"
$keystore = Join-Path $PSScriptRoot "paintmix-dev.p12"
$apk = Join-Path $PSScriptRoot "PaintMixJournal.apk"
Invoke-BuildTool $javac @("-encoding","UTF-8","-source","8","-target","8","-classpath",$platform,"-d",$classes,(Join-Path $PSScriptRoot "src\MainActivity.java"))
$classFiles = @(Get-ChildItem -LiteralPath $classes -Filter "*.class" -File -Recurse | ForEach-Object FullName)
Invoke-BuildTool $d8 (@("--min-api","26","--lib",$platform,"--output",$dex) + $classFiles)
Invoke-BuildTool $aapt @("compile","--dir",(Join-Path $PSScriptRoot "res"),"-o",(Join-Path $build "resources.zip"))
Invoke-BuildTool $aapt @("link","-o",$base,"-I",$platform,"--manifest",(Join-Path $PSScriptRoot "AndroidManifest.xml"),"-A",(Join-Path $PSScriptRoot "assets"),"--version-code","6","--version-name","1.5",(Join-Path $build "resources.zip"))
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::Open($base, [IO.Compression.ZipArchiveMode]::Update)
try {
    [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,(Join-Path $dex "classes.dex"),"classes.dex")
} finally { $archive.Dispose() }
Invoke-BuildTool $zipalign @("-f","4",$base,$aligned)
if (!(Test-Path -LiteralPath $keystore)) {
    Invoke-BuildTool $keytool @("-genkeypair","-keystore",$keystore,"-storetype","PKCS12","-storepass","android","-alias","paintmix","-keyalg","RSA","-keysize","2048","-validity","3650","-dname","CN=Paint Mix Journal Local")
}
Invoke-BuildTool $signer @("sign","--ks",$keystore,"--ks-pass","pass:android","--out",$apk,$aligned)
Invoke-BuildTool $signer @("verify",$apk)
Write-Output $apk
