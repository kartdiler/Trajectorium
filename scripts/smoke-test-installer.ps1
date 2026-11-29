param([Parameter(Mandatory)][string]$Setup)
$ErrorActionPreference = "Stop"

$work = Join-Path ([IO.Path]::GetTempPath()) "trajectorium-smoke"
Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $work | Out-Null
$dir = Join-Path $work "app"
$csv = Join-Path $work "result.csv"
$exe = Join-Path $dir "Trajectorium.exe"

$p = Start-Process $Setup -Wait -PassThru -ArgumentList @(
    "/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/DIR=`"$dir`"", "/LOG=`"$work\setup.log`"")
if ($p.ExitCode -ne 0) { throw "Установщик вернул код $($p.ExitCode), журнал: $work\setup.log" }
if (-not (Test-Path $exe)) { throw "После установки нет файла $exe" }

$p = Start-Process $exe -Wait -PassThru -ArgumentList @(
    "--headless", "--scene=preset:binary-star", "--steps=10", "--format=csv", "--out=`"$csv`"")
if ($p.ExitCode -ne 0) { throw "Программа вернула код $($p.ExitCode)" }
if (-not (Test-Path $csv)) { throw "Результат не создан: $csv" }
$lines = @(Get-Content $csv).Count
if ($lines -ne 4) { throw "В результате $lines строк, ожидалось 4 (заголовок и три тела)" }

Start-Process (Join-Path $dir "unins000.exe") -Wait -ArgumentList @("/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART")
for ($i = 0; $i -lt 30 -and (Test-Path $exe); $i++) { Start-Sleep -Seconds 1 }
if (Test-Path $exe) { throw "После удаления остался файл $exe" }

Write-Host "Проверка установщика пройдена"