# Shared checks for packaged resources and the pinned native archive.
$VerifyLibraryMixins=@('Hundred1122DeathMixin','Hundred1122SpringMixin','Hundred1122NpcFilterMixin','Hundred1122GoalMixin','Hundred1122BeastFleeMixin')

function Read-VerifyArchiveText($Entry) {
    $stream=$Entry.Open()
    $reader=[IO.StreamReader]::new($stream,[Text.UTF8Encoding]::new($false,$true),$false)
    try {$value=$reader.ReadToEnd()}
    catch {throw "Expected valid UTF-8: $($Entry.FullName)"}
    finally {$reader.Dispose()}
    if($value.Length -and $value[0] -eq [char]0xFEFF){throw "Unexpected BOM: $($Entry.FullName)"}
    return $value
}

function Assert-VerifyHash($Path,$Expected,$Label) {
    if(!(Test-Path -LiteralPath $Path -PathType Leaf)){throw "$Label missing: $Path"}
    if((Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash -ne $Expected){throw "$Label SHA256 mismatch: $Path"}
}

function Get-VerifyRegistryDump($Root,$Jar) {
    $dir=Join-Path $Root 'build/tools'
    if(!(Test-Path -LiteralPath $dir -PathType Container)){throw 'Extract a complete JDK21 into build/tools first.'}
    $jdk=Get-ChildItem -LiteralPath $dir -Directory -Filter 'jdk-21*' | Select-Object -First 1
    if(!$jdk){throw 'Extract a complete JDK21 into build/tools first.'}
    foreach($exe in @('java.exe','javac.exe','javap.exe')){
        if(!(Test-Path -LiteralPath (Join-Path $jdk.FullName "bin/$exe") -PathType Leaf)){throw "Incomplete JDK21 (missing $exe)"}
    }
    $javap=Join-Path $jdk.FullName 'bin/javap.exe'
    $version=(& $javap -version) -join ''
    if($LASTEXITCODE -or $version -notmatch '^21(?:\.|$)'){throw "Expected working Java 21 javap, got: $version"}
    $dump=(& $javap -p -c -classpath $Jar net.guzhenren.init.GuzhenrenModEntities) -join "`n"
    if($LASTEXITCODE -or !$dump){throw 'Cannot inspect the pinned native entity registry'}
    return $dump
}
