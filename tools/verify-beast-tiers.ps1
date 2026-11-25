param([string]$DocumentPath='')
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
if(!$DocumentPath){$DocumentPath=Join-Path $root 'docs\reference\beast-tiers-supplied.md'}
$raw=Get-Content -LiteralPath $DocumentPath -Raw
$section=[regex]::Match($raw,'(?s)## 四、1~5 转总清单(.*?)(?=## 五、)').Groups[1].Value
if(!$section){throw 'Document canonical list missing'}
$mapping=@{};$tier=0
foreach($line in $section -split "`n") {
    if($line -match '^### ([1-5]) 转'){$tier=[int]$Matches[1]}
    if($line -match '^\|[^|]+\|[^|]+\|\s*`guzhenren:([a-z0-9_]+)`\s*\|') {
        $id=$Matches[1];if(!$tier -or $mapping.ContainsKey($id)){throw "Invalid/duplicate document row $id"};$mapping[$id]=$tier
    }
}
if($mapping.Count -ne 91){throw "Expected 91 true beasts, found $($mapping.Count)"}
$java=Get-Content -LiteralPath "$root\src\main\java\net\guzhenren\malice\hundred\HundredRealms.java" -Raw
$body=[regex]::Match($java,'(?s)CATALOGUE=List\.of\((.*?)\);\s*private static final Map').Groups[1].Value
$groups=[regex]::Matches($body,'List\.of\(([^)]*)\)')
if($groups.Count -ne 5){throw 'Expected five production catalogue groups'}
$actual=@{};$counts=@()
for($i=0;$i -lt 5;$i++) {
    $ids=@([regex]::Matches($groups[$i].Groups[1].Value,'"([a-z0-9_]+)"') | ForEach-Object {$_.Groups[1].Value});$counts+=$ids.Count
    foreach($id in $ids){if($actual.ContainsKey($id) -or $mapping[$id] -ne $i+1){throw "Classification mismatch: $id"};$actual[$id]=$i+1}
}
if($actual.Count -ne $mapping.Count){throw 'Production catalogue omits document entries'}
$jar=Join-Path $root 'build\inputs\guzhenren蛊真人模组本体9.8.jar'
$jarHash=(Get-FileHash -LiteralPath $jar).Hash
if($jarHash -ne '50219570D6CCC77072DEDC885840475C827C0A8469061565A8E494F5F808E0D9'){throw 'Actual 9.8 baseline changed'}
$jdk=Get-ChildItem "$root\build\tools" -Directory -Filter 'jdk-21*' | Select-Object -First 1
$registry=(& "$($jdk.FullName)\bin\javap.exe" -p -c -classpath $jar net.guzhenren.init.GuzhenrenModEntities) -join "`n"
if($LASTEXITCODE){throw 'Cannot inspect actual registry'}
$registered=[Collections.Generic.HashSet[string]]::new()
foreach($m in [regex]::Matches($registry,'// String ([a-z0-9_]+)')){[void]$registered.Add($m.Groups[1].Value)}
foreach($id in $mapping.Keys){if(!$registered.Contains($id)){throw "Missing actual 9.8 ID: $id"}}
$proofCount=0;$proofPath=Join-Path $root 'build\index98-audit\index98-comparison.json'
if(Test-Path -LiteralPath $proofPath) {
    $proof=Get-Content -LiteralPath $proofPath -Raw | ConvertFrom-Json
    if($proof.actualJarSha256 -ne $jarHash){throw 'Prior initialization evidence has a different baseline'}
    foreach($row in $proof.beasts) {
        $id=$row.id.Replace('guzhenren:','');if(!$mapping.ContainsKey($id)){continue}
        if($row.actualInitialRankWrites.Count) {
            foreach($write in $row.actualInitialRankWrites){if($write.value -ne $mapping[$id]){throw "Native initialization rank conflicts: $id"}}
            $proofCount++
        }
    }
}
[ordered]@{documentSha256=(Get-FileHash -LiteralPath $DocumentPath).Hash;documentBasis='10.20 reference; explicit user classification';actual98JarSha256=$jarHash;counts=$counts;registered=91;explicitInitializationProofs=$proofCount;excludedEffects=@('ling_hu_hei_dong','tieguanyingxuying');tiers=$actual;note='Classification is separate from raid safety admission; other types are not automatically admitted.'} | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath "$root\build\beast-tiers-verification.json" -Encoding utf8
"Beast tiers PASS: document/production/9.8 IDs=91; counts=$($counts -join '/'); explicit initialization proofs=$proofCount"
