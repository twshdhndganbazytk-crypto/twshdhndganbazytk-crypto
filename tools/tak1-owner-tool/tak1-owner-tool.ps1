param(
    [string]$Phone = ""
)

$ErrorActionPreference = "Stop"

function ConvertTo-Tak1AsciiDigitsStrict {
    param([string]$InputText)
    if ([string]::IsNullOrEmpty($InputText)) { return $null }
    $sb = New-Object System.Text.StringBuilder($InputText.Length)
    foreach ($ch in $InputText.ToCharArray()) {
        $code = [int][char]$ch
        if ($code -ge 0x0030 -and $code -le 0x0039) {
            [void]$sb.Append($ch)
        }
        elseif ($code -ge 0x06F0 -and $code -le 0x06F9) {
            [void]$sb.Append([char](0x0030 + ($code - 0x06F0)))
        }
        elseif ($code -ge 0x0660 -and $code -le 0x0669) {
            [void]$sb.Append([char](0x0030 + ($code - 0x0660)))
        }
        else {
            return $null
        }
    }
    return $sb.ToString()
}

function Get-Tak1ActivationDetails {
    param([string]$RawPhone)
    if ($null -eq $RawPhone -or $RawPhone.Length -ne 11) {
        throw "شماره موبایل باید دقیقاً ۱۱ رقم (بدون فاصله، حروف یا علامت) باشد. مثال: 09339509691"
    }
    $digits = ConvertTo-Tak1AsciiDigitsStrict -InputText $RawPhone
    if ($null -eq $digits -or $digits -notmatch '^09\d{9}$') {
        throw "شماره موبایل نامعتبر است. فقط شماره موبایل ۱۱ رقمی با ارقام مجاز (مثل 09339509691) پذیرفته می‌شود."
    }

    # 1-based odd positions: 1, 3, 5, 7, 9, 11 => 0-based indices: 0, 2, 4, 6, 8, 10
    $oddDigits = "" + $digits[0] + $digits[2] + $digits[4] + $digits[6] + $digits[8] + $digits[10]
    $lastFour = $digits.Substring(7, 4)
    $finalCode = "8" + $oddDigits + $lastFour + "8"

    return [PSCustomObject]@{
        Phone11   = $digits
        OddDigits = $oddDigits
        LastFour  = $lastFour
        Code12    = $finalCode
    }
}

if (-not [string]::IsNullOrEmpty($Phone)) {
    try {
        $d = Get-Tak1ActivationDetails -RawPhone $Phone
        Write-Output ("PHONE_11=" + $d.Phone11)
        Write-Output ("ODD_DIGITS=" + $d.OddDigits)
        Write-Output ("LAST_4=" + $d.LastFour)
        Write-Output ("ACTIVATION_CODE=" + $d.Code12)
        exit 0
    }
    catch {
        [Console]::Error.WriteLine($_.Exception.Message)
        exit 1
    }
}

# Built-in Windows Desktop UI (no JDK / external dependencies needed)
try {
    Add-Type -AssemblyName System.Windows.Forms
    Add-Type -AssemblyName System.Drawing
}
catch {
    Write-Host "TAK1 Owner Tool - Console Mode"
    while ($true) {
        $entered = Read-Host "Enter 11-digit mobile number (or q to quit)"
        if ($entered -eq "q") { break }
        try {
            $d = Get-Tak1ActivationDetails -RawPhone $entered
            Write-Host ("12-digit code: " + $d.Code12)
        }
        catch {
            Write-Host ("Error: " + $_.Exception.Message)
        }
    }
    exit 0
}

[System.Windows.Forms.Application]::EnableVisualStyles()

$form = New-Object System.Windows.Forms.Form
$form.Text = "ابزار مالک همراه تک۱ (TAK1) - ساخت کد فعال‌سازی"
$form.Size = New-Object System.Drawing.Size(560, 460)
$form.StartPosition = "CenterScreen"
$form.FormBorderStyle = "FixedDialog"
$form.MaximizeBox = $false
$form.BackColor = [System.Drawing.Color]::FromArgb(245, 247, 251)
$form.RightToLeft = [System.Windows.Forms.RightToLeft]::Yes
$form.RightToLeftLayout = $true

$fontTitle = New-Object System.Drawing.Font("Tahoma", 11, [System.Drawing.FontStyle]::Bold)
$fontBody = New-Object System.Drawing.Font("Tahoma", 9.5)
$fontBold = New-Object System.Drawing.Font("Tahoma", 9.5, [System.Drawing.FontStyle]::Bold)
$fontCode = New-Object System.Drawing.Font("Consolas", 16, [System.Drawing.FontStyle]::Bold)

$lblTitle = New-Object System.Windows.Forms.Label
$lblTitle.Text = "صدور کد فعال‌سازی ۱۲ رقمی همراه تک۱ (آفلاین)"
$lblTitle.Font = $fontTitle
$lblTitle.ForeColor = [System.Drawing.Color]::FromArgb(15, 23, 42)
$lblTitle.Location = New-Object System.Drawing.Point(20, 16)
$lblTitle.Size = New-Object System.Drawing.Size(500, 26)
$form.Controls.Add($lblTitle)

$lblPhone = New-Object System.Windows.Forms.Label
$lblPhone.Text = "شماره موبایل ۱۱ رقمی کاربر (فقط عدد، مثال: 09339509691):"
$lblPhone.Font = $fontBold
$lblPhone.Location = New-Object System.Drawing.Point(20, 56)
$lblPhone.Size = New-Object System.Drawing.Size(500, 22)
$form.Controls.Add($lblPhone)

$txtPhone = New-Object System.Windows.Forms.TextBox
$txtPhone.Font = New-Object System.Drawing.Font("Consolas", 13, [System.Drawing.FontStyle]::Bold)
$txtPhone.Text = "09339509691"
$txtPhone.MaxLength = 20
$txtPhone.RightToLeft = [System.Windows.Forms.RightToLeft]::No
$txtPhone.TextAlign = [System.Windows.Forms.HorizontalAlignment]::Center
$txtPhone.Location = New-Object System.Drawing.Point(20, 82)
$txtPhone.Size = New-Object System.Drawing.Size(320, 32)
$form.Controls.Add($txtPhone)

$btnGenerate = New-Object System.Windows.Forms.Button
$btnGenerate.Text = "تولید کد"
$btnGenerate.Font = $fontBold
$btnGenerate.BackColor = [System.Drawing.Color]::FromArgb(37, 99, 235)
$btnGenerate.ForeColor = [System.Drawing.Color]::White
$btnGenerate.FlatStyle = "Flat"
$btnGenerate.Location = New-Object System.Drawing.Point(355, 81)
$btnGenerate.Size = New-Object System.Drawing.Size(165, 34)
$form.Controls.Add($btnGenerate)

$lblBreakdown = New-Object System.Windows.Forms.Label
$lblBreakdown.Font = $fontBody
$lblBreakdown.ForeColor = [System.Drawing.Color]::FromArgb(51, 65, 85)
$lblBreakdown.Location = New-Object System.Drawing.Point(20, 126)
$lblBreakdown.Size = New-Object System.Drawing.Size(500, 44)
$form.Controls.Add($lblBreakdown)

$lblCodeTitle = New-Object System.Windows.Forms.Label
$lblCodeTitle.Text = "کد فعال‌سازی ۱۲ رقمی نهایی:"
$lblCodeTitle.Font = $fontBold
$lblCodeTitle.Location = New-Object System.Drawing.Point(20, 178)
$lblCodeTitle.Size = New-Object System.Drawing.Size(500, 22)
$form.Controls.Add($lblCodeTitle)

$txtCode = New-Object System.Windows.Forms.TextBox
$txtCode.ReadOnly = $true
$txtCode.Font = $fontCode
$txtCode.RightToLeft = [System.Windows.Forms.RightToLeft]::No
$txtCode.TextAlign = [System.Windows.Forms.HorizontalAlignment]::Center
$txtCode.BackColor = [System.Drawing.Color]::FromArgb(236, 253, 245)
$txtCode.ForeColor = [System.Drawing.Color]::FromArgb(22, 133, 72)
$txtCode.Location = New-Object System.Drawing.Point(20, 204)
$txtCode.Size = New-Object System.Drawing.Size(500, 36)
$form.Controls.Add($txtCode)

$txtMessage = New-Object System.Windows.Forms.TextBox
$txtMessage.Multiline = $true
$txtMessage.ReadOnly = $true
$txtMessage.Font = $fontBody
$txtMessage.ScrollBars = "Vertical"
$txtMessage.Location = New-Object System.Drawing.Point(20, 252)
$txtMessage.Size = New-Object System.Drawing.Size(500, 96)
$form.Controls.Add($txtMessage)

$btnCopyCode = New-Object System.Windows.Forms.Button
$btnCopyCode.Text = "کپی فقط کد ۱۲ رقمی"
$btnCopyCode.Font = $fontBold
$btnCopyCode.BackColor = [System.Drawing.Color]::FromArgb(55, 65, 81)
$btnCopyCode.ForeColor = [System.Drawing.Color]::White
$btnCopyCode.FlatStyle = "Flat"
$btnCopyCode.Location = New-Object System.Drawing.Point(20, 362)
$btnCopyCode.Size = New-Object System.Drawing.Size(240, 38)
$form.Controls.Add($btnCopyCode)

$btnCopyMsg = New-Object System.Windows.Forms.Button
$btnCopyMsg.Text = "کپی پیام آماده برای کاربر"
$btnCopyMsg.Font = $fontBold
$btnCopyMsg.BackColor = [System.Drawing.Color]::FromArgb(22, 133, 72)
$btnCopyMsg.ForeColor = [System.Drawing.Color]::White
$btnCopyMsg.FlatStyle = "Flat"
$btnCopyMsg.Location = New-Object System.Drawing.Point(280, 362)
$btnCopyMsg.Size = New-Object System.Drawing.Size(240, 38)
$form.Controls.Add($btnCopyMsg)

$generateAction = {
    try {
        $d = Get-Tak1ActivationDetails -RawPhone $txtPhone.Text
        $lblBreakdown.ForeColor = [System.Drawing.Color]::FromArgb(51, 65, 85)
        $lblBreakdown.Text = "شماره: $($d.Phone11)  |  ارقام فرد (۱،۳،۵،۷،۹،۱۱): $($d.OddDigits)  |  ۴ رقم آخر: $($d.LastFour)"
        $txtCode.Text = $d.Code12
        $txtMessage.Text = "سلام، کد فعال‌سازی هوش مصنوعی همراه تک۱ (TAK1) برای شماره $($d.Phone11) آماده شد:`r`n$($d.Code12)`r`nلطفاً شماره و کد بالا را بدون فاصله وارد کنید."
    }
    catch {
        $lblBreakdown.ForeColor = [System.Drawing.Color]::FromArgb(185, 28, 28)
        $lblBreakdown.Text = $_.Exception.Message
        $txtCode.Text = ""
        $txtMessage.Text = ""
    }
}

$btnGenerate.Add_Click($generateAction)
$btnCopyCode.Add_Click({
    if (-not [string]::IsNullOrEmpty($txtCode.Text)) {
        [System.Windows.Forms.Clipboard]::SetText($txtCode.Text)
        [System.Windows.Forms.MessageBox]::Show("کد ۱۲ رقمی کپی شد: " + $txtCode.Text, "کپی شد")
    }
})
$btnCopyMsg.Add_Click({
    if (-not [string]::IsNullOrEmpty($txtMessage.Text)) {
        [System.Windows.Forms.Clipboard]::SetText($txtMessage.Text)
        [System.Windows.Forms.MessageBox]::Show("پیام کامل برای ارسال به کاربر کپی شد.", "کپی شد")
    }
})

$form.AcceptButton = $btnGenerate
& $generateAction
[void]$form.ShowDialog()
