[CmdletBinding()]
param([switch]$StopOnly)
$ErrorActionPreference='Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)
$OutputEncoding=[Console]::OutputEncoding
$pkg='local.y700.nr'
$expected='076CE37F046C9D0719920088A1EB8D2DB31B9F6943E8D0A113ADF356F71C4334'
$archive=Join-Path (Split-Path -Parent $PSScriptRoot) 'Y700-5G.apk'
$adbPath='C:\Program Files (x86)\platform-tools\adb.exe'
$inside="custom($pkg/.InternalTile)"
$physical="custom($pkg/.SimTile)"
function Invoke-Y700Shell {
    param([Parameter(Mandatory=$true)][string] $Command,[switch] $Optional)
    $result=& $adbPath -t $transport shell $Command
    if($LASTEXITCODE -ne 0 -and !$Optional) {throw '平板未完成操作。请确认USB连接正常、屏幕已解锁，然后重试。'}
    return ($result -join [Environment]::NewLine).Trim()
}
function Get-Y700Bridge {
    $reply=Invoke-Y700Shell "$bridge status 2>/dev/null" -Optional
    if ($reply -match '(?m)^OK\s*$' -and $reply -match 'slot=1 ') {return $reply}
    return ''
}
function Get-Y700Tiles {
    return (Invoke-Y700Shell 'settings get secure sysui_qs_tiles')
}
function Add-Y700Tile {
    param([string]$Tile)
    Invoke-Y700Shell "cmd statusbar add-tile $pkg/.$Tile" | Out-Null
    Start-Sleep -Milliseconds 700
}
function Reset-Y700Tile {
    param([string]$Tile)
    Invoke-Y700Shell "cmd statusbar remove-tile $pkg/.$Tile" | Out-Null
    Start-Sleep -Milliseconds 650
    Add-Y700Tile $Tile
}
function Repair-Y700Tiles {
    $initial=Get-Y700Tiles
    $entries=@($initial -split ',')
    if(!$initial -or $initial -eq 'null') { Write-Host '请在控制中心编辑页添加两个5G按钮。';return }
    $diag=Invoke-Y700Shell 'dumpsys activity service com.android.systemui/.SystemUIService | grep -F local.y700.nr' -Optional
    $reset=$false
    foreach($tile in @('SimTile','InternalTile')){
        $spec="custom($pkg/.$tile)"
        if($entries -notcontains $spec){Add-Y700Tile $tile}
        elseif($diag -match ([regex]::Escape($spec)+'[^\r\n]*,state=0,')){
            Write-Host '正在重新连接控制中心按钮…'
            Reset-Y700Tile $tile
            $reset=$true
        }
    }
    $after=Get-Y700Tiles
    if($reset -and $initial -ne $after -and $entries -contains $inside -and $entries -contains $physical) {
        $orig=($entries | Where-Object {$_ -ne $inside -and $_ -ne $physical}) -join ','
        $rest=(($after -split ',') | Where-Object {$_ -ne $inside -and $_ -ne $physical}) -join ','
        if($orig -eq $rest -and $initial -match '^[A-Za-z0-9_.$(),/-]+$'){
            Invoke-Y700Shell "cmd statusbar set-tiles '$initial'" -Optional | Out-Null
            Start-Sleep -Milliseconds 500
        }
    }
    $final=@((Get-Y700Tiles) -split ',')
    if($final -notcontains $inside -or $final -notcontains $physical) {
        Write-Host '如未显示按钮，请在控制中心编辑页添加。' -ForegroundColor Yellow
    }
}
try {
    Write-Host 'Y700无极  |  5G开关' -ForegroundColor Cyan
    if(!(Test-Path -LiteralPath $adbPath -PathType Leaf)){
        $adbPath=(Get-Command adb.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
        if(!$adbPath){throw '未找到adb.exe。请将Android SDK平台工具所在目录加入PATH，再重新运行。'}
    }
    $list=& $adbPath devices -l
    if($LASTEXITCODE -ne 0){throw 'ADB未能列出设备，请重新连接。'}
    $targets=@(foreach($line in $list){
        if($line -match '^\S+\s+device\s+.*\bmodel:TB324ZC\s+.*\btransport_id:(\d+)\s*$'){$Matches[1]}
    })
    if($targets.Count -eq 0){throw '没有找到已授权的Y700无极。请解锁平板、开启USB调试、连接数据线，允许本机调试后重试。'}
    if($targets.Count -ne 1){throw '找到多条Y700无极连接，请只保留一条再启动。'}
    $transport=$targets[0]
    if((Invoke-Y700Shell 'getprop ro.product.model') -ne 'TB324ZC' -or (Invoke-Y700Shell 'am get-current-user') -ne '0'){
        throw '设备或用户与当前版本不匹配，已停止。'
    }
    $path=Invoke-Y700Shell "pm path $pkg" -Optional
    if(!$path) {
        if($StopOnly) {Write-Host '应用未安装。';exit 0}
        if(!(Test-Path -LiteralPath $archive) -or (Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ne $expected){
            throw '请将原版Y700-5G.apk放在启动脚本旁，再重试。'
        }
        Write-Host '首次安装可能需要几十秒，请保持连接。'
        & $adbPath -t $transport install -r $archive
        if($LASTEXITCODE -ne 0){throw '安装未完成，请检查平板上的安装提示。'}
        $path=Invoke-Y700Shell "pm path $pkg"
    }
    if($path -notmatch '^package:(/data/app/[a-zA-Z0-9~_=./-]+/base\.apk)$'){throw '应用的安装位置不符合预期。'}
    $apk=$Matches[1]
    $digest=(Invoke-Y700Shell "sha256sum $apk") -split '\s+'
    if($digest[0] -ne $expected){throw '平板上的安装包版本不同。请先在平板上用配套APK覆盖安装，再运行同版启动脚本。'}
    $bridge="CLASSPATH=$apk app_process /system/bin $pkg.Bridge"
    $status=Get-Y700Bridge
    if($StopOnly){
        if($status){Invoke-Y700Shell "$bridge stop" | Out-Null}
        Write-Host 'USB辅助服务已停止。Shizuku独立运行，当前网络模式保持不变。'
        exit 0
    }
    if(!$status) {
        Write-Host '正在启动平板端辅助服务…'
        Invoke-Y700Shell "CLASSPATH=$apk nohup setsid app_process /system/bin --nice-name=y700.nr.bridge $pkg.Bridge </dev/null >/dev/null 2>&1 &" | Out-Null
        for($n=0;$n -lt 6 -and !$status;$n++){
            Start-Sleep -Milliseconds 650
            $status=Get-Y700Bridge
        }
    }
    if(!$status){throw '未能启动辅助服务。请确认平板已解锁。如刚升级系统，可能需要适配新版本。'}
    Invoke-Y700Shell "am start -W -n $pkg/.MainActivity" | Out-Null
    Start-Sleep -Milliseconds 1400
    Repair-Y700Tiles
    $status=Get-Y700Bridge
    if(!$status){throw '辅助服务中断，请重新运行。'}
    foreach($slot in @(1,0)) {
        $label=if($slot -eq 1){'内置流量卡'}else{'实体SIM卡'}
        if($status -match "slot=$slot sub=(-?\d+) data=(true|false) mask=(\d+) nr=(true|false) rat=(\d+)"){
            $network=if($Matches[3] -eq '0'){'卡片未就绪'}elseif($Matches[4] -eq 'true'){'5G自动'}else{'4G优先'}
            $tag=if($Matches[2] -eq 'true'){'  ·  默认上网卡'}else{''}
            Write-Host ("{0}    {1}{2}" -f $label,$network,$tag)
        }
    }
    Write-Host 'USB备用服务已连接，可以拔线。若已授权Shizuku，5G开关会优先使用它。' -ForegroundColor Green
    exit 0
} catch {
    Write-Host $_.Exception.Message -ForegroundColor Red
    exit 1
}
