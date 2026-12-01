# -InnerOnly verifies the archive against the pinned inner JAR, not outer-wrapper compatibility.
param([switch]$InnerOnly,[ValidateSet('1122','sect')][string]$Variant='1122')
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
Add-Type -AssemblyName System.IO.Compression.FileSystem
. (Join-Path $PSScriptRoot 'verify-archive-common.ps1')
$version=((Get-Content "$root/version.properties") -split '=',2)[1].Trim()
$label=if($Variant -eq 'sect'){'宗门更新'}else{'11.22'}
$path="$root/build/libs/蛊界100天-$version-$label.jar"
if($Variant -eq '1122' -and !(Test-Path -LiteralPath $path)){
    # Keep the already verified 1.8.0 delivery readable after the naming change.
    $legacy="$root/build/libs/guzhenren_malice-$version-mc1122.jar"
    if(Test-Path -LiteralPath $legacy){$path=$legacy}
}
$outer="$root/build/compat-$Variant/guzhenren-$Variant-outer.jar"
$inner="$root/build/compat-$Variant/guzhenren-$Variant-inner.jar"
$outerHash=if($Variant -eq 'sect'){'191B4821A9516A43C98D4A6EE26C03E5B0342CAA390CF8CE51FA64C5AB6A3266'}else{'531B0ED215A4E1D60A44AB299E31A52E9A7A24106EFA090034FB7E870443CF32'}
if(!$InnerOnly){Assert-VerifyHash $outer $outerHash "$label outer"}
Assert-VerifyHash $inner '005FE6FC4F89C8ECC9F51BC805D4868112B9472750F1E381067EE6ACC5714E72' '11.22 inner'
$verificationScope=if($InnerOnly){'inner-only; exact outer not checked'}else{'strict outer and inner'}
$ids=[Collections.Generic.HashSet[string]]::new()
foreach($id in Get-Content "$root/tools/entities-11.22.txt"){[void]$ids.Add($id)}
if($ids.Count -ne 656){throw 'Expected 656 actual native entity IDs'}
$dump=Get-VerifyRegistryDump $root $inner
foreach($id in $ids){if($dump -notmatch "// String $([regex]::Escape($id))\r?\n"){throw "Unproven registry ID $id"}}
$realmSource=[IO.File]::ReadAllText("$root/src/main/java/net/guzhenren/malice/hundred/HundredRealms.java")
$catalogue=[regex]::Match($realmSource,'(?s)CATALOGUE=List\.of\((.*?)\);\s*private static final Map').Groups[1].Value
$beasts=@([regex]::Matches($catalogue,'"([a-z0-9_]+)"') | ForEach-Object {$_.Groups[1].Value})
if($beasts.Count -ne 91){throw 'Expected 91 classified beasts'}
foreach($id in $beasts){if(!$ids.Contains($id)){throw "Classified beast missing in 11.22: $id"}}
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
                foreach($id in $json.values){if($id -like 'guzhenren:*' -and !$ids.Contains($id.Substring(10))){throw "Unknown 11.22 ID $id"}}
                $counts[$e.FullName]=$json.values.Count
            }
        }
    }
    $mixins=(Read 'guzhenren_malice.mixins.json' | ConvertFrom-Json).mixins
    foreach($m in $mixins){if(!$z.GetEntry("net/guzhenren/malice/mixin/$m.class")){throw "Missing mixin $m"}}
    foreach($m in $VerifyLibraryMixins){if($mixins -notcontains $m){throw "Missing 11.22-only library mixin registration: $m"}}
    if($mixins.Count -ne 31 -or @($mixins | Select-Object -Unique).Count -ne 31){throw "Expected 31 distinct mixins for 11.22, found $($mixins.Count)"}
    if((Read 'malice_variant.txt').Trim() -ne $Variant){throw 'Wrong variant'}
    $meta=Read 'META-INF/neoforge.mods.toml'
    if(!$meta.Contains($label) -or !$meta.Contains('蛊界100天') -or $meta -match '__VARIANT_' -or $meta -notmatch "version = `"$version`""){throw 'Wrong metadata'}
    if($meta -notmatch '\[21\.1\.259,\)'){throw 'Wrong NeoForge minimum'}
    $native=[IO.Compression.ZipFile]::OpenRead($inner)
    try{
        foreach($file in Get-ChildItem "$root/src/main/java" -Recurse -Filter '*.java'){
            foreach($m in [regex]::Matches([IO.File]::ReadAllText($file.FullName),'net\.guzhenren\.(?:entity|procedures|network)\.[A-Za-z0-9_$]+')){
                $n=$m.Value.Replace('.','/')+'.class';if(!$native.GetEntry($n)){throw "Missing production native dependency $n"}
            }
        }
    }finally{$native.Dispose()}
    "$label verify PASS ($verificationScope): registry=656; classified beasts=91; Java21 classes=$classes; mixins=$($mixins.Count); tags=$($counts | ConvertTo-Json -Compress)"
}finally{$z.Dispose()}
