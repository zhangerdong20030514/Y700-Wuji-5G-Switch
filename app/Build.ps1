param(
    [Parameter(Mandatory=$true)][string]$BuildTools,
    [Parameter(Mandatory=$true)][string]$AndroidJar,
    [Parameter(Mandatory=$true)][string]$Ecj,
    [string]$OutDir=(Join-Path $PSScriptRoot '..\build'),
    [string]$Signing=(Join-Path $PSScriptRoot '..\signing')
)
$ErrorActionPreference='Stop'
function Assert-Success { if ($LASTEXITCODE -ne 0) { throw "Command failed $LASTEXITCODE" } }
$BuildTools = (Resolve-Path -LiteralPath $BuildTools).Path
$AndroidJar = (Resolve-Path -LiteralPath $AndroidJar).Path
$Ecj = (Resolve-Path -LiteralPath $Ecj).Path
$OutDir = [IO.Path]::GetFullPath($OutDir)
$Signing = [IO.Path]::GetFullPath($Signing)
$Source = $PSScriptRoot
New-Item -ItemType Directory -Force -Path $OutDir, $Signing | Out-Null
if (!(Test-Path -LiteralPath "$Signing\y700.p12")) {
    [IO.File]::WriteAllText("$Signing\pass.txt",([Guid]::NewGuid().ToString('N')+[Guid]::NewGuid().ToString('N')))
    keytool -genkeypair -keystore "$Signing\y700.p12" -storetype PKCS12 -storepass:file "$Signing\pass.txt" -alias nrswitch -keyalg RSA -keysize 3072 -sigalg SHA256withRSA -validity 10000 -dname 'CN=Y700 Local NR Switch,OU=Personal'
    Assert-Success
}
$job=Join-Path $OutDir ([Guid]::NewGuid().ToString('N').Substring(0,8))
New-Item -ItemType Directory -Path $job,"$job\gen","$job\classes" | Out-Null
Push-Location $job
try {
    & "$BuildTools\aapt2.exe" compile --dir "$Source\res" -o res.zip
    Assert-Success
    & "$BuildTools\aapt2.exe" link -o basic.apk -I $AndroidJar -A "$Source\assets" --manifest "$Source\AndroidManifest.xml" --java gen --min-sdk-version 34 --target-sdk-version 36 res.zip
    Assert-Success
    $srcs=(Get-ChildItem -File -Recurse "$Source\src", "$job\gen","$Source\stubs" -Filter '*.java').FullName
    $libs=(Get-ChildItem -File "$Source\libs" -Filter '*.jar').FullName
    if($libs.Count -ne 4){throw 'Shizuku libraries missing'}
    $cp=$libs -join ';'
    java -jar $Ecj -source 1.8 -target 1.8 -encoding UTF-8 -warn:-deprecation -classpath $cp -bootclasspath "$AndroidJar;$BuildTools\core-lambda-stubs.jar" -d classes $srcs
    Assert-Success
    $classes=(Get-ChildItem -File -Recurse "$job\classes\local" -Filter '*.class').FullName
    java -cp "$BuildTools\lib\d8.jar" com.android.tools.r8.D8 --release --min-api 34 --lib $AndroidJar --output . $classes $libs
    Assert-Success
    Add-Type -AssemblyName System.IO.Compression
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip=[IO.Compression.ZipFile]::Open("$job\basic.apk",[IO.Compression.ZipArchiveMode]::Update)
    try {
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,"$job\classes.dex",'classes.dex',[IO.Compression.CompressionLevel]::NoCompression) | Out-Null
    } finally { $zip.Dispose() }
    & "$BuildTools\zipalign.exe" -f -p 4 basic.apk aligned.apk
    Assert-Success
    java -jar "$BuildTools\lib\apksigner.jar" sign --ks "$Signing\y700.p12" --ks-pass "file:$Signing\pass.txt" --ks-key-alias nrswitch --v4-signing-enabled false --out Y700-5G.apk aligned.apk
    Assert-Success
    java -jar "$BuildTools\lib\apksigner.jar" verify --verbose Y700-5G.apk
    Assert-Success
    Copy-Item -LiteralPath "$job\Y700-5G.apk" -Destination "$OutDir\Y700-5G.apk" -Force
    Get-FileHash -LiteralPath "$OutDir\Y700-5G.apk" -Algorithm SHA256
} finally {Pop-Location}
