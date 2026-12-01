param([ValidateSet('98','104','1122','sect')][string]$Variant='104')
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$root=Split-Path -Parent $PSScriptRoot
$version=((Get-Content -LiteralPath "$root\version.properties" | Where-Object {$_ -match '^version='}) -split '=',2)[1].Trim()
$nativeLabel=if($Variant -eq 'sect'){'宗门更新'}elseif($Variant -eq '1122'){'11.22'}elseif($Variant -eq '104'){'10.4'}else{'9.8'}
$base=Join-Path $root "build\libs\蛊界100天-$version-$nativeLabel.jar"
$path=Join-Path $root "build\libs\蛊界100天-$version-$nativeLabel-整合.jar"
if(!(Test-Path -LiteralPath $base)){throw "Build the normal $Variant jar first: $base"}

# L2Hostility 3.0.18 required dependencies. l2library and l2hostility carry their
# own nested JarJar metadata for l2core/l2damagetracker/etc.; do not flatten those here.
$deps=@(
    @{Path=(Join-Path $root 'build\inputs\[莱特兰-恶意] l2hostility-3.0.18.jar'); Name='l2hostility-3.0.18.jar'; Group='dev.xkmc.l2hostility'; Artifact='l2hostility'; Version='3.0.18'; Range='[3.0.18,)'; Hash='8821952B49C5E9B1980B4D7CCECBCFA8E957204D39AC62D8D40DFF34FAAAF780'},
    @{Path=(Join-Path $root 'build\inputs\l2library-3.0.10.jar'); Name='l2library-3.0.10.jar'; Group='dev.xkmc.l2library'; Artifact='l2library'; Version='3.0.10'; Range='[3.0.3,)'; Hash='A3A50E982A600741989B0BB78E063C10F73E5C558FE3311A1D99F9F301346FF8'},
    @{Path=(Join-Path $root 'build\runtime-1122-test\mods\[莱特兰-扩充] l2complements-3.1.3.jar'); Name='l2complements-3.1.3.jar'; Group='dev.xkmc.l2complements'; Artifact='l2complements'; Version='3.1.3'; Range='[3.1.2,)'; Hash='94E34372F6C0EE1D36FD18EEDA5F2C6676800D32D63AA250C194472C7196B8A7'},
    @{Path=(Join-Path $root 'build\runtime-1122-test\mods\curios-neoforge-9.5.1+1.21.1.jar'); Name='curios-neoforge-9.5.1+1.21.1.jar'; Group='top.theillusivec4.curios'; Artifact='curios-neoforge'; Version='9.5.1+1.21.1'; Range='[5,)'; Hash='A45DF2125C26219974ABA7507FFC9AFE7B83ACC941A386AF3FAACB1CC0056FDE'},
    @{Path=(Join-Path $root 'build\runtime-1122-test\mods\[帕秋莉手册] Patchouli-1.21.1-93-NEOFORGE.jar'); Name='patchouli-1.21.1-93-neoforge.jar'; Group='vazkii.patchouli'; Artifact='patchouli'; Version='1.21.1-93-NEOFORGE'; Range='[0,)'; Hash='959AF52ED6640C316C3A8469203420BE4AEEA11AD6603890BA83BF48F5D9F993'}
)
foreach($d in $deps){
    if(!(Test-Path -LiteralPath $d.Path)){throw "Missing dependency: $($d.Path)"}
    if((Get-FileHash -LiteralPath $d.Path -Algorithm SHA256).Hash -ne $d.Hash){throw "SHA256 mismatch: $($d.Path)"}
}

New-Item -ItemType Directory -Path (Split-Path -Parent $path) -Force | Out-Null
$tmp="$path.tmp"
if(Test-Path -LiteralPath $tmp){Remove-Item -LiteralPath $tmp -Force}
$stream=[IO.File]::Open($tmp,[IO.FileMode]::CreateNew)
$zip=[IO.Compression.ZipArchive]::new($stream,[IO.Compression.ZipArchiveMode]::Create)
function Add-Text($name,$text){$e=$zip.CreateEntry($name);$w=[IO.StreamWriter]::new($e.Open(),[Text.UTF8Encoding]::new($false));$w.Write($text);$w.Dispose()}
function Add-File($name,$source){
    $e=$zip.CreateEntry($name);$o=$e.Open();$i=[IO.File]::OpenRead($source)
    try{$i.CopyTo($o)}finally{$i.Dispose();$o.Dispose()}
}
try{
    $baseZip=[IO.Compression.ZipFile]::OpenRead($base)
    try{
        foreach($e in $baseZip.Entries){
            if($e.FullName.EndsWith('/')){continue}
            $new=$zip.CreateEntry($e.FullName);$o=$new.Open();$i=$e.Open()
            try{$i.CopyTo($o)}finally{$i.Dispose();$o.Dispose()}
        }
    }finally{$baseZip.Dispose()}
    foreach($d in $deps){Add-File "META-INF/jarjar/$($d.Name)" $d.Path}
    $jars=@()
    foreach($d in $deps){
        $jars+=@{
            identifier=@{group=$d.Group;artifact=$d.Artifact}
            version=@{range=$d.Range;artifactVersion=$d.Version}
            path="META-INF/jarjar/$($d.Name)"
            isObfuscated=$false
        }
    }
    Add-Text 'META-INF/jarjar/metadata.json' (@{jars=$jars} | ConvertTo-Json -Depth 8)
}finally{$zip.Dispose();$stream.Dispose()}
try{Move-Item -LiteralPath $tmp -Destination $path -Force}
catch{
    # Windows can keep the previous jar open for a few seconds (scanner/launcher).
    Copy-Item -LiteralPath $tmp -Destination $path -Force
    Remove-Item -LiteralPath $tmp -Force
}
Write-Output "Bundled: $path"
Get-FileHash -LiteralPath $path -Algorithm SHA256
