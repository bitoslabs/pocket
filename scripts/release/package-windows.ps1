# Build and package PocketZap for Windows (x86_64 .zip).
param(
    [string]$Version = "",
    [string]$OutDir = ""
)

$ErrorActionPreference = "Stop"

$RootDir = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
if ([string]::IsNullOrWhiteSpace($Version)) {
    $VersionFile = Join-Path $RootDir "VERSION"
    if (Test-Path $VersionFile) {
        $Version = (Get-Content $VersionFile -Raw).Trim()
    } else {
        $Version = "1.0.0"
    }
}
if ([string]::IsNullOrWhiteSpace($OutDir)) {
    $OutDir = Join-Path $RootDir "dist\windows"
}

# Ensure bindgen/whisper-rs can locate libclang.dll on GitHub Actions Windows runners
if (-not $env:LIBCLANG_PATH) {
    $llvmBin = "C:\Program Files\LLVM\bin"
    if (Test-Path $llvmBin) {
        $env:LIBCLANG_PATH = $llvmBin
    }
}

Write-Host "==> Building PocketZap Windows desktop binary (release)..."
$env:CARGO_TARGET_DIR = Join-Path $RootDir ".desktop-target"
$env:POCKETZAP_VERSION = $Version
& cargo build --release --manifest-path (Join-Path $RootDir "apps\windows\Cargo.toml")
if ($LASTEXITCODE -ne 0) {
    throw "cargo build failed with exit code $LASTEXITCODE"
}

$BinPath = Join-Path $env:CARGO_TARGET_DIR "release\pocketzap-windows.exe"
if (-not (Test-Path $BinPath)) {
    throw "Missing built binary at $BinPath"
}

$BundleName = "PocketZap-$Version-windows-x86_64"
$StageDir = Join-Path $OutDir $BundleName
if (Test-Path $StageDir) {
    Remove-Item -Recurse -Force $StageDir
}
New-Item -ItemType Directory -Force -Path $StageDir | Out-Null

Copy-Item $BinPath (Join-Path $StageDir "PocketZap.exe")

@"
PocketZap $Version (Windows x86_64)
===================================

Run PocketZap.exe to start the desktop application.
Data is stored locally under %LOCALAPPDATA%\PocketZap\pocketzap.db.
"@ | Set-Content -Encoding UTF8 (Join-Path $StageDir "README.txt")

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$ZipPath = Join-Path $OutDir "$BundleName.zip"
if (Test-Path $ZipPath) {
    Remove-Item -Force $ZipPath
}

Write-Host "==> Creating ZIP archive: $ZipPath"
Compress-Archive -Path "$StageDir\*" -DestinationPath $ZipPath -CompressionLevel Optimal
Remove-Item -Recurse -Force $StageDir

Write-Host "==> Windows artifact ready:"
Get-Item $ZipPath | Format-Table Name, Length
