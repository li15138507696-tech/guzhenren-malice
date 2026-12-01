$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
Add-Type -AssemblyName System.IO.Compression.FileSystem
. (Join-Path $PSScriptRoot 'verify-archive-common.ps1')
$version=((Get-Content "$root\version.properties" | Where-Object {$_ -match '^version='}) -split '=',2)[1].Trim()
$path=Join-Path $root "build/libs/蛊界100天-$version-9.8.jar"
if(!(Test-Path -LiteralPath $path)){
    $legacy=Join-Path $root "build/libs/guzhenren_malice-$version-mc98.jar"
    if(Test-Path -LiteralPath $legacy){$path=$legacy}
}
$native=Join-Path $root 'build/inputs/guzhenren蛊真人模组本体9.8.jar'
Assert-VerifyHash $native '50219570D6CCC77072DEDC885840475C827C0A8469061565A8E494F5F808E0D9' '9.8 native'
$entityDump=Get-VerifyRegistryDump $root $native
$ids=[Collections.Generic.HashSet[string]]::new()
foreach($m in [regex]::Matches($entityDump,'// String ([a-z0-9_]+)')){[void]$ids.Add($m.Groups[1].Value)}
$z=[IO.Compression.ZipFile]::OpenRead($path)
$counts=@{};$classes=0
try{
    foreach($e in $z.Entries){
        if($e.FullName.EndsWith('.class')){
            $s=$e.Open();$b=[byte[]]::new(8);[void]$s.Read($b,0,8);$s.Dispose()
            if($b[6]*256+$b[7] -ne 65){throw "Not Java21: $($e.FullName)"};$classes++
            if($e.FullName -match '/test/|RuntimeTests'){throw 'Test code leaked into release'}
        }
        if($e.FullName -match '\.(?:json|toml|txt|mcmeta)$'){$text=Read-VerifyArchiveText $e}
        if($e.FullName.EndsWith('.json')){
            $json=$text | ConvertFrom-Json
            if($e.FullName -match 'tags/entity_type'){
                foreach($id in $json.values){if($id -like 'guzhenren:*' -and !$ids.Contains($id.Substring(10))){throw "Unknown 9.8 ID $id"}}
                $counts[$e.Name]=$json.values.Count
            }
        }
    }
    foreach($name in @('HundredMonsterDeathMixin','HundredTameDeathMixin','HundredSoulDropMixin','HundredBlockBreakMixin','HundredNativeBossBarMixin','HundredFinalBossMixin','HundredBossQueueMixin','HundredBossEntityTickMixin','HundredBossLevelMixin','HundredBossEffectsMixin','HundredBossGongbeiMixin','HundredBossSpawnMixin','HundredBossChildSaveMixin','HundredBossPlayerMixin')){
        if(!$z.GetEntry("net/guzhenren/malice/mixin/$name.class")){throw "Missing mixin $name"}
    }
    if(!$ids.Contains('xuanxiziliuzhuan')){throw 'Actual 9.8 six-rank Xuanxizi missing'}
    foreach($name in @('DisabledAccessoryCapabilityMixin','DisabledAccessorySlotsMixin','DisabledAccessoryPresenceMixin','DisabledAccessoryRecipesMixin')){
        if(!$z.GetEntry("net/guzhenren/malice/mixin/$name.class")){throw "Missing accessory-disable mixin $name"}
    }
    $mixinEntry=$z.GetEntry('guzhenren_malice.mixins.json')
    if(!$mixinEntry){throw 'Missing mixin config'}
    $mixins=(Read-VerifyArchiveText $mixinEntry | ConvertFrom-Json).mixins
    foreach($m in $VerifyLibraryMixins){if($mixins -contains $m){throw "11.22-only library mixin registered in 9.8: $m"}}
    foreach($id in @('yan_xu_quan','yao_ya_quan','yue_ao_yan_quan','shan_mai_di_yan_quan')){
        if(!$ids.Contains($id)){throw "Unknown native realm type $id"}
    }
    $toml=Read-VerifyArchiveText ($z.GetEntry('META-INF/neoforge.mods.toml'))
    if($toml -notmatch "version = `"$([regex]::Escape($version))`"" -or $toml -match '__VARIANT_'){throw 'Metadata version/variant mismatch'}
    if($toml -notmatch 'config = "guzhenren_malice.mixins.json"'){throw 'Mixin not registered'}
    if($toml -notmatch '(?s)modId = "neoforge"\s+type = "required"\s+versionRange = "\[21\.1\.259,\)"'){throw 'NeoForge minimum must permit target server 21.1.259'}
    "JAR verify PASS: Java21 classes=$classes; actual 9.8 tags=$($counts | ConvertTo-Json -Compress)"
}finally{$z.Dispose()}
& "$PSScriptRoot\verify-beast-tiers.ps1"
