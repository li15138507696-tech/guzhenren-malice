$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$root=Split-Path -Parent $PSScriptRoot
$version=((Get-Content -LiteralPath "$root\version.properties" | Where-Object {$_ -match '^version='}) -split '=',2)[1].Trim()
$stamp=Get-Date -Format 'yyyyMMdd-HHmmss'
$destination="$root\build\delivery\hundred-$version-mc98-test-$stamp"
$source="$destination\source"
$evidence="$destination\evidence"
New-Item -ItemType Directory -Path $source,$evidence -Force | Out-Null
foreach($name in @('src','tests','tools','docs','README.md','version.properties','.gitignore')) {
    Copy-Item -LiteralPath "$root\$name" -Destination $source -Recurse
}
[IO.Compression.ZipFile]::CreateFromDirectory($source,"$destination\hundred-$version-source.zip")
Copy-Item -LiteralPath "$root\build\libs\guzhenren_malice-$version-mc98.jar" -Destination $destination
foreach($name in @('hundred-mode.md','hundred-validation.md')) {
    Copy-Item -LiteralPath "$root\docs\$name" -Destination $destination
}
if(Test-Path -LiteralPath "$root\docs\hundred-server-259.md") {
    Copy-Item -LiteralPath "$root\docs\hundred-server-259.md" -Destination $destination
}
Copy-Item -LiteralPath "$root\docs\xuanxizi6-integration.md" -Destination $destination
if(Test-Path -LiteralPath "$root\docs\level-management.md") {
    Copy-Item -LiteralPath "$root\docs\level-management.md" -Destination $destination
    $permissionEvidence="$evidence\level-permissions"
    New-Item -ItemType Directory -Path $permissionEvidence -Force | Out-Null
    foreach($name in @('native-commands.txt','level-editor.txt','integrated-owner.txt','class-comparison.txt','dedicated-final.log','dedicated-suggestions-red.log','single-final.log','single-restart-final.log','single-first-entry-timeout.log','single-permissions.png')) {
        $path=Join-Path "$root\build\permission-audit" $name
        if(Test-Path -LiteralPath $path){Copy-Item -LiteralPath $path -Destination $permissionEvidence}
    }
}
if(Test-Path -LiteralPath "$root\docs\disabled-accessories.md") {
    Copy-Item -LiteralPath "$root\docs\disabled-accessories.md" -Destination $destination
    $accessoryEvidence="$evidence\accessory-disable"
    New-Item -ItemType Directory -Path $accessoryEvidence -Force | Out-Null
    foreach($name in @('runtime-final.log','runtime-first.log','curio-bytecode.txt','curios-api.txt','curios-hooks.txt','loot-requirement.txt','class-comparison.txt')) {
        $path=Join-Path "$root\build\accessory-audit" $name
        if(Test-Path -LiteralPath $path){Copy-Item -LiteralPath $path -Destination $accessoryEvidence}
    }
}
$bossEvidence="$evidence\xuanxizi6"
New-Item -ItemType Directory -Path $bossEvidence -Force | Out-Null
foreach($name in @('boss-final.log','boss-lifecycle.log','boss-restart.log','main-flow.log','main-restart.log','formation.log','player-drop-regression-red.log','boss-attempt-1.log','boss-attempt-2.log')) {
    $path=Join-Path "$root\build\xuanxizi-validation" $name
    if(Test-Path -LiteralPath $path){Copy-Item -LiteralPath $path -Destination $bossEvidence}
}
$image="$root\build\runtime-259-client\screenshots\hundred-xuanxizi.png"
if(Test-Path -LiteralPath $image){Copy-Item -LiteralPath $image -Destination "$bossEvidence\hundred-xuanxizi.png"}
foreach($name in @('dependency-lock.json','native-audit.txt','native-realm-audit.txt','native-beast-realms-audit.txt','native-canine-realms-audit.txt','native-rank-proof.txt','growth-cap-audit.txt','l2-traits-audit.txt','final-static-checks.txt','beast-tiers-verification.json')) {
    Copy-Item -LiteralPath "$root\build\$name" -Destination $evidence
}
Copy-Item -LiteralPath "$root\build\runtime-test\console.log" -Destination "$evidence\server-console.log"
foreach($entry in @(
    @('runtime-259-test\console.log','server-259-console.log'),
    @('runtime-259-test\installer-259.log','server-259-installer.log'),
    @('runtime-259-client\client-console.log','client-259-console.log'),
    @('runtime-259-client\screenshots\hundred-client.png','hundred-client-259.png')
)) {
    $path=Join-Path "$root\build" $entry[0]
    if(Test-Path -LiteralPath $path){Copy-Item -LiteralPath $path -Destination (Join-Path $evidence $entry[1])}
}
if(Test-Path -LiteralPath "$root\build\permission-audit\single-restart-final.log") {
    Copy-Item -LiteralPath "$evidence\client-259-console.log" -Destination "$evidence\client-259-previous-release.log"
    Copy-Item -LiteralPath "$root\build\permission-audit\single-restart-final.log" -Destination "$evidence\client-259-console.log"
}
if(Test-Path -LiteralPath "$root\build\index98-audit") {
    Copy-Item -LiteralPath "$root\build\index98-audit" -Destination "$evidence\index98-audit" -Recurse
}
$crashes=Get-ChildItem -LiteralPath "$root\build\runtime-test\crash-reports" -Filter 'crash-*-server.txt' -File -ErrorAction SilentlyContinue
if($crashes) {
    New-Item -ItemType Directory -Path "$evidence\isolated-server-crashes" -Force | Out-Null
    foreach($crash in $crashes){Copy-Item -LiteralPath $crash.FullName -Destination "$evidence\isolated-server-crashes"}
}
if(Test-Path -LiteralPath "$root\build\runtime-default-test\console.log") {
    Copy-Item -LiteralPath "$root\build\runtime-default-test\console.log" -Destination "$evidence\default-start-server-console.log"
}
Copy-Item -LiteralPath "$root\build\runtime-client\client-console.log" -Destination "$evidence\client-console.log"
Copy-Item -LiteralPath "$root\build\runtime-client\screenshots\hundred-client.png" -Destination $evidence
foreach($entry in @(
    @('runtime-combat-test\console.log','combat-server-console.log'),
    @('runtime-combat-client\client-console.log','combat-client-console.log'),
    @('runtime-combat-buddy\client-console.log','combat-buddy-console.log'),
    @('runtime-combat-client\screenshots\hundred-combat.png','hundred-combat.png'),
    @('runtime-combat-client\screenshots\hundred-combat-single.png','hundred-combat-single.png')
)) {
    $path=Join-Path "$root\build" $entry[0]
    if(Test-Path -LiteralPath $path){Copy-Item -LiteralPath $path -Destination (Join-Path $evidence $entry[1])}
}
@'
9.8专用开发测试交付；首次建立挑战数据时默认开启模式及候选池，已有关闭/暂停/完成状态保留。
请先阅读 hundred-mode.md 和 hundred-validation.md。
源码及构建工具位于 source/，另提供独立源码ZIP。
evidence/保留真实JAR审计、实际测试日志与客户端截图；日志含历史失败，当前结果以验证说明中的最后运行段为准。
未包含Minecraft、本体、L2或JDK二进制，不附带任何用户存档，不自动安装。
真人多人战斗、长期建筑/容器/地形和完整整合包性能验收仍待完成。
'@ | Set-Content -LiteralPath "$destination\交付说明.txt" -Encoding utf8
$hashes=Get-ChildItem -LiteralPath $destination -Recurse -File | Get-FileHash -Algorithm SHA256 | ForEach-Object {
    "$($_.Hash)  $([IO.Path]::GetRelativePath($destination,$_.Path))"
}
$hashes | Set-Content -LiteralPath "$destination\SHA256SUMS.txt" -Encoding utf8
[IO.Compression.ZipFile]::CreateFromDirectory($destination,"$destination.zip")
Get-Item -LiteralPath "$destination.zip"
Get-FileHash -LiteralPath "$destination.zip" -Algorithm SHA256
