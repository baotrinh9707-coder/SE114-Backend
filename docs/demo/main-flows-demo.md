# Kịch bản demo các luồng chính

Khoảng 15 phút, hai phần: mua bán trên app Android (8 phút), quản trị trên Admin Web (7 phút). Cách cài APK và xử lý sự cố: [demo-guide.md](demo-guide.md). Lỗi đã biết: [../STATUS.md](../STATUS.md).

Phần A đã chạy đạt qua API, phần B đã chạy đạt trên trình duyệt với backend thật (01/01/2027). **Chưa bấm thử trên app.** Hướng dẫn từng nút trên app, có thanh toán sandbox: [app-demo-guide.md](app-demo-guide.md).

## 1. Chuẩn bị

Cần Docker Desktop, Python 3.10+, Node.js 22.12+, hai máy Android (hoặc máy ảo) và ứng dụng Authenticator trên điện thoại.

Backend demo chạy ở cổng 8088 (`DEMO_PORT=8088` trong `.env`), vì 8080 đang bị dự án khác chiếm. `admin-web/.env` phải có `VITE_API_BASE_URL=http://localhost:8088`. Cổng 9000 phải trống.

Chạy tại thư mục `SE114-Backend`:

```powershell
$env:DEMO_API = "http://127.0.0.1:8088/api/v1"
docker compose -f compose.yaml -f compose.demo.yaml up -d --build --wait
python scripts/demo/nearby_demo.py flow       # kiểm tra nhanh, phải đủ 9 bước
python scripts/demo/nearby_demo.py restore    # về dữ liệu sạch
python scripts/demo/prepare_admin.py          # tạo việc cho phần Admin
```

Chạy Admin Web ở cửa sổ khác, tại `SE114-android/admin-web`:

```powershell
npm ci
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
npm run dev
```

Mở http://localhost:5173. **Đăng ký TOTP sau lần `restore` cuối cùng**, vì `restore` xóa cả TOTP và nhân viên đã tạo:

1. Đăng nhập bằng `ADMIN_EMAIL` và `ADMIN_PASSWORD` trong `.env`.
2. Quét mã QR bằng Authenticator, nhập mã 6 số. Nếu được yêu cầu thì đặt mật khẩu mới.
3. Vào **Tài khoản quản trị**, tạo một nhân viên vai trò `MODERATOR`.
4. Đăng nhập nhân viên đó ở cửa sổ ẩn danh, làm lại bước TOTP.

Phải có hai nhân viên vì người đề xuất hoàn tiền không được tự duyệt.

| Vai | Đăng nhập | Mật khẩu |
|---|---|---|
| Người bán | `0900000001` | `Demo2026a` |
| Người mua | `0900000002` | `Demo2026b` |

Đặt GPS hai máy gần UIT (10.8700, 106.8031). Backend từ chối vị trí bị đánh dấu là giả, nên thử check-in trên máy ảo trước.

## 2. Phần A: mua bán trên app

| # | Ai | Thao tác | Cần thấy |
|---|---|---|---|
| 1 | Người bán | Đăng nhập, đăng tin "Xe đạp mini Nhật", 900.000 đ, một ảnh dưới 5 MB | Tin đang bán |
| 2 | Người mua | Mở tin gần, chọn tin | Có khoảng cách làm tròn, không lộ vị trí chính xác |
| 3 | Người mua | Bấm Chat, gửi "Còn hàng không bạn?" | Người bán nhận tin |
| 4 | Người mua | **Đề nghị mua** 850.000 đ | Người bán có thông báo trong app |
| 5 | Người bán | Chấp nhận | Tin chuyển sang đã giữ chỗ |
| 6 | Người mua | **Đề xuất lịch hẹn** sau 10 phút tại cổng trường; người bán **Đồng ý lịch hẹn** | Hai máy cùng thấy giờ và điểm hẹn |
| 7 | Người mua | Mở thanh toán, chọn **VietQR** | Mã QR có số tiền và nội dung. **Không chuyển khoản thật** |
| 8 | Người bán | Xác nhận đã nhận tiền | Thanh toán được ghi nhận |
| 9 | Cả hai | Bấm **Tôi đã đến** | Cả hai đã ở gần điểm hẹn |
| 10 | Cả hai | Người bán xác nhận đã giao, người mua xác nhận đã nhận | Giao dịch hoàn tất, tin đã bán |
| 11 | Cả hai | **Đánh giá** 5 sao, mở hồ sơ | Đánh giá hiện khi đủ hai bên, uy tín tăng |

`prepare_admin.py` đã lưu sẵn tài khoản nhận tiền giả cho người bán để bước 7 chạy được.

## 3. Phần B: quản trị trên Admin Web

`MOD` là nhân viên MODERATOR, `ADMIN` là tài khoản đầu tiên.

| # | Ai | Thao tác | Cần thấy |
|---|---|---|---|
| 1 | ADMIN | Mở **Bảng điều khiển** | Số liệu hệ thống |
| 2 | MOD | **Tranh chấp**: bấm vào cột trạng thái của vụ đang chờ (bấm vào tên sẽ mở hồ sơ người dùng), **Nhận xử lý**, **Ra quyết định** chấp nhận và hoàn tiền | Đề xuất chờ người khác duyệt |
| 3 | ADMIN | Mở cùng vụ, bấm **Duyệt** | Đã giải quyết; tiền hoàn trong khoảng 1 phút |
| 4 | ADMIN | **Tài chính**: **Tạo lô chi trả**, mở lô, **Đánh dấu đã chuyển** | Khoản 500.000 đ đã chi trả (thêm khoản vừa bán trên app, nếu có) |
| 5 | MOD | **Hàng đợi báo cáo**: mở báo cáo, **Nhận xử lý** trước, rồi **Quyết định** khóa 7 ngày, có lý do | Người mua bị khóa |
| 6 | Người mua | Đăng nhập lại trên app, xem lý do, gửi kháng nghị | Kháng nghị đã gửi |
| 7 | ADMIN | Mục kháng nghị: **Nhận xem xét**, **Quyết định** gỡ phạt | Người mua đăng nhập lại được |
| 8 | ADMIN | Mở **Audit log** | Các thao tác vừa làm đều được ghi |

Bước 5 để sau phần A, vì người mua sẽ bị đăng xuất.

## 4. Tránh khi demo

- Đổi bán kính 2–4 km ở trang chủ app: kết quả không đổi.
- Trả Safe Payment ngay trên app: chưa có màn hình. Dùng `sandbox_pay.py` theo [app-demo-guide.md](app-demo-guide.md).
- Tạo lô chi trả lần hai khi không còn khoản nào: báo lỗi 404.
- Nói rằng hệ thống đã thanh toán VNPAY thật. Phần Safe Payment dùng cổng giả lập `SANDBOX`.

## 5. Dự phòng

- App hoặc máy ảo hỏng: chạy `python scripts/demo/nearby_demo.py flow` và trình bày 9 bước in ra.
- Dữ liệu hỏng: chạy `restore`, rồi `prepare_admin.py`, rồi đăng ký lại TOTP và nhân viên.
- Khu vực xác minh trong bản sao lưu hết hạn khoảng **21/01/2027**. Demo sau ngày đó phải tạo lại dữ liệu theo mục 6 của [demo-guide.md](demo-guide.md).
