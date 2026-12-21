# Сборка lista-binaries.zip из частей (Windows PowerShell)
# Использование: powershell -ExecutionPolicy Bypass -File assemble.ps1
$ErrorActionPreference = "Stop"
Set-Location -Path $PSScriptRoot

$parts = Get-ChildItem -Filter "lista-binaries.zip.part-*" | Sort-Object Name
if ($parts.Count -eq 0) {
    Write-Error "Не найдены части lista-binaries.zip.part-*"
    exit 1
}

Write-Host "Собираю из $($parts.Count) частей..."
$out = "lista-binaries.zip"
if (Test-Path $out) { Remove-Item $out }
foreach ($p in $parts) {
    $fs = [System.IO.File]::OpenRead($p.FullName)
    $os = [System.IO.File]::Open($out, [System.IO.FileMode]::Append)
    $fs.CopyTo($os)
    $os.Close(); $fs.Close()
}

# Проверка SHA-256
$sumsFile = Join-Path $PSScriptRoot "SHA256SUMS"
if (Test-Path $sumsFile) {
    $expected = (Get-Content $sumsFile | Where-Object { $_ -match '\slista-binaries\.zip$' }) -split '\s+' | Select-Object -First 1
    $actual = (Get-FileHash -Algorithm SHA256 -Path $out).Hash.ToLower()
    if ($actual -eq $expected.ToLower()) {
        Write-Host "OK: SHA-256 совпадает ($actual)"
    } else {
        Write-Error "SHA-256 не совпадает! ожидался $expected, получен $actual"
        exit 1
    }
}

Write-Host "Распаковываю в .\binaries ..."
Expand-Archive -Path $out -DestinationPath . -Force
Write-Host "Готово."
Get-ChildItem binaries | Format-Table Name, Length
