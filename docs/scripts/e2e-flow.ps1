# Luong chinh 3 vai tro. DB trong: tai khoan dang ky dau tien tu thanh ADMIN.
# DB da co admin: truyen -AdminEmail (va -AdminPassword) de dung admin co san.
param([string]$Base = "http://localhost:8080/api/v1", [string]$AdminEmail = '', [string]$AdminPassword = 'Test@123456')
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$script:pass = 0; $script:fail = 0
$ts = Get-Date -Format 'MMddHHmmss'
$pw = 'Test@123456'

function Call($method, $path, $token, $body) {
    $h = @{}
    if ($token) { $h['Authorization'] = "Bearer $token" }
    $p = @{ Uri = "$Base$path"; Method = $method; Headers = $h; UseBasicParsing = $true; ContentType = 'application/json; charset=utf-8' }
    if ($null -ne $body) { $p['Body'] = [Text.Encoding]::UTF8.GetBytes(($body | ConvertTo-Json -Depth 6)) }
    try {
        $r = Invoke-WebRequest @p
        $txt = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
        $code = [int]$r.StatusCode
    } catch {
        $resp = $_.Exception.Response
        if (-not $resp) { return @{ code = 0; raw = $_.Exception.Message; data = $null } }
        $code = [int]$resp.StatusCode
        $txt = $_.ErrorDetails.Message
        if (-not $txt) { try { $sr = New-Object IO.StreamReader($resp.GetResponseStream(), [Text.Encoding]::UTF8); $txt = $sr.ReadToEnd() } catch { $txt = '' } }
    }
    if ($null -eq $txt) { $txt = '' }
    $data = $null; try { $data = $txt | ConvertFrom-Json } catch {}
    return @{ code = $code; raw = $txt; data = $data }
}
function Check($name, $res, [int[]]$expect, $extra) {
    $ok = $expect -contains $res.code
    if ($ok -and $extra) { $ok = & $extra $res.data }
    if ($ok) { $script:pass++; $tag = 'PASS' } else { $script:fail++; $tag = 'FAIL' }
    $snippet = $res.raw; if ($snippet.Length -gt 160) { $snippet = $snippet.Substring(0,160) + '...' }
    "[{0}] {1} -> HTTP {2} | {3}" -f $tag, $name, $res.code, $snippet
}
function Login($email) { $p = if ($AdminEmail -and $email -eq $AdminEmail) { $AdminPassword } else { $pw }; (Call POST '/auth/login' $null @{ email = $email; password = $p }) }

"===== 1. AUTH: dang ky 3 tai khoan ====="
$emails = @{ admin = "techbo.test.admin.$ts@example.com"; owner = "techbo.test.owner.$ts@example.com"; user = "techbo.test.user.$ts@example.com" }
$toRegister = 'admin','owner','user'
if ($AdminEmail) { $emails.admin = $AdminEmail; $toRegister = 'owner','user' }
foreach ($k in $toRegister) {
    $r = Call POST '/auth/register' $null @{ full_name = "Test $k"; email = $emails[$k]; password = $pw }
    Check "register $k ($($emails[$k]))" $r 200,201
    if ($r.code -notin 200,201) { "DUNG: dang ky that bai -> kiem tra firebase-service-account.json (xem docs muc Su co)"; exit 1 }
}
$r = Call POST '/auth/register' $null @{ full_name = 'dup'; email = $emails.user; password = $pw }
Check "register trung email -> loi" $r 400,409,500

$tok = @{}; $uid = @{}; $role = @{}
foreach ($k in 'admin','owner','user') {
    $r = Login $emails[$k]; Check "login $k" $r 200 { param($d) $d.accessToken -or $d.token -or $d.idToken }
    $tok[$k] = if ($r.data.accessToken) { $r.data.accessToken } elseif ($r.data.token) { $r.data.token } else { $r.data.idToken }
    $u = if ($r.data.user) { $r.data.user } else { $r.data.userInfo }
    $uid[$k] = $u.firebaseUid; $role[$k] = $u.role
    "      role=$($role[$k]) uid=$($uid[$k])"
}
$r = Call POST '/auth/login' $null @{ email = $emails.user; password = 'wrong-pass' }
Check "login sai mat khau -> loi" $r 400,401,403,500
Check "goi API khong co token -> 401/403" (Call GET '/users/me' $null $null) 401,403
Check "GET /users/me (user)" (Call GET '/users/me' $tok.user $null) 200

"===== 2. ADMIN: nang quyen owner ====="
Check "admin stats" (Call GET '/admin/stats' $tok.admin $null) 200
Check "user goi admin API -> 403" (Call GET '/admin/stats' $tok.user $null) 403
Check "admin upgrade owner" (Call PUT "/admin/users/$($uid.owner)/upgrade" $tok.admin $null) 200
$r = Login $emails.owner; $tok.owner = if ($r.data.accessToken) { $r.data.accessToken } else { $r.data.token }
Check "owner login lai (lay token co role OWNER)" $r 200

"===== 3. OWNER: tao san -> ADMIN duyet ====="
$venueBody = @{ name = "San Test $ts"; address = '1 Vo Van Ngan'; city = 'Ho Chi Minh'; district = 'Thu Duc'; lat = 10.85; lng = 106.77
    phone = '0901234567'; description = 'San test tu dong'; bankBin = '970436'; bankName = 'Vietcombank'; bankAccountNumber = '0123456789'; bankAccountName = 'TEST OWNER'
    openTime = '00:00'; closeTime = '00:00' }   # mo 24/24 (open == close): muc 7 dat san "now + 70s" chay duoc o moi gio
Check "user tao san -> 403" (Call POST '/venues' $tok.user $venueBody) 403
$r = Call POST '/venues' $tok.owner $venueBody; Check "owner tao san (cho duyet)" $r 201 { param($d) $d.isActive -eq $false }
$venueId = $r.data.id
$r = Call GET '/venues' $tok.user $null; Check "san chua duyet KHONG hien voi user" $r 200 { param($d) -not (@($d) | Where-Object { $_.id -eq $venueId }) }
Check "admin xem san cho duyet" (Call GET '/admin/venues/pending' $tok.admin $null) 200 { param($d) @($d) | Where-Object { $_.id -eq $venueId } }
Check "admin duyet san" (Call PUT "/admin/venues/$venueId/approve" $tok.admin $null) 200
$r = Call GET '/venues' $tok.user $null; Check "san da duyet hien voi user" $r 200 { param($d) @($d) | Where-Object { $_.id -eq $venueId } }
Check "owner xem my-venues" (Call GET '/venues/my-venues' $tok.owner $null) 200

"===== 4. OWNER: them san con (court) + voucher ====="
$r = Call POST "/venues/$venueId/courts" $tok.owner @{ name = 'San 1'; sport = 'BADMINTON'; pricePerHour = 100000; isActive = $true }
Check "owner tao court 100k/h" $r 200,201; $courtId = $r.data.id
Check "user tao court -> 403" (Call POST "/venues/$venueId/courts" $tok.user @{ name = 'x'; sport = 'BADMINTON'; pricePerHour = 1 }) 403
Check "chi tiet venue" (Call GET "/venues/$venueId" $tok.user $null) 200
$vcode = "TEST$ts"
$now = Get-Date
$r = Call POST '/owner/vouchers' $tok.owner @{ code = $vcode; type = 'PERCENT'; value = 10; minOrderAmount = 0; validFrom = $now.AddDays(-1).ToString('yyyy-MM-ddTHH:mm:sszzz'); validTo = $now.AddDays(30).ToString('yyyy-MM-ddTHH:mm:sszzz'); usageLimit = 100; active = $true; venueIds = @($venueId) }
Check "owner tao voucher giam 10%" $r 200,201

"===== 5. USER: dat san -> tra tien -> owner xac nhan -> huy -> hoan tien ====="
$day = (Get-Date).AddDays(1).ToString('yyyy-MM-dd')
$r = Call GET "/venues/$venueId/courts/$courtId/availability?date=$day" $tok.user $null
Check "xem lich trong ngay mai" $r 200 { param($d) @($d).Count -gt 0 }
$b1 = @{ court_id = $courtId; start_time = "$($day)T18:00:00"; end_time = "$($day)T19:30:00"; payment_option = 'DEPOSIT' }
$r = Call POST '/bookings' $tok.user $b1; Check "tao booking 18:00-19:30, coc 30%" $r 201 { param($d) $d.status -eq 'PENDING_PAYMENT' -and [decimal]$d.totalAmount -eq 150000 -and [decimal]$d.depositAmount -eq 45000 }
$bookingId = $r.data.id
Check "dat trung gio -> 409" (Call POST '/bookings' $tok.user $b1) 409
Check "ap voucher" (Call PUT "/bookings/$bookingId/apply-voucher" $tok.user @{ voucher_code = $vcode }) 200 { param($d) [decimal]$d.discount_value -eq 15000 }
Check "ap voucher lan 2 -> 409" (Call PUT "/bookings/$bookingId/apply-voucher" $tok.user @{ voucher_code = $vcode }) 409
Check "owner xac nhan khi user chua tra -> loi" (Call PUT "/bookings/$bookingId/confirm-payment" $tok.owner $null) 400
Check "user bao da chuyen khoan (mark-paid)" (Call PUT "/bookings/$bookingId/mark-paid" $tok.user @{ refundBankName = 'ACB'; refundAccountNumber = '111222333'; refundAccountName = 'TEST USER' }) 200 { param($d) $d.status -eq 'AWAITING_CONFIRM' }
Check "owner thay don cho xac nhan" (Call GET '/bookings/owner/pending' $tok.owner $null) 200 { param($d) @($d) | Where-Object { $_.id -eq $bookingId } }
Check "user tu xac nhan -> 403" (Call PUT "/bookings/$bookingId/confirm-payment" $tok.user $null) 403
Check "owner xac nhan thanh toan" (Call PUT "/bookings/$bookingId/confirm-payment" $tok.owner $null) 200 { param($d) $d.status -eq 'CONFIRMED' }
Check "user xem lich su booking" (Call GET '/bookings' $tok.user $null) 200
$r = Call PUT "/bookings/$bookingId/cancel" $tok.user @{ cancel_reason = 'Ban viec'; bank_name = 'ACB'; account_number = '111222333'; account_holder_name = 'TEST USER' }
# 150k - voucher 10% = 135k -> coc 30% = 40.500 -> huy >6h hoan 100% coc = 40.500
Check "user huy (>6h truoc gio da -> hoan 100% tien coc da tra = 40.500)" $r 200 { param($d) $d.status -eq 'REFUND_PENDING' -and [decimal]$d.refundAmount -eq 40500 }
Check "owner xac nhan da hoan tien" (Call PUT "/bookings/$bookingId/refund-confirm" $tok.owner $null) 200 { param($d) $d.status -eq 'CANCELED' }

"===== 6. TU CHOI DON ====="
$b2 = @{ court_id = $courtId; start_time = "$($day)T08:00:00"; end_time = "$($day)T09:00:00"; payment_option = 'FULL_PAYMENT' }
$r = Call POST '/bookings' $tok.user $b2; $b2Id = $r.data.id
Check "tao booking tra full" $r 201 { param($d) [decimal]$d.depositAmount -eq 100000 }
Call PUT "/bookings/$b2Id/mark-paid" $tok.user $null | Out-Null
Check "owner tu choi don" (Call PUT "/bookings/$b2Id/decline" $tok.owner $null) 200 { param($d) $d.status -eq 'CANCELED' }

"===== 7. BOOKING NGAN -> scheduler COMPLETED -> REVIEW ====="
$s = (Get-Date).AddSeconds(70); $e = $s.AddSeconds(40)
$r = Call POST '/bookings' $tok.user @{ court_id = $courtId; start_time = $s.ToString('yyyy-MM-ddTHH:mm:ss'); end_time = $e.ToString('yyyy-MM-ddTHH:mm:ss'); payment_option = 'FULL_PAYMENT' }
Check "tao booking sap dien ra" $r 201; $b3Id = $r.data.id
Call PUT "/bookings/$b3Id/mark-paid" $tok.user $null | Out-Null
Call PUT "/bookings/$b3Id/confirm-payment" $tok.owner $null | Out-Null
Check "review khi chua xong -> loi" (Call POST '/reviews' $tok.user @{ bookingId = $b3Id; rating = 5; comment = 'x' }) 400,409,500
"      ... cho scheduler (chay moi 60s) chuyen sang COMPLETED"
$status = ''
for ($i = 0; $i -lt 20 -and $status -ne 'COMPLETED'; $i++) { Start-Sleep 10; $status = (Call GET "/bookings/$b3Id" $tok.user $null).data.status }
Check "scheduler chuyen booking -> COMPLETED" @{ code = 200; raw = "status=$status"; data = $status } 200 { param($d) $d -eq 'COMPLETED' }
Check "user danh gia 5 sao" (Call POST '/reviews' $tok.user @{ bookingId = $b3Id; rating = 5; comment = 'San dep, test tu dong' }) 200,201
Check "booking -> REVIEWED" (Call GET "/bookings/$b3Id" $tok.user $null) 200 { param($d) $d.status -eq 'REVIEWED' }
Check "review lan 2 -> loi" (Call POST '/reviews' $tok.user @{ bookingId = $b3Id; rating = 4 }) 400,409,500
Check "xem review cua venue" (Call GET "/venues/$venueId/reviews" $tok.user $null) 200

"===== 8. THONG BAO + DOANH THU ====="
foreach ($k in 'admin','owner','user') {
    $r = Call GET '/notifications/my-notifications' $tok[$k] $null
    Check "thong bao cua $k" $r 200
    @($r.data) | Select-Object -First 6 | ForEach-Object { "        - [$($_.type)] $($_.title)" }
}
Check "owner xem doanh thu: phai = 50.000d cua don da REVIEWED (don huy/tu choi khong tinh)" (Call GET '/bookings/owner/revenue-stats' $tok.owner $null) 200 { param($d) (@($d) | Measure-Object -Property value -Sum).Sum -eq 50000 }

""
"TONG KET: PASS=$script:pass FAIL=$script:fail"
"Tai khoan test (mat khau $pw):"; $emails.GetEnumerator() | ForEach-Object { "  $($_.Key): $($_.Value)" }


