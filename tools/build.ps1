param(
    [switch]$SkipApk,
    [switch]$SkipTests,
    [switch]$RunBenchmarks,
    [string]$OutputApk = ""
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $repoRoot

function Require-Command([string]$name, [string]$hint) {
    if (-not (Get-Command $name -ErrorAction SilentlyContinue)) {
        throw "Prasyarat hilang: '$name'. $hint"
    }
}

Write-Host "==> Memeriksa prasyarat..." -ForegroundColor Cyan
Require-Command "node" "Pasang Node.js 20+."
Require-Command "npm.cmd" "Pasang npm bersama Node.js."
Require-Command "cargo" "Pasang Rust melalui rustup."
Require-Command "rustc" "Pasang Rust melalui rustup."
Require-Command "flutter.bat" "Pasang Flutter SDK dan tambahkan bin/ ke PATH."
Require-Command "java" "Pasang JDK 17."

$targets = & rustup target list --installed 2>$null
if ($LASTEXITCODE -eq 0 -and ($targets -notcontains 'aarch64-linux-android')) {
    throw "Target Rust 'aarch64-linux-android' belum terpasang. Jalankan: rustup target add aarch64-linux-android"
}

$androidSdk = $env:ANDROID_HOME
if (-not $androidSdk) { $androidSdk = $env:ANDROID_SDK_ROOT }
if (-not $androidSdk) { $androidSdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
if (-not (Test-Path $androidSdk)) {
    throw "Android SDK tidak ditemukan di '$androidSdk'. Atur ANDROID_HOME atau ANDROID_SDK_ROOT."
}
$env:ANDROID_HOME = $androidSdk

$ndkDir = Get-ChildItem (Join-Path $androidSdk 'ndk') -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -First 1
if (-not $ndkDir) { throw "Android NDK tidak ditemukan di '$androidSdk\ndk'." }
$env:ANDROID_NDK_HOME = $ndkDir.FullName

$buildToolsDir = Get-ChildItem (Join-Path $androidSdk 'build-tools') -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -First 1
if (-not $buildToolsDir) { throw "Android build-tools tidak ditemukan di '$androidSdk\build-tools'." }

# Detect version name from build.gradle
$gradleText = Get-Content (Join-Path $repoRoot 'build.gradle') -Raw
$vName = [regex]::Match($gradleText, "versionName\s+'([^']+)'").Groups[1].Value
$vSuffix = [regex]::Match($gradleText, "versionNameSuffix\s+'([^']+)'").Groups[1].Value
$fullVersion = "$vName$vSuffix"
if (-not $OutputApk) { $OutputApk = "Browtic-$fullVersion.apk" }
Write-Host "    Version: $fullVersion | NDK: $($ndkDir.Name) | Build-Tools: $($buildToolsDir.Name)"

if (-not $SkipTests) {
    Write-Host "==> 1/4 Rust unit tests..." -ForegroundColor Cyan
    & cargo test --locked --manifest-path core/Cargo.toml
    if ($LASTEXITCODE -ne 0) { throw "Rust unit tests gagal." }

    Write-Host "==> 2/4 Flutter analyze & widget tests..." -ForegroundColor Cyan
    Push-Location agent_ui
    try {
        & flutter.bat analyze
        if ($LASTEXITCODE -ne 0) { throw "Flutter analyze gagal." }
        & flutter.bat test
        if ($LASTEXITCODE -ne 0) { throw "Flutter widget tests gagal." }
    } finally {
        Pop-Location
    }

    Write-Host "==> 3/4 Node, DOM, Shared AI & Playwright tests..." -ForegroundColor Cyan
    & npm.cmd test
    if ($LASTEXITCODE -ne 0) { throw "npm test gagal." }
    & npm.cmd run test:target
    if ($LASTEXITCODE -ne 0) { throw "Playwright target tests gagal." }
}

if ($RunBenchmarks) {
    Write-Host "==> Benchmark DOM & Shared AI..." -ForegroundColor Cyan
    & node tools/benchmark.cjs
    if ($LASTEXITCODE -ne 0) { throw "Benchmark gagal." }
}

Write-Host "==> 4/4 Gradle JVM tests & APK build..." -ForegroundColor Cyan
$gradleArgs = @('--no-daemon', '--no-problems-report', '--max-workers=2', '-Pkotlin.compiler.execution.strategy=in-process')
if (Test-Path (Join-Path $env:USERPROFILE '.gradle\caches')) {
    $env:GRADLE_RO_DEP_CACHE = Join-Path $env:USERPROFILE '.gradle\caches'
    $env:GRADLE_USER_HOME = Join-Path $env:TEMP 'browtic-gradle-check'
    $gradleArgs += '--offline'
}
$tasks = if ($SkipApk) { @('testDebugUnitTest') } else { @('testDebugUnitTest', 'assembleDebug') }

$localGradle = Get-Item "$env:USERPROFILE\.gradle\wrapper\dists\gradle-9.7.1-bin\*\gradle-9.7.1\bin\gradle.bat" -ErrorAction SilentlyContinue | Select-Object -First 1
if ($localGradle) {
    & $localGradle.FullName @gradleArgs @tasks
} else {
    & .\gradlew.bat @gradleArgs @tasks
}
if ($LASTEXITCODE -ne 0) { throw "Gradle build gagal." }

if (-not $SkipApk) {
    $builtApk = Join-Path $repoRoot 'build\outputs\apk\debug\Browtic-debug.apk'
    if (-not (Test-Path $builtApk)) { throw "APK output tidak ditemukan: $builtApk" }
    $zipalign = Join-Path $buildToolsDir.FullName 'zipalign.exe'
    $apksigner = Join-Path $buildToolsDir.FullName 'apksigner.bat'

    Write-Host "==> Memverifikasi zipalign & apksigner..." -ForegroundColor Cyan
    & $zipalign -c -v 4 $builtApk | Select-Object -Last 3
    if ($LASTEXITCODE -ne 0) { throw "zipalign gagal." }
    & $apksigner verify --print-certs $builtApk
    if ($LASTEXITCODE -ne 0) { throw "apksigner verify gagal." }

    $destApk = Join-Path $repoRoot $OutputApk
    Copy-Item -Force $builtApk $destApk
    $hash = (Get-FileHash $destApk -Algorithm SHA256).Hash.ToLower()
    $sizeMb = [math]::Round((Get-Item $destApk).Length / 1MB, 2)
    Write-Host "==> SUKSES: $OutputApk ($sizeMb MB)" -ForegroundColor Green
    Write-Host "    SHA-256: $hash" -ForegroundColor Green
}
