param([Parameter(Mandatory)][string]$Archive,[Parameter(Mandatory)][string]$Destination)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$expected=[IO.Path]::GetFullPath((Join-Path $root 'build\tools'))
if([IO.Path]::GetFullPath($Destination) -ne $expected){throw 'JDK destination must be project build/tools'}
Expand-Archive -LiteralPath $Archive -DestinationPath $Destination -Force
