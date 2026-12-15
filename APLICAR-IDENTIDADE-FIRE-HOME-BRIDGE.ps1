[CmdletBinding()]
param([Parameter(Mandatory=$true)][string]$SourceRoot)
$ErrorActionPreference='Stop'
$root=[IO.Path]::GetFullPath($SourceRoot)
if(-not(Test-Path -LiteralPath (Join-Path $root 'AndroidManifest.xml'))){throw "Raiz-fonte inválida: $root"}
$replacements=[ordered]@{
 'com.fabiotrace.firehomemanager'='com.firehome.manager'
 'Fire Home Manager'='Fire Home Bridge'
 'FireHomeManager'='FireHomeBridge'
 'FIRE_HOME_MANAGER'='FIRE_HOME_BRIDGE'
 'FIRE-HOME-MANAGER'='FIRE-HOME-BRIDGE'
 'fire-home-manager'='fire-home-bridge'
 'firehomemanager'='firehomebridge'
}
$extensions=@('.java','.xml','.ps1','.md','.txt','.properties','.gradle','.json','.yml','.yaml','.bat','.cmd','.sh','.ini')
$changed=0
Get-ChildItem -LiteralPath $root -Recurse -File | Where-Object {$extensions -contains $_.Extension.ToLowerInvariant()} | ForEach-Object {
 $file=$_.FullName
 $content=[IO.File]::ReadAllText($file)
 $updated=$content
 foreach($key in $replacements.Keys){$updated=$updated.Replace($key,[string]$replacements[$key])}
 if($updated -cne $content){
  [IO.File]::WriteAllText($file,$updated,[System.Text.UTF8Encoding]::new($false))
  $changed++
 }
}
$moves=@{
 'src\com\fabiotrace\firehomemanager'='src\com\firehome\manager'
 'tests\com\fabiotrace\firehomemanager'='tests\com\firehome\manager'
}
foreach($oldRelative in $moves.Keys){
 $old=Join-Path $root $oldRelative
 $new=Join-Path $root $moves[$oldRelative]
 if(Test-Path -LiteralPath $old){
  New-Item -ItemType Directory -Force -Path (Split-Path -Parent $new) | Out-Null
  if(Test-Path -LiteralPath $new){throw "Destino de pacote já existe: $new"}
  Move-Item -LiteralPath $old -Destination $new
 }
}
Get-ChildItem -LiteralPath $root -Recurse -File | Where-Object {$_.Name -match 'FireHomeManager|FIRE-HOME-MANAGER|fire-home-manager'} | ForEach-Object {
 $newName=$_.Name.Replace('FireHomeManager','FireHomeBridge').Replace('FIRE-HOME-MANAGER','FIRE-HOME-BRIDGE').Replace('fire-home-manager','fire-home-bridge')
 if($newName -ne $_.Name){Rename-Item -LiteralPath $_.FullName -NewName $newName}
}
$remaining=@()
Get-ChildItem -LiteralPath $root -Recurse -File | Where-Object {$extensions -contains $_.Extension.ToLowerInvariant()} | ForEach-Object {
 $s=[IO.File]::ReadAllText($_.FullName)
 if($s.Contains('com.fabiotrace.firehomemanager') -or $s.Contains('Fire Home Manager') -or $s.Contains('FireHomeManager') -or $s.Contains('FIRE-HOME-MANAGER')){$remaining += $_.FullName}
}
if($remaining.Count){throw "Identidade antiga ainda encontrada: $($remaining -join '; ')"}
if(-not(Test-Path -LiteralPath (Join-Path $root 'src\com\firehome\manager\ProductIdentity.java'))){throw 'ProductIdentity.java não foi movido para com.firehome.manager.'}
if(-not(Test-Path -LiteralPath (Join-Path $root 'tests\com\firehome\manager\ProductIdentityTest.java'))){throw 'ProductIdentityTest.java não foi movido para com.firehome.manager.'}
Write-Host "Identidade Fire Home Bridge aplicada; arquivos de texto atualizados: $changed. Ícones e recursos binários preservados."
