param([ValidateSet('98','104','1122','sect')][string]$Variant='98')
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$root=Split-Path -Parent $PSScriptRoot
$version=((Get-Content -LiteralPath "$root\version.properties" | Where-Object {$_ -match '^version='}) -split '=',2)[1].Trim()
$nativeLabel=@{'98'='9.8';'104'='10.4';'1122'='11.22';'sect'='宗门更新'}[$Variant]
$libraryMixins=$Variant -in '1122','sect'
$registryLabel=if($libraryMixins){'11.22'}else{$nativeLabel}
$path=Join-Path $root "build\libs\蛊界100天-$version-$nativeLabel.jar"
New-Item -ItemType Directory -Path (Split-Path -Parent $path) -Force | Out-Null
# Write to a temporary file and replace the real jar only after a successful run,
# so a mid-way failure can never truncate an existing build artifact.
$tmp="$path.tmp"
if(Test-Path -LiteralPath $tmp){Remove-Item -LiteralPath $tmp -Force}
$stream=[IO.File]::Open($tmp,[IO.FileMode]::CreateNew)
$zip=[IO.Compression.ZipArchive]::new($stream,[IO.Compression.ZipArchiveMode]::Create)
# Windows PowerShell 5.1 has no [IO.Path]::GetRelativePath (that is a .NET Core API);
# compute the relative archive name from the known base path instead.
function Rel($base,$full){
    $b=$base.TrimEnd('\')
    if(!$full.StartsWith($b,[StringComparison]::OrdinalIgnoreCase)){throw "Not under base: $full"}
    return $full.Substring($b.Length+1).Replace('\','/')
}
$baseIds=[Collections.Generic.HashSet[string]]::new()
foreach($id in Get-Content -LiteralPath "$root\tools\entities-$registryLabel.txt"){if($id.Trim()){[void]$baseIds.Add($id.Trim())}}
function Add-Text($name,$text){$e=$zip.CreateEntry($name);$w=[IO.StreamWriter]::new($e.Open(),[Text.UTF8Encoding]::new($false));$w.Write($text);$w.Dispose()}
try{
    foreach($f in Get-ChildItem -LiteralPath "$root\build\hundred-classes" -Recurse -File){
        $name=Rel "$root\build\hundred-classes" $f.FullName
        if(!$libraryMixins -and $name -eq 'net/guzhenren/malice/mixin/Hundred1122BeastFleeMixin.class'){continue}
        # These four target 11.22-only library classes and are never registered on 10.4.
        # Omit their class files too, so the 10.4 artifact has no inert library bindings.
        if($Variant -eq '104' -and $name -match '^net/guzhenren/malice/mixin/Hundred1122(Death|Spring|NpcFilter|Goal)Mixin\.class$'){continue}
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,$f.FullName,$name) | Out-Null
    }
    foreach($f in Get-ChildItem -LiteralPath "$root\src\main\resources" -Recurse -File){
        $name=Rel "$root\src\main\resources" $f.FullName
        if($name -match '^data/(guzhenren|l2hostility)/tags/entity_type/') {
            $json=Get-Content -LiteralPath $f.FullName -Raw | ConvertFrom-Json
            $kept=@($json.values | Where-Object {$_ -notlike 'guzhenren:*' -or $baseIds.Contains($_.Substring(10))} | Select-Object -Unique)
            Add-Text $name (@{replace=$false;values=$kept} | ConvertTo-Json -Depth 8)
            continue
        }
        if($name -eq 'META-INF/neoforge.mods.toml'){
            # Read as UTF-8 explicitly: the file carries Chinese text and PS5.1 would otherwise
            # decode it with the ANSI code page, which also corrupts the __VARIANT_*__ markers.
            $t=[IO.File]::ReadAllText($f.FullName,[Text.Encoding]::UTF8).Replace('__VARIANT_LABEL__',$nativeLabel).Replace('__VARIANT_DESC__',"本体$nativeLabel（百天兽潮）")
            Add-Text $name $t
        }elseif($name -eq 'guzhenren_malice.mixins.json' -and $libraryMixins){
            $config=Get-Content -LiteralPath $f.FullName -Raw | ConvertFrom-Json
            $config.mixins+=@('Hundred1122DeathMixin','Hundred1122SpringMixin','Hundred1122NpcFilterMixin','Hundred1122GoalMixin','Hundred1122BeastFleeMixin')
            Add-Text $name ($config | ConvertTo-Json -Depth 8)
        }else{[IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,$f.FullName,$name) | Out-Null}
    }
    Add-Text 'malice_variant.txt' $Variant
}finally{$zip.Dispose();$stream.Dispose()}
Move-Item -LiteralPath $tmp -Destination $path -Force
Write-Output "Packaged: $path"
Get-FileHash -LiteralPath $path -Algorithm SHA256
