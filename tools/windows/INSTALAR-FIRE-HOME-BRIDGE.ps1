[CmdletBinding()]
param(
    [string]$Device = '',
    [string]$AdbPath = '',
    [switch]$Configurar
)
$ErrorActionPreference = 'Stop'
$Package = 'com.firehome.manager'
$Apk = Join-Path $PSScriptRoot 'FireHomeBridge.apk'
$Expected = (Get-Content -LiteralPath (Join-Path $PSScriptRoot 'SHA256.txt') -Raw).Trim()
if ($Expected -notmatch '^[0-9a-f]{64}$' -or (Get-FileHash -LiteralPath $Apk -Algorithm SHA256).Hash -ne $Expected) {
    throw 'SHA-256 divergente. Instalacao cancelada.'
}

if (!$AdbPath) {
    $candidates = @(
        'C:\ProjectivyBridge-Dependencias\android-sdk\platform-tools\adb.exe'
        'C:\ProjectivyBridge-Dependencias\platform-tools\adb.exe'
        'C:\FireHomeBridge-Dependencies\android-sdk\platform-tools\adb.exe'
        "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
        "$env:LOCALAPPDATA\FireHome\platform-tools\adb.exe"
        (Get-Command adb.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
    )
    $AdbPath = $candidates | Where-Object { $_ -and (Test-Path -LiteralPath $_ -PathType Leaf) } | Select-Object -First 1
}
if (!$AdbPath -or !(Test-Path -LiteralPath $AdbPath -PathType Leaf)) {
    throw 'ADB ausente. Instale Android SDK Platform Tools ou informe -AdbPath.'
}
if (!$Device) { $Device = Read-Host 'IPv4 do Fire TV exibido nas configuracoes de rede' }
if ($Device -notmatch '^(?<ip>(?:\d{1,3}\.){3}\d{1,3})(?::(?<port>\d{1,5}))?$') {
    throw 'Informe um IPv4 valido com porta opcional.'
}
$port = if ($Matches.port) { [int]$Matches.port } else { 5555 }
$octets = @($Matches.ip.Split('.') | ForEach-Object { [int]$_ })
if (@($octets | Where-Object { $_ -gt 255 }).Count -or $port -lt 1 -or $port -gt 65535) {
    throw 'Endereco ou porta invalida.'
}
$Device = ($octets -join '.') + ':' + $port

function Invoke-FireAdb([string[]]$Arguments) {
    $result = & $AdbPath -s $Device @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Falha ADB em $($Arguments[0]). Confira a autorizacao na TV." }
    return ($result | Out-String).Trim()
}

& $AdbPath connect $Device
if ($LASTEXITCODE -ne 0 -or (Invoke-FireAdb @('get-state')) -ne 'device') {
    throw 'Sem conexao autorizada. Aceite a solicitacao na TV e tente novamente.'
}
$maker = Invoke-FireAdb @('shell','getprop','ro.product.manufacturer')
$model = Invoke-FireAdb @('shell','getprop','ro.product.model')
$user = Invoke-FireAdb @('shell','am','get-current-user')
if ($maker -ne 'Amazon' -or $model -notmatch '^AFT[A-Z0-9]+$' -or $user -ne '0') {
    throw 'Destino recusado. Esperado Amazon Fire TV com usuario 0.'
}
Write-Host "Destino confirmado: $maker $model ($Device)."
$services = Invoke-FireAdb @('shell','settings','get','secure','enabled_accessibility_services')
if ($services -match '(^|:)tv\.dumbtv\.home/') {
    throw 'Pause o Guard antigo e verifique a restauracao do alarme antes da migracao.'
}
$installed = Invoke-FireAdb @('install','-r',$Apk)
if ($installed -notmatch '(?m)^Success\s*$') { throw "Instalacao nao confirmada. $installed" }
Write-Host 'APK instalado. Dados existentes preservados.'
if ($Configurar) {
    foreach ($perm in @('android.permission.READ_LOGS','android.permission.WRITE_SECURE_SETTINGS')) {
        Invoke-FireAdb @('shell','pm','grant',$Package,$perm) | Out-Null
        $details = Invoke-FireAdb @('shell','dumpsys','package',$Package)
        if ($details -notmatch ([regex]::Escape($perm) + ':\s*granted=true\b')) {
            throw "APK instalado. Permissao nao confirmada: $perm"
        }
    }
    Invoke-FireAdb @('shell','dumpsys','deviceidle','whitelist',('+' + $Package)) | Out-Null
    $power = Invoke-FireAdb @('shell','dumpsys','deviceidle','whitelist')
    if ($power -notmatch '(?m)^[^,]+,com\.firehome\.manager,') {
        throw 'APK instalado. Excecao de energia nao confirmada.'
    }
    Write-Host 'Permissoes e excecao de energia confirmadas.'
}
$launch = Invoke-FireAdb @('shell','am','start','-n',($Package + '/.ManagerActivity'))
if ($launch -match '(?im)^Error') { throw 'APK instalado. Confira a abertura na TV.' }
Write-Host 'Confira o estado do Guard na TV. O instalador preserva a lista de acessibilidade.'
