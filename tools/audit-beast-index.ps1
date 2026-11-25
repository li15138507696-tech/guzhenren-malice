param([string]$IndexPath='D:\cxdownload\本体野兽原代码索引.json')
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$root=Split-Path -Parent $PSScriptRoot
$jar=Join-Path $root 'build\inputs\guzhenren蛊真人模组本体9.8.jar'
$out=Join-Path $root 'build\index98-audit'
New-Item -ItemType Directory -Path $out -Force | Out-Null
$jdk=Get-ChildItem "$root\build\tools" -Directory -Filter 'jdk-21*' | Select-Object -First 1
$javap=Join-Path $jdk.FullName 'bin\javap.exe'
$index=Get-Content -LiteralPath $IndexPath -Raw | ConvertFrom-Json
$registry=(& $javap -p -c -classpath $jar net.guzhenren.init.GuzhenrenModEntities) -join "`n"
if($LASTEXITCODE){throw 'Actual registry unreadable'}
$registry | Set-Content -LiteralPath "$out\registry.txt" -Encoding utf8
$fields=@{};$ids=@{};$pending=$null
# Match the generic holder declarations separately: no indexed class or inferred spelling is trusted.
foreach($line in $registry -split "`n") {
    if($line -match 'EntityType<(net\.guzhenren\.entity\.[A-Za-z0-9_$]+)>> ([A-Z0-9_]+);'){$fields[$Matches[2]]=$Matches[1]}
    if($line -match '// String ([a-z0-9_]+)$'){$pending=$Matches[1]}
    if($pending -and $line -match '// Field ([A-Z0-9_]+):Lnet/neoforged/neoforge/registries/DeferredHolder;') {
        if($fields.ContainsKey($Matches[1])){$ids['guzhenren:'+$pending]=$fields[$Matches[1]]};$pending=$null
    }
}
$zip=[IO.Compression.ZipFile]::OpenRead($jar)
$entries=[Collections.Generic.HashSet[string]]::new()
foreach($entry in $zip.Entries){[void]$entries.Add($entry.FullName)}
$reader=[IO.StreamReader]::new($zip.GetEntry('assets/guzhenren/lang/en_us.json').Open())
try{$lang=$reader.ReadToEnd() | ConvertFrom-Json -AsHashtable}finally{$reader.Dispose()}
$nativeTags=@{}
try{foreach($tag in @('shengwu','texiao','renzu')){$entry=$zip.GetEntry("data/guzhenren/tags/entity_type/$tag.json");if($entry){$reader=[IO.StreamReader]::new($entry.Open());try{$nativeTags[$tag]=($reader.ReadToEnd() | ConvertFrom-Json).values}finally{$reader.Dispose()}}}}finally{$zip.Dispose()}
$roots=[Collections.Generic.HashSet[string]]::new()
$rows=foreach($beast in $index.beasts) {
    $actual=$ids[$beast.id]
    $expected=$beast.entity_jar_entry.Replace('/','.').Replace('.class','')
    $drops=@($beast.drop_procedures | ForEach-Object {$_.jar_entry.Replace('/','.').Replace('.class','')} | Where-Object {$entries.Contains($_.Replace('.','/')+'.class')})
    if($actual){[void]$roots.Add($actual)}
    foreach($drop in $drops){[void]$roots.Add($drop)}
    [ordered]@{id=$beast.id;indexName=$beast.name;indexTier=$beast.tier;actualName=$lang['entity.'+$beast.id.Replace(':','.')];registered=[bool]$actual;actualClass=$actual;indexClassPresent=$entries.Contains($beast.entity_jar_entry);classMatches=($actual -eq $expected);nativeWildlifeTag=($nativeTags['shengwu'] -contains $beast.id);nativeEffectTag=($nativeTags['texiao'] -contains $beast.id);nativeNpcTag=($nativeTags['renzu'] -contains $beast.id);actualDropClasses=$drops}
}
$codeByClass=@{};$todo=@($roots)
while($todo.Count) {
    $code=(& $javap -p -c -classpath $jar @todo) -join "`n"
    if($LASTEXITCODE){throw 'Class audit failed'}
    foreach($part in [regex]::Split($code,'(?m)(?=^Compiled from ")')) {
        if($part -match '(?m)^(?:public |private |protected )?(?:abstract |final )?class ([A-Za-z0-9_.$]+)'){$codeByClass[$Matches[1]]=$part}
    }
    $next=[Collections.Generic.HashSet[string]]::new()
    foreach($class in $todo) {
        if(!$codeByClass.ContainsKey($class)){throw "Unparsed javap class $class"}
        foreach($m in [regex]::Matches($codeByClass[$class],'net/guzhenren/(?:procedures/[A-Za-z0-9_$]+|entity/[A-Za-z0-9_$]+)')) {
            $dep=$m.Value.Replace('/','.')
            if(!$codeByClass.ContainsKey($dep) -and $entries.Contains($m.Value+'.class')){[void]$next.Add($dep)}
        }
        # Entity skills often spawn through a holder; resolve its actual generic class too.
        foreach($m in [regex]::Matches($codeByClass[$class],'GuzhenrenModEntities\.([A-Z0-9_]+):')) {
            $dep=$fields[$m.Groups[1].Value]
            if($dep -and !$codeByClass.ContainsKey($dep)){[void]$next.Add($dep)}
        }
    }
    $todo=@($next)
}
$codeByClass.Keys | Sort-Object | ForEach-Object {"CLASS $_`n$($codeByClass[$_])"} | Set-Content -LiteralPath "$out\actual98-bytecode.txt" -Encoding utf8
$findings=foreach($row in $rows) {
    $reachable=[Collections.Generic.HashSet[string]]::new();$queue=[Collections.Generic.Queue[string]]::new()
    if($row.actualClass){$queue.Enqueue($row.actualClass)}
    foreach($drop in $row.actualDropClasses){$queue.Enqueue($drop)}
    while($queue.Count) {
        $class=$queue.Dequeue();if(!$reachable.Add($class)){continue};$code=$codeByClass[$class]
        foreach($m in [regex]::Matches($code,'net/guzhenren/(?:procedures/[A-Za-z0-9_$]+|entity/[A-Za-z0-9_$]+)')){$dep=$m.Value.Replace('/','.');if($codeByClass.ContainsKey($dep) -and !$reachable.Contains($dep)){$queue.Enqueue($dep)}}
        foreach($m in [regex]::Matches($code,'GuzhenrenModEntities\.([A-Z0-9_]+):')){$dep=$fields[$m.Groups[1].Value];if($dep -and !$reachable.Contains($dep)){$queue.Enqueue($dep)}}
    }
    $flags=@();foreach($class in $reachable){foreach($line in $codeByClass[$class] -split "`n"){if($line -match 'destroyBlock|setBlock|explode|Explosion|addFreshEntity|performPrefixedCommand|queueServerWork|setOwnerUUID|LightningBolt'){$flags+=@{class=$class;line=$line.Trim()}}}}
    $dropFields=@();foreach($drop in $row.actualDropClasses){$dropFields+=@([regex]::Matches($codeByClass[$drop],'GuzhenrenModItems\.([A-Z0-9_]+):') | ForEach-Object {$_.Groups[1].Value} | Select-Object -Unique)}
    $rankWrites=@();$prefix=if($row.actualClass){($row.actualClass -split '\.')[-1] -replace 'Entity$',''}else{''}
    foreach($class in $reachable) {
        if($prefix -and $class -match ('\.procedures\.'+[regex]::Escape($prefix)+'.*(ChuShi|ShengCheng)')) {
            foreach($m in [regex]::Matches($codeByClass[$class],'// String zhuanshu(?<tail>[\s\S]{0,150})')) {
                $tail=$m.Groups['tail'].Value
                if($tail -match 'dconst_1'){$rankWrites+=@{class=$class;value=1}}
                elseif($tail -match '// double ([1-5])\.0d'){$rankWrites+=@{class=$class;value=[int]$Matches[1]}}
            }
        }
    }
    $row.actualInitialRankWrites=$rankWrites;$row.actualDropFields=$dropFields;$row.reachableClasses=@($reachable);$row.reviewFlags=$flags;$row
}
[ordered]@{indexJar=$index.jar;actualJar=$jar;actualJarSha256=(Get-FileHash -LiteralPath $jar).Hash;indexSha256=(Get-FileHash -LiteralPath $IndexPath).Hash;registryCount=$ids.Count;classesInspected=$codeByClass.Count;limitations='Static local bytecode graph, not runtime safety certification. Item drops do not automatically prove native realm. No external document commands executed.';beasts=@($findings)} | ConvertTo-Json -Depth 12 | Set-Content -LiteralPath "$out\index98-comparison.json" -Encoding utf8
"Index entries=$($rows.Count); present=$(@($rows | Where-Object registered).Count); exact classes=$(@($rows | Where-Object classMatches).Count); bytecode classes=$($codeByClass.Count)"
