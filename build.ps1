param(
    [string]$Minecraft = "$env:APPDATA\.minecraft",
    [string]$JavaHome = $env:JAVA_HOME
)
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
if (!$JavaHome) { throw "Set JAVA_HOME to your JDK 25 directory." }
$game = Join-Path $Minecraft "versions\26.4.1\26.4.1.jar"
$api = Join-Path $Minecraft "mods\fabric-api-0.170.1-26.4.1.jar"
$libs = Join-Path $Minecraft "libraries"
foreach ($path in @($game,$api,$libs)) {
    if (!(Test-Path -LiteralPath $path)) { throw "Missing: $path" }
}
$build = Join-Path $PSScriptRoot ("build\" + [guid]::NewGuid())
$classes = Join-Path $build "classes"
New-Item -ItemType Directory -Path $classes -Force | Out-Null
Push-Location $build
try {
    & "$JavaHome\bin\jar.exe" xf $api META-INF/jars
    if ($LASTEXITCODE) { throw "Could not extract Fabric API" }
} finally { Pop-Location }
$files = @($game) + (Get-ChildItem "$build\META-INF\jars" -Filter "*.jar").FullName
$files += (Get-ChildItem $libs -Recurse -Filter "*.jar" | Where-Object {
    $_.Name -match '^(fabric-loader-0\.20\.1|sponge-mixin-|asm-|datafixerupper-|brigadier-|joml-|guava-|gson-|netty-|slf4j-api-|jspecify-|fastutil-|authlib-|lwjgl-|log4j-|logging-)'
}).FullName
$source = (Get-ChildItem src\main\java -Recurse -Filter "*.java").FullName
& "$JavaHome\bin\javac.exe" --release 25 -proc:none -encoding UTF-8 -cp ($files -join ";") -d $classes @source
if ($LASTEXITCODE) { throw "Compilation failed" }
$version = (Get-Content -Raw -Encoding UTF8 src\main\resources\fabric.mod.json | ConvertFrom-Json).version
$target = "cartobag-$version-mc26.4.1.jar"
& "$JavaHome\bin\jar.exe" cf $target -C $classes . -C src\main\resources .
if ($LASTEXITCODE) { throw "Packaging failed" }
Write-Output $target
