$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$source=Join-Path $root 'build\runtime-259-test\hundred-xuanxizi-140-validation'
if(!(Test-Path -LiteralPath "$source\level.dat")){throw 'Project-owned test world missing'}
$name='permission-single-'+(Get-Date -Format 'yyyyMMdd-HHmmss')
$base=[IO.Path]::GetFullPath((Join-Path $root 'build\runtime-permission-client\saves'))
$target=[IO.Path]::GetFullPath((Join-Path $base $name))
if(!$target.StartsWith($base+[IO.Path]::DirectorySeparatorChar)){throw 'Invalid test-world destination'}
New-Item -ItemType Directory -Path $target -Force | Out-Null
Get-ChildItem -LiteralPath $source | ForEach-Object {Copy-Item -LiteralPath $_.FullName -Destination $target -Recurse}
$jdk=Get-ChildItem "$root\build\tools" -Directory -Filter 'jdk-21*' | Select-Object -First 1
$cp=(Get-Content "$root\build\classpath.txt" -Raw).Trim()
New-Item -ItemType Directory -Path "$root\build\permission-tool" -Force | Out-Null
& "$($jdk.FullName)\bin\javac.exe" -encoding UTF-8 --release 21 -cp $cp -d "$root\build\permission-tool" "$root\tools\PermissionWorld.java"
if($LASTEXITCODE){throw 'Test-world tool compile failed'}
& "$($jdk.FullName)\bin\java.exe" -cp "$cp;$root\build\permission-tool" PermissionWorld "$target\level.dat"
if($LASTEXITCODE){throw 'Test-world preparation failed'}
$name | Set-Content -LiteralPath "$root\build\permission-audit\single-world-name.txt" -Encoding ascii
"Copied only project-owned test world to $target"
