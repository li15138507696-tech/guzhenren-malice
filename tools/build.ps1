param([switch]$TestsOnly,[string]$NeoForgeVersion='21.1.259',[ValidateSet('98','104','1122')][string]$Variant='98')
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $root
$jdk=Get-ChildItem -LiteralPath "$root\build\tools" -Directory -Filter 'jdk-21*' | Select-Object -First 1
if(!$jdk){throw 'Extract a complete JDK21 into build/tools first.'}
$javac=Join-Path $jdk.FullName 'bin\javac.exe'
$java=Join-Path $jdk.FullName 'bin\java.exe'
$testOut=Join-Path $root 'build\test-classes'
New-Item -ItemType Directory -Path $testOut -Force | Out-Null
$pure=@('HundredRules','HundredClock','HundredGroups','HundredRealms','HundredBossQueue','HundredPhases','SpawnDiagnostics','RewardRules','BeastTypes') | ForEach-Object {"$root\src\main\java\net\guzhenren\malice\hundred\$_.java"}
$pure+=Join-Path $root 'src\main\java\net\guzhenren\malice\ManagementRules.java'
$tests=Get-ChildItem -LiteralPath "$root\tests" -Filter '*.java' | Select-Object -ExpandProperty FullName
& $javac -encoding UTF-8 --release 21 -d $testOut @pure @tests
if($LASTEXITCODE){throw 'Test compilation failed'}
foreach($test in $tests){& $java -ea -cp $testOut ([IO.Path]::GetFileNameWithoutExtension($test));if($LASTEXITCODE){throw 'Tests failed'}}
if($TestsOnly){return}

Add-Type -AssemblyName System.IO.Compression.FileSystem
$mc='D:\game\mcmod\1\.minecraft'
$mods=Join-Path $mc 'versions\转生到蛊界就要拿出真本事\mods'
$libraries=Join-Path $mc 'libraries'
$profilePath=Join-Path $mc 'versions\shengxian-0.3.95-model-test\shengxian-0.3.95-model-test.json'
$profile=if(Test-Path -LiteralPath $profilePath){Get-Content -LiteralPath $profilePath -Raw | ConvertFrom-Json}else{@{libraries=@()}}
$cp=[Collections.Generic.List[string]]::new()
foreach($rel in @("net\neoforged\neoforge\$NeoForgeVersion\neoforge-$NeoForgeVersion-client.jar",'net\minecraft\client\1.21.1-20240808.144430\client-1.21.1-20240808.144430-srg.jar',"net\neoforged\neoforge\$NeoForgeVersion\neoforge-$NeoForgeVersion-universal.jar")){
    $p=Join-Path $libraries $rel;if(!(Test-Path -LiteralPath $p)){throw "Missing $p"};$cp.Add($p)
}
foreach($lib in $profile.libraries){$rel=$lib.downloads.artifact.path;if($rel){$p=Join-Path $libraries $rel;if((Test-Path -LiteralPath $p) -and $p -notmatch 'net[\\/]neoforged[\\/]neoforge'){$cp.Add($p)}}}
if(!(Test-Path -LiteralPath $profilePath)){
    # Reuse the last frozen library paths if the user's launcher profile was removed.
    # Never carry its native mod input into a build for another version.
    $previous=(Get-Content -LiteralPath "$root\build\classpath.txt" -Raw -Encoding UTF8).Trim() -split ';'
    foreach($p in $previous){
        if($p -match '[\\/]build[\\/]inputs[\\/]|compat-10[24][\\/]guzhenren-10[24]-inner\.jar|net[\\/]neoforged[\\/]neoforge'){continue}
        if(!(Test-Path -LiteralPath $p)){throw "Frozen library missing: $p"}
        $cp.Add($p)
    }
}
$deps=Join-Path $root 'build\dependencies'
New-Item -ItemType Directory -Path $deps -Force | Out-Null
$extraPath=Join-Path $deps 'mixinextras-neoforge-0.5.5.jar'
$nfZip=[IO.Compression.ZipFile]::OpenRead((Join-Path $libraries "net\neoforged\neoforge\$NeoForgeVersion\neoforge-$NeoForgeVersion-universal.jar"))
try{[IO.Compression.ZipFileExtensions]::ExtractToFile($nfZip.GetEntry('META-INF/jarjar/mixinextras-neoforge-0.5.5.jar'),$extraPath,$true)}finally{$nfZip.Dispose()}
$cp.Add($extraPath)
$curios=Get-ChildItem -LiteralPath "$root\build\runtime-259-test\mods" -Filter 'curios-*.jar' | Select-Object -First 1
if(!$curios){throw 'Actual Curios 9.5.1 dependency missing from isolated runtime'}
$cp.Add($curios.FullName)
$nested=[Collections.Generic.List[string]]::new()
$nativeName=if($Variant -eq '1122'){'guzhenren-1122-inner.jar'}elseif($Variant -eq '104'){'guzhenren-104-inner.jar'}else{'guzhenren蛊真人模组本体9.8.jar'}
foreach($name in @($nativeName,'[莱特兰-恶意] l2hostility-3.0.18.jar','l2library-3.0.10.jar')){
    $inputs=Join-Path $root 'build\inputs';New-Item -ItemType Directory -Path $inputs -Force | Out-Null
    $p=if($Variant -eq '1122' -and $name -eq $nativeName){Join-Path $root "build\compat-1122\$name"}elseif($Variant -eq '104' -and $name -eq $nativeName){Join-Path $root "build\compat-104\$name"}else{Join-Path $inputs $name}
    if($Variant -eq '1122' -and $name -eq $nativeName -and (Get-FileHash -LiteralPath $p -Algorithm SHA256).Hash -ne '005FE6FC4F89C8ECC9F51BC805D4868112B9472750F1E381067EE6ACC5714E72'){throw '11.22 inner SHA256 mismatch'}
    if($Variant -eq '104' -and $name -eq $nativeName -and (Get-FileHash -LiteralPath $p -Algorithm SHA256).Hash -ne 'B6D314D3810B8BC5FCFDBC4F588DB8721F0EFDFC14D27A0A06D88143A01FE2BC'){throw '10.4 inner SHA256 mismatch'}
    if(!(Test-Path -LiteralPath $p)){
        $source=Join-Path $mods $name
        if(!(Test-Path -LiteralPath $source) -and $name -eq 'guzhenren蛊真人模组本体9.8.jar'){$source=Join-Path $mods "$name.disabled"}
        if(!(Test-Path -LiteralPath $source)){throw "Missing $source"}
        Copy-Item -LiteralPath $source -Destination $p
    }
    if($name -eq 'guzhenren蛊真人模组本体9.8.jar' -and (Get-FileHash -LiteralPath $p -Algorithm SHA256).Hash -ne '50219570D6CCC77072DEDC885840475C827C0A8469061565A8E494F5F808E0D9'){throw '9.8 SHA256 mismatch'}
    if($name -like '*l2hostility*' -and (Get-FileHash -LiteralPath $p -Algorithm SHA256).Hash -ne '8821952B49C5E9B1980B4D7CCECBCFA8E957204D39AC62D8D40DFF34FAAAF780'){throw 'L2Hostility SHA256 mismatch'}
    $cp.Add($p)
    $z=[IO.Compression.ZipFile]::OpenRead($p)
    try{foreach($e in $z.Entries){if($e.FullName.EndsWith('.jar')){
        $target=Join-Path $deps $e.Name
        [IO.Compression.ZipFileExtensions]::ExtractToFile($e,$target,$true)
        $nested.Add($target)
    }}}finally{$z.Dispose()}
}
# Resolve the highest bundled L2Core once; never include the 10.x inner Guzhenren jar.
$core=$nested | Where-Object { [IO.Path]::GetFileName($_) -like 'l2core-*' } | Sort-Object -Descending | Select-Object -First 1
foreach($p in $nested){if([IO.Path]::GetFileName($p) -notlike 'l2core-*' -or $p -eq $core){$cp.Add($p)}}
$cp=@($cp | Select-Object -Unique)
$cp | ForEach-Object {Get-FileHash -LiteralPath $_ -Algorithm SHA256} | Select-Object Path,Hash | ConvertTo-Json | Set-Content -LiteralPath 'build/dependency-lock.json' -Encoding utf8
$out=Join-Path $root 'build\hundred-classes'
if(Test-Path -LiteralPath $out){
    $resolved=(Resolve-Path -LiteralPath $out).Path
    if($resolved -ne "$root\build\hundred-classes"){throw 'Unexpected classes path'}
    Remove-Item -LiteralPath $resolved -Recurse -Force
}
New-Item -ItemType Directory -Path $out -Force | Out-Null
$sources=Get-ChildItem -LiteralPath "$root\src\main\java" -Recurse -Filter '*.java' | Select-Object -ExpandProperty FullName
& $javac -encoding UTF-8 --release 21 -proc:none -d $out -cp ($cp -join ';') @sources
if($LASTEXITCODE){throw 'Mod compilation failed'}
$cp -join ';' | Set-Content -LiteralPath 'build/classpath.txt' -Encoding utf8
Write-Output "Java21 full compilation PASS ($($sources.Count) sources)"
& "$PSScriptRoot\package.ps1" -Variant $Variant
