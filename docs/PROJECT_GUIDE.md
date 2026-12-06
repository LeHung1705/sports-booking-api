# TechBo – Sports Booking: Hướng dẫn toàn bộ dự án

> **Người mới / tester:** bắt đầu từ [huong-dan-trien-khai/1-CAI-DAT-VA-CHAY-APP.md](huong-dan-trien-khai/1-CAI-DAT-VA-CHAY-APP.md) (cài đặt + chạy app) và [huong-dan-trien-khai/2-UI-TEST-CHECKLIST.md](huong-dan-trien-khai/2-UI-TEST-CHECKLIST.md) (test giao diện).

> Tài liệu ghi nhớ để quay lại dự án sau thời gian dài. Cập nhật: 02/12/2026 (sau đợt kiểm thử toàn hệ thống: mục 8 và 10).
> Hai repo: **sports-booking-api** (backend) và **sports-booking-ui** (app mobile).

---

## 1. Tổng quan

App đặt sân thể thao (cầu lông, bóng đá, tennis, bóng rổ, bóng chuyền) với 3 vai trò:

| Vai trò | Làm được gì |
|---|---|
| **USER** (người chơi) | Tìm sân (danh sách / bản đồ), xem lịch trống, đặt sân, áp voucher, chuyển khoản VietQR, hủy & nhận hoàn tiền, đánh giá |
| **OWNER** (chủ sân) | Tạo khu sân (venue) → chờ duyệt, thêm sân con (court), tạo voucher, xác nhận / từ chối đơn, xác nhận hoàn tiền, xem doanh thu |
| **ADMIN** | Duyệt / từ chối venue, nâng USER ↔ OWNER, xem thống kê |

> ⚠️ **Người đăng ký đầu tiên trên một database trống tự động thành ADMIN.**

## 2. Kiến trúc

```
 App Expo (React Native)  ──HTTP/JSON──►  Spring Boot API :8080  ──JPA──►  MySQL :3306 (booking_api)
   │  axios + Bearer token                    │
   │                                          ├─► Firebase Auth (tạo user, verify ID token, custom claim "role")
   │                                          ├─► Cloudinary (lưu ảnh)
   │                                          ├─► Expo Push API (gửi thông báo đẩy)
   └─ img.vietqr.io (ảnh QR chuyển khoản)     └─► VNPay sandbox (có code, app KHÔNG dùng)
```

| | Backend | App |
|---|---|---|
| Ngôn ngữ / framework | Java 21, Spring Boot 3.5.6, Spring Security, JPA/Hibernate | TypeScript, **Expo SDK 58**, React Native 0.88, React 19.3, expo-router 58 (nâng từ SDK 54 ngày 02/12/2026, nhánh `upgrade/expo-sdk-58`) |
| Thư mục | `D:\sports-booking-api` | `D:\sports-booking-ui` |
| Cấu hình chính | `src/main/resources/application.properties` | `api/apiClient.ts` (`API_BASE_URL`) |

### Xác thực (quan trọng để hiểu lỗi 401/403)
1. `POST /auth/register` → backend tạo user trên **Firebase** + lưu vào **MySQL** + gán custom claim `role`.
2. `POST /auth/login` → backend gọi Firebase REST `signInWithPassword` (API key web) → trả `accessToken` (Firebase ID token, sống 1 giờ) + thông tin user lấy từ **MySQL**.
3. App lưu token vào AsyncStorage, gắn `Authorization: Bearer <token>` cho mọi request.
4. `FirebaseAuthFilter` verify token bằng **service account** → lấy role từ custom claim → `ROLE_USER/OWNER/ADMIN`.
5. App nhận 401 → tự xóa token và đưa về màn đăng nhập.

Hệ quả:
- Role được kiểm tra 2 lớp: custom claim trong token (`FirebaseAuthFilter`), sau đó `UserRoleFilter` đọc lại role từ **MySQL**. Test D8 cho thấy hạ quyền có hiệu lực ngay cả với token cũ. Tuy vậy app lưu role lúc đăng nhập để dựng menu, nên **sau khi đổi role người dùng vẫn phải đăng nhập lại** mới thấy menu mới.
- Tài khoản có trên Firebase nhưng **không có trong MySQL** (ví dụ DB mới) → đăng nhập báo lỗi "User not found" (trả 400). Phải đăng ký lại bằng email khác, hoặc khôi phục DB cũ.
- Chỉ `/api/v1/auth/**` là public; mọi API khác (kể cả xem danh sách sân) đều cần token.

## 3. Cấu trúc code

### Backend `src/main/java/com/example/booking_api/`
| Thư mục | Nội dung |
|---|---|
| `controller/` | REST API: Auth, User, Admin, Venue, Court, Booking, Payment (VNPay), Review, Voucher, Notification, FileUpload; `owner/OwnerVoucherController` |
| `service/` | Nghiệp vụ. Quan trọng nhất: `BookingService` (đặt / hủy / xác nhận / hoàn tiền), `VenueService`, `VoucherService`, `NotificationService`, `ExpoPushService` |
| `entity/` + `entity/enums/` | Bảng DB: users, venues, courts, bookings, payments, reviews, vouchers, voucher_redemptions, voucher_venues, notifications, fcm_tokens, venue_pricing_config |
| `event/` | `BookingEvent`, `VenueEvent` + listener **@Async** → lưu thông báo DB + đẩy Expo Push |
| `scheduler/` | `BookingScheduler` (CONFIRMED → COMPLETED khi hết giờ, chạy mỗi 60s), `BookingCleanupScheduler` (PENDING_PAYMENT quá 10 phút → CANCELED) |
| `security/` | `FirebaseAuthFilter`, `UserRoleFilter` |
| `config/` | Security, CORS, Firebase, Cloudinary, VNPay, Jackson |

### App `D:\sports-booking-ui/`
| Thư mục | Nội dung |
|---|---|
| `app/(auth)/` | login, register, forgot-password |
| `app/(tabs)/` | index (trang chủ), map (bản đồ sân), notification, profile (menu thay đổi theo role) |
| `app/venue/[id]`, `app/court/[id]` | Chi tiết khu sân / sân con |
| `app/booking/` | schedule → checkout → payment (QR) → success; my_bookings, detail, review |
| `app/owner/` | my-venues, CreateVenueScreen, VenueDetailScreen, edit-venue, add-court, court-list, bookings (duyệt đơn), history, listvoucher, create (voucher) |
| `app/admin/` | approve-venues, manage-users |
| `api/` | Mỗi file gọi một nhóm API; `apiClient.ts` chứa base URL + interceptor token |
| `context/NotificationContext.tsx`, `utils/pushNotifications.ts` | Đăng ký Expo push token với backend |

## 4. Luồng nghiệp vụ

### 4.1 Vòng đời venue
```
OWNER tạo venue (isActive=false) ──► ADMIN duyệt ──► isActive=true, hiện cho USER
                                  └─► ADMIN từ chối ──► venue bị XÓA
(mỗi bước đều gửi thông báo: VENUE_CREATED → admin, VENUE_APPROVED / VENUE_REJECTED → owner)
```

### 4.2 Vòng đời booking (luồng thanh toán mà app đang dùng)
```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT: USER đặt sân
    PENDING_PAYMENT --> CANCELED: quá 10 phút chưa trả (scheduler)
    PENDING_PAYMENT --> AWAITING_CONFIRM: USER bấm "đã chuyển khoản" (mark-paid)
    PENDING_PAYMENT --> CANCELED: OWNER từ chối (decline)
    AWAITING_CONFIRM --> CONFIRMED: OWNER xác nhận (confirm-payment)
    AWAITING_CONFIRM --> CANCELED: OWNER từ chối (decline)
    CONFIRMED --> COMPLETED: hết giờ chơi (scheduler 60s)
    COMPLETED --> REVIEWED: USER đánh giá
    CONFIRMED --> REFUND_PENDING: hủy, được hoàn > 0
    CONFIRMED --> CANCELED: hủy, hoàn = 0
    REFUND_PENDING --> CANCELED: OWNER xác nhận đã hoàn (refund-confirm)
```

**Quy tắc tính tiền**
- Chia theo từng ô **30 phút**, giá = `pricePerHour × 0.5`; nếu venue có `pricingConfig` (giá theo khung giờ) thì dùng giá đó.
- `payment_option = DEPOSIT` → cọc **30%**; `FULL_PAYMENT` → trả 100%.
- Voucher `PERCENT` / `FIXED`, có `minOrderAmount`, `usageLimit`, hạn dùng; chỉ áp khi booking còn `PENDING_PAYMENT`; mỗi booking 1 voucher; voucher của owner nào chỉ dùng cho sân của owner đó.

**Chính sách hoàn tiền khi hủy** (tính trên số tiền đã cọc / đã trả):
| Thời gian trước giờ đá | Hoàn |
|---|---|
| > 6 giờ | 100% |
| 2 – 6 giờ | 50% |
| < 2 giờ | 0% → CANCELED ngay |
| Đã qua giờ bắt đầu | Không được hủy |

**Thanh toán trên app**: màn `booking/payment` tạo ảnh QR từ `img.vietqr.io` bằng `bankBin` + `bankAccountNumber` của venue → người chơi tự chuyển khoản → bấm xác nhận → chủ sân kiểm tra tài khoản rồi xác nhận. **Không có đối soát tự động.**

### 4.3 Thông báo
Sự kiện → lưu bảng `notifications` + gửi Expo Push tới các token trong `fcm_tokens`:
`BOOKING_CREATED` (khi user mark-paid → owner), `BOOKING_CONFIRMED`, `BOOKING_CANCELLED`, `REFUND_REQUESTED`, `REFUND_COMPLETED`, `VENUE_CREATED / APPROVED / REJECTED`, `REMINDER` (nhắc trước giờ đá).
Bấm vào thông báo trên app → điều hướng tới màn liên quan (xem `app/_layout.tsx`).

## 5. Danh sách API chính (prefix `/api/v1`)

| Nhóm | Endpoint |
|---|---|
| Auth | `POST /auth/register`, `POST /auth/login`, `POST /auth/forgot-password`, `POST /auth/change-password`, `POST /auth/logout`, `GET /auth/test` |
| User | `GET /users/me`, `PUT /users/me` |
| Venue | `GET /venues`, `GET /venues/{id}`, `GET /venues/{id}/availability?date=`, `GET /venues/my-venues`, `POST/PUT/DELETE /venues[/{id}]` (OWNER/ADMIN) |
| Court | `GET /venues/{vid}/courts[/{cid}]`, `GET .../{cid}/availability?date=`, `POST/PUT/DELETE` (OWNER) |
| Booking | `POST /bookings`, `GET /bookings`, `GET /bookings/{id}`, `PUT /bookings/{id}/apply-voucher | remove-voucher | cancel | mark-paid` |
| Booking (owner) | `GET /bookings/owner`, `GET /bookings/owner/pending`, `GET /bookings/owner/revenue-stats`, `PUT /bookings/{id}/confirm-payment | decline | refund-confirm` |
| Voucher (owner) | `GET/POST /owner/vouchers`, `PUT/DELETE /owner/vouchers/{id}` |
| Review | `POST /reviews`, `GET /venues/{id}/reviews`, `GET /courts/{id}/reviews` |
| Notification | `POST /notifications/register | unregister`, `GET /notifications/my-notifications`, `PUT /notifications/{id}/read` |
| Admin | `GET /admin/stats`, `GET /admin/users`, `GET /admin/venues/pending`, `PUT /admin/venues/{id}/approve | reject`, `PUT /admin/users/{uid}/upgrade | degrade` |
| Khác | `POST /upload/image` (Cloudinary), `POST /payments/create` + `GET /payments/vnpay/ipn` (VNPay, app chưa dùng) |

Body mẫu: `postman_body_examples.json` ở gốc repo backend và script `docs/scripts/e2e-flow.ps1`.

## 6. Cài đặt môi trường (Windows)

Đã cài qua `winget` ngày 02/12/2026: Git, Microsoft OpenJDK 21, Node.js LTS, MySQL Server 8.4.

**Firebase:** từ 02/12/2026 dùng project riêng **`sports-booking-5b846`** (tài khoản Google của Nhật Minh). Project cũ `booking-app-a3ea2` do tech lead tạo, key đã bị thu hồi và không còn truy cập được. Các tài khoản người dùng cũ nằm trên project đó nên không dùng được nữa.

**Các file bí mật / cấu hình máy:**
| Cấu hình | Lấy ở đâu |
|---|---|
| `src/main/resources/firebase-service-account.json` (không có trong git) | Firebase Console → project → ⚙️ Project settings → *Service accounts* → **Generate new private key** |
| `firebase.api.key` trong `application.properties` | ⚙️ Project settings → *General* → Web API Key (chỉ hiện sau khi bật Authentication và thêm một Web app `</>`) |
| Firebase Authentication | *Security → Authentication → Sign-in method* → bật **Email/Password** |
| IP trong `sports-booking-ui/api/apiClient.ts` | `ipconfig` → IPv4 của card Wi‑Fi (hiện là `192.168.102.54`) |

Hai thứ `firebase-service-account.json` và `firebase.api.key` **phải cùng một project**. Nếu lệch: đăng nhập thì được nhưng mọi API khác trả 401.

**MySQL** được cài dạng chạy tay (không phải Windows service), dữ liệu nằm ở `D:\mysql-data`, user `root`, mật khẩu theo `application.properties`, database `booking_api`. Bảng do Hibernate tự tạo (`ddl-auto=update`).

## 7. Chạy hằng ngày

Mở 3 cửa sổ PowerShell, chạy theo thứ tự:

```powershell
# 1) MySQL
& "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysqld.exe" --datadir=D:\mysql-data --console

# 2) Backend  (chờ dòng "Started BookingApiApplication")
cd D:\sports-booking-api
.\mvnw.cmd spring-boot:run
#    kiểm tra: http://localhost:8080/api/v1/auth/test  → "Backend is running!"

# 3) App  (terminal mở trước khi cài Node / chưa khởi động lại máy: nạp PATH trước)
$env:Path = [Environment]::GetEnvironmentVariable('Path','Machine') + ';' + [Environment]::GetEnvironmentVariable('Path','User')
cd D:\sports-booking-ui
$env:REACT_NATIVE_PACKAGER_HOSTNAME = '192.168.102.54'   # IP Wi-Fi của máy (tránh Expo lấy nhầm IP Tailscale)
npx.cmd expo start --offline --clear   # --offline: không hỏi đăng nhập Expo (câu hỏi đó làm điện thoại báo "request timed out")
#    quét QR: iPhone dùng app Camera, Android dùng Expo Go (điện thoại cùng Wi-Fi với máy tính)
```

Lưu ý:
- Nếu chạy bằng file jar (`java -jar target\booking_api-0.0.1-SNAPSHOT.jar`) thì phải build lại (`.\mvnw.cmd -DskipTests package`) sau khi thay `firebase-service-account.json`, vì file này được đóng gói vào jar.
- Expo Go trên store chỉ hỗ trợ **SDK mới nhất** (iOS không cài được bản cũ). App đã được nâng lên SDK 58 vì lý do này; khi Expo ra SDK mới hơn thì phải nâng tiếp (`npx.cmd expo install expo@^<bản mới> --fix -- --legacy-peer-deps`, đọc changelog trên expo.dev/changelog). Thông báo đẩy không hoạt động trong Expo Go.
- iPhone: phải bật **Cài đặt → Quyền riêng tư & Bảo mật → Mạng cục bộ → Expo Go**, nếu không Expo Go báo "request timed out".
- Dùng `npx.cmd` thay `npx` nếu PowerShell báo "running scripts is disabled" (Windows chặn file `.ps1`).
- Mở `http://<IP>:8081` bằng trình duyệt máy tính sẽ thấy lỗi `react-native-maps` trên web: bình thường, app chỉ dành cho điện thoại.
- Windows Firewall phải cho phép Java (cổng 8080) và Node (cổng 8081) trên mạng Private.

## 8. Kiểm thử end-to-end tự động

Hai script, chạy khi backend + MySQL đang bật. Mỗi lần chạy tạo user mới thật trên Firebase (email `@example.com`, mật khẩu `Test@123456`).

| Script | Nội dung | Thời gian |
|---|---|---|
| `docs/scripts/e2e-flow.ps1` | **Luồng chính** của 3 vai trò: đăng ký/đăng nhập → admin nâng owner → owner tạo venue → admin duyệt → court + voucher → user xem lịch, đặt, đặt trùng, áp voucher → mark-paid → owner xác nhận → hủy + hoàn tiền → từ chối đơn → scheduler COMPLETED → review → thông báo, doanh thu | ~3 phút |
| `docs/scripts/e2e-rules.ps1` | **Quy tắc & ràng buộc**: V = kiểm tra dữ liệu đầu vào, A = phân quyền chéo giữa các user/owner, B = quy tắc đặt sân (trùng giờ, đặt đồng thời, khung hủy, tự hủy 10 phút, giá giờ vàng), C = voucher, D = vòng đời venue/admin, E = tài khoản/thông báo | ~2 phút |

```powershell
# DB trống: tài khoản đăng ký đầu tiên của e2e-flow tự thành ADMIN
powershell -ExecutionPolicy Bypass -File D:\sports-booking-api\docs\scripts\e2e-flow.ps1
# DB đã có admin: truyền email admin
powershell -ExecutionPolicy Bypass -File D:\sports-booking-api\docs\scripts\e2e-flow.ps1  -AdminEmail techbo.test.admin.1202222619@example.com
powershell -ExecutionPolicy Bypass -File D:\sports-booking-api\docs\scripts\e2e-rules.ps1 -AdminEmail techbo.test.admin.1202222619@example.com
```
Trong `e2e-rules.ps1`, mỗi ca ghi **kết quả đúng theo nghiệp vụ**. `FAIL` = hệ thống làm sai, tức là bug cần sửa (xem mục 10).

### Kết quả ngày 02/12/2026
| Bộ test | Ban đầu | Sau sửa bug nghiêm trọng (#1–#4) | Sau sửa bug trung bình (#5–#10) |
|---|---|---|---|
| Unit test backend (`mvnw package`) | 16/20 (4 ca thiếu mock) | 33/33 | **48/48 PASS** (thêm `VenueScheduleTest` 5, `VenueServiceDeleteTest` 3, `BookingServiceTest` +7); sau sửa bug nhẹ (06/12/2026) **50/50** |
| e2e-flow (luồng chính) | 50/50 (doanh thu rỗng, kỳ vọng sai) | 50/50 | **50/50 PASS** |
| e2e-rules (quy tắc) | 66/80 | 76/84 | **91/93 PASS**; sau PR #25 **92/93**; sau sửa bug nhẹ #11, #13, #14 (06/12/2026) **109/109 PASS** (thêm E12–E14, P1–P13) |

> Ghi chú script: venue trong e2e-flow và venue `VA24` trong e2e-rules mở **24/24** (`openTime = closeTime = 00:00`) vì có ca đặt theo giờ tương đối (now + 70 giây, now + 4h); nếu dùng 05:00–23:00 thì chạy test ban đêm sẽ bị chặn bởi giờ mở cửa.
| App: đóng gói Android (`expo export`) | Thành công |
| App: TypeScript (`tsc`) | 10 lỗi kiểu (không chặn chạy) |

**Những gì đã xác nhận hoạt động đúng:** đăng ký/đăng nhập/đổi mật khẩu; tài khoản đầu tiên thành ADMIN; nâng/hạ quyền có hiệu lực ngay (role đọc lại từ DB mỗi request, kể cả token cũ); venue chờ duyệt bị ẩn với user, duyệt xong mới hiện; venue bị từ chối thì bị xóa; chặn đặt trùng giờ (409), cho đặt sát giờ (end = start) và đặt cùng giờ ở court khác; **8 request đặt cùng slot đồng thời chỉ 1 thành công**; tính tiền theo ô 30 phút, cọc 30%, giá giờ vàng (`pricingConfig`); hủy > 6h hoàn 100% cọc, 2–6h hoàn 50%, < 2h hoàn 0 và hủy ngay; tự hủy đơn chưa thanh toán sau 10 phút; CONFIRMED → COMPLETED khi hết giờ; chỉ review được đơn COMPLETED, mỗi đơn 1 lần → REVIEWED; voucher: giá trị tối thiểu, hết hạn, tắt, giới hạn lượt, gỡ voucher trả lại lượt, giảm không âm, voucher của owner khác bị từ chối, không áp sau khi đã báo chuyển khoản; user/owner khác không xem, hủy, xác nhận được đơn của người khác; thông báo DB được tạo đúng cho từng sự kiện.

### Tài khoản test đang có trong DB (mật khẩu `Test@123456`)
| Vai trò | Email | Ghi chú |
|---|---|---|
| ADMIN | `techbo.test.admin.1202222619@example.com` | Admin duy nhất của DB hiện tại |
| OWNER | `techbo.test.owner.1202223307@example.com` | Có venue "San Test 1202223307" đã duyệt, 1 court 100k/h, voucher `TEST1202223307` (10%) |
| USER | `techbo.test.user.1202223307@example.com` | Có lịch sử đặt / hủy / đánh giá |
| OWNER / USER | `techbo.rules.{ownera,usera,...}.<thời gian>@example.com` | Do e2e-rules tạo; `userb` đã đổi mật khẩu thành `New@123456` |

Dùng các tài khoản này đăng nhập trên app để xem từng màn hình theo vai trò.

## 9. Sự cố thường gặp

| Triệu chứng | Nguyên nhân / cách xử lý |
|---|---|
| Đăng ký báo `Lỗi hệ thống: ... invalid_grant ... Invalid JWT Signature` | Private key trong `firebase-service-account.json` đã bị xóa / thu hồi trên Google Cloud → tạo key mới (mục 6), build lại, khởi động lại backend |
| Mọi API trả 401 dù đã đăng nhập | Token hết hạn (1 giờ) hoặc backend chưa khởi tạo được Firebase (xem log: `Failed to initialize Firebase`) |
| Đăng nhập báo 400 "Thiếu dữ liệu hoặc lỗi khác" | Sai mật khẩu, **hoặc** email có trên Firebase nhưng chưa có trong MySQL. Backend gộp mọi lỗi đăng nhập thành 400 |
| Được nâng OWNER nhưng vẫn 403 | Đăng xuất rồi đăng nhập lại để lấy token có role mới |
| App báo `Network Error` | Sai IP trong `apiClient.ts`, khác Wi‑Fi, firewall chặn, hoặc backend chưa chạy |
| Đã chép file key nhưng backend vẫn dùng key cũ | Windows ẩn đuôi file nên dễ đặt nhầm tên thành `firebase-service-account.json.json`. Kiểm tra bằng `dir src\main\resources`. Nhớ build lại jar |
| Truy vấn DB bằng tay thấy giờ lệch 7 tiếng | Bình thường: DB lưu **UTC** (JDBC `serverTimezone=UTC`), app hiển thị giờ VN. Khi viết SQL so sánh thời gian, dùng `UTC_TIMESTAMP()` thay vì `NOW()` |
| Thiếu bảng `venues / payments / notifications / fcm_tokens` trên DB mới | Đã sửa bằng `hibernate.globally_quoted_identifiers_skip_column_definitions=true` trong `application.properties` (02/12/2026) |

## 10. Bug đã xác nhận bằng test (02/12/2026), xếp theo mức độ

### 🔴 Nghiêm trọng — ✅ ĐÃ SỬA 02/12/2026 (chưa commit)
| # | Bug | Test | Cách đã sửa |
|---|---|---|---|
| 1 | **Owner bất kỳ thêm / sửa giá / xóa court trong venue của owner khác** (ví dụ đổi giá sân đối thủ về 1đ) | A10–A12 ✅ | `CourtController` truyền `firebaseUid`; `CourtService` kiểm tra người gọi là chủ venue hoặc ADMIN → 403; court không thuộc venue trên URL → 404 |
| 2 | **Voucher không giảm số tiền phải chuyển**: trả full 100k + voucher 10% → `depositAmount` (số tiền trên QR) vẫn 100k; cọc vẫn 30% giá gốc → hoàn tiền cũng sai | C12, C15–C17 ✅ | Cột mới `bookings.payment_option` (`DEPOSIT`/`FULL_PAYMENT`; đơn cũ null thì suy ra từ `deposit < total`). `applyVoucher / removeVoucher` tính lại `depositAmount` = 30% hoặc 100% tổng mới |
| 3 | **Không hủy / từ chối được lần thứ 2 cùng khung giờ**: unique `(court_id, start_time, end_time, status)` → `Duplicate entry` khi có 2 đơn `CANCELED` | B12, B13 ✅ | Đổi thành index thường `idx_booking_court_time`; `config/SchemaMigrationRunner` tự `DROP` unique cũ khi khởi động (idempotent). Unique cũ từng vô tình chặn đặt trùng đồng thời → thay bằng **khóa bi quan trên court** (`CourtRepository.findByIdForUpdate`) + `createBooking` chạy `READ_COMMITTED` (với REPEATABLE READ, snapshot tạo trước khi lấy khóa nên vẫn lọt 3/8 request) |
| 4 | **Doanh thu bỏ sót đơn đã đánh giá** (`REVIEWED`) | e2e-flow ✅ | `BookingService.getRevenueStats` + app `app/owner/history.tsx` thêm `REVIEWED` |

### 🟠 Trung bình — ✅ ĐÃ SỬA 02/12/2026 (chưa commit)
| # | Bug | Test | Cách đã sửa |
|---|---|---|---|
| 5 | Đặt được sân ở venue **chưa được admin duyệt** (gọi thẳng API) | B20 ✅ | `createBooking`: venue `isActive != true` → 400 "Sân chưa được duyệt, chưa thể đặt" |
| 6 | Đặt được **ngoài giờ mở cửa** của venue | V11–V14 ✅ | `createBooking` kiểm tra bằng `service/VenueSchedule` → 400 "Ngoài giờ mở cửa của sân (05:00 - 23:00)". Lịch trống (cả 2 API) cũng sinh ô theo đúng giờ mở cửa |
| 7 | Lịch trống hiển thị **giá thường cho giờ vàng** | B17, B22 ✅ | Cả `GET /venues/{id}/courts/{courtId}/availability` và `GET /venues/{id}/availability` (app dùng) lấy giá từ `VenueSchedule.pricePerHourAt`, **cùng công thức** với lúc tính tiền |
| 8 | Voucher giới hạn theo venue **không được kiểm tra** | C14 ✅ | `applyVoucher`: `voucher.venues` khác rỗng mà không chứa venue của booking → 400 "Voucher không áp dụng cho sân này". Danh sách rỗng = mọi venue của owner |
| 9 | Admin **không từ chối được venue đã có court**; xóa venue trả câu SQL thô | D3, D4, D9–D12 ✅ | `VenueService.removeVenueCompletely` (dùng cho owner xóa + admin từ chối): gỡ liên kết `voucher_venues` → xóa court → xóa venue, trong 1 transaction. Venue **đã có booking** thì không xóa (giữ lịch sử/doanh thu) → 409 với thông báo rõ |
| 10 | Không có xử lý lỗi chung: validation 400 **không có thông báo**, lộ câu SQL | V5, D4 ✅ | `config/GlobalExceptionHandler` (`@RestControllerAdvice`): mọi lỗi dạng `{"message": ...}`; validation thêm `"errors": {field: lỗi}`; lỗi ràng buộc DB → 409 không lộ SQL; lỗi lạ → 500 "Lỗi hệ thống..." (chi tiết chỉ ghi log). Controller tự try/catch vẫn giữ nguyên |

**Quy ước giờ mở cửa** (`VenueSchedule`): null → 05:00–23:00; `close > open` → trong ngày; `close < open` → qua đêm (vd 18:00–02:00); `open == close` → 24/24. Booking được kết thúc đúng giờ đóng cửa.

### 🟡 Nhẹ — ✅ ĐÃ SỬA HẾT 06/12/2026
| # | Bug | Test |
|---|---|---|
| 11 | ~~User khác đánh dấu "đã đọc" được thông báo của người khác~~ ✅ `NotificationService.markAsRead(id, firebaseUid)` chỉ cho chủ thông báo; người khác hoặc id không tồn tại → 404 | E11, E14 ✅ |
| 12 | ~~Tạo trùng mã voucher trả 500 thay vì 400/409~~ ✅ đã sửa ở PR #25 (06/12/2026): trả 409 "Mã voucher đã tồn tại" | C6 ✅ |
| 13 | ~~Sai mật khẩu khi đăng nhập trả 400 "Thiếu dữ liệu hoặc lỗi khác" thay vì 401~~ ✅ `AuthService.login` đọc mã lỗi Firebase: thiếu dữ liệu 400, sai email/mật khẩu 401 "Email hoặc mật khẩu không đúng", sai quá nhiều lần 429, khóa 403; app hiện đúng thông báo và không tự chuyển trang khi 401 ở màn đăng nhập | E6, E12, E13, e2e-flow ✅ |
| 14 | ~~Không có API cấu hình giá giờ vàng~~ ✅ `PUT /venues/{id}` nhận `pricingConfig` (`[{startTime:"17:00", endTime:"22:00", pricePerHour:200000}]`; bỏ trống = giữ nguyên, `[]` = xóa hết; kiểm tra bắt đầu < kết thúc, tròn 30 phút, không chồng nhau; `endTime 00:00` = hết ngày). `GET /venues/{id}` trả `pricingConfig`. App: mục **Giờ vàng** trong màn Chỉnh sửa sân | P1–P13 ✅ |

### Ràng buộc database (Hibernate tự tạo)
- **Khóa ngoại** (đều `NO ACTION`, không cascade): bookings → courts/users, courts → venues, venues → users, payments/reviews/voucher_redemptions → bookings, vouchers → users, voucher_venues → vouchers/venues, venue_pricing_config → venues. Bảng `notifications` **không có khóa ngoại**.
- **Unique:** `users.email`, `users.firebase_uid`, `payments.booking_id`, `payments.vnp_txn_ref`, `fcm_tokens.token`, `voucher_redemptions(voucher_id, booking_id)`. (Unique `bookings(court_id, start_time, end_time, status)` đã bỏ — bug #3.)
- **Chỉ được kiểm tra trong code, DB không chặn:** mã voucher không trùng, mỗi booking 1 review, rating 1..5, không đặt chồng giờ. Chống đặt chồng giờ đồng thời dựa vào khóa `SELECT … FOR UPDATE` trên court + `READ_COMMITTED` (B18 cùng slot, B21 chồng một phần: 8 request → đúng 1 thành công).
- Kiểu `enum` của MySQL cho các trạng thái: thêm giá trị mới vào enum Java thì Hibernate `ddl-auto=update` tự `ALTER` cột.

## 11. Nợ kỹ thuật khác

- **Bảo mật:** mật khẩu DB, Cloudinary secret, VNPay hash secret đang commit thẳng vào repo (`application.properties`, `VnPayConfig.java`). Nên chuyển sang biến môi trường. Firebase web API key đã chuyển từ `AuthService.java` sang `application.properties` (key này vốn công khai).
- `POST /auth/change-password` là API public, xác thực bằng email + mật khẩu cũ chứ không bằng token.
- `VoucherController` map tới `/v1/vouchers` (thiếu `/api`) và không khớp với rule `/v1/owner/**`, `/v1/admin/**` trong `SecurityConfig`. Các rule này thực tế không có tác dụng; phân quyền thật nằm ở `@PreAuthorize`.
- Lịch trống của court (`/courts/{id}/availability`) cố định 05:00–23:00; lịch trống của venue thì dùng `openTime / closeTime`.
- VNPay: URL return / IPN trỏ `localhost` và IPN đòi xác thực → không hoạt động với điện thoại thật. App hiện không dùng.
- Repo backend commit cả `node_modules/` (~7.300 file) cùng `package.json` chứa `firebase` không dùng tới → nên xóa khỏi git.
- Test: `BookingServiceTest` lỗi 4 ca vì thiếu mock `eventPublisher`, `taskScheduler`. `PaymentServiceTest` pass 8/8.
- App: 10 lỗi TypeScript cũ đã sửa khi nâng SDK 58 (`tsc` = 0 lỗi, `expo-doctor` 20/20). Đã gỡ các gói không còn dùng: `@react-navigation/*` (expo-router 58 không cần), `react-native-linear-gradient`.
- Lockfile của app không đồng bộ (`npm ci` lỗi) → dùng `npm install`.
