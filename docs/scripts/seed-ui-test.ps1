# Tao du lieu test giao dien (UI) tren 1 may moi, sau khi backend da chay.
#
#   powershell -ExecutionPolicy Bypass -File docs\scripts\seed-ui-test.ps1
#   (DB da co admin)  ... -AdminEmail <email admin> -AdminPassword <mat khau>
#   (MySQL root khong phai mat khau mac dinh)  ... -DbPassword <mat khau MySQL>
#
# Tao: 1 ADMIN (neu DB chua co admin: tai khoan dang ky dau tien tu thanh ADMIN), 1 OWNER, 1 USER,
#      san "San UI Test" (05:00-23:00, court 100k/h, GIO VANG 17:00-22:00 = 200k/h, da duyet),
#      san "San 24h" (mo 24/24) + 1 don da xac nhan sap ket thuc -> ~2 phut sau thanh "Hoan thanh" de test viet danh gia,
#      voucher giam 10%.
# Email co hau to thoi gian (vd ui.user.1203101530@example.com) vi Firebase dung chung giua cac may:
# moi may / moi lan chay co bo tai khoan rieng. Ket qua in ra man hinh va luu vao ui-test-accounts.txt (khong commit).
param(
    [string]$Base = "http://localhost:8080/api/v1",
    [string]$AdminEmail = '',
    [string]$AdminPassword = 'Test@123456',
    [string]$MySql = "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe",
    [string]$DbUser = 'root',
    [string]$DbPassword = 'Lehung1705',
    [string]$DbName = 'booking_api'
)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$ts = Get-Date -Format 'MMddHHmmss'
$pw = 'Test@123456'

function Call($method, $path, $token, $body) {
    $h = @{}
    if ($token) { $h['Authorization'] = "Bearer $token" }
    $p = @{ Uri = "$Base$path"; Method = $method; Headers = $h; UseBasicParsing = $true; ContentType = 'application/json; charset=utf-8' }
    if ($null -ne $body) { $p['Body'] = [Text.Encoding]::UTF8.GetBytes(($body | ConvertTo-Json -Depth 6)) }
    try {
        $r = Invoke-WebRequest @p
        $txt = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray()); $code = [int]$r.StatusCode
    } catch {
        $resp = $_.Exception.Response
        if (-not $resp) { return @{ code = 0; raw = $_.Exception.Message; data = $null } }
        $code = [int]$resp.StatusCode; $txt = $_.ErrorDetails.Message
    }
    if ($null -eq $txt) { $txt = '' }
    $data = $null; try { $data = $txt | ConvertFrom-Json } catch {}
    return @{ code = $code; raw = $txt; data = $data }
}
function Must($what, $res, [int[]]$ok = @(200, 201)) {
    if ($ok -notcontains $res.code) { Write-Host "LOI: $what -> HTTP $($res.code) $($res.raw)" -ForegroundColor Red; exit 1 }
    Write-Host "  ok  $what"
    return $res.data
}
function Login($email, $pass = $pw) { $d = Must "dang nhap $email" (Call POST '/auth/login' $null @{ email = $email; password = $pass }) @(200); return $d }

Write-Host "== Kiem tra backend $Base"
$t = Call GET '/auth/test' $null $null
if ($t.code -ne 200) { Write-Host "Backend chua chay hoac sai dia chi ($($t.raw)). Chay backend truoc (xem huong dan muc 4)." -ForegroundColor Red; exit 1 }

Write-Host "== Tai khoan"
$acc = [ordered]@{}
if ($AdminEmail) {
    $acc.admin = @{ email = $AdminEmail; pass = $AdminPassword }
} else {
    $acc.admin = @{ email = "ui.admin.$ts@example.com"; pass = $pw }
    Must "dang ky admin" (Call POST '/auth/register' $null @{ full_name = 'UI Admin'; email = $acc.admin.email; password = $pw }) | Out-Null
}
$acc.owner = @{ email = "ui.owner.$ts@example.com"; pass = $pw }
$acc.user  = @{ email = "ui.user.$ts@example.com";  pass = $pw }
Must "dang ky owner" (Call POST '/auth/register' $null @{ full_name = 'UI Chu san'; email = $acc.owner.email; password = $pw }) | Out-Null
Must "dang ky user"  (Call POST '/auth/register' $null @{ full_name = 'UI Nguoi dung'; email = $acc.user.email; password = $pw }) | Out-Null

$a = Login $acc.admin.email $acc.admin.pass
if ($a.user.role -ne 'ADMIN') {
    Write-Host "DB nay DA CO admin khac, nen '$($acc.admin.email)' chi la USER." -ForegroundColor Yellow
    Write-Host "Chay lai voi: -AdminEmail <email admin co san> -AdminPassword <mat khau>" -ForegroundColor Yellow
    exit 1
}
$admin = $a.accessToken
$o = Login $acc.owner.email
Must "admin nang quyen owner -> OWNER" (Call PUT "/admin/users/$($o.user.firebaseUid)/upgrade" $admin $null) | Out-Null
$owner = (Login $acc.owner.email).accessToken
$user = (Login $acc.user.email).accessToken

Write-Host "== San, court, voucher"
function NewVenue($name, $open, $close) {
    @{ name = $name; address = '1 Vo Van Ngan'; city = 'Ho Chi Minh'; district = 'Thu Duc'; lat = 10.85; lng = 106.77; phone = '0901234567'
       description = 'San du lieu test giao dien'; bankBin = '970436'; bankName = 'Vietcombank'; bankAccountNumber = '0123456789'
       bankAccountName = 'UI TEST OWNER'; openTime = $open; closeTime = $close }
}
$v1 = (Must "tao San UI Test $ts (05:00-23:00)" (Call POST '/venues' $owner (NewVenue "San UI Test $ts" '05:00' '23:00'))).id
$v2 = (Must "tao San 24h $ts (mo 24/24)" (Call POST '/venues' $owner (NewVenue "San 24h $ts" '00:00' '00:00'))).id
Must "admin duyet San UI Test" (Call PUT "/admin/venues/$v1/approve" $admin $null) | Out-Null
Must "admin duyet San 24h" (Call PUT "/admin/venues/$v2/approve" $admin $null) | Out-Null
$c1 = (Must "court San 1 (100k/h)" (Call POST "/venues/$v1/courts" $owner @{ name = 'San 1'; sport = 'BADMINTON'; pricePerHour = 100000; isActive = $true })).id
$c2 = (Must "court San 24h-1 (100k/h)" (Call POST "/venues/$v2/courts" $owner @{ name = 'San 24h-1'; sport = 'BADMINTON'; pricePerHour = 100000; isActive = $true })).id
$vcode = "UITEST$ts"
$now = Get-Date
Must "voucher $vcode giam 10%" (Call POST '/owner/vouchers' $owner @{ code = $vcode; type = 'PERCENT'; value = 10; minOrderAmount = 0
    validFrom = $now.AddDays(-1).ToString('yyyy-MM-ddTHH:mm:sszzz'); validTo = $now.AddDays(60).ToString('yyyy-MM-ddTHH:mm:sszzz')
    usageLimit = 100; active = $true; venueIds = @($v1, $v2) }) | Out-Null

Write-Host "== Gio vang 17:00-22:00 = 200k/h (chua co API -> ghi thang vao MySQL)"
$hex = ($v1 -replace '-', '')
$env:MYSQL_PWD = $DbPassword
$old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
& $MySql "-u$DbUser" -D $DbName -e "INSERT INTO venue_pricing_config (venue_id,start_time,end_time,price_per_hour) VALUES (UNHEX('$hex'),'17:00:00','22:00:00',200000);" 2>$null
$sqlOk = $LASTEXITCODE -eq 0
$ErrorActionPreference = $old
if ($sqlOk) { Write-Host "  ok  gio vang" } else { Write-Host "  CANH BAO: khong ghi duoc gio vang (sai duong dan mysql.exe / mat khau MySQL?). Cac buoc test gio vang se khong dung." -ForegroundColor Yellow }

Write-Host "== Don sap hoan thanh (de test viet danh gia)"
$s = (Get-Date).AddSeconds(75); $e = $s.AddMinutes(1)
$b = Must "user dat San 24h, ket thuc sau ~2 phut" (Call POST '/bookings' $user @{ court_id = $c2; start_time = $s.ToString('yyyy-MM-ddTHH:mm:ss'); end_time = $e.ToString('yyyy-MM-ddTHH:mm:ss'); payment_option = 'FULL_PAYMENT' })
Must "user bao da chuyen khoan" (Call PUT "/bookings/$($b.id)/mark-paid" $user @{}) | Out-Null
Must "owner xac nhan" (Call PUT "/bookings/$($b.id)/confirm-payment" $owner $null) | Out-Null

$out = @"
=== TAI KHOAN TEST GIAO DIEN (tao luc $(Get-Date -Format 'yyyy-MM-dd HH:mm')) ===
Mat khau: $pw (admin co san: mat khau ban da truyen vao)
ADMIN      : $($acc.admin.email)
CHU SAN    : $($acc.owner.email)
NGUOI DUNG : $($acc.user.email)
San chinh  : San UI Test $ts  (05:00-23:00, San 1 = 100k/h, gio vang 17:00-22:00 = 200k/h)
San phu    : San 24h $ts      (mo 24/24, co 1 don se thanh 'Hoan thanh' sau ~2 phut -> test viet danh gia)
Voucher    : $vcode (giam 10%)
"@
Write-Host ""; Write-Host $out -ForegroundColor Green
$file = Join-Path (Get-Location) 'ui-test-accounts.txt'
$out | Out-File -FilePath $file -Encoding utf8
Write-Host "Da luu: $file (gui file nay / doi chieu khi lam checklist)"
