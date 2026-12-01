$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$jdk=Get-ChildItem "$root\build\tools" -Directory -Filter 'jdk-21*' | Select-Object -First 1
$cp=(Get-Content "$root\build\classpath.txt" -Raw).Trim()+";$root\build\hundred-classes"
$out="$root\build\testmod-classes"
New-Item -ItemType Directory -Path $out -Force | Out-Null
$sources=@(Get-ChildItem "$root\src\testmod\java" -Recurse -Filter '*.java' | Select-Object -ExpandProperty FullName)
& "$($jdk.FullName)\bin\javac.exe" -encoding UTF-8 --release 21 -proc:none -cp $cp -d $out @sources
if($LASTEXITCODE){throw 'Testmod compile failed'}
New-Item -ItemType Directory -Path "$out\META-INF" -Force | Out-Null
@'
modLoader="javafml"
loaderVersion="[4,)"
license="All Rights Reserved"
[[mods]]
modId="hundred_runtime_tests"
version="1.0.0"
displayName="Hundred isolated runtime checks"
[[dependencies.hundred_runtime_tests]]
modId="guzhenren_malice"
type="required"
versionRange="[1.4.2,)"
ordering="AFTER"
side="BOTH"
[[mixins]]
config="hundred-runtime-tests.mixins.json"
'@ | Set-Content "$out\META-INF\neoforge.mods.toml" -Encoding utf8
@'
{"required":true,"minVersion":"0.8","package":"net.guzhenren.malice.test.mixin","compatibilityLevel":"JAVA_21","mixins":["TraceRemovalMixin"],"injectors":{"defaultRequire":1}}
'@ | Set-Content "$out\hundred-runtime-tests.mixins.json" -Encoding utf8
# NeoForge's TOML/JSON readers reject a UTF-8 BOM; PS 5.1 Set-Content -Encoding utf8 adds one.
foreach($meta in "$out\META-INF\neoforge.mods.toml","$out\hundred-runtime-tests.mixins.json"){
  [IO.File]::WriteAllText($meta,[IO.File]::ReadAllText($meta),(New-Object Text.UTF8Encoding($false)))
}
# Offline checks share a package with production classes for package-private access.
# Keep them in testmod-classes for standalone JVM runs, never in the separate NeoForge module.
& "$($jdk.FullName)\bin\jar.exe" --create --file "$root\build\runtime-test\mods\hundred-runtime-tests.jar" `
  -C $out META-INF -C $out hundred-runtime-tests.mixins.json -C $out net/guzhenren/malice/test
if($LASTEXITCODE){throw 'Testmod package failed'}
