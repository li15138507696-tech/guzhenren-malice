param([string]$JarPath,[ValidateSet('1122','sect')][string]$Variant='1122')
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$outerHash=if($Variant -eq 'sect'){
    if(!$JarPath){$JarPath='D:\daima\mcmod\蛊真人本体\大爱仙尊-（宗门更新）.jar'}
    '191B4821A9516A43C98D4A6EE26C03E5B0342CAA390CF8CE51FA64C5AB6A3266'
}else{
    if(!$JarPath){$JarPath='D:\cxdownload\guzhenren蛊真人11.22-宗门家族优化.jar'}
    '531B0ED215A4E1D60A44AB299E31A52E9A7A24106EFA090034FB7E870443CF32'
}
if((Get-FileHash -LiteralPath $JarPath -Algorithm SHA256).Hash -ne $outerHash){throw "Unexpected base JAR for $Variant"}
$dir=Join-Path $root "build/compat-$Variant"
New-Item -ItemType Directory -Path $dir -Force | Out-Null
Copy-Item -LiteralPath $JarPath -Destination "$dir/guzhenren-$Variant-outer.jar" -Force
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z=[IO.Compression.ZipFile]::OpenRead($JarPath)
try{[IO.Compression.ZipFileExtensions]::ExtractToFile($z.GetEntry('META-INF/jarjar/guzhenren-0.1-neoforge-1.21.1.jar'),"$dir/guzhenren-$Variant-inner.jar",$true)}finally{$z.Dispose()}
$jdk=Get-ChildItem "$root/build/tools" -Directory -Filter 'jdk-21*' | Select-Object -First 1
& "$($jdk.FullName)/bin/javap.exe" -p -c -classpath "$dir/guzhenren-$Variant-inner.jar" net.guzhenren.init.GuzhenrenModEntities | Set-Content "$dir/entities.javap.txt" -Encoding utf8
if($LASTEXITCODE){throw "Registry inspection failed for $Variant"}
"Prepared $Variant dependency in $dir"
