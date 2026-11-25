param([string]$JarPath='D:\daima\mcmod\蛊真人本体\guzhenrn蛊真人模组本体10.4.jar')
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
if((Get-FileHash -LiteralPath $JarPath -Algorithm SHA256).Hash -ne '2C6A1481BB1116AD85BB62DF56298FDADE3E2987AD7BD44604079439DAEBE9D2'){throw 'This adapter targets the supplied 10.4 JAR only'}
$dir=Join-Path $root 'build/compat-104'
New-Item -ItemType Directory -Path $dir -Force | Out-Null
Copy-Item -LiteralPath $JarPath -Destination "$dir/guzhenren-104-outer.jar" -Force
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z=[IO.Compression.ZipFile]::OpenRead($JarPath)
try{[IO.Compression.ZipFileExtensions]::ExtractToFile($z.GetEntry('META-INF/jarjar/guzhenren-0.1-neoforge-1.21.1.jar'),"$dir/guzhenren-104-inner.jar",$true)}finally{$z.Dispose()}
if((Get-FileHash -LiteralPath "$dir/guzhenren-104-inner.jar" -Algorithm SHA256).Hash -ne 'B6D314D3810B8BC5FCFDBC4F588DB8721F0EFDFC14D27A0A06D88143A01FE2BC'){throw 'Unexpected embedded 10.4 inner JAR'}
$jdk=Get-ChildItem "$root/build/tools" -Directory -Filter 'jdk-21*' | Select-Object -First 1
& "$($jdk.FullName)/bin/javap.exe" -p -c -classpath "$dir/guzhenren-104-inner.jar" net.guzhenren.init.GuzhenrenModEntities | Set-Content "$dir/entities.javap.txt" -Encoding utf8
if($LASTEXITCODE){throw 'Actual 10.4 registry inspection failed'}
'Prepared exact 10.4 dependency; original JAR was not modified.'
