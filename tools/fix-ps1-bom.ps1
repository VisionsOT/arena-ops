#requires -Version 5.1
<#
  Convert .ps1 files to UTF-8 WITH BOM.
  Why: Windows PowerShell 5.1 reads .ps1 as ANSI/GBK unless a BOM is present.
       UTF-8 without BOM makes Chinese strings garbled and can even break quoting
       (parser errors like "Unexpected token '}'").
  Usage:
       powershell -ExecutionPolicy Bypass -File tools\fix-ps1-bom.ps1
  This script itself is ASCII-only on purpose, so it runs even without a BOM.
#>
param([string]$Root = '')

$ErrorActionPreference = 'Stop'
if (-not $Root) { $Root = Split-Path -Parent $PSScriptRoot }

$utf8Bom = New-Object System.Text.UTF8Encoding($true)
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
$changed = 0

Get-ChildItem -Path $Root -Recurse -Filter *.ps1 -File | ForEach-Object {
    $bytes = [System.IO.File]::ReadAllBytes($_.FullName)
    $hasBom = ($bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF)
    if ($hasBom) {
        Write-Host ("  [OK]   " + $_.FullName)
        return
    }
    # Decode as UTF-8 (file was written by tooling as UTF-8 without BOM)
    $text = $utf8NoBom.GetString($bytes)
    [System.IO.File]::WriteAllText($_.FullName, $text, $utf8Bom)
    Write-Host ("  [FIX]  " + $_.FullName)
    $script:changed++
}

Write-Host ""
Write-Host ("Done. fixed=" + $changed)
