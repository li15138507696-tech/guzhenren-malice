$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
Add-Type -AssemblyName System.IO.Compression.FileSystem
$version=((Get-Content "$root/version.properties") -split '=',2)[1].Trim()
$jar=Get-Item "$root/build/libs/guzhenren_malice-$version-mc1122.jar"
$hash=(Get-FileHash -LiteralPath $jar.FullName).Hash
$serverHash=(Get-FileHash -LiteralPath "$root/build/runtime-1122-test/mods/$($jar.Name)").Hash
$clientHash=(Get-FileHash -LiteralPath "$root/build/runtime-1122-client/mods/$($jar.Name)").Hash
if($hash -ne $serverHash -or $hash -ne $clientHash){throw 'Release/server/client JAR mismatch'}
foreach($name in @('boss','permissions','realms','damage-drops','direct-drops','loot-sources','rewards','main')){
    $log=Get-Item "$root/build/compat-1122/$name-final.log"
    if($log.LastWriteTimeUtc -lt $jar.LastWriteTimeUtc -or [IO.File]::ReadAllText($log.FullName) -notmatch 'SUMMARY PASS'){throw "Stale/missing verification: $name"}
}
$dest="$root/build/delivery/hundred-$version-mc1122-$(Get-Date -Format 'yyyyMMdd-HHmmss')"
if(Test-Path $dest){throw 'Delivery destination already exists'}
New-Item -ItemType Directory -Path "$dest/source","$dest/evidence" -Force | Out-Null
Copy-Item -LiteralPath $jar.FullName -Destination $dest
foreach($name in @('src','tools','tests','docs','version.properties','README.md')){Copy-Item -LiteralPath "$root/$name" -Destination "$dest/source" -Recurse}
foreach($name in @('1.8.0-11.22适配.md','1.8.0-验证记录.md')){Copy-Item -LiteralPath "$root/docs/$name" -Destination $dest}
foreach($file in Get-ChildItem "$root/build/compat-1122" -File){
    if($file.Extension -in @('.log','.json','.txt','.toml','.png')){Copy-Item -LiteralPath $file.FullName -Destination "$dest/evidence"}
}
[ordered]@{version=$version;variant='1122';jar=$jar.Name;sha256=$hash;serverSha256=$serverHash;clientSha256=$clientHash;nativeOuterSha256='531B0ED215A4E1D60A44AB299E31A52E9A7A24106EFA090034FB7E870443CF32';nativeInnerSha256='005FE6FC4F89C8ECC9F51BC805D4868112B9472750F1E381067EE6ACC5714E72';verifiedAt=(Get-Date).ToString('o')} | ConvertTo-Json | Set-Content "$dest/release-manifest.json" -Encoding utf8
[IO.Compression.ZipFile]::CreateFromDirectory("$dest/source","$dest/hundred-$version-source.zip")
[IO.Compression.ZipFile]::CreateFromDirectory($dest,"$dest.zip")
$z=[IO.Compression.ZipFile]::OpenRead("$dest.zip")
try{foreach($n in @($jar.Name,"hundred-$version-source.zip",'release-manifest.json','1.8.0-验证记录.md','evidence/main-final.log')){if(!$z.GetEntry($n)){throw "Archive missing $n"}}}finally{$z.Dispose()}
Get-FileHash -LiteralPath $jar.FullName,"$dest.zip" -Algorithm SHA256 | Format-List
"Delivery: $dest.zip"
