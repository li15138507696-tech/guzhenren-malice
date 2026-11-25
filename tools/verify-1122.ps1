$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
Add-Type -AssemblyName System.IO.Compression.FileSystem
$version=((Get-Content "$root/version.properties") -split '=',2)[1].Trim()
$path="$root/build/libs/蛊界100天-$version-11.22.jar"
if(!(Test-Path -LiteralPath $path)){
    # Keep the already verified 1.8.0 delivery readable after the naming change.
    $legacy="$root/build/libs/guzhenren_malice-$version-mc1122.jar"
    if(Test-Path -LiteralPath $legacy){$path=$legacy}
}
$outer="$root/build/compat-1122/guzhenren-1122-outer.jar"
$inner="$root/build/compat-1122/guzhenren-1122-inner.jar"
if((Get-FileHash $outer).Hash -ne '531B0ED215A4E1D60A44AB299E31A52E9A7A24106EFA090034FB7E870443CF32'){throw '11.22 outer mismatch'}
if((Get-FileHash $inner).Hash -ne '005FE6FC4F89C8ECC9F51BC805D4868112B9472750F1E381067EE6ACC5714E72'){throw '11.22 inner mismatch'}
$ids=[Collections.Generic.HashSet[string]]::new()
foreach($id in Get-Content "$root/tools/entities-11.22.txt"){[void]$ids.Add($id)}
if($ids.Count -ne 656){throw 'Expected 656 actual native entity IDs'}
$dump=[IO.File]::ReadAllText("$root/build/compat-1122/entities.javap.txt")
foreach($id in $ids){if($dump -notmatch "// String $([regex]::Escape($id))\r?\n"){throw "Unproven registry ID $id"}}
$realmSource=[IO.File]::ReadAllText("$root/src/main/java/net/guzhenren/malice/hundred/HundredRealms.java")
$catalogue=[regex]::Match($realmSource,'(?s)CATALOGUE=List\.of\((.*?)\);\s*private static final Map').Groups[1].Value
$beasts=@([regex]::Matches($catalogue,'"([a-z0-9_]+)"') | ForEach-Object {$_.Groups[1].Value})
if($beasts.Count -ne 91){throw 'Expected 91 classified beasts'}
foreach($id in $beasts){if(!$ids.Contains($id)){throw "Classified beast missing in 11.22: $id"}}
$z=[IO.Compression.ZipFile]::OpenRead($path)
function Read($name){$e=$z.GetEntry($name);if(!$e){throw "Missing $name"};$s=[IO.StreamReader]::new($e.Open());try{$s.ReadToEnd()}finally{$s.Dispose()}}
try {
    $classes=0;$counts=@{}
    foreach($e in $z.Entries){
        if($e.FullName.EndsWith('.class')){
            $s=$e.Open();$b=[byte[]]::new(8);[void]$s.Read($b,0,8);$s.Dispose()
            if($b[6]*256+$b[7] -ne 65){throw 'Not Java21'};$classes++
            if($e.FullName -match '/test/|RuntimeTests'){throw 'Test code in release'}
        }
        if($e.FullName -match '\.json$'){
            $json=Read $e.FullName | ConvertFrom-Json
            if($e.FullName -match 'tags/entity_type'){
                foreach($id in $json.values){if($id -like 'guzhenren:*' -and !$ids.Contains($id.Substring(10))){throw "Unknown 11.22 ID $id"}}
                $counts[$e.FullName]=$json.values.Count
            }
        }
    }
    $mixins=(Read 'guzhenren_malice.mixins.json' | ConvertFrom-Json).mixins
    foreach($m in $mixins){if(!$z.GetEntry("net/guzhenren/malice/mixin/$m.class")){throw "Missing mixin $m"}}
    if($mixins -notcontains 'Hundred1122DeathMixin'){throw 'New library NPC death protection missing'}
    if((Read 'malice_variant.txt').Trim() -ne '1122'){throw 'Wrong variant'}
    $meta=Read 'META-INF/neoforge.mods.toml'
    if($meta -notmatch '11\.22' -or $meta -notmatch '蛊界100天' -or $meta -match '__VARIANT_' -or $meta -notmatch "version = `"$version`""){throw 'Wrong metadata'}
    if($meta -notmatch '\[21\.1\.259,\)'){throw 'Wrong NeoForge minimum'}
    $native=[IO.Compression.ZipFile]::OpenRead($inner)
    try{
        foreach($file in Get-ChildItem "$root/src/main/java" -Recurse -Filter '*.java'){
            foreach($m in [regex]::Matches([IO.File]::ReadAllText($file.FullName),'net\.guzhenren\.(?:entity|procedures|network)\.[A-Za-z0-9_$]+')){
                $n=$m.Value.Replace('.','/')+'.class';if(!$native.GetEntry($n)){throw "Missing production native dependency $n"}
            }
        }
    }finally{$native.Dispose()}
    "11.22 verify PASS: registry=656; classified beasts=91; Java21 classes=$classes; mixins=$($mixins.Count); tags=$($counts | ConvertTo-Json -Compress)"
}finally{$z.Dispose()}
