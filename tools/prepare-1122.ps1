param([string]$JarPath='D:\cxdownload\guzhenren蛊真人11.22-宗门家族优化.jar')
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
if((Get-FileHash -LiteralPath $JarPath -Algorithm SHA256).Hash -ne '531B0ED215A4E1D60A44AB299E31A52E9A7A24106EFA090034FB7E870443CF32'){throw 'This adapter targets the supplied 11.22 sect/family JAR only'}
$dir=Join-Path $root 'build/compat-1122'
New-Item -ItemType Directory -Path $dir -Force | Out-Null
Copy-Item -LiteralPath $JarPath -Destination "$dir/guzhenren-1122-outer.jar" -Force
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z=[IO.Compression.ZipFile]::OpenRead($JarPath)
try{[IO.Compression.ZipFileExtensions]::ExtractToFile($z.GetEntry('META-INF/jarjar/guzhenren-0.1-neoforge-1.21.1.jar'),"$dir/guzhenren-1122-inner.jar",$true)}finally{$z.Dispose()}
$jdk=Get-ChildItem "$root/build/tools" -Directory -Filter 'jdk-21*' | Select-Object -First 1
& "$($jdk.FullName)/bin/javap.exe" -p -c -classpath "$dir/guzhenren-1122-inner.jar" net.guzhenren.init.GuzhenrenModEntities | Set-Content "$dir/entities.javap.txt" -Encoding utf8
if($LASTEXITCODE){throw 'Actual 11.22 registry inspection failed'}
'Prepared exact 11.22 dependency; original JAR was not modified.'
