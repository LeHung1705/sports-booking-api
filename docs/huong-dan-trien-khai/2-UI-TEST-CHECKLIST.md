# Checklist test giao diện app TechBo

Dành cho người test giao diện trên điện thoại (iPhone hoặc Android).
**Trước khi bắt đầu:** làm xong [1-CAI-DAT-VA-CHAY-APP.md](1-CAI-DAT-VA-CHAY-APP.md) đến mục 7, tức là app đã hiện màn đăng nhập trên điện thoại.

## Cách làm

1. Đi lần lượt từng bảng. Ở mỗi bước, làm đúng cột **Thao tác** rồi so màn hình với cột **Phải thấy**.
2. Khớp thì đánh dấu `[x]`. Không khớp thì **chụp màn hình** và ghi lại theo mẫu ở cuối file.
3. Một số bước cần **đổi vai trò**: vào tab **Tài khoản → Đăng xuất**, rồi đăng nhập tài khoản khác. Các chỗ này có ghi 🔁.

## Dữ liệu test

Lấy trong file `ui-test-accounts.txt` do `seed-ui-test.ps1` tạo. `<số>` là dãy số ở cuối tên, ví dụ `1203001344`.

| Ký hiệu trong checklist | Lấy từ file | Ghi chú |
|---|---|---|
| **NGƯỜI DÙNG** | dòng `NGUOI DUNG` | mật khẩu `Test@123456` |
| **CHỦ SÂN** | dòng `CHU SAN` | mật khẩu `Test@123456` |
| **ADMIN** | dòng `ADMIN` | mật khẩu `Test@123456` |
| **Sân chính** | `San UI Test <số>` | mở 05:00–23:00, "San 1" giá 100.000đ/giờ, **giờ vàng 17:00–22:00 giá 200.000đ/giờ** |
| **Sân 24h** | `San 24h <số>` | có sẵn 1 đơn sẽ thành "Hoàn thành" khoảng 2 phút sau khi chạy seed |
| **Voucher** | `UITEST<số>` | giảm 10% |

Mẹo: copy-dán email thay vì gõ tay, vì iPhone hay thêm dấu cách vào cuối email.

---

## A. Đăng nhập và đăng ký

| # | Thao tác | Phải thấy | OK |
|---|---|---|---|
| A1 | Màn đăng nhập: nhập email NGƯỜI DÙNG + mật khẩu **sai** | Thông báo **"Email hoặc mật khẩu không đúng"**, vẫn ở màn đăng nhập, email vừa gõ **không bị xóa** | [ ] |
| A2 | Bấm sang màn **Đăng ký**, bỏ trống mật khẩu, bấm **Đăng Ký** | Báo thiếu thông tin, không tạo tài khoản | [ ] |
| A3 | Đăng nhập NGƯỜI DÙNG với mật khẩu **đúng** | Vào app, có 4 tab dưới: **Trang chủ · Bản đồ · Thông báo · Tài khoản** | [ ] |

## U. Người dùng: tìm sân, đặt sân, voucher, hủy, đánh giá

Đăng nhập: **NGƯỜI DÙNG**

| # | Thao tác | Phải thấy | OK |
|---|---|---|---|
| U1 | Tab **Trang chủ**, kéo xuống để làm mới | Danh mục môn (Bóng đá, Cầu lông…) và danh sách sân; có **Sân chính** | [ ] |
| U2 | Tab **Bản đồ** (cho phép truy cập vị trí nếu được hỏi) | Bản đồ hiện, có điểm đánh dấu sân; chạm vào điểm thì mở được sân | [ ] |
| U3 | Mở **Sân chính** | Có mục Giới thiệu, "Các sân tại địa điểm" (San 1), nút **Đặt sân ngay** | [ ] |
| U4 | **Đặt sân ngay** → chọn **ngày mai** | Lịch chỉ từ **05:00 đến 23:00** | [ ] |
| U5 | Xem giá các ô (mỗi ô 30 phút) | Ô trước 17:00 giá **50.000đ**; ô từ **17:00 đến 21:30** giá **100.000đ** (giờ vàng) | [ ] |
| U6 | Chọn 2 ô **18:00** và **18:30** → **Tiếp tục** | "Tạm tính" = **200.000đ** | [ ] |
| U7 | Màn **Thanh toán**: chọn **Đặt cọc (30%)** | Số phải trả **60.000đ** | [ ] |
| U8 | Nhập **Voucher** → **Áp dụng** | Giảm **20.000đ**, tổng **180.000đ**, **tiền cọc tính lại = 54.000đ**; mã QR theo số tiền này | [ ] |
| U9 | Xác nhận đặt sân → bấm **"Tôi đã thanh toán"** | Báo thành công; đơn ở trạng thái **Chờ duyệt** | [ ] |
| U10 | Quay lại lịch ngày mai của Sân chính | Ô 18:00 và 18:30 hiện **Đã đặt**, không chọn được | [ ] |
| U11 | **Tài khoản → Lịch sử đặt sân của tôi** | Có đơn vừa đặt; các tab lọc gồm Tất cả / Đã duyệt / Chờ duyệt / Đã hủy / Hoàn thành / Đã đánh giá | [ ] |
| U12 | Tab **Hoàn thành** → đơn ở **Sân 24h** → **Viết đánh giá**: 5 sao, nội dung từ 10 ký tự trở lên | Gửi thành công; đơn chuyển sang tab **Đã đánh giá**; không viết đánh giá lần 2 được | [ ] |

🔁 Đăng nhập **CHỦ SÂN** → làm bước **O1, O2** → 🔁 quay lại **NGƯỜI DÙNG**:

| # | Thao tác | Phải thấy | OK |
|---|---|---|---|
| U13 | Mở đơn 18:00 (giờ ở trạng thái **Đã duyệt**) → **Hủy đặt sân** | Hiện chính sách hoàn tiền; vì hủy trước hơn 6 tiếng nên **hoàn 100% số đã trả** | [ ] |
| U14 | Điền **Thông tin nhận tiền hoàn** (Chọn Ngân hàng, Số Tài khoản, tên chủ tài khoản) → **Gửi yêu cầu** | Đơn chuyển **Chờ hoàn tiền**, số tiền hoàn = **54.000đ** | [ ] |
| U15 | Tab **Thông báo** | Có thông báo đơn được xác nhận / hủy | [ ] |
| U16 | **Tài khoản → Chỉnh sửa hồ sơ**: đổi tên → lưu | Tên mới hiện ở trang Tài khoản | [ ] |

## O. Chủ sân

Đăng nhập: **CHỦ SÂN**

| # | Thao tác | Phải thấy | OK |
|---|---|---|---|
| O1 | Tab **Tài khoản** | Có mục **QUẢN LÝ SÂN BÃI**: Sân của tôi, Quản lý đặt sân, Lịch sử & Doanh thu, Voucher | [ ] |
| O2 | **Quản lý đặt sân** → đơn 18:00 của NGƯỜI DÙNG → **Xác nhận thanh toán** | Đơn chuyển **Đã duyệt** | [ ] |
| O3 | *(sau khi người dùng làm U14)* **Quản lý đặt sân** | Đơn có **Yêu cầu hoàn tiền** kèm thông tin ngân hàng → bấm **Xác nhận đã hoàn tiền** → đơn **Đã hủy** | [ ] |
| O4 | 🔁 NGƯỜI DÙNG đặt thêm 1 đơn bất kỳ + "Tôi đã thanh toán" → 🔁 CHỦ SÂN bấm **Từ chối** | Đơn **Đã hủy**; người dùng cũng thấy đơn bị hủy | [ ] |
| O5 | **Lịch sử & Doanh thu** | Có số liệu doanh thu, **biểu đồ hiện bình thường**, không có màn hình đỏ | [ ] |
| O6 | **Voucher** → tạo voucher mới (mã ví dụ `MOI10`, giá trị 10) | Voucher mới hiện trong danh sách | [ ] |
| O7 | Tạo voucher **trùng mã** với Voucher có sẵn | Hiện thông báo **"Mã voucher đã tồn tại"**; app **không bị văng**, không hiện màn hình đỏ | [ ] |
| O8 | **Sân của tôi** → tạo sân mới tên **"San Checklist"**, điền đủ: địa chỉ, SĐT, ngân hàng, giờ mở/đóng cửa | Tạo thành công, sân có nhãn **Đang chờ duyệt** | [ ] |
| O9 | Mở "San Checklist" → **thêm sân con (court)**: tên, môn, giá | Sân con hiện trong danh sách | [ ] |
| O10 | 🔁 NGƯỜI DÙNG tìm "San Checklist" | **Không thấy**, vì sân chưa được duyệt | [ ] |
| O11 | **Sân của tôi** → mở **Sân chính** → bấm nút **bút chì** (góc trên phải hoặc nút tròn góc dưới) → kéo xuống mục **Giờ vàng** | Đã có sẵn 1 khung **17:00 – 22:00, giá 200000** (do seed tạo) | [ ] |
| O12 | Sửa khung đó thành **18:00 – 22:00**, giá **300000** → **Lưu thay đổi** | Báo cập nhật thành công | [ ] |
| O13 | 🔁 NGƯỜI DÙNG mở lịch **ngày mai** của Sân chính | Ô **17:00, 17:30** về giá thường **50.000đ**; ô **18:00 đến 21:30** giá **150.000đ** | [ ] |
| O14 | 🔁 CHỦ SÂN thêm khung **19:00 – 21:00** (chồng lên khung 18:00 – 22:00) → Lưu | Báo lỗi **"... bị chồng lên khung khác"**, không lưu | [ ] |
| O15 | Xóa khung lỗi vừa thêm, sửa khung còn lại về **17:00 – 22:00, giá 200000** → Lưu | Lưu thành công (trả lại như ban đầu để các bước khác đúng giá) | [ ] |

## D. Admin

Đăng nhập: **ADMIN**

| # | Thao tác | Phải thấy | OK |
|---|---|---|---|
| D1 | Tab **Tài khoản** | Có mục **QUẢN TRỊ HỆ THỐNG**: Phê duyệt Venue mới, Quản lý users | [ ] |
| D2 | **Phê duyệt Venue mới** | Thấy "San Checklist" (Chờ duyệt) | [ ] |
| D3 | Bấm **Duyệt** | Báo thành công; sân biến khỏi danh sách chờ | [ ] |
| D4 | 🔁 NGƯỜI DÙNG tìm "San Checklist" | **Thấy** sân, đặt được trong giờ mở cửa đã khai báo | [ ] |
| D5 | 🔁 CHỦ SÂN tạo thêm sân "San Bi Tu Choi" → 🔁 ADMIN bấm **Từ chối → Từ chối & Xóa** | Báo đã từ chối và xóa; chủ sân không còn thấy sân này | [ ] |
| D6 | **Quản lý users** | Có danh sách user, nút Upgrade / Degrade (nâng / hạ quyền) | [ ] |

---

## Không tính là lỗi khi test bằng Expo Go

- **Thông báo đẩy** (hiện ở màn hình khóa) không chạy trong Expo Go. Thông báo trong **tab Thông báo** thì vẫn phải có.
- Thanh toán là **giả lập**: mã QR VietQR + nút "Tôi đã thanh toán", không có tiền thật.
- Màn hình "This is the developer menu…" chỉ là giới thiệu của Expo Go, bấm **Continue** để đóng. Lắc điện thoại sẽ mở menu này (có nút **Reload** để tải lại app).

## Mẫu báo lỗi (gửi kèm ảnh chụp)

```
Bước: U8
Máy: iPhone 13, iOS 18 (hoặc Android ...)
Tài khoản: ui.user.<số>@example.com
Thao tác: nhập voucher UITEST<số> rồi bấm Áp dụng
Thấy: tổng vẫn 200.000đ
Đúng ra: tổng 180.000đ, cọc 54.000đ
Ảnh: (đính kèm; nếu là màn hình đỏ thì chụp cả phần Call Stack)
```
