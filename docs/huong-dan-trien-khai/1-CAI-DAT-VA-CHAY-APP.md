# Cài đặt và chạy app TechBo (máy mới, Windows)

Dành cho người mới clone code về để **chạy và test giao diện app**. Làm lần lượt từ mục 1 đến mục 7. Lần đầu mất khoảng 45–60 phút, chủ yếu là thời gian tải.

```
 Điện thoại (Expo Go) ──Wi-Fi──►  Laptop: Metro :8081 (app)  +  Backend :8080  ──►  MySQL :3306
                                                                    └──► Firebase (đăng nhập)
```

Hệ thống gồm 2 repo, đặt cạnh nhau:
- `sports-booking-api`: backend Spring Boot. Thư mục `docs/` của repo này chứa tài liệu.
- `sports-booking-ui`: app di động, viết bằng Expo SDK 58 / React Native.

> Mọi lệnh bên dưới chạy trong **PowerShell** (hoặc terminal của VS Code).

---

## 1. Cài công cụ (một lần)

```powershell
winget install --id Git.Git -e
winget install --id Microsoft.OpenJDK.21 -e
winget install --id OpenJS.NodeJS.LTS -e
winget install --id Oracle.MySQL -e
```

Cài xong thì **khởi động lại máy**, hoặc ít nhất đóng hẳn VS Code và mọi terminal. Nếu không, terminal sẽ báo `npx`, `git`, `java` "is not recognized".

Kiểm tra:
```powershell
git --version; java -version; node -v; & "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysqld.exe" --version
```
Node cần bản **22.13 trở lên** (Expo SDK 58 yêu cầu). Nếu thư mục MySQL không phải `8.4` thì sửa đường dẫn trong các lệnh bên dưới cho đúng.

Trên điện thoại, cài **Expo Go** từ App Store hoặc CH Play.

## 2. Lấy code

```powershell
cd D:\            # hoặc thư mục bạn muốn
git clone https://github.com/LeHung1705/sports-booking-api.git
git clone https://github.com/LeHung1705/sports-booking-ui.git
```

## 3. MySQL (một lần)

MySQL cài bằng winget chưa có dữ liệu và chưa chạy dưới dạng dịch vụ. Cần tạo thư mục dữ liệu và đặt mật khẩu `root` **trùng với cấu hình backend** (`Lehung1705`):

```powershell
$my = "C:\Program Files\MySQL\MySQL Server 8.4\bin"
& "$my\mysqld.exe" --initialize-insecure --datadir=D:\mysql-data      # tạo dữ liệu, root chưa có mật khẩu
Start-Process "$my\mysqld.exe" -ArgumentList '--datadir=D:\mysql-data','--port=3306','--console'   # mở cửa sổ MySQL, ĐỪNG tắt
Start-Sleep 10
& "$my\mysql.exe" -uroot -e "ALTER USER 'root'@'localhost' IDENTIFIED BY 'Lehung1705';"
```

- Không cần tạo database. Backend tự tạo `booking_api` và các bảng ở lần chạy đầu.
- Nếu máy **đã có MySQL sẵn** (XAMPP, MySQL Installer...) với mật khẩu khác, chỉ cần đặt biến môi trường trước khi chạy backend: `$env:DB_PASSWORD = '<mật khẩu của bạn>'`. Không phải sửa file.
- Mỗi lần mở lại máy, chạy lại dòng `Start-Process ... mysqld.exe ...` ở trên để bật MySQL.

## 4. Backend

**4.1 File key Firebase (bắt buộc, KHÔNG có trên GitHub).** Xin file `firebase-service-account.json` từ trưởng nhóm qua Zalo, Drive hoặc email, rồi chép vào:
```
sports-booking-api\src\main\resources\firebase-service-account.json
```
Windows hay ẩn đuôi file, nên dễ đặt nhầm thành `firebase-service-account.json.json`. Kiểm tra bằng lệnh `dir src\main\resources`.

**4.2 Chạy backend:**
```powershell
cd D:\sports-booking-api
.\mvnw.cmd spring-boot:run
```
- Lần đầu mất vài phút để tải thư viện. Chờ đến khi thấy dòng `Started BookingApiApplication`. **Giữ cửa sổ này mở.**
- Kiểm tra bằng cách mở trình duyệt vào http://localhost:8080/api/v1/auth/test, phải thấy `Backend is running!`.
- Nếu Windows hỏi cho phép **Java** qua tường lửa thì chọn **Allow**, tick cả **Private** và **Public**.

## 5. Tạo dữ liệu test (mỗi máy chạy 1 lần)

Mở **terminal thứ 2** (backend vẫn chạy ở terminal 1):
```powershell
cd D:\sports-booking-api
powershell -ExecutionPolicy Bypass -File docs\scripts\seed-ui-test.ps1
```
Script tạo các dữ liệu sau và in ra màn hình, đồng thời lưu vào file `ui-test-accounts.txt`:
- 3 tài khoản: **ADMIN, CHỦ SÂN, NGƯỜI DÙNG**, mật khẩu `Test@123456`.
- Sân **"San UI Test …"** mở cửa 05:00–23:00, giá 100k/giờ, **giờ vàng 17:00–22:00 giá 200k/giờ**.
- Sân **"San 24h …"**, kèm 1 đơn sẽ tự chuyển sang "Hoàn thành" sau khoảng 2 phút (để test viết đánh giá).
- Voucher **UITEST…** giảm 10%.

Các trường hợp đặc biệt:
- Database đã có admin thì thêm `-AdminEmail <email admin> -AdminPassword <mật khẩu>`.
- Mật khẩu MySQL khác `Lehung1705` thì thêm `-DbPassword <mật khẩu>`.
- MySQL không phải bản 8.4 thì thêm `-MySql "<đường dẫn>\mysql.exe"`.

## 6. App: chạy trên laptop (Metro)

Mở **terminal thứ 3**:
```powershell
cd D:\sports-booking-ui
npm install                 # lần đầu, khoảng 1 phút (file .npmrc đã cấu hình sẵn)
npx.cmd expo login          # đăng nhập tài khoản Expo (miễn phí, tạo ở https://expo.dev/signup). BẮT BUỘC với iPhone
npx.cmd expo start --clear  # chạy app, hiện mã QR. GIỮ cửa sổ này mở
```
- App **tự tìm địa chỉ backend** theo IP của laptop, không cần sửa code khi đổi máy hoặc đổi Wi-Fi.
- Nếu laptop có nhiều mạng (VPN, Tailscale, máy ảo...) và mã QR hiện sai IP, đặt IP Wi-Fi trước khi chạy. Xem IP bằng lệnh `ipconfig`, dòng IPv4 của Wi-Fi:
  ```powershell
  $env:REACT_NATIVE_PACKAGER_HOSTNAME = '192.168.x.x'
  npx.cmd expo start --clear
  ```
- Nếu Windows hỏi cho phép **Node.js** qua tường lửa thì chọn **Allow**, tick cả **Private** và **Public**.
- App chỉ chạy trên điện thoại. Mở `http://localhost:8081` bằng trình duyệt sẽ thấy lỗi `react-native-maps`, **điều này là bình thường**.
- *(Tùy chọn)* Muốn xem app ngay trên laptop thì cài Android Studio, tạo máy ảo Android, rồi bấm phím `a` trong cửa sổ Metro.

## 7. App: mở trên điện thoại

1. Điện thoại và laptop dùng **cùng một Wi-Fi**, và tắt 4G.
2. **iPhone:** vào **Cài đặt → Quyền riêng tư & Bảo mật → Mạng cục bộ** và bật **Expo Go**.
3. Mở Expo Go và **đăng nhập cùng tài khoản Expo** đã dùng ở lệnh `npx.cmd expo login`.
4. Quét mã QR trong cửa sổ Metro:
   - **iPhone:** dùng app **Camera** → bấm "Mở bằng Expo Go".
   - **Android:** mở Expo Go → **Scan QR code**.
5. Lần đầu tải khoảng 1 phút, sau đó hiện màn **đăng nhập**. Dùng tài khoản trong `ui-test-accounts.txt`, rồi làm theo [2-UI-TEST-CHECKLIST.md](2-UI-TEST-CHECKLIST.md).

---

## 8. Mỗi lần làm việc (sau khi đã cài xong)

```powershell
# Terminal 1: MySQL
Start-Process "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysqld.exe" -ArgumentList '--datadir=D:\mysql-data','--port=3306','--console'
# Terminal 1: Backend
cd D:\sports-booking-api; .\mvnw.cmd spring-boot:run
# Terminal 2: App
cd D:\sports-booking-ui; npx.cmd expo start --clear
# Điện thoại: quét mã QR
```
Khi code trên GitHub có thay đổi, chạy `git pull` ở **cả 2 repo**. Sau đó chạy `npm install` ở `sports-booking-ui`.

## 9. Gặp lỗi

| Triệu chứng | Cách xử lý |
|---|---|
| `npx` / `git` / `java` **is not recognized** | Khởi động lại máy. Nếu vẫn lỗi, chạy dòng sau rồi thử lại: `$env:Path = [Environment]::GetEnvironmentVariable('Path','Machine') + ';' + [Environment]::GetEnvironmentVariable('Path','User')` |
| `running scripts is disabled on this system` | Dùng `npx.cmd`, `npm.cmd` thay cho `npx`, `npm` |
| `Need to install the following packages: expo@...` | Đang đứng **sai thư mục**. Chạy `cd D:\sports-booking-ui` trước |
| Điện thoại báo **Request timed out** | (1) iPhone chưa bật quyền **Mạng cục bộ** cho Expo Go. (2) Cửa sổ Metro đang hỏi `Log in / Proceed anonymously`, hãy chạy `npx.cmd expo login` rồi chạy lại. (3) Điện thoại khác Wi-Fi, hoặc Wi-Fi công cộng chặn các máy kết nối với nhau (thử phát Wi-Fi từ laptop) |
| **You need to be signed in to Expo Go and Expo CLI** | Đăng nhập **cùng 1 tài khoản Expo** ở cả `npx.cmd expo login` và app Expo Go |
| **Project is incompatible with this version of Expo Go** | Expo Go đã lên SDK mới hơn 58. Báo trưởng nhóm nâng SDK (`npx.cmd expo install expo@^<bản mới> --fix`) |
| Lỗi về `owner` / project không thuộc tài khoản của bạn | Trong `app.json`, xóa dòng `"owner": ...` và khối `"eas": {...}` trên máy mình (**không commit** thay đổi này) |
| App báo **"Email hoặc mật khẩu không đúng"** | Gõ sai email hoặc mật khẩu: chú ý chữ **T** viết hoa trong `Test@123456`, và iPhone hay thêm **dấu cách ở cuối** email. Nên copy-dán email từ `ui-test-accounts.txt` |
| **Network Error** trên app | Backend chưa chạy, hoặc tường lửa chặn Java. Trên điện thoại mở `http://<IP laptop>:8080/api/v1/auth/test`, phải thấy `Backend is running!` |
| Màn hình đỏ `Gradient package was not found` / thiếu module | Chưa chạy `npm install` sau khi `git pull` |
| Backend lỗi `invalid_grant` / `Failed to initialize Firebase` | Thiếu hoặc sai file `firebase-service-account.json` (xem mục 4.1) |
| Backend lỗi `Access denied for user 'root'` | Mật khẩu MySQL khác `Lehung1705`. Đặt `$env:DB_PASSWORD='<mật khẩu>'` rồi chạy lại |
| Backend lỗi `Communications link failure` | MySQL chưa bật (xem mục 3) |

Tài liệu kỹ thuật đầy đủ (kiến trúc, API, luồng nghiệp vụ, bug đã biết) nằm trong [../PROJECT_GUIDE.md](../PROJECT_GUIDE.md).
