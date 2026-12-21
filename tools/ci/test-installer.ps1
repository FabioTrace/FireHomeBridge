# Windows PowerShell 5.1. Simulate ADB responses without connecting to a device.
$ErrorActionPreference = 'Stop'
$root = Join-Path $PWD 'build\installer-test'
New-Item -ItemType Directory -Path $root -Force | Out-Null
$script = Join-Path $root 'install.ps1'
Copy-Item 'tools\windows\INSTALAR-FIRE-HOME-BRIDGE.ps1' $script
$apk = Join-Path $root 'FireHomeBridge.apk'
Copy-Item 'build\aligned.apk' $apk
$checksum = Join-Path $root 'SHA256.txt'
(Get-FileHash $apk -Algorithm SHA256).Hash | Set-Content $checksum -Encoding ASCII
$fake = Join-Path $root 'fake.ps1'
$log = Join-Path $root 'calls.txt'
@'
$cmd = $args -join ' '
Add-Content (Join-Path $PSScriptRoot 'calls.txt') $cmd
if ($cmd -eq 'connect 192.0.2.1:5555') { exit 0 }
if (!$cmd.StartsWith('-s 192.0.2.1:5555 ')) { throw 'Wrong serial' }
switch -Regex ($cmd) {
    'get-state$'            { 'device' }
    'manufacturer$'         { $env:ADB_TEST_MAKER }
    'product.model$'        { 'AFTSSS' }
    'get-current-user$'     { $env:ADB_TEST_USER }
    'enabled_accessibility_services$' { $env:ADB_TEST_SERVICES }
    'install -r '           { 'Success' }
    'pm grant '             { }
    'dumpsys package '      { 'android.permission.READ_LOGS: granted=true'; 'android.permission.WRITE_SECURE_SETTINGS: granted=true' }
    'deviceidle whitelist'  { 'user,com.firehome.manager,10009' }
    'am start '             { 'Starting' }
    default                 { throw 'Unexpected ADB operation' }
}
exit 0
'@ | Set-Content $fake -Encoding ASCII

function Test-Rejection([string]$Reason) {
    Remove-Item $log -ErrorAction SilentlyContinue
    try {
        & $script -AdbPath $fake -Device '192.0.2.1' -Configurar
        throw 'Expected installer to abort'
    } catch {
        if ($_.Exception.Message -notlike "*$Reason*") { throw }
    }
    if ((Test-Path $log) -and (Select-String -Path $log -Pattern ' install | pm grant | am start ')) {
        throw 'Unexpected change on rejected device'
    }
}
$env:ADB_TEST_MAKER = 'Other'
$env:ADB_TEST_USER = '0'
$env:ADB_TEST_SERVICES = 'null'
Test-Rejection 'Destino recusado'
$env:ADB_TEST_MAKER = 'Amazon'
$env:ADB_TEST_USER = '10'
Test-Rejection 'Destino recusado'
$env:ADB_TEST_USER = '0'
$env:ADB_TEST_SERVICES = 'tv.dumbtv.home/.Guard'
Test-Rejection 'Guard antigo'
$env:ADB_TEST_SERVICES = 'com.spocky.projengmenu/.services.ProjectivyAccessibilityService'
Remove-Item $log
& $script -AdbPath $fake -Device '192.0.2.1'
if (!(Select-String -Path $log -Pattern ' install -r ') -or (Select-String -Path $log -Pattern ' pm grant ')) {
    throw 'Unexpected default installer behavior'
}
& $script -AdbPath $fake -Device '192.0.2.1:5555' -Configurar
if (@(Select-String -Path $log -Pattern ' pm grant ').Count -ne 2) { throw 'Grant count' }
'bad' | Set-Content $checksum
Test-Rejection 'SHA-256 divergente'
if (Test-Path $log) { throw 'ADB invoked before hash verification' }
Write-Host 'Installer checks passed.'
