param(
    [switch]$Installer,
    [switch]$SkipTests,
    [switch]$Javadoc
)
$ErrorActionPreference = "Stop"

function Find-Iscc {
    $cmd = Get-Command iscc -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    foreach ($dir in @(${env:ProgramFiles(x86)}, $env:ProgramFiles, "$env:LOCALAPPDATA\Programs")) {
        $candidate = Join-Path $dir "Inno Setup 6\ISCC.exe"
        if (Test-Path $candidate) { return $candidate }
    }
    throw "Не найден ISCC.exe. Установите Inno Setup 6: winget install JRSoftware.InnoSetup"
}

$root = $PSScriptRoot
while ($root -and -not (Test-Path (Join-Path $root "pom.xml"))) { $root = Split-Path $root -Parent }
if (-not $root) { throw "Не найден pom.xml: запускайте скрипт из папки проекта" }
Set-Location $root

[xml]$pom = Get-Content (Join-Path $root "pom.xml") -Encoding UTF8
$version = "$($pom.project.version)".Trim()
if (-not $version) { $version = "$($pom.project.parent.version)".Trim() }
$numeric = $version -replace "-.*$", ""
if ($numeric -notmatch '^\d+\.\d+\.\d+$') {
    throw "Версия '$version' в pom.xml не подходит: нужен вид 1.2.3"
}
Write-Host "Версия: $version"

$mvnArgs = @("-B", "-q", "-Pdist", "clean", "package")
if ($SkipTests) { $mvnArgs += "-DskipTests" }
mvn @mvnArgs
if ($LASTEXITCODE -ne 0) { throw "Сборка Maven не удалась" }
$jar = Join-Path $root "target\trajectorium-$version-all.jar"
if (-not (Test-Path $jar)) { throw "Не найден $jar" }

$work = Join-Path $env:TEMP "trajectorium-jpackage"
Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path "$work\input", "$work\dest", "$work\tmp", "$work\out" | Out-Null
Copy-Item $jar "$work\input\"

$jdkMajor = ((cmd /c "java -XshowSettings:properties -version 2>&1" | Select-String "java.specification.version") -split "=")[1].Trim()
$modules = (jdeps --ignore-missing-deps --multi-release $jdkMajor --print-module-deps $jar).Trim()
$modules += ",java.desktop,java.logging,java.management,java.naming,java.prefs,java.sql,java.xml,jdk.unsupported,jdk.crypto.ec"

$icon = Join-Path $root "packaging\trajectorium.ico"
$jpackageArgs = @(
    "--type", "app-image",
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
if (Test-Path $icon) {
    Copy-Item $icon "$work\icon.ico"
    $jpackageArgs += @("--icon", "$work\icon.ico")
}
jpackage @jpackageArgs
if ($LASTEXITCODE -ne 0) { throw "jpackage завершился с ошибкой" }

if ($Installer) {
    $iscc = Find-Iscc
    Copy-Item (Join-Path $root "packaging\trajectorium.iss") "$work\trajectorium.iss"
    $issArgs = @("/Q", "/DAppVersion=$numeric", "/DSourceDir=$work\dest\Trajectorium", "/DOutputDir=$work\out")
    if (Test-Path $icon) { $issArgs += "/DIconFile=$work\icon.ico" }
    $license = Join-Path $root "LICENSE"
    if (Test-Path $license) {
        Copy-Item $license "$work\LICENSE"
        $issArgs += "/DLicenseFile=$work\LICENSE"
    }
    & $iscc @issArgs "$work\trajectorium.iss"
    if ($LASTEXITCODE -ne 0) { throw "ISCC завершился с ошибкой" }
}

$dist = Join-Path $root "target\dist"
Remove-Item $dist -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $dist | Out-Null
Compress-Archive -Path "$work\dest\Trajectorium" -DestinationPath "$dist\Trajectorium-$version-windows.zip" -Force
Copy-Item $jar $dist
if ($Installer) { Copy-Item "$work\out\*.exe" $dist }

if ($Javadoc) {
    mvn -B -q javadoc:javadoc
    if ($LASTEXITCODE -ne 0) { throw "Не удалось собрать документацию API" }
    $api = (Get-ChildItem (Join-Path $root "target") -Recurse -Directory -Filter apidocs | Select-Object -First 1).FullName
    Compress-Archive -Path "$api\*" -DestinationPath "$dist\Trajectorium-$version-javadoc.zip" -Force
}

Get-ChildItem $dist -File | Where-Object { $_.Name -ne "SHA256SUMS.txt" } | ForEach-Object {
    "{0}  {1}" -f (Get-FileHash $_.FullName -Algorithm SHA256).Hash.ToLower(), $_.Name
} | Set-Content (Join-Path $dist "SHA256SUMS.txt") -Encoding ascii

Write-Host "Готово: $dist"
Get-ChildItem $dist | Format-Table Name, @{ n = "МБ"; e = { [math]::Round($_.Length / 1MB, 1) } }