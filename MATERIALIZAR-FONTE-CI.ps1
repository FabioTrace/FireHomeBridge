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
$encoded=[string]::Concat($parts.ToArray())
if(($encoded.Length%4)-ne 0){throw 'Base64 truncado ou desalinhado.'}
try{$archiveBytes=[Convert]::FromBase64String($encoded)}catch{throw "Base64 inválido: $($_.Exception.Message)"}
$expected=(Get-Content -LiteralPath $hashPath -Raw).Trim().Split(' ')[0].ToLowerInvariant()
$sha=[Security.Cryptography.SHA256]::Create()
try{$actual=([BitConverter]::ToString($sha.ComputeHash($archiveBytes))).Replace('-','').ToLowerInvariant()}finally{$sha.Dispose()}
if($actual-ne$expected){throw "SHA-256 divergente. Esperado $expected; obtido $actual"}
$dest=[IO.Path]::GetFullPath($Destination)
if(Test-Path -LiteralPath $dest){Remove-Item -LiteralPath $dest -Recurse -Force}
New-Item -ItemType Directory -Force -Path $dest|Out-Null
$archive=Join-Path $env:RUNNER_TEMP 'FireHomeManager-PC-4.0.0.tar.xz'
[IO.File]::WriteAllBytes($archive,$archiveBytes)
& tar.exe -xf $archive -C $dest
if($LASTEXITCODE-ne 0){throw "tar.exe falhou: $LASTEXITCODE"}
$root=Join-Path $dest 'FireHomeManager-PC-4.0.0'
foreach($f in @('AndroidManifest.xml','BUILD-APK.ps1','INSTALAR-FIRE-HOME-MANAGER.ps1','REVERTER-MIGRACAO.ps1','src','res','tests','tests\Migration-Contract.Tests.ps1','CERTIFICADO-REFERENCIA-SHA256.txt')){
 if(-not(Test-Path -LiteralPath (Join-Path $root $f))){throw "Arquivo-fonte ausente: $f"}
}
$utf8=[System.Text.UTF8Encoding]::new($false)
[IO.File]::AppendAllText($env:GITHUB_OUTPUT,"source_root=$root$([Environment]::NewLine)",$utf8)
[IO.File]::AppendAllText($env:GITHUB_OUTPUT,"source_sha256=$actual$([Environment]::NewLine)",$utf8)
Write-Host "Fonte íntegra: $actual"
