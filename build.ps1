param(
    [string]$ForgeJar = 'F:\hmcl启动器\.minecraft\libraries\net\minecraftforge\forge\1.7.10-10.13.4.1614-1.7.10\forge-1.7.10-10.13.4.1614-1.7.10.jar',
    [string]$Log4jApi = 'F:\hmcl启动器\.minecraft\libraries\org\apache\logging\log4j\log4j-api\2.0-beta9\log4j-api-2.0-beta9.jar',
    [string]$Log4jCore = 'F:\hmcl启动器\.minecraft\libraries\org\apache\logging\log4j\log4j-core\2.0-beta9\log4j-core-2.0-beta9.jar',
    [string]$JdkHome = 'F:\java\java_17LTS'
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root
$jna = Join-Path $root 'lib\jna-5.15.0.jar'
foreach ($p in @($ForgeJar, $Log4jApi, $Log4jCore, $jna)) {
    if (-not (Test-Path -LiteralPath $p)) { throw "Missing build dependency: $p" }
}
$javac = Join-Path $JdkHome 'bin\javac.exe'
$jar = Join-Path $JdkHome 'bin\jar.exe'
$build = Join-Path $root 'build'
if (Test-Path -LiteralPath $build) { Remove-Item -LiteralPath $build -Recurse -Force }
$classes = Join-Path $build 'classes'
$stage = Join-Path $build 'stage'
New-Item -ItemType Directory -Force -Path $classes, $stage | Out-Null

$src = Get-ChildItem -LiteralPath (Join-Path $root 'src') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$cp = ($ForgeJar, $Log4jApi, $Log4jCore, $jna) -join ';'
& $javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -cp $cp -d $classes @src
if ($LASTEXITCODE -ne 0) { throw "javac failed ($LASTEXITCODE)" }

# stage our classes + mcmod.info
Copy-Item -Path (Join-Path $classes '*') -Destination $stage -Recurse -Force -ErrorAction Stop
Copy-Item -LiteralPath (Join-Path $root 'src\mcmod.info') -Destination (Join-Path $stage 'mcmod.info') -Force
Copy-Item -LiteralPath (Join-Path $root 'LICENSE') -Destination (Join-Path $stage 'LICENSE-GTNH-IME-FIX.txt') -Force

# extract only JNA classes + licenses + native libraries into the staged jar
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead($jna)
try {
    foreach ($e in $zip.Entries) {
        $n = $e.FullName
        if ($n.EndsWith('/')) { continue }
        if ($n -eq 'META-INF/MANIFEST.MF') { continue }
        if ($n -like 'META-INF/versions/*') { continue }
        if ($n -like 'META-INF/maven/*') { continue }
        if (-not ($n.StartsWith('com/sun/jna/') -or $n -in @('META-INF/LICENSE','META-INF/AL2.0','META-INF/LGPL2.1'))) { continue }
        $target = Join-Path $stage $n
        $dir = Split-Path -Parent $target
        if (-not (Test-Path -LiteralPath $dir)) { New-Item -ItemType Directory -Force -Path $dir | Out-Null }
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($e, $target, $true)
    }
} finally { $zip.Dispose() }

$manifest = Join-Path $build 'MANIFEST.MF'
@(
 'Manifest-Version: 1.0',
 'Implementation-Title: GTNH IME Fix',
 'Implementation-Version: 1.1.1',
 'Implementation-Vendor: heom_yyds',
 '' ) | Set-Content -LiteralPath $manifest -Encoding ASCII

$outDir = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$out = Join-Path $outDir 'gtnh-ime-fix-1.1.1.jar'
if (Test-Path -LiteralPath $out) { Remove-Item -LiteralPath $out -Force }
& $jar cfm $out $manifest -C $stage .
if ($LASTEXITCODE -ne 0) { throw "jar failed ($LASTEXITCODE)" }
$fi = Get-Item -LiteralPath $out
"Built: $($fi.FullName)  $($fi.Length) bytes  sha256=$((Get-FileHash -Algorithm SHA256 -LiteralPath $out).Hash)"
