[CmdletBinding()]
param([Parameter(Mandatory=$true)][string]$Destination)
$ErrorActionPreference='Stop'
$chunkRoot=Join-Path $PSScriptRoot 'source\chunks'
$hashPath=Join-Path $PSScriptRoot 'source\SHA256.txt'
$chunks=@(Get-ChildItem -LiteralPath $chunkRoot -Filter 'part-*.b64' -File | Sort-Object Name)
if($chunks.Count -ne 12){throw "Esperados 12 blocos-fonte; encontrados: $($chunks.Count)."}
$parts=[System.Collections.Generic.List[string]]::new()
foreach($chunk in $chunks){
 $part=[IO.File]::ReadAllText($chunk.FullName).Trim()
 if([string]::IsNullOrWhiteSpace($part) -or $part -notmatch '^[A-Za-z0-9+/=]+$'){throw "Bloco inválido: $($chunk.Name)"}
 $parts.Add($part)
}
$expected=(Get-Content -LiteralPath $hashPath -Raw).Trim().Split(' ')[0].ToLowerInvariant()
$encoded=[string]::Concat($parts.ToArray())
$archiveBytes=$null
$actual=$null
if(($encoded.Length%4)-eq 0){
 try{$archiveBytes=[Convert]::FromBase64String($encoded)}catch{throw "Base64 inválido: $($_.Exception.Message)"}
 $sha=[Security.Cryptography.SHA256]::Create()
 try{$actual=([BitConverter]::ToString($sha.ComputeHash($archiveBytes))).Replace('-','').ToLowerInvariant()}finally{$sha.Dispose()}
}
if($actual-ne$expected){
 if(($encoded.Length%4)-ne 1){throw "SHA-256 divergente ou Base64 desalinhado. Esperado $expected."}
 # Localiza um caractere excedente no primeiro bloco pela comparação com o hash oficial.
 $first=$parts[0]
 $tail=[string]::Concat($parts.GetRange(1,$parts.Count-1).ToArray())
 $sha=[Security.Cryptography.SHA256]::Create()
 $found=$false
 try{
  for($i=0;$i -lt $first.Length;$i++){
   if($i -gt 0 -and $first[$i] -eq $first[$i-1]){continue}
   $candidate=$first.Remove($i,1)+$tail
   if(($candidate.Length%4)-ne 0){continue}
   try{$bytes=[Convert]::FromBase64String($candidate)}catch{continue}
   $candidateHash=([BitConverter]::ToString($sha.ComputeHash($bytes))).Replace('-','').ToLowerInvariant()
   if($candidateHash -eq $expected){
    $encoded=$candidate; $archiveBytes=$bytes; $actual=$candidateHash; $found=$true
    Write-Warning "Bloco 001 corrigido por validação criptográfica; caractere excedente na posição $($i+1)."
    break
   }
  }
 }finally{$sha.Dispose()}
 if(-not $found){throw "Não foi possível reparar os blocos: SHA-256 esperado $expected não encontrado."}
}
$dest=[IO.Path]::GetFullPath($Destination)
if(Test-Path -LiteralPath $dest){Remove-Item -LiteralPath $dest -Recurse -Force}
New-Item -ItemType Directory -Force -Path $dest|Out-Null
$archive=Join-Path $env:RUNNER_TEMP 'FireHomeBridge-PC-4.0.0.tar.xz'
[IO.File]::WriteAllBytes($archive,$archiveBytes)
& tar.exe -xf $archive -C $dest
if($LASTEXITCODE-ne 0){throw "tar.exe falhou: $LASTEXITCODE"}
$root=Join-Path $dest 'FireHomeManager-PC-4.0.0'
foreach($f in @('AndroidManifest.xml','BUILD-APK.ps1','INSTALAR-FIRE-HOME-MANAGER.ps1','REVERTER-MIGRACAO.ps1','src','res','tests','tests\Migration-Contract.Tests.ps1','CERTIFICADO-REFERENCIA-SHA256.txt')){
 if(-not(Test-Path -LiteralPath (Join-Path $root $f))){throw "Arquivo-fonte ausente: $f"}
}
& (Join-Path $PSScriptRoot 'APLICAR-IDENTIDADE-FIRE-HOME-BRIDGE.ps1') -SourceRoot $root
if(-not $?) {throw 'Falha ao aplicar identidade Fire Home Bridge.'}
foreach($f in @('AndroidManifest.xml','BUILD-APK.ps1','INSTALAR-FIRE-HOME-BRIDGE.ps1','REVERTER-MIGRACAO.ps1','src','res','tests','tests\Migration-Contract.Tests.ps1','CERTIFICADO-REFERENCIA-SHA256.txt')){
 if(-not(Test-Path -LiteralPath (Join-Path $root $f))){throw "Arquivo pós-migração ausente: $f"}
}
$utf8=[System.Text.UTF8Encoding]::new($false)
[IO.File]::AppendAllText($env:GITHUB_OUTPUT,"source_root=$root$([Environment]::NewLine)",$utf8)
[IO.File]::AppendAllText($env:GITHUB_OUTPUT,"source_sha256=$actual$([Environment]::NewLine)",$utf8)
Write-Host "Fonte íntegra e identidade Fire Home Bridge aplicada: $actual"
