$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$jdk=Get-ChildItem "$root\build\tools" -Directory -Filter 'jdk-21*' | Select-Object -First 1
$cp=(Get-Content "$root\build\classpath.txt" -Raw).Trim()+";$root\build\hundred-classes"
$out="$root\build\testclient-classes"
New-Item -ItemType Directory -Path "$out\META-INF" -Force | Out-Null
$sources=@(Get-ChildItem "$root\src\testclient\java" -Recurse -Filter '*.java' | Select-Object -ExpandProperty FullName)
& "$($jdk.FullName)\bin\javac.exe" -encoding UTF-8 --release 21 -proc:none -cp $cp -d $out @sources
if($LASTEXITCODE){throw 'Client testmod compile failed'}
@'
modLoader="javafml"
loaderVersion="[4,)"
license="All Rights Reserved"
[[mods]]
modId="hundred_client_tests"
version="1.0.0"
displayName="Hundred isolated client smoke"
'@ | Set-Content "$out\META-INF\neoforge.mods.toml" -Encoding utf8
New-Item -ItemType Directory -Path "$root\build\runtime-client\mods" -Force | Out-Null
& "$($jdk.FullName)\bin\jar.exe" --create --file "$root\build\runtime-client\mods\hundred-client-tests.jar" -C $out .
if($LASTEXITCODE){throw 'Client testmod package failed'}
