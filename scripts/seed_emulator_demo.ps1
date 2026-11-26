param(
    [switch]$GenerateOnly,
    [switch]$CleanOld
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing

$repoRoot = Split-Path -Parent $PSScriptRoot
$demoAssetsDir = Join-Path $repoRoot "demo_assets"
$outDir = Join-Path $repoRoot "build\demo_seed_screenshots"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

function New-CardBitmap([int]$w, [int]$h, [string]$bgHex) {
    $bmp = New-Object System.Drawing.Bitmap($w, $h)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit
    $g.Clear([System.Drawing.ColorTranslator]::FromHtml($bgHex))
    return @{ Bitmap = $bmp; Graphics = $g }
}

function Draw-RoundedRect($g, $brush, [float]$x, [float]$y, [float]$w, [float]$h, [float]$r) {
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    $d = $r * 2
    $path.AddArc($x, $y, $d, $d, 180, 90)
    $path.AddArc($x + $w - $d, $y, $d, $d, 270, 90)
    $path.AddArc($x + $w - $d, $y + $h - $d, $d, $d, 0, 90)
    $path.AddArc($x, $y + $h - $d, $d, $d, 90, 90)
    $path.CloseFigure()
    $g.FillPath($brush, $path)
    $path.Dispose()
}

function Save-Screenshot([string]$fileName, [scriptblock]$drawBlock) {
    $ctx = New-CardBitmap 900 1440 "#F8F9FA"
    $g = $ctx.Graphics
    & $drawBlock $g
    $path = Join-Path $outDir $fileName
    $ctx.Bitmap.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $g.Dispose()
    $ctx.Bitmap.Dispose()
    Write-Host "  [OK] $fileName"
    return $path
}

Write-Host "Generating 4 crisp mobile screenshots in $outDir..."

$shotOrderHeadphones = Save-Screenshot "screenshot_order_headphones.png" {
    param($g)
    $dark = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#18181B"))
    $muted = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#52525B"))
    $accent = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#15803D"))
    $white = [System.Drawing.SolidBrush]::new([System.Drawing.Color]::White)
    $pill = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#DCFCE7"))
    $header = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#111827"))

    $g.FillRectangle($header, 0, 0, 900, 170)
    $g.DrawString("SoundPeak Store", (New-Object System.Drawing.Font("Segoe UI", 30, [System.Drawing.FontStyle]::Bold)), $white, 48, 70)

    Draw-RoundedRect $g $white 40 210 820 560 32
    Draw-RoundedRect $g $pill 80 250 310 56 28
    $g.DrawString("ORDER CONFIRMED", (New-Object System.Drawing.Font("Segoe UI", 18, [System.Drawing.FontStyle]::Bold)), $accent, 110, 263)
    $g.DrawString("Thanks for your order, Alex!", (New-Object System.Drawing.Font("Segoe UI", 32, [System.Drawing.FontStyle]::Bold)), $dark, 80, 335)
    $g.DrawString("Order #RCL-98421", (New-Object System.Drawing.Font("Segoe UI", 26, [System.Drawing.FontStyle]::Bold)), $accent, 80, 415)
    $g.DrawString("SoundPeak QuietPro ANC Headphones", (New-Object System.Drawing.Font("Segoe UI", 24, [System.Drawing.FontStyle]::Regular)), $dark, 80, 490)
    $g.DrawString("Midnight Black  |  Qty: 1", (New-Object System.Drawing.Font("Segoe UI", 20)), $muted, 80, 545)
    $g.DrawString("Total Paid: $189.00", (New-Object System.Drawing.Font("Segoe UI", 26, [System.Drawing.FontStyle]::Bold)), $dark, 80, 620)
    $g.DrawString("Estimated Delivery: Nov 28, 2026", (New-Object System.Drawing.Font("Segoe UI", 20)), $muted, 80, 690)
}

$shotPriceSneakers = Save-Screenshot "screenshot_price_sneakers.png" {
    param($g)
    $dark = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#0F172A"))
    $muted = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#475569"))
    $red = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#DC2626"))
    $white = [System.Drawing.SolidBrush]::new([System.Drawing.Color]::White)
    $blueBg = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#DBEAFE"))
    $badgeBg = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#FEE2E2"))

    Draw-RoundedRect $g $blueBg 40 60 820 500 36
    $g.DrawString("STRIDELAB", (New-Object System.Drawing.Font("Segoe UI", 42, [System.Drawing.FontStyle]::Bold)), $dark, 270, 260)
    Draw-RoundedRect $g $white 40 600 820 620 36
    Draw-RoundedRect $g $badgeBg 80 645 250 54 27
    $g.DrawString("PRICE DROP 24%", (New-Object System.Drawing.Font("Segoe UI", 17, [System.Drawing.FontStyle]::Bold)), $red, 102, 658)
    $g.DrawString("StrideLab CloudRunner Pro", (New-Object System.Drawing.Font("Segoe UI", 34, [System.Drawing.FontStyle]::Bold)), $dark, 80, 730)
    $g.DrawString("Running Sneakers - Ocean Blue", (New-Object System.Drawing.Font("Segoe UI", 22)), $muted, 80, 800)
    $g.DrawString("$129.99", (New-Object System.Drawing.Font("Segoe UI", 52, [System.Drawing.FontStyle]::Bold)), $red, 80, 880)
    $g.DrawString("Was $169.99  |  In Stock (Size 10)", (New-Object System.Drawing.Font("Segoe UI", 22)), $muted, 80, 995)
    $g.DrawString("Free 2-Day Express Shipping", (New-Object System.Drawing.Font("Segoe UI", 20)), $dark, 80, 1070)
}

$shotPriceEspresso = Save-Screenshot "screenshot_price_espresso.png" {
    param($g)
    $dark = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#1C1917"))
    $muted = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#57534E"))
    $amber = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#B45309"))
    $white = [System.Drawing.SolidBrush]::new([System.Drawing.Color]::White)
    $cream = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#FEF3C7"))

    Draw-RoundedRect $g $cream 40 60 820 460 36
    $g.DrawString("BARISTA PRO", (New-Object System.Drawing.Font("Segoe UI", 40, [System.Drawing.FontStyle]::Bold)), $amber, 250, 240)
    Draw-RoundedRect $g $white 40 560 820 620 36
    $g.DrawString("Breville Bambino Espresso Maker", (New-Object System.Drawing.Font("Segoe UI", 32, [System.Drawing.FontStyle]::Bold)), $dark, 80, 620)
    $g.DrawString("Brushed Stainless Steel", (New-Object System.Drawing.Font("Segoe UI", 22)), $muted, 80, 695)
    $g.DrawString("$249.00", (New-Object System.Drawing.Font("Segoe UI", 52, [System.Drawing.FontStyle]::Bold)), $dark, 80, 780)
    $g.DrawString("Lowest price in 30 days (Was $299.95)", (New-Object System.Drawing.Font("Segoe UI", 22)), $amber, 80, 895)
    $g.DrawString("KitchenHub Online  |  4.8 Stars (2,410)", (New-Object System.Drawing.Font("Segoe UI", 20)), $muted, 80, 970)
}

$shotOrderConcert = Save-Screenshot "screenshot_order_concert.png" {
    param($g)
    $dark = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#1E1B4B"))
    $muted = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#4338CA"))
    $white = [System.Drawing.SolidBrush]::new([System.Drawing.Color]::White)
    $lav = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml("#E0E7FF"))

    $g.FillRectangle($dark, 0, 0, 900, 240)
    $g.DrawString("LIVE PASS TICKETS", (New-Object System.Drawing.Font("Segoe UI", 30, [System.Drawing.FontStyle]::Bold)), $white, 48, 95)
    Draw-RoundedRect $g $white 40 280 820 620 36
    Draw-RoundedRect $g $lav 80 325 320 54 27
    $g.DrawString("CONFIRMATION #TKT-7741", (New-Object System.Drawing.Font("Segoe UI", 17, [System.Drawing.FontStyle]::Bold)), $muted, 100, 338)
    $g.DrawString("Indie Acoustic Night", (New-Object System.Drawing.Font("Segoe UI", 34, [System.Drawing.FontStyle]::Bold)), $dark, 80, 420)
    $g.DrawString("Section B  |  Row 4  |  Seats 11-12", (New-Object System.Drawing.Font("Segoe UI", 23)), $dark, 80, 500)
    $g.DrawString("Dec 12, 2026 at 7:30 PM", (New-Object System.Drawing.Font("Segoe UI", 22)), $muted, 80, 570)
    $g.DrawString("Total Paid: $94.50", (New-Object System.Drawing.Font("Segoe UI", 26, [System.Drawing.FontStyle]::Bold)), $dark, 80, 660)
}

if ($GenerateOnly) {
    Write-Host "GenerateOnly mode complete."
    exit 0
}

$adb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
if (-not (Test-Path $adb)) {
    throw "adb.exe not found at $adb"
}

if ($CleanOld) {
    Write-Host "Cleaning previous demo images on emulator..."
    & $adb shell "rm -rf /sdcard/Pictures/RecallDemo /sdcard/Pictures/Screenshots/screenshot_*.png"
}

& $adb shell "mkdir -p /sdcard/Pictures/RecallDemo /sdcard/Pictures/Screenshots"

# Push photorealistic AI-generated demo assets (Camera/Gallery photos)
if (Test-Path $demoAssetsDir) {
    Get-ChildItem $demoAssetsDir -File | ForEach-Object {
        $remote = "/sdcard/Pictures/RecallDemo/$($_.Name)"
        Write-Host "Pushing $($_.Name) -> $remote"
        & $adb push $_.FullName $remote | Out-Null
        & $adb shell "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$remote" | Out-Null
    }
}

# Push crisp mobile screenshots
$shots = @($shotOrderHeadphones, $shotPriceSneakers, $shotPriceEspresso, $shotOrderConcert)
foreach ($s in $shots) {
    $name = Split-Path -Leaf $s
    $remote = "/sdcard/Pictures/Screenshots/$name"
    Write-Host "Pushing $name -> $remote"
    & $adb push $s $remote | Out-Null
    & $adb shell "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$remote" | Out-Null
}

Write-Host "Done! All photorealistic demo photos + mobile screenshots pushed and MediaStore scan triggered."
