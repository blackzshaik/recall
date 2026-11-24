<#
.SYNOPSIS
    Generates 5 crisp synthetic demo PNGs for Recall (#BuildHybridAI 2026) and pushes them
    to a connected Android emulator/device, then triggers MediaStore indexing.

.EXAMPLE
    .\scripts\seed_emulator_demo.ps1
    .\scripts\seed_emulator_demo.ps1 -GenerateOnly
#>
[CmdletBinding()]
param(
    [switch]$GenerateOnly,
    [string]$OutputDir = ""
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($OutputDir)) {
    $OutputDir = Join-Path $PSScriptRoot "..\build\demo_seed"
}

Add-Type -AssemblyName System.Drawing

function New-Canvas {
    param(
        [int]$Width = 1080,
        [int]$Height = 1440,
        [System.Drawing.Color]$BackgroundColor
    )
    $bmp = New-Object System.Drawing.Bitmap($Width, $Height)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit
    $g.Clear($BackgroundColor)
    return @{ Bitmap = $bmp; Graphics = $g }
}

function Save-AndDispose {
    param(
        [hashtable]$Canvas,
        [string]$FilePath
    )
    $Canvas.Bitmap.Save($FilePath, [System.Drawing.Imaging.ImageFormat]::Png)
    $Canvas.Graphics.Dispose()
    $Canvas.Bitmap.Dispose()
}

function Draw-RoundedRect {
    param(
        [System.Drawing.Graphics]$Graphics,
        [System.Drawing.Brush]$FillBrush,
        [System.Drawing.Pen]$BorderPen,
        [float]$X,
        [float]$Y,
        [float]$Width,
        [float]$Height,
        [float]$Radius = 24
    )
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    $d = $Radius * 2
    $path.AddArc($X, $Y, $d, $d, 180, 90)
    $path.AddArc($X + $Width - $d, $Y, $d, $d, 270, 90)
    $path.AddArc($X + $Width - $d, $Y + $Height - $d, $d, $d, 0, 90)
    $path.AddArc($X, $Y + $Height - $d, $d, $d, 90, 90)
    $path.CloseFigure()
    if ($FillBrush) { $Graphics.FillPath($FillBrush, $path) }
    if ($BorderPen) { $Graphics.DrawPath($BorderPen, $path) }
    $path.Dispose()
}

function New-PrescriptionPng {
    param([string]$Path)
    $c = New-Canvas -Width 1080 -Height 1440 -BackgroundColor ([System.Drawing.Color]::FromArgb(245, 247, 250))
    $g = $c.Graphics

    $white = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White)
    $navy = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(20, 54, 93))
    $dark = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(30, 35, 42))
    $muted = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(95, 105, 120))
    $accent = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(14, 124, 123))
    $borderPen = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(215, 222, 232), 3)

    Draw-RoundedRect -Graphics $g -FillBrush $white -BorderPen $borderPen -X 70 -Y 80 -Width 940 -Height 1280 -Radius 30
    $g.FillRectangle($navy, 70, 80, 940, 170)

    $fClinic = New-Object System.Drawing.Font("Segoe UI", 34, [System.Drawing.FontStyle]::Bold)
    $fSub = New-Object System.Drawing.Font("Segoe UI", 20, [System.Drawing.FontStyle]::Regular)
    $fRx = New-Object System.Drawing.Font("Segoe UI", 54, [System.Drawing.FontStyle]::Bold)
    $fHeading = New-Object System.Drawing.Font("Segoe UI", 28, [System.Drawing.FontStyle]::Bold)
    $fBody = New-Object System.Drawing.Font("Segoe UI", 24, [System.Drawing.FontStyle]::Regular)
    $fLabel = New-Object System.Drawing.Font("Segoe UI", 19, [System.Drawing.FontStyle]::Bold)

    $g.DrawString("CITY CARE MEDICAL CLINIC", $fClinic, $white, 115, 115)
    $g.DrawString("Dr. Sarah Lin, MD  |  Internal Medicine  |  Oct 18, 2026", $fSub, $white, 118, 185)

    $g.DrawString("Rx", $fRx, $accent, 115, 290)
    $g.DrawString("Prescription #RX-448210", $fLabel, $muted, 250, 325)

    $g.DrawLine($borderPen, 115, 415, 965, 415)

    $g.DrawString("PATIENT: Alex Rivera", $fLabel, $dark, 115, 445)
    $g.DrawString("DATE ISSUED: October 18, 2026", $fLabel, $muted, 115, 490)

    $g.DrawString("Amoxicillin 500mg Capsules", $fHeading, $navy, 115, 580)
    $g.DrawString("DOSAGE & DIRECTIONS:", $fLabel, $accent, 115, 665)
    $g.DrawString("Take 1 capsule (500mg) by mouth", $fBody, $dark, 115, 715)
    $g.DrawString("three times daily for 10 days.", $fBody, $dark, 115, 765)
    $g.DrawString("Finish entire course with food or water.", $fBody, $muted, 115, 830)

    $g.DrawLine($borderPen, 115, 930, 965, 930)
    $g.DrawString("QTY: 30 Capsules   |   REFILLS: 0", $fLabel, $dark, 115, 965)
    $g.DrawString("PHARMACY: Harbor Health Pharmacy", $fBody, $muted, 115, 1025)
    $g.DrawString("Signed: Sarah Lin, MD", $fBody, $navy, 115, 1210)

    Save-AndDispose -Canvas $c -FilePath $Path
}

function New-OrderHeadphonesPng {
    param([string]$Path)
    $c = New-Canvas -Width 1080 -Height 1920 -BackgroundColor ([System.Drawing.Color]::FromArgb(246, 248, 252))
    $g = $c.Graphics

    $white = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White)
    $teal = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(13, 148, 136))
    $dark = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(24, 30, 41))
    $muted = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(100, 116, 139))
    $cardBorder = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(226, 232, 240), 3)

    $g.FillRectangle($teal, 0, 0, 1080, 260)

    $fBrand = New-Object System.Drawing.Font("Segoe UI", 34, [System.Drawing.FontStyle]::Bold)
    $fHeader = New-Object System.Drawing.Font("Segoe UI", 40, [System.Drawing.FontStyle]::Bold)
    $fTitle = New-Object System.Drawing.Font("Segoe UI", 28, [System.Drawing.FontStyle]::Bold)
    $fBody = New-Object System.Drawing.Font("Segoe UI", 24, [System.Drawing.FontStyle]::Regular)
    $fPrice = New-Object System.Drawing.Font("Segoe UI", 34, [System.Drawing.FontStyle]::Bold)

    $g.DrawString("SoundCraft Direct", $fBrand, $white, 70, 65)
    $g.DrawString("Order Confirmed", $fHeader, $white, 70, 140)

    Draw-RoundedRect -Graphics $g -FillBrush $white -BorderPen $cardBorder -X 60 -Y 320 -Width 960 -Height 500 -Radius 28
    $g.DrawString("ORDER #RCL-98421", $fTitle, $teal, 105, 370)
    $g.DrawString("Placed: Nov 14, 2026", $fBody, $muted, 105, 440)
    $g.DrawString("Estimated Delivery: Nov 26, 2026", $fBody, $dark, 105, 500)
    $g.DrawString("Carrier: Express Tracked Shipping", $fBody, $muted, 105, 560)
    $g.DrawString("Status: Shipped from Regional Hub", $fTitle, $dark, 105, 660)

    Draw-RoundedRect -Graphics $g -FillBrush $white -BorderPen $cardBorder -X 60 -Y 880 -Width 960 -Height 520 -Radius 28
    $g.DrawString("ITEMS IN YOUR ORDER", $fTitle, $muted, 105, 930)
    $g.DrawString("Sony WH-1000XM5 Wireless Headphones", $fTitle, $dark, 105, 1015)
    $g.DrawString("Color: Midnight Black  |  Qty: 1", $fBody, $muted, 105, 1080)
    $g.DrawLine($cardBorder, 105, 1175, 975, 1175)
    $g.DrawString("Order Total", $fTitle, $dark, 105, 1225)
    $g.DrawString('$348.00', $fPrice, $teal, 760, 1220)

    Save-AndDispose -Canvas $c -FilePath $Path
}

function New-PriceSneakersPng {
    param([string]$Path)
    $c = New-Canvas -Width 1080 -Height 1920 -BackgroundColor ([System.Drawing.Color]::White)
    $g = $c.Graphics

    $bgCard = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(241, 245, 249))
    $dark = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(15, 23, 42))
    $muted = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(100, 116, 139))
    $coral = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(225, 29, 72))
    $navy = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(30, 64, 175))
    $white = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White)

    Draw-RoundedRect -Graphics $g -FillBrush $bgCard -BorderPen $null -X 60 -Y 120 -Width 960 -Height 720 -Radius 36

    # Minimal sneaker silhouette graphic
    $soleBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(226, 232, 240))
    $shoeBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(30, 58, 138))
    $stripeBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(56, 189, 248))
    Draw-RoundedRect -Graphics $g -FillBrush $shoeBrush -BorderPen $null -X 230 -Y 380 -Width 600 -Height 210 -Radius 65
    Draw-RoundedRect -Graphics $g -FillBrush $soleBrush -BorderPen $null -X 210 -Y 555 -Width 640 -Height 65 -Radius 30
    $g.FillRectangle($stripeBrush, 370, 445, 260, 26)

    $fBadge = New-Object System.Drawing.Font("Segoe UI", 22, [System.Drawing.FontStyle]::Bold)
    $fTitle = New-Object System.Drawing.Font("Segoe UI", 38, [System.Drawing.FontStyle]::Bold)
    $fPrice = New-Object System.Drawing.Font("Segoe UI", 58, [System.Drawing.FontStyle]::Bold)
    $fBody = New-Object System.Drawing.Font("Segoe UI", 26, [System.Drawing.FontStyle]::Regular)

    Draw-RoundedRect -Graphics $g -FillBrush $coral -BorderPen $null -X 70 -Y 900 -Width 280 -Height 64 -Radius 32
    $g.DrawString("PRICE DROP", $fBadge, $white, 115, 914)

    $g.DrawString("StrideLab CloudRunner Pro", $fTitle, $dark, 70, 1010)
    $g.DrawString("Running Sneakers - Ocean Blue", $fBody, $muted, 70, 1085)

    $g.DrawString('$129.99', $fPrice, $coral, 70, 1190)
    $g.DrawString('List Price: $169.99 (Save 24%)', $fBody, $muted, 70, 1300)
    $g.DrawString("In Stock  |  Size 10  |  Free 2-Day Shipping", $fBody, $dark, 70, 1390)

    Draw-RoundedRect -Graphics $g -FillBrush $navy -BorderPen $null -X 70 -Y 1540 -Width 940 -Height 110 -Radius 28
    $g.DrawString('Add to Bag  -  $129.99', $fTitle, $white, 290, 1564)

    Save-AndDispose -Canvas $c -FilePath $Path
}

function Draw-SleevelessTopGraphic {
    param(
        [System.Drawing.Graphics]$Graphics,
        [System.Drawing.Color]$GarmentColor,
        [System.Drawing.Color]$ShadowColor,
        [int]$OffsetY = 260
    )
    $fill = New-Object System.Drawing.SolidBrush($GarmentColor)
    $shadow = New-Object System.Drawing.Pen($ShadowColor, 5)
    $hangerPen = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(120, 113, 108), 10)

    # Hanger hook + bar
    $Graphics.DrawArc($hangerPen, 505, $OffsetY - 125, 70, 70, 180, 220)
    $Graphics.DrawLine($hangerPen, 540, $OffsetY - 55, 315, $OffsetY + 20)
    $Graphics.DrawLine($hangerPen, 540, $OffsetY - 55, 765, $OffsetY + 20)

    # Sleeveless top polygon
    $points = [System.Drawing.Point[]]@(
        [System.Drawing.Point]::new(340, $OffsetY + 20),
        [System.Drawing.Point]::new(430, $OffsetY + 20),
        [System.Drawing.Point]::new(470, $OffsetY + 115),
        [System.Drawing.Point]::new(610, $OffsetY + 115),
        [System.Drawing.Point]::new(650, $OffsetY + 20),
        [System.Drawing.Point]::new(740, $OffsetY + 20),
        [System.Drawing.Point]::new(730, $OffsetY + 215),
        [System.Drawing.Point]::new(785, $OffsetY + 690),
        [System.Drawing.Point]::new(295, $OffsetY + 690),
        [System.Drawing.Point]::new(350, $OffsetY + 215)
    )
    $Graphics.FillPolygon($fill, $points)
    $Graphics.DrawPolygon($shadow, $points)

    # Subtle fabric drape lines
    $Graphics.DrawLine($shadow, 460, $OffsetY + 190, 440, $OffsetY + 660)
    $Graphics.DrawLine($shadow, 620, $OffsetY + 190, 640, $OffsetY + 660)

    $fill.Dispose()
    $shadow.Dispose()
    $hangerPen.Dispose()
}

function New-WardrobeOliveTopPng {
    param([string]$Path)
    $c = New-Canvas -Width 1080 -Height 1440 -BackgroundColor ([System.Drawing.Color]::FromArgb(247, 244, 238))
    $g = $c.Graphics

    Draw-SleevelessTopGraphic -Graphics $g `
        -GarmentColor ([System.Drawing.Color]::FromArgb(107, 124, 78)) `
        -ShadowColor ([System.Drawing.Color]::FromArgb(78, 92, 55)) `
        -OffsetY 270

    $muted = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(100, 96, 88))
    $fCaption = New-Object System.Drawing.Font("Segoe UI", 26, [System.Drawing.FontStyle]::Regular)
    $g.DrawString("My Closet - Olive Green Sleeveless Linen Top", $fCaption, $muted, 165, 1140)

    Save-AndDispose -Canvas $c -FilePath $Path
}

function New-StoreOliveTopPng {
    param([string]$Path)
    $c = New-Canvas -Width 1080 -Height 1440 -BackgroundColor ([System.Drawing.Color]::FromArgb(242, 243, 245))
    $g = $c.Graphics

    Draw-SleevelessTopGraphic -Graphics $g `
        -GarmentColor ([System.Drawing.Color]::FromArgb(115, 132, 84)) `
        -ShadowColor ([System.Drawing.Color]::FromArgb(84, 98, 59)) `
        -OffsetY 260

    # Store price tag
    $tagBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 251, 235))
    $tagBorder = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(180, 83, 9), 4)
    $dark = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(30, 30, 30))
    Draw-RoundedRect -Graphics $g -FillBrush $tagBrush -BorderPen $tagBorder -X 700 -Y 340 -Width 230 -Height 140 -Radius 18

    $fTag = New-Object System.Drawing.Font("Segoe UI", 24, [System.Drawing.FontStyle]::Bold)
    $fPrice = New-Object System.Drawing.Font("Segoe UI", 34, [System.Drawing.FontStyle]::Bold)
    $g.DrawString("NEW ARRIVAL", $fTag, $dark, 725, 360)
    $g.DrawString('$38.00', $fPrice, $dark, 745, 408)

    Save-AndDispose -Canvas $c -FilePath $Path
}

New-Item -ItemType Directory -Path $OutputDir -Force | Out-Null

$assets = @(
    @{ Name = "prescription_oct.png"; RemoteDir = "/sdcard/Pictures/RecallDemo"; Generator = { param($p) New-PrescriptionPng -Path $p } },
    @{ Name = "screenshot_order_headphones.png"; RemoteDir = "/sdcard/Pictures/Screenshots"; Generator = { param($p) New-OrderHeadphonesPng -Path $p } },
    @{ Name = "screenshot_price_sneakers.png"; RemoteDir = "/sdcard/Pictures/Screenshots"; Generator = { param($p) New-PriceSneakersPng -Path $p } },
    @{ Name = "wardrobe_olive_top.png"; RemoteDir = "/sdcard/Pictures/RecallDemo"; Generator = { param($p) New-WardrobeOliveTopPng -Path $p } },
    @{ Name = "store_olive_top.png"; RemoteDir = "/sdcard/Pictures/RecallDemo"; Generator = { param($p) New-StoreOliveTopPng -Path $p } }
)

Write-Host "Generating 5 synthetic Recall demo PNGs in $OutputDir..."
foreach ($asset in $assets) {
    $localPath = Join-Path $OutputDir $asset.Name
    & $asset.Generator $localPath
    Write-Host "  [OK] $($asset.Name)"
}

if ($GenerateOnly) {
    Write-Host "GenerateOnly specified; skipping adb push."
    exit 0
}

$adb = Get-Command adb -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source -First 1
if (-not $adb) {
    $sdkAdb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
    if (Test-Path $sdkAdb) { $adb = $sdkAdb }
}
if (-not $adb) {
    throw "adb not found on PATH or in $env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe."
}

$devices = & $adb devices | Select-String -Pattern "\tdevice$"
if (-not $devices) {
    throw "No connected Android emulator/device found. Start an emulator and re-run this script."
}

& $adb shell "mkdir -p /sdcard/Pictures/Screenshots /sdcard/Pictures/RecallDemo" | Out-Null

foreach ($asset in $assets) {
    $localPath = Join-Path $OutputDir $asset.Name
    $remotePath = "$($asset.RemoteDir)/$($asset.Name)"
    Write-Host "Pushing $($asset.Name) -> $remotePath"
    & $adb push $localPath $remotePath | Out-Null
    & $adb shell "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$remotePath" | Out-Null
}

Write-Host "Done! All 5 demo photos pushed and MediaStore scan broadcasts sent."
