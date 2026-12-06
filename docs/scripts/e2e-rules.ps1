# Kiem tra quy tac nghiep vu, phan quyen, rang buoc du lieu.
# Moi ca ghi KY VONG DUNG THEO NGHIEP VU; FAIL = he thong lam khac ky vong (bug / lo hong).
# Chay: powershell -ExecutionPolicy Bypass -File docs\scripts\e2e-rules.ps1 -AdminEmail <email admin> [-AdminPassword Test@123456]
param(
    [Parameter(Mandatory = $true)][string]$AdminEmail,
    [string]$AdminPassword = 'Test@123456',
    [string]$Base = "http://localhost:8080/api/v1",
    [string]$MySql = "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe",
    [string]$DbPassword = 'Lehung1705'
)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$script:pass = 0; $script:fail = 0; $script:failed = @()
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
        if (-not $txt) { try { $txt = (New-Object IO.StreamReader($resp.GetResponseStream(), [Text.Encoding]::UTF8)).ReadToEnd() } catch { $txt = '' } }
    }
    if ($null -eq $txt) { $txt = '' }
    $data = $null; try { $data = $txt | ConvertFrom-Json } catch {}
    return @{ code = $code; raw = $txt; data = $data }
}
function Check($id, $name, $res, [int[]]$expect, $extra) {
    $ok = $expect -contains $res.code
    if ($ok -and $extra) { $ok = [bool](& $extra $res.data) }
    if ($ok) { $script:pass++; $tag = 'PASS' } else { $script:fail++; $tag = 'FAIL'; $script:failed += "$id $name" }
    $s = "$($res.raw)" -replace '\s+', ' '; if ($s.Length -gt 150) { $s = $s.Substring(0, 150) + '...' }
    "[{0}] {1,-4} {2} -> HTTP {3} | {4}" -f $tag, $id, $name, $res.code, $s
}
function Sql($q) { $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'; $env:MYSQL_PWD = $DbPassword; & $MySql -uroot -N -D booking_api -e $q 2>$null; $ErrorActionPreference = $old }
function Bin($uuid) { "UNHEX(REPLACE('$uuid','-',''))" }
function T($dt) { $dt.ToString('yyyy-MM-ddTHH:mm:ss') }
function Tok($r) { if ($r.data.accessToken) { $r.data.accessToken } else { $r.data.token } }
function Login($email, $pass = $pw) { Call POST '/auth/login' $null @{ email = $email; password = $pass } }
function NewVenue($name, $open = '05:00', $close = '23:00') {
    @{ name = $name; address = '1 Vo Van Ngan'; city = 'Ho Chi Minh'; district = 'Thu Duc'; lat = 10.85; lng = 106.77; phone = '0901234567'
       description = 'test'; bankBin = '970436'; bankName = 'Vietcombank'; bankAccountNumber = '0123456789'; bankAccountName = 'TEST OWNER'; openTime = $open; closeTime = $close }
}
function Book($tok, $court, $start, $end, $opt = 'DEPOSIT') { Call POST '/bookings' $tok @{ court_id = $court; start_time = (T $start); end_time = (T $end); payment_option = $opt } }
function CancelBody { @{ cancel_reason = 'test'; bank_name = 'ACB'; account_number = '111'; account_holder_name = 'TEST' } }
function Voucher($tok, $code, $type, $value, $min = 0, $from = (Get-Date).AddDays(-1), $to = (Get-Date).AddDays(30), $limit = 100, $active = $true, $venues = @()) {
    Call POST '/owner/vouchers' $tok @{ code = $code; type = $type; value = $value; minOrderAmount = $min; validFrom = $from.ToString('yyyy-MM-ddTHH:mm:sszzz')
        validTo = $to.ToString('yyyy-MM-ddTHH:mm:sszzz'); usageLimit = $limit; active = $active; venueIds = @($venues) }
}

"################ SETUP ################"
$r = Login $AdminEmail $AdminPassword; if ($r.code -ne 200) { "Khong dang nhap duoc admin $AdminEmail"; exit 1 }
$admin = Tok $r
$acc = @{}
foreach ($k in 'ownerA', 'ownerB', 'userA', 'userB') {
    $email = "techbo.rules.$($k.ToLower()).$ts@example.com"
    $r = Call POST '/auth/register' $null @{ full_name = "Rules $k"; email = $email; password = $pw }
    if ($r.code -ne 200) { "Dang ky $k that bai: $($r.raw)"; exit 1 }
    $l = Login $email; $acc[$k] = @{ email = $email; tok = (Tok $l); uid = $l.data.user.firebaseUid }
}
foreach ($k in 'ownerA', 'ownerB') { Call PUT "/admin/users/$($acc[$k].uid)/upgrade" $admin $null | Out-Null; $acc[$k].tok = Tok (Login $acc[$k].email) }
$oA = $acc.ownerA.tok; $oB = $acc.ownerB.tok; $uA = $acc.userA.tok; $uB = $acc.userB.tok
function MkVenue($tok, $name, $approve = $true, $open = '05:00', $close = '23:00') { $v = (Call POST '/venues' $tok (NewVenue $name $open $close)).data.id; if ($approve) { Call PUT "/admin/venues/$v/approve" $admin $null | Out-Null }; $v }
function MkCourt($tok, $venue, $name, $price = 100000, $active = $true) { (Call POST "/venues/$venue/courts" $tok @{ name = $name; sport = 'BADMINTON'; pricePerHour = $price; isActive = $active }).data.id }
$VA = MkVenue $oA "Rules VA $ts"; $VA2 = MkVenue $oA "Rules VA2 $ts"; $VB = MkVenue $oB "Rules VB $ts"
# VA24 mo 24/24 (open == close): cac ca dat theo gio tuong doi (now + Xh) khong phu thuoc gio chay test
$VA24 = MkVenue $oA "Rules VA24 $ts" $true '00:00' '00:00'
$CA1 = MkCourt $oA $VA 'A1'; $CA3 = MkCourt $oA $VA24 'A3-relative'; $CA4 = MkCourt $oA $VA 'A4-race'; $CA2off = MkCourt $oA $VA 'A2-off' 100000 $false
$CVA2 = MkCourt $oA $VA2 'VA2-1'; $CB1 = MkCourt $oB $VB 'B1'
"venues: VA=$VA VA2=$VA2 VB=$VB | courts: CA1=$CA1 CB1=$CB1"
$d2 = (Get-Date).Date.AddDays(2); $d3 = (Get-Date).Date.AddDays(3); $d4 = (Get-Date).Date.AddDays(4); $d5 = (Get-Date).Date.AddDays(5)

"################ V. VALIDATION ################"
Check V1 'Dang ky thieu mat khau' (Call POST '/auth/register' $null @{ full_name = 'x'; email = "v1.$ts@example.com" }) 400
$bad = NewVenue 'bad'; $bad.lat = 200
Check V2 'Venue lat=200 (ngoai -90..90)' (Call POST '/venues' $oA $bad) 400
$bad = NewVenue 'bad'; $bad.phone = '123'
Check V3 'Venue so dien thoai sai dinh dang' (Call POST '/venues' $oA $bad) 400
$bad = NewVenue 'bad'; $bad.Remove('bankAccountName')
Check V4 'Venue thieu ten chu tai khoan' (Call POST '/venues' $oA $bad) 400
$r = Call POST '/venues' $oA $bad
Check V5 'Loi validation tra ve thong bao + truong loi de app hien thi' $r 400 { param($d) $d.message -and $d.errors.bankAccountName }
Check V6 'Booking gio ket thuc truoc gio bat dau' (Book $uA $CA1 $d2.AddHours(10) $d2.AddHours(9)) 400
Check V7 'Booking trong qua khu' (Book $uA $CA1 (Get-Date).AddHours(-3) (Get-Date).AddHours(-2)) 400
Check V8 'Booking court khong ton tai' (Book $uA ([guid]::NewGuid()) $d2.AddHours(9) $d2.AddHours(10)) 404
Check V9 'Booking court da tat (isActive=false)' (Book $uA $CA2off $d2.AddHours(9) $d2.AddHours(10)) 400
Check V10 'Review rating = 6' (Call POST '/reviews' $uA @{ bookingId = [guid]::NewGuid(); rating = 6 }) 400
Check V11 'Booking ngoai gio mo cua venue (02:00-03:00, venue mo 05:00)' (Book $uA $CA1 $d2.AddHours(2) $d2.AddHours(3)) 400
Check V12 'Booking vuot gio dong cua (22:30-23:30, venue dong 23:00)' (Book $uA $CA1 $d2.AddHours(22.5) $d2.AddHours(23.5)) 400 { param($d) $d.message -match '05:00 - 23:00' }
Check V13 'Booking sat gio: 05:00-06:00 (dung gio mo cua) duoc phep' (Book $uA $CA1 $d2.AddHours(5) $d2.AddHours(6)) 201
Check V14 'Booking sat gio: 22:00-23:00 (ket thuc dung gio dong cua) duoc phep' (Book $uA $CA1 $d2.AddHours(22) $d2.AddHours(23)) 201

"################ A. PHAN QUYEN CHEO ################"
$bA = (Book $uA $CA1 $d2.AddHours(18) $d2.AddHours(19)).data.id
Check A1 'userB xem booking cua userA' (Call GET "/bookings/$bA" $uB $null) 403
Check A2 'userB huy booking cua userA' (Call PUT "/bookings/$bA/cancel" $uB (CancelBody)) 403
Check A3 'userB mark-paid booking cua userA' (Call PUT "/bookings/$bA/mark-paid" $uB $null) 403
Check A4 'userB ap voucher vao booking cua userA' (Call PUT "/bookings/$bA/apply-voucher" $uB @{ voucher_code = 'ANY' }) 403
Check A5 'ownerB xem booking o venue cua ownerA' (Call GET "/bookings/$bA" $oB $null) 403
Call PUT "/bookings/$bA/mark-paid" $uA $null | Out-Null
Check A6 'ownerB xac nhan thanh toan booking cua venue ownerA' (Call PUT "/bookings/$bA/confirm-payment" $oB $null) 403
Check A7 'ownerB tu choi booking cua venue ownerA' (Call PUT "/bookings/$bA/decline" $oB $null) 403
Check A8 'ownerB sua venue cua ownerA' (Call PUT "/venues/$VA" $oB @{ name = 'hack' }) 403
Check A9 'ownerB xoa venue cua ownerA' (Call DELETE "/venues/$VA" $oB $null) 403
Check A10 'ownerB them court vao venue cua ownerA' (Call POST "/venues/$VA/courts" $oB @{ name = 'hack'; sport = 'TENNIS'; pricePerHour = 1 }) 403
Check A11 'ownerB doi gia court cua ownerA' (Call PUT "/venues/$VA/courts/$CA1" $oB @{ name = 'A1'; sport = 'BADMINTON'; pricePerHour = 1 }) 403
Call PUT "/venues/$VA/courts/$CA1" $oA @{ name = 'A1'; sport = 'BADMINTON'; pricePerHour = 100000; isActive = $true } | Out-Null   # khoi phuc gia neu A11 lot
Check A12 'ownerB xoa court cua ownerA' (Call DELETE "/venues/$VA/courts/$CA2off" $oB $null) 403
Check A13 'user tao voucher' (Voucher $uA "U$ts" 'PERCENT' 10) 403
Check A14 'owner duyet venue (quyen admin)' (Call PUT "/admin/venues/$VA/approve" $oA $null) 403
Check A15 'user nang quyen chinh minh' (Call PUT "/admin/users/$($acc.userA.uid)/upgrade" $uA $null) 403
Check A16 'token gia mao' (Call GET '/users/me' 'abc.def.ghi' $null) 401

"################ B. QUY TAC DAT SAN ################"
$r = Book $uA $CA1 $d3.AddHours(9) $d3.AddHours(10)
Check B1 'Dat 09:00-10:00' $r 201; $b1 = $r.data.id
Check B2 'Dat sat nhau 10:00-11:00 (end==start) duoc phep' (Book $uA $CA1 $d3.AddHours(10) $d3.AddHours(11)) 201
Check B3 'Dat chong 09:30-10:30 -> 409' (Book $uB $CA1 $d3.AddHours(9.5) $d3.AddHours(10.5)) 409
Check B4 'Dat cung gio o court khac duoc phep' (Book $uB $CA3 $d3.AddHours(9) $d3.AddHours(10)) 201
Check B5 'Mark-paid 2 lan -> lan 2 loi' (& { Call PUT "/bookings/$b1/mark-paid" $uA $null | Out-Null; Call PUT "/bookings/$b1/mark-paid" $uA $null }) 400
Check B6 'Owner xac nhan' (Call PUT "/bookings/$b1/confirm-payment" $oA $null) 200 { param($d) $d.status -eq 'CONFIRMED' }
Check B7 'Owner tu choi don da CONFIRMED -> loi' (Call PUT "/bookings/$b1/decline" $oA $null) 400
Check B8 'refund-confirm khi chua REFUND_PENDING -> loi' (Call PUT "/bookings/$b1/refund-confirm" $oA $null) 400
Check B9 'Owner huy don (owner duoc phep huy)' (Call PUT "/bookings/$b1/cancel" $oA (CancelBody)) 200 { param($d) $d.status -eq 'REFUND_PENDING' }
Call PUT "/bookings/$b1/refund-confirm" $oA $null | Out-Null
Check B10 'Huy lan 2 -> 409' (Call PUT "/bookings/$b1/cancel" $uA (CancelBody)) 409
Check B11 'Slot da huy duoc dat lai' (Book $uB $CA1 $d3.AddHours(9) $d3.AddHours(10)) 201

# Cung 1 slot: dat -> huy -> hoan -> dat lai -> huy -> hoan (2 ban ghi CANCELED trung court/gio)
$x1 = (Book $uA $CA1 $d4.AddHours(14) $d4.AddHours(15)).data.id
Call PUT "/bookings/$x1/cancel" $uA (CancelBody) | Out-Null; Call PUT "/bookings/$x1/refund-confirm" $oA $null | Out-Null
$x2 = (Book $uA $CA1 $d4.AddHours(14) $d4.AddHours(15)).data.id
Call PUT "/bookings/$x2/cancel" $uA (CancelBody) | Out-Null
Check B12 'Huy lan thu 2 cung khung gio (2 ban ghi CANCELED)' (Call PUT "/bookings/$x2/refund-confirm" $oA $null) 200 { param($d) $d.status -eq 'CANCELED' }
$x3 = (Book $uA $CA1 $d4.AddHours(16) $d4.AddHours(17)).data.id; Call PUT "/bookings/$x3/decline" $oA $null | Out-Null
$x4 = (Book $uA $CA1 $d4.AddHours(16) $d4.AddHours(17)).data.id
Check B13 'Owner tu choi don thu 2 cung khung gio' (Call PUT "/bookings/$x4/decline" $oA $null) 200 { param($d) $d.status -eq 'CANCELED' }

# Khung huy theo thoi gian (court rieng CA3)
$now = Get-Date
$r = Book $uA $CA3 $now.AddHours(4) $now.AddHours(5); $bh = $r.data.id
Check B14 'Huy truoc 2-6h -> hoan 50% coc' (Call PUT "/bookings/$bh/cancel" $uA (CancelBody)) 200 { param($d) $d.status -eq 'REFUND_PENDING' -and [decimal]$d.refundAmount -eq 15000 }
$r = Book $uA $CA3 $now.AddMinutes(60) $now.AddMinutes(90); $bl = $r.data.id
Check B15 'Huy truoc <2h -> hoan 0, CANCELED ngay' (Call PUT "/bookings/$bl/cancel" $uA (CancelBody)) 200 { param($d) $d.status -eq 'CANCELED' -and [decimal]$d.refundAmount -eq 0 }

# Gia theo khung gio (chen truc tiep vao DB vi khong co API)
Sql "INSERT INTO venue_pricing_config (venue_id,start_time,end_time,price_per_hour) VALUES ($(Bin $VA),'17:00:00','22:00:00',200000);"
$r = Book $uB $CA1 $d5.AddHours(16.5) $d5.AddHours(17.5) 'FULL_PAYMENT'
Check B16 'Gia gio vang: 16:30-17:30 = 50k (thuong) + 100k (gio vang 200k/h)' $r 201 { param($d) [decimal]$d.totalAmount -eq 150000 }
Check B17 'Availability (court) hien gia gio vang cho slot 17:00' (Call GET "/venues/$VA/courts/$CA1/availability?date=$($d5.ToString('yyyy-MM-dd'))" $uB $null) 200 { param($d) [decimal](@($d) | Where-Object { $_.time -eq '17:00' }).price -eq 100000 -and [decimal](@($d) | Where-Object { $_.time -eq '16:30' }).price -eq 50000 }
# Lich ma app dang dung: GET /venues/{id}/availability
Check B22 'Availability (venue, app dung) gio vang 17:00 = 100k/o, lich tu 05:00 den 23:00' (Call GET "/venues/$VA/availability?date=$($d5.ToString('yyyy-MM-dd'))" $uB $null) 200 {
    param($d) $s = @((@($d.courts) | Where-Object { $_.courtId -eq $CA1 }).slots)
    [decimal]($s | Where-Object { $_.time -eq '17:00' }).price -eq 100000 -and $s[0].time -eq '05:00' -and $s[-1].endTime -eq '23:00' }
Check B23 'Availability venue 24/24 co du 48 o' (Call GET "/venues/$VA24/availability?date=$($d5.ToString('yyyy-MM-dd'))" $uB $null) 200 { param($d) @((@($d.courts) | Where-Object { $_.courtId -eq $CA3 }).slots).Count -eq 48 }

# Dat dong thoi cung 1 slot
$pool = [runspacefactory]::CreateRunspacePool(1, 8); $pool.Open(); $jobs = @()
$payload = (@{ court_id = $CA4; start_time = (T $d5.AddHours(20)); end_time = (T $d5.AddHours(21)); payment_option = 'DEPOSIT' } | ConvertTo-Json)
foreach ($t in @($uA, $uB, $uA, $uB, $uA, $uB, $uA, $uB)) {
    $ps = [powershell]::Create(); $ps.RunspacePool = $pool
    [void]$ps.AddScript({ param($u, $t, $b) try { (Invoke-WebRequest -Uri $u -Method Post -Body $b -ContentType 'application/json' -Headers @{ Authorization = "Bearer $t" } -UseBasicParsing).StatusCode } catch { [int]$_.Exception.Response.StatusCode } }).AddArgument("$Base/bookings").AddArgument($t).AddArgument($payload)
    $jobs += @{ ps = $ps; h = $ps.BeginInvoke() }
}
$codes = $jobs | ForEach-Object { $_.ps.EndInvoke($_.h); $_.ps.Dispose() }; $pool.Close()
$ok = @($codes | Where-Object { $_ -eq 201 }).Count
Check B18 "8 request dat cung slot dong thoi -> chi 1 thanh cong (codes: $($codes -join ','))" @{ code = 200; raw = "so booking thanh cong = $ok"; data = $ok } 200 { param($d) $d -eq 1 }

# Dat dong thoi CHONG GIO MOT PHAN (cac khung khac nhau nhung giao nhau) -> chi 1 thanh cong
$pool = [runspacefactory]::CreateRunspacePool(1, 8); $pool.Open(); $jobs = @()
$offsets = 0, 0.5, 0.25, 0.75, 0, 0.5, 0.25, 0.75
for ($i = 0; $i -lt 8; $i++) {
    $st0 = $d5.AddHours(8 + $offsets[$i]); $body = (@{ court_id = $CA4; start_time = (T $st0); end_time = (T $st0.AddHours(1)); payment_option = 'DEPOSIT' } | ConvertTo-Json)
    $t = @($uA, $uB)[$i % 2]
    $ps = [powershell]::Create(); $ps.RunspacePool = $pool
    [void]$ps.AddScript({ param($u, $t, $b) try { (Invoke-WebRequest -Uri $u -Method Post -Body $b -ContentType 'application/json' -Headers @{ Authorization = "Bearer $t" } -UseBasicParsing).StatusCode } catch { [int]$_.Exception.Response.StatusCode } }).AddArgument("$Base/bookings").AddArgument($t).AddArgument($body)
    $jobs += @{ ps = $ps; h = $ps.BeginInvoke() }
}
$codes = $jobs | ForEach-Object { $_.ps.EndInvoke($_.h); $_.ps.Dispose() }; $pool.Close()
$ok = @($codes | Where-Object { $_ -eq 201 }).Count
Check B21 "8 request dong thoi CHONG GIO MOT PHAN (08:00/08:15/08:30/08:45) -> chi 1 thanh cong (codes: $($codes -join ','))" @{ code = 200; raw = "so booking thanh cong = $ok"; data = $ok } 200 { param($d) $d -eq 1 }

# Tu huy don PENDING_PAYMENT qua 10 phut (lui created_at trong DB)
$r = Book $uB $CA3 $d5.AddHours(6) $d5.AddHours(7); $bp = $r.data.id
Sql "UPDATE bookings SET created_at = UTC_TIMESTAMP() - INTERVAL 11 MINUTE WHERE id = $(Bin $bp);"
$st = ''; for ($i = 0; $i -lt 9 -and $st -ne 'CANCELED'; $i++) { Start-Sleep 10; $st = (Call GET "/bookings/$bp" $uB $null).data.status }
Check B19 'Scheduler tu huy don chua thanh toan > 10 phut' @{ code = 200; raw = "status=$st"; data = $st } 200 { param($d) $d -eq 'CANCELED' }

# Venue chua duyet
$VP = MkVenue $oA "Rules pending $ts" $false; $CP = MkCourt $oA $VP 'P1'
Check B20 'Dat san o venue CHUA duoc duyet -> bi chan' (Book $uA $CP $d2.AddHours(9) $d2.AddHours(10)) 400, 403, 404

"################ C. VOUCHER ################"
$c1 = (Book $uA $CA1 $d2.AddHours(6) $d2.AddHours(7.5)).data.id   # 150k, coc 45k
Voucher $oA "MIN$ts" 'PERCENT' 10 500000 | Out-Null
Check C1 'Chua dat gia tri toi thieu (500k)' (Call PUT "/bookings/$c1/apply-voucher" $uA @{ voucher_code = "MIN$ts" }) 400
Voucher $oA "EXP$ts" 'PERCENT' 10 0 (Get-Date).AddDays(-10) (Get-Date).AddDays(-1) | Out-Null
Check C2 'Voucher het han' (Call PUT "/bookings/$c1/apply-voucher" $uA @{ voucher_code = "EXP$ts" }) 400
Voucher $oA "OFF$ts" 'PERCENT' 10 0 (Get-Date).AddDays(-1) (Get-Date).AddDays(30) 100 $false | Out-Null
Check C3 'Voucher bi tat (active=false)' (Call PUT "/bookings/$c1/apply-voucher" $uA @{ voucher_code = "OFF$ts" }) 400
Voucher $oB "OB$ts" 'PERCENT' 10 | Out-Null
Check C4 'Voucher cua ownerB dung cho san ownerA' (Call PUT "/bookings/$c1/apply-voucher" $uA @{ voucher_code = "OB$ts" }) 400
Check C5 'Ma voucher khong ton tai' (Call PUT "/bookings/$c1/apply-voucher" $uA @{ voucher_code = "NOPE$ts" }) 400
Check C6 'Tao trung ma voucher' (Voucher $oA "MIN$ts" 'FIXED' 1) 400, 409
Voucher $oA "ONE$ts" 'FIXED' 20000 0 (Get-Date).AddDays(-1) (Get-Date).AddDays(30) 1 | Out-Null
Check C7 'Voucher gioi han 1 luot: lan 1' (Call PUT "/bookings/$c1/apply-voucher" $uA @{ voucher_code = "ONE$ts" }) 200 { param($d) [decimal]$d.total_amount -eq 130000 }
$c2 = (Book $uB $CA1 $d2.AddHours(12) $d2.AddHours(13)).data.id
Check C8 'Voucher gioi han 1 luot: nguoi thu 2 bi tu choi' (Call PUT "/bookings/$c2/apply-voucher" $uB @{ voucher_code = "ONE$ts" }) 400
Check C9 'Go voucher -> tra lai gia goc' (Call PUT "/bookings/$c1/remove-voucher" $uA $null) 200 { param($d) [decimal]$d.total_amount -eq 150000 }
Check C10 'Sau khi go, luot voucher duoc tra lai cho nguoi khac' (Call PUT "/bookings/$c2/apply-voucher" $uB @{ voucher_code = "ONE$ts" }) 200
Voucher $oA "BIG$ts" 'FIXED' 1000000 | Out-Null
Check C11 'Voucher lon hon tong tien -> tong = 0 (khong am)' (Call PUT "/bookings/$c1/apply-voucher" $uA @{ voucher_code = "BIG$ts" }) 200 { param($d) [decimal]$d.total_amount -eq 0 }
Call PUT "/bookings/$c1/remove-voucher" $uA $null | Out-Null
$c3 = (Book $uA $CA1 $d2.AddHours(13) $d2.AddHours(14) 'FULL_PAYMENT').data.id   # 100k tra full
Voucher $oA "P10$ts" 'PERCENT' 10 | Out-Null
Call PUT "/bookings/$c3/apply-voucher" $uA @{ voucher_code = "P10$ts" } | Out-Null
Check C12 'Tra full + voucher 10% -> so tien phai chuyen = 90k' (Call GET "/bookings/$c3" $uA $null) 200 { param($d) [decimal]$d.depositAmount -eq 90000 }
Call PUT "/bookings/$c3/mark-paid" $uA $null | Out-Null
Check C13 'Ap voucher sau khi da bao chuyen khoan -> loi' (Call PUT "/bookings/$c3/apply-voucher" $uA @{ voucher_code = "BIG$ts" }) 400, 409
$c5 = (Book $uB $CA1 $d2.AddHours(15) $d2.AddHours(17) 'DEPOSIT').data.id   # 200k, coc 60k
Check C15 'Dat coc + voucher 10% -> tong 180k, coc tinh lai = 54k' (& { Call PUT "/bookings/$c5/apply-voucher" $uB @{ voucher_code = "P10$ts" } | Out-Null; Call GET "/bookings/$c5" $uB $null }) 200 { param($d) [decimal]$d.totalPrice -eq 180000 -and [decimal]$d.depositAmount -eq 54000 }
Check C16 'Go voucher -> coc tro lai 60k' (& { Call PUT "/bookings/$c5/remove-voucher" $uB $null | Out-Null; Call GET "/bookings/$c5" $uB $null }) 200 { param($d) [decimal]$d.totalPrice -eq 200000 -and [decimal]$d.depositAmount -eq 60000 }
$c6 = (Book $uB $CA1 $d2.AddHours(14) $d2.AddHours(15) 'FULL_PAYMENT').data.id  # 100k tra full (14h ngoai gio vang 17-22h)
Call PUT "/bookings/$c6/apply-voucher" $uB @{ voucher_code = "P10$ts" } | Out-Null
Call PUT "/bookings/$c6/mark-paid" $uB $null | Out-Null; Call PUT "/bookings/$c6/confirm-payment" $oA $null | Out-Null
Check C17 'Tra full 90k (sau voucher) roi huy >6h -> hoan dung 90k, khong hoan du' (Call PUT "/bookings/$c6/cancel" $uB (CancelBody)) 200 { param($d) [decimal]$d.refundAmount -eq 90000 }
Voucher $oA "VA$ts" 'PERCENT' 10 0 (Get-Date).AddDays(-1) (Get-Date).AddDays(30) 100 $true @($VA) | Out-Null
$c4 = (Book $uA $CVA2 $d2.AddHours(9) $d2.AddHours(10)).data.id
Check C14 'Voucher chi ap dung cho VA bi tu choi o VA2' (Call PUT "/bookings/$c4/apply-voucher" $uA @{ voucher_code = "VA$ts" }) 400

"################ D. VENUE / ADMIN ################"
$VR = MkVenue $oA "Rules reject $ts" $false
Check D1 'Admin tu choi venue trong -> venue bi xoa' (Call PUT "/admin/venues/$VR/reject" $admin $null) 200
Check D2 'Venue bi tu choi khong con' (Call GET "/venues/$VR" $uA $null) 404
Check D3 'Admin tu choi venue da co court' (Call PUT "/admin/venues/$VP/reject" $admin $null) 200
Check D4 'Owner xoa venue da co booking -> 409, thong bao ro, khong lo SQL' (Call DELETE "/venues/$VA2" $oA $null) 409 { param($d) $d.message -and $d.message -notmatch 'statement|SQL|constraint|foreign key' }
Check D9 'Admin tu choi venue da co booking -> 409, khong lo SQL' (Call PUT "/admin/venues/$VA2/reject" $admin $null) 409 { param($d) $d.message -and $d.message -notmatch 'statement|SQL|constraint|foreign key' }
Check D10 'Venue VA2 van con sau 2 lan bi chan' (Call GET "/venues/$VA2" $uA $null) 200
$VD = MkVenue $oA "Rules delete $ts"; MkCourt $oA $VD 'D1' | Out-Null; MkCourt $oA $VD 'D2' | Out-Null
Voucher $oA "VD$ts" 'PERCENT' 5 0 (Get-Date).AddDays(-1) (Get-Date).AddDays(30) 100 $true @($VD, $VA) | Out-Null
Check D11 'Owner xoa venue co 2 court + gan voucher, chua co booking -> 200' (Call DELETE "/venues/$VD" $oA $null) 200
Check D12 'Venue da xoa -> 404' (Call GET "/venues/$VD" $uA $null) 404
Check D5 'Admin xem danh sach user' (Call GET '/admin/users' $admin $null) 200
Check D6 'Admin ha quyen ownerB -> USER' (Call PUT "/admin/users/$($acc.ownerB.uid)/degrade" $admin $null) 200
$oB2 = Tok (Login $acc.ownerB.email)
Check D7 'ownerB (da ha quyen) tao venue -> 403' (Call POST '/venues' $oB2 (NewVenue 'x')) 403
Check D8 'Token cu (truoc khi ha quyen) bi chan ngay vi role doc tu DB' (Call POST '/venues' $oB (NewVenue "Old token $ts")) 403

"################ E. TAI KHOAN / THONG BAO ################"
Check E1 'Cap nhat ho so' (Call PUT '/users/me' $uA @{ full_name = 'Rules userA moi'; phone = '0912345678' }) 200
Check E2 'Ho so da doi' (Call GET '/users/me' $uA $null) 200 { param($d) $d.full_name -eq 'Rules userA moi' }
Check E3 'Doi mat khau sai mat khau cu' (Call POST '/auth/change-password' $null @{ email = $acc.userB.email; currentPassword = 'sai'; newPassword = 'New@123456' }) 400
Check E4 'Doi mat khau dung' (Call POST '/auth/change-password' $null @{ email = $acc.userB.email; currentPassword = $pw; newPassword = 'New@123456' }) 200
Check E5 'Dang nhap bang mat khau moi' (Login $acc.userB.email 'New@123456') 200
Check E6 'Dang nhap bang mat khau cu bi tu choi -> 401 kem thong bao' (Login $acc.userB.email) 401 { param($d) $d.message }
Check E12 'Dang nhap thieu mat khau -> 400 kem thong bao' (Call POST '/auth/login' $null @{ email = $acc.userB.email; password = '' }) 400 { param($d) $d.message }
Check E13 'Dang nhap email khong ton tai -> 401' (Login "khongco.$ts@example.com") 401 { param($d) $d.message }
Check E7 'Dang ky push token' (Call POST '/notifications/register' $uA @{ token = "ExponentPushToken[test$ts]"; device = 'e2e' }) 200, 201
$r = Call GET '/notifications/my-notifications' $oA $null
Check E8 'OwnerA co thong bao BOOKING_CREATED / REFUND_REQUESTED' $r 200 { param($d) (@($d).type -contains 'BOOKING_CREATED') -and (@($d).type -contains 'REFUND_REQUESTED') }
$r = Call GET '/notifications/my-notifications' $uA $null
Check E9 'UserA co thong bao BOOKING_CONFIRMED / huy / hoan tien' $r 200 { param($d) (@($d).type -contains 'BOOKING_CONFIRMED') }
"      thong bao userA: " + ((@($r.data) | Group-Object type | ForEach-Object { "$($_.Name)x$($_.Count)" }) -join ', ')
$nid = @($r.data)[0].id
Check E10 'Danh dau da doc' (Call PUT "/notifications/$nid/read" $uA $null) 200
Check E11 'User khac danh dau thong bao cua userA -> 404' (Call PUT "/notifications/$nid/read" $uB $null) 404
Check E14 'Danh dau thong bao khong ton tai -> 404' (Call PUT "/notifications/$([guid]::NewGuid())/read" $uA $null) 404

# ===== P. Cai dat gio vang qua API (PUT /venues/{id} pricingConfig) =====
$VP = MkVenue $oA "Rules VP $ts"; $CP = MkCourt $oA $VP 'P1' 100000; $dp = $d5.ToString('yyyy-MM-dd')
function SlotPrice($d, $t) { [decimal]((@((@($d.courts) | Where-Object { $_.courtId -eq $CP }).slots) | Where-Object { $_.time -eq $t }).price) }
Check P1 'Owner cai gio vang 18:00-00:00 gia 200k' (Call PUT "/venues/$VP" $oA @{ pricingConfig = @(@{ startTime = '18:00'; endTime = '00:00'; pricePerHour = 200000 }) }) 200
Check P2 'Chi tiet san tra ve pricingConfig' (Call GET "/venues/$VP" $uB $null) 200 { param($d) @($d.pricingConfig).Count -eq 1 -and $d.pricingConfig[0].startTime -eq '18:00' -and [decimal]$d.pricingConfig[0].pricePerHour -eq 200000 }
Check P3 'Lich: 17:30 gia thuong 50k/o, 18:00 va 22:30 gio vang 100k/o' (Call GET "/venues/$VP/availability?date=$dp" $uB $null) 200 { param($d) (SlotPrice $d '17:30') -eq 50000 -and (SlotPrice $d '18:00') -eq 100000 -and (SlotPrice $d '22:30') -eq 100000 }
Check P4 'Dat 18:00-19:00 tinh gia gio vang = 200k' (Book $uB $CP $d5.AddHours(18) $d5.AddHours(19)) 200, 201 { param($d) [decimal]$d.totalAmount -eq 200000 }
Check P5 'Khung gio chong nhau -> 400' (Call PUT "/venues/$VP" $oA @{ pricingConfig = @(@{ startTime = '17:00'; endTime = '20:00'; pricePerHour = 150000 }, @{ startTime = '19:00'; endTime = '22:00'; pricePerHour = 200000 }) }) 400 { param($d) $d.message }
Check P6 'Gio bat dau sau gio ket thuc -> 400' (Call PUT "/venues/$VP" $oA @{ pricingConfig = @(@{ startTime = '20:00'; endTime = '18:00'; pricePerHour = 150000 }) }) 400 { param($d) $d.message }
Check P7 'Gia am -> 400' (Call PUT "/venues/$VP" $oA @{ pricingConfig = @(@{ startTime = '18:00'; endTime = '20:00'; pricePerHour = -5 }) }) 400
Check P8 'OwnerB sua gio vang san cua ownerA -> 403' (Call PUT "/venues/$VP" $oB @{ pricingConfig = @() }) 403
Check P9 'Gio vang cu van giu sau cac lan loi' (Call GET "/venues/$VP" $uB $null) 200 { param($d) @($d.pricingConfig).Count -eq 1 }
Check P10 'Sua thong tin khac (khong gui pricingConfig) -> 200' (Call PUT "/venues/$VP" $oA @{ description = 'mo ta moi' }) 200
Check P11 '...gio vang van giu nguyen 1 khung' (Call GET "/venues/$VP" $uB $null) 200 { param($d) @($d.pricingConfig).Count -eq 1 }
Check P12 'Xoa het gio vang (gui mang rong)' (Call PUT "/venues/$VP" $oA @{ pricingConfig = @() }) 200
Check P13 '...lich 18:00 ve gia thuong 50k/o' (Call GET "/venues/$VP/availability?date=$dp" $uB $null) 200 { param($d) (SlotPrice $d '18:00') -eq 50000 }

""
"TONG KET: PASS=$script:pass FAIL=$script:fail"
if ($script:failed.Count) { "Cac ca FAIL:"; $script:failed | ForEach-Object { "  - $_" } }
"Tai khoan (mat khau $pw, userB doi thanh New@123456):"; foreach ($k in 'ownerA', 'ownerB', 'userA', 'userB') { "  ${k}: $($acc[$k].email)" }

