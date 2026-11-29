param(
    [ValidateSet("app-image", "msi", "exe")][string]$Type = "app-image",
    [switch]$SkipTests
)
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
Set-Location $root

$version = (mvn -q -DforceStdout help:evaluate "-Dexpression=project.version").Trim()
if ($LASTEXITCODE -ne 0) { throw "Не удалось прочитать версию из pom.xml" }
$numeric = $version -replace "-.*$", ""
if ($numeric -notmatch '^\d+\.\d+\.\d+$') {
    throw "Версия '$version' не подходит для установщика: нужен вид 1.2.3"
}

$mvnArgs = @("-B", "-q", "-Pdist", "clean", "package")
if ($SkipTests) { $mvnArgs += "-DskipTests" }
mvn @mvnArgs
if ($LASTEXITCODE -ne 0) { throw "Сборка Maven не удалась" }
$jar = Join-Path $root "target\trajectorium-$version-all.jar"
if (-not (Test-Path $jar)) { throw "Не найден $jar" }

$work = Join-Path $env:TEMP "trajectorium-jpackage"
Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path "$work\input", "$work\dest", "$work\tmp" | Out-Null
Copy-Item $jar "$work\input\"

$jdkMajor = ((cmd /c "java -XshowSettings:properties -version 2>&1" | Select-String "java.specification.version") -split "=")[1].Trim()
$modules = (jdeps --ignore-missing-deps --multi-release $jdkMajor --print-module-deps $jar).Trim()
$modules += ",java.desktop,java.logging,java.management,java.naming,java.prefs,java.sql,java.xml,jdk.unsupported,jdk.crypto.ec"

$jpackageArgs = @(
    "--type", $Type,
    "--name", "Trajectorium",
    "--app-version", $numeric,
    "--vendor", "Trajectorium",
    "--description", "Orbit simulator",
    "--input", "$work\input",
    "--main-jar", (Split-Path $jar -Leaf),
    "--main-class", "trajectorium.Launcher",
    "--dest", "$work\dest",
    "--temp", "$work\tmp",
    "--add-modules", $modules,
    "--java-options", "-Dfile.encoding=UTF-8"
)
$icon = Join-Path $root "packaging\trajectorium.ico"
if (Test-Path $icon) {
    Copy-Item $icon "$work\icon.ico"
    $jpackageArgs += @("--icon", "$work\icon.ico")
}
if ($Type -ne "app-image") {
    $jpackageArgs += @("--win-menu", "--win-shortcut", "--win-per-user-install", "--win-dir-chooser",
                       "--win-upgrade-uuid", "e3a1c3b2-6f0b-4e0f-9d3a-5b7c2f1a8d44")
}
jpackage @jpackageArgs
if ($LASTEXITCODE -ne 0) { throw "jpackage завершился с ошибкой" }

New-Item -ItemType Directory -Path "$root\target\dist" -Force | Out-Null
if ($Type -eq "app-image") {
    Compress-Archive -Path "$work\dest\Trajectorium" -DestinationPath "$root\target\dist\Trajectorium-$version-windows.zip" -Force
} else {
    Copy-Item "$work\dest\*" "$root\target\dist\" -Force
}
Write-Host "Готово: $root\target\dist"