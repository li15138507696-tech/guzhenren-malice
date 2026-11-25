param(
    [string[]]$EntityNames=@('HuiLang','TuQuan','DianLang','Xiong','HuiXiong','HongXiong','DianXiong','TuLang','Bao'),
    [string]$ReportName='native-audit.txt',
    [switch]$FullCode
)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$jar=Join-Path $root 'build\inputs\guzhenren蛊真人模组本体9.8.jar'
$javap=Join-Path (Get-ChildItem "$root\build\tools" -Directory -Filter 'jdk-21*' | Select-Object -First 1 -ExpandProperty FullName) 'bin\javap.exe'
$queue=[Collections.Generic.Queue[string]]::new()
foreach($name in $EntityNames){$queue.Enqueue("net.guzhenren.entity.${name}Entity")}
$seen=[Collections.Generic.HashSet[string]]::new()
$report=[Collections.Generic.List[string]]::new()
$report.Add('9.8 reachable native call graph. Heuristic static audit, not client combat certification.')
$report.Add((Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash)
while($queue.Count -gt 0){
    $name=$queue.Dequeue();if(!$seen.Add($name)){continue}
    $code=(& $javap -classpath $jar -p -c $name 2>&1) -join "`n"
    if($LASTEXITCODE){throw "javap failed: $name"}
    $report.Add("`nCLASS $name")
    if($FullCode){$report.Add($code)}
    foreach($line in $code -split "`n"){
        if($line -match 'destroyBlock|setBlock|explode|Explosion|LightningBolt|ItemEntity|addFreshEntity|performPrefixedCommand|queueServerWork|setOwnerUUID|tame\('){$report.Add("REVIEW $line")}
    }
    foreach($m in [regex]::Matches($code,'net/guzhenren/(?:procedures/[A-Za-z0-9_$]+|entity/[A-Za-z0-9_$]+)')){
        $dep=$m.Value.Replace('/','.');if(!$seen.Contains($dep)){$queue.Enqueue($dep)}
    }
}
$report.Add("`nClasses inspected: $($seen.Count)")
$report | Set-Content -LiteralPath "$root\build\$ReportName" -Encoding utf8
Write-Output "Native reachable audit saved: $($seen.Count) classes"
