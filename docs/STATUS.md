# Trạng thái tích hợp Nearby (01/01/2027)

Phạm vi: `SE114-Backend`, app Android và `admin-web` trong `SE114-android`. Các bản sửa B1, W1, W2 nằm ở nhánh `fix/safe-payment-completion` (backend) và `fix/admin-csv-report-reasons` (frontend).

**Kết luận:** backend đủ luồng R1. Android và Admin Web đã nối với API thật ở các luồng chính, nhưng chưa khớp 100%. Điểm nặng nhất còn lại: app không có màn hình Safe Payment.

Demo: [app Android](demo/app-demo-guide.md), [các luồng chính và Admin Web](demo/main-flows-demo.md).

## 1. File `.env`

Ban đầu thiếu 13 biến (Payment, VNPAY, Admin TOTP). Đã bổ sung đủ theo `.env.example`; các giá trị có sẵn được giữ nguyên.

| Nhóm | Trạng thái |
|---|---|
| PostgreSQL, Redis, MinIO, RabbitMQ, JWT, OTP | Đủ, backend khởi động bình thường |
| `PAYMENT_AES_KEY`, `ADMIN_TOTP_AES_KEY` | Đã sinh ngẫu nhiên. Cần sao lưu: mất khóa thì không đọc lại được số tài khoản và TOTP |
| Gmail SMTP | Đăng nhập SMTP được. Chưa gửi thử email |
| eSMS | Đã có key nhưng chưa thử. `SMS_PROVIDER=log` nên OTP chỉ nằm trong log |
| `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET` | **Trống.** Lấy khi đăng ký VNPAY sandbox. Chưa cần khi dùng `SANDBOX` |
| `DEMO_FCM_CREDENTIALS` | Đã cấu hình cho container demo. Google chấp nhận khóa; chưa thử push tới điện thoại thật. `FCM_CREDENTIALS` để trống khi chạy trực tiếp trên máy và khi chạy test |
| `VNPAY_ALLOWED_IPS`, `ADMIN_ALLOWED_CIDRS` | Để trống là đúng khi chạy local |
| `DEMO_PORT`, `DEMO_MINIO_PUBLIC_ENDPOINT` | Đã thêm: backend demo ở cổng 8088, ảnh qua `localhost:9000` |

`app/google-services.json` đã có, cùng project Firebase với backend. Phải build lại app để dùng.

## 2. Đã kiểm thử

| Hạng mục | Kết quả |
|---|---|
| Build và chạy 5 container Docker | Đạt |
| Mua bán: đăng tin, đề nghị, hẹn, check-in, giao nhận, đánh giá, uy tín | Đạt 9/9 bước qua API |
| Chat REST, thông báo, yêu thích, tìm kiếm, bản đồ | Đạt qua API |
| Admin: đăng nhập, TOTP, đổi mật khẩu, tạo nhân viên | Đạt qua API |
| VietQR; Safe Payment với `SANDBOX`; chi trả cho người bán | Đạt qua API |
| Tranh chấp, hai người duyệt, hoàn tiền | Đạt qua API |
| Báo cáo, khóa tài khoản, khiếu nại, mở khóa | Đạt qua API |
| Admin Web: lint, build, test | Đạt, 82/82 test |
| Admin Web trên Chrome với backend thật | Đạt 27/27 bước |
| Bộ test tự động của backend (`gradlew build`) | Đạt 2573/2573, coverage 96,8% |
| Safe Payment chưa trả tiền | Bị chặn xác nhận giao, nhận (409) qua API |
| FCM phía backend | Đạt: gửi bằng token giả, Google nhận khóa và từ chối token |

**Chưa kiểm thử:**

- App Android: máy này không có Android SDK, nên chưa build, chưa chạy test và chưa bấm thử. Phần Android chỉ dựa trên đọc code.
- Chat qua STOMP giữa hai máy, VNPAY thật, push tới điện thoại thật, SMS thật.

## 3. Mức tích hợp theo luồng

| Luồng | Backend | Android (đọc code) | Admin Web (đọc code) |
|---|---|---|---|
| Đăng ký OTP, đăng nhập, quên mật khẩu | Đủ | Đủ | Đủ, có TOTP |
| Xác minh khu vực | Đủ | Đủ | — |
| Tin gần, tìm kiếm, bản đồ, đăng tin, yêu thích | Đủ | Đủ, có lỗi bán kính (A2) | — |
| Chat, thông báo | Đủ | Đủ; push chờ thử trên máy thật | — |
| Giao dịch, hẹn, check-in, đánh giá | Đủ | Đủ | — |
| Tiền mặt, VietQR | Đủ | Đủ | — |
| Safe Payment | Đủ với `SANDBOX` | **Chưa có màn hình** | Đủ |
| Báo cáo, tranh chấp, khóa, khiếu nại | Đủ | Đủ, trừ tranh chấp thanh toán | Đủ, có lỗi nhỏ (W3–W5) |
| Đối soát | Chưa có (R2) | — | Chưa có |

Cả 126 endpoint mà app Android gọi đều có trong backend.

## 4. Việc cần sửa

| Mã | Mức | Vấn đề | Vị trí | Bằng chứng |
|---|---|---|---|---|
| A1 | **Cao** | App không gọi `POST /transactions/{id}/payments/safe`, cũng không xử lý `nearby://payment-result` | `ui/payment` | Đọc code |
| A2 | Trung bình | Đổi bán kính 2–4 km không đổi kết quả khi đã có khu vực | `HomeViewModel.kt`, `DiscoveryService.java:196` | Đọc code |
| A3 | Trung bình | Danh sách giao dịch dừng ở 30 mục mỗi vai trò | `TransactionListViewModel.kt:50` | Đọc code |
| W3 | Trung bình | Chuyển báo cáo không nhập lý do thì lỗi 422, dù giao diện ghi là tùy chọn | `ReassignDialog.tsx:73` | Đọc code |
| W4 | Trung bình | Tạo lô khi không có khoản nào đến hạn: báo thành công rồi lỗi 404 | `FinancePage.tsx:268` | Đọc code |
| W5 | Trung bình | Nút quyết định hiện cả khi chưa nhận xử lý, bấm vào lỗi 409 | `ReportsPage.tsx:500` | Đọc code |
| B2 | Thấp | Ảnh tin quá 5 MB kẹt ở `UPLOADING` thay vì `REJECTED` | `ListingImageService.java:78` | Đọc code |
| B3 | Thấp | Từ chối lịch hẹn không gửi thông báo cho người đề xuất | `AppointmentService.java:113` | Đọc code |
| B4 | Thấp | Tên khu vực luôn trống; tài liệu ghi là để sau R1 | `UserArea.java:52` | Đọc code |
| C1 | Cấu hình | Bản release Android trỏ tới `api.example.com`; demo phải dùng bản debug | `app/build.gradle.kts:61` | Đọc code |

Thứ tự đề xuất: A2, W3–W5, rồi A1.

### Đã sửa (01/01/2027)

| Mã | Cách sửa |
|---|---|
| B1 | Khi đã chọn Safe Payment, hai bên chỉ xác nhận hoặc đánh dấu đã bán được sau khi tiền đang được giữ; nếu không, lỗi `409 SAFE_PAYMENT_NOT_HELD`. Không thể chọn Safe Payment sau khi một bên đã xác nhận |
| W1 | Tải CSV gửi `Accept: text/csv` |
| W2 | Bộ lọc lý do gọi API theo từng loại đối tượng; đổi loại thì bỏ lý do đang chọn |
