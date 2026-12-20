param(
    [switch]$Build
)

# 把 art\ 里画好的贴图校验尺寸后拷回游戏资源目录。
# 用法：pwsh -NoProfile -File art\应用贴图.ps1 [-Build]

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$artDir = Join-Path $root 'art'
$resDir = Join-Path $root 'src\main\resources\assets\psyche'
$itemSrc = Join-Path $resDir 'textures\item'
$iconSrc = Join-Path $resDir 'icon.png'

Add-Type -AssemblyName System.Drawing

function Get-Size($path) {
    $img = [System.Drawing.Image]::FromFile($path)
    try { return @{ W = $img.Width; H = $img.Height } } finally { $img.Dispose() }
}

$ok = 0
$bad = 0

# ---- 物品贴图 ----
$itemsDir = Join-Path $artDir 'items'
if (Test-Path $itemsDir) {
    Get-ChildItem -LiteralPath $itemsDir -Filter *.png | ForEach-Object {
        $name = $_.Name
        $size = Get-Size $_.FullName
        if ($size.W -ne $size.H) {
            Write-Host "  X $name : 必须是正方形，现在 $($size.W)x$($size.H)" -ForegroundColor Red
            $bad++
            return
        }
        if ($size.W -ne 16 -and $size.W -ne 32) {
            Write-Host "  X $name : 物品贴图只能是 16x16 或 32x32，现在 $($size.W)x$($size.H)" -ForegroundColor Red
            $bad++
            return
        }
        $target = Join-Path $itemSrc $name
        Copy-Item -LiteralPath $_.FullName -Destination $target -Force
        Write-Host "  OK $name ($($size.W)x$($size.H)) -> textures\item" -ForegroundColor Green
        $ok++
    }
}

# ---- 模组图标 ----
$iconDir = Join-Path $artDir 'icon'
if (Test-Path $iconDir) {
    $icon = Get-ChildItem -LiteralPath $iconDir -Filter *.png | Where-Object { $_.Name -eq 'icon_128.png' }
    if ($icon) {
        $size = Get-Size $icon.FullName
        if ($size.W -ne $size.H -or $size.W -lt 64) {
            Write-Host "  X icon_128.png : 必须正方形且不小于 64x64，现在 $($size.W)x$($size.H)" -ForegroundColor Red
            $bad++
        } else {
            Copy-Item -LiteralPath $icon.FullName -Destination $iconSrc -Force
            Write-Host "  OK icon_128.png ($($size.W)x$($size.H)) -> icon.png" -ForegroundColor Green
            $ok++
        }
    }
}

Write-Host ""
Write-Host "完成：$ok 张已应用，$bad 张有问题。" -ForegroundColor Cyan
if ($bad -gt 0) {
    Write-Host "有问题的图没有拷进去，改好尺寸再跑一次即可。" -ForegroundColor Yellow
}

if ($Build) {
    Write-Host ""
    Write-Host "开始构建…" -ForegroundColor Cyan
    $wrapper = Join-Path $root 'gradlew.bat'
    if (-not (Test-Path $wrapper)) {
        Write-Host "没找到 gradlew.bat，跳过构建（贴图已经拷好了）" -ForegroundColor Yellow
        return
    }
    Push-Location $root
    try {
        & $wrapper build --console=plain
        if ($LASTEXITCODE -eq 0) {
            Write-Host "构建成功，产物在 build\libs\" -ForegroundColor Green
        } else {
            Write-Host "构建失败，看上面的报错" -ForegroundColor Red
        }
    } finally {
        Pop-Location
    }
}
