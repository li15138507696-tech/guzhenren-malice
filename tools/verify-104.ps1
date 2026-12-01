# -InnerOnly verifies the archive against the pinned inner JAR, not outer-wrapper compatibility.
param([switch]$InnerOnly)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
Add-Type -AssemblyName System.IO.Compression.FileSystem
. (Join-Path $PSScriptRoot 'verify-archive-common.ps1')
$version=((Get-Content "$root/version.properties") -split '=',2)[1].Trim()
$path="$root/build/libs/蛊界100天-$version-10.4.jar"
$outer="$root/build/compat-104/guzhenren-104-outer.jar"
$inner="$root/build/compat-104/guzhenren-104-inner.jar"
if(!$InnerOnly){Assert-VerifyHash $outer '2C6A1481BB1116AD85BB62DF56298FDADE3E2987AD7BD44604079439DAEBE9D2' '10.4 outer'}
Assert-VerifyHash $inner 'B6D314D3810B8BC5FCFDBC4F588DB8721F0EFDFC14D27A0A06D88143A01FE2BC' '10.4 inner'
$verificationScope=if($InnerOnly){'inner-only; exact outer not checked'}else{'strict outer and inner'}
$ids=[Collections.Generic.HashSet[string]]::new()
foreach($id in Get-Content "$root/tools/entities-10.4.txt"){[void]$ids.Add($id)}
if($ids.Count -ne 656){throw 'Expected 656 actual native entity IDs'}
$dump=Get-VerifyRegistryDump $root $inner
foreach($id in $ids){if($dump -notmatch "// String $([regex]::Escape($id))\r?\n"){throw "Unproven registry ID $id"}}
$realmSource=[IO.File]::ReadAllText("$root/src/main/java/net/guzhenren/malice/hundred/HundredRealms.java")
$catalogue=[regex]::Match($realmSource,'(?s)CATALOGUE=List\.of\((.*?)\);\s*private static final Map').Groups[1].Value
$beasts=@([regex]::Matches($catalogue,'"([a-z0-9_]+)"') | ForEach-Object {$_.Groups[1].Value})
if($beasts.Count -ne 91){throw 'Expected 91 classified beasts'}
foreach($id in $beasts){if(!$ids.Contains($id)){throw "Classified beast missing in 10.4: $id"}}
$z=[IO.Compression.ZipFile]::OpenRead($path)
function Read($name){$e=$z.GetEntry($name);if(!$e){throw "Missing $name"};Read-VerifyArchiveText $e}
try {
    $classes=0;$counts=@{}
    foreach($e in $z.Entries){
        if($e.FullName.EndsWith('.class')){
            $s=$e.Open();$b=[byte[]]::new(8);[void]$s.Read($b,0,8);$s.Dispose()
            if($b[6]*256+$b[7] -ne 65){throw 'Not Java21'};$classes++
            if($e.FullName -match '/test/|RuntimeTests'){throw 'Test code in release'}
        }
        if($e.FullName -match '\.(?:json|toml|txt|mcmeta)$'){$text=Read-VerifyArchiveText $e}
        if($e.FullName -match '\.json$'){
            $json=$text | ConvertFrom-Json
            if($e.FullName -match 'tags/entity_type'){
                foreach($id in $json.values){if($id -like 'guzhenren:*' -and !$ids.Contains($id.Substring(10))){throw "Unknown 10.4 ID $id"}}
                $counts[$e.FullName]=$json.values.Count
            }
        }
    }
    $mixins=(Read 'guzhenren_malice.mixins.json' | ConvertFrom-Json).mixins
    foreach($m in $mixins){if(!$z.GetEntry("net/guzhenren/malice/mixin/$m.class")){throw "Missing mixin $m"}}
    foreach($m in $VerifyLibraryMixins){
        if($mixins -contains $m -or $z.GetEntry("net/guzhenren/malice/mixin/$m.class")){
            throw "11.22-only library mixin leaked into 10.4: $m"
        }
    }
    if($mixins -notcontains 'HundredFinalBossMixin'){throw 'Final boss mixin missing'}
    if($mixins.Count -ne 26){throw "Expected 26 mixins for 10.4, found $($mixins.Count)"}
    if(!$z.GetEntry('net/guzhenren/malice/hundred/NativeXuanxiziAi.class')){throw 'Missing 10.4 native AI bridge'}
    if((Read 'malice_variant.txt').Trim() -ne '104'){throw 'Wrong variant'}
    $meta=Read 'META-INF/neoforge.mods.toml'
    if($meta -notmatch '10\.4' -or $meta -notmatch '蛊界100天' -or $meta -match '__VARIANT_' -or $meta -notmatch "version = `"$version`""){throw 'Wrong metadata'}
    if($meta -notmatch '\[21\.1\.259,\)'){throw 'Wrong NeoForge minimum'}
    $native=[IO.Compression.ZipFile]::OpenRead($inner)
    try{
        foreach($file in Get-ChildItem "$root/src/main/java" -Recurse -Filter '*.java'){
            foreach($m in [regex]::Matches([IO.File]::ReadAllText($file.FullName),'net\.guzhenren\.(?:entity|procedures|network)\.[A-Za-z0-9_$]+')){
                $n=$m.Value.Replace('.','/')+'.class';if(!$native.GetEntry($n)){throw "Missing production native dependency $n"}
            }
        }
    }finally{$native.Dispose()}
    $expected=@{'data/guzhenren/tags/entity_type/malice_normal.json'=28;'data/guzhenren/tags/entity_type/malice_elite.json'=62;
        'data/guzhenren/tags/entity_type/malice_boss.json'=13;'data/guzhenren/tags/entity_type/malice_exclude.json'=23;
        'data/l2hostility/tags/entity_type/whitelist.json'=103}
    foreach($k in $expected.Keys){if($counts[$k] -ne $expected[$k]){throw "Tag count mismatch $k : $($counts[$k])"}}
    "10.4 verify PASS ($verificationScope): registry=656; classified beasts=91; Java21 classes=$classes; mixins=$($mixins.Count); tags=$($counts | ConvertTo-Json -Compress)"
}finally{$z.Dispose()}
