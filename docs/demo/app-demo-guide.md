# Hướng dẫn demo bằng app Android (có thanh toán sandbox)

Khoảng 12 phút với hai máy Android. Phần quản trị sau đó: [main-flows-demo.md](main-flows-demo.md), mục 3.

Backend, lệnh sandbox và Admin Web đã chạy thử ngày 01/01/2027. **Các thao tác trên app chưa được bấm thử**: tên nút lấy từ mã nguồn. Hãy tập trọn một lần trước buổi demo.

**Thanh toán:** app chưa có màn hình trả tiền cho Safe Payment. Vì vậy người thuyết trình chạy `sandbox_pay.py` để đóng vai cổng thanh toán, rồi app hiện trạng thái tiền đang được giữ. Không có tiền thật. Khi trình bày, hãy nói rõ đây là cổng giả lập.

## 1. Chuẩn bị một lần

### Cấu hình

`.env` của backend cần các dòng sau:

```
DEMO_FCM_CREDENTIALS=/run/secrets/fcm.json
DEMO_PORT=8088
DEMO_MINIO_PUBLIC_ENDPOINT=http://localhost:9000
```

`admin-web/.env` cần `VITE_API_BASE_URL=http://localhost:8088`.

Dùng 8088 vì cổng 8080 của máy đang bị dự án khác chiếm. File `deploy/secrets/fcm.json` và `app/google-services.json` phải thuộc cùng project Firebase. Cả hai đều không được commit.

### Build app

Cần Android Studio, Android SDK 37 và JDK 25. Chạy tại `SE114-android`:

```powershell
.\gradlew.bat :app:assembleDebug "-PAPI_BASE_URL=http://localhost:8080/"
```

APK nằm ở `app/build/outputs/apk/debug/app-debug.apk`. Không dùng APK cũ trên GitHub nếu muốn có push. Nếu `local.properties` có dòng `API_BASE_URL` thì dòng đó được ưu tiên, nên hãy xóa hoặc sửa cho khớp.

### Thiết bị

Dùng hai máy: một người bán, một người mua. Một máy ảo cộng một điện thoại cắm USB nhẹ hơn hai máy ảo. Máy ảo phải là loại có **Google Play** thì mới nhận được push.

Lấy mã thiết bị bằng `adb devices`, rồi chạy cho **từng máy**:

```powershell
adb -s <mã> install -r app-debug.apk
adb -s <mã> reverse tcp:8080 tcp:8088
adb -s <mã> reverse tcp:9000 tcp:9000
```

App gọi `localhost:8080` trên điện thoại, `adb reverse` chuyển về cổng 8088 của máy tính. Phải chạy lại hai lệnh `reverse` mỗi khi rút cáp hoặc khởi động lại máy ảo.

Đặt vị trí máy ảo ở UIT (kinh độ trước, vĩ độ sau):

```powershell
adb -s <mã> emu geo fix 106.8031 10.8700
```

Người bán nên dùng máy ảo, vì vị trí đăng tin phải cách khu vực "Nhà" ở UIT dưới 1.500 m.

## 2. Ngay trước buổi demo

Chạy tại `SE114-Backend`, trong cùng một cửa sổ PowerShell:

```powershell
$env:DEMO_API = "http://127.0.0.1:8088/api/v1"
docker compose -f compose.yaml -f compose.demo.yaml up -d --wait
python scripts/demo/nearby_demo.py restore
python scripts/demo/prepare_admin.py
```

Giữ cửa sổ này mở để chạy lệnh thanh toán ở bước 7. Sau `restore`, phải đăng nhập lại trên app.

| Vai | Số điện thoại | Mật khẩu |
|---|---|---|
| Người bán | `0900000001` | `Demo2026a` |
| Người mua | `0900000002` | `Demo2026b` |

Trên mỗi máy: đăng nhập, **cho phép thông báo** và **cho phép vị trí chính xác**.

## 3. Kịch bản

| # | Máy | Thao tác | Cần thấy |
|---|---|---|---|
| 1 | Bán | Tab **Khám phá** → **Đăng tin mới**. Thêm ảnh dưới 5 MB, tiêu đề "Xe đạp mini Nhật", giá 900.000, bật nhận thương lượng giá, lấy vị trí GPS → **Đăng tin ngay** | Tin đã đăng |
| 2 | Mua | Tab **Khám phá**, tải lại, mở tin | Có khoảng cách, vị trí được làm mờ |
| 3 | Mua | **Nhắn tin**, gửi "Còn hàng không bạn?". Trước đó cho máy bán về màn hình chính | Máy bán hiện **thông báo đẩy**; bấm vào để mở chat |
| 4 | Mua | Ở trang tin: **Trả giá**, nhập 850.000 → **Gửi đề nghị** | Trạng thái "Đang chờ trả lời" |
| 5 | Bán | Mở **Thông báo** → giao dịch → **Chấp nhận** | "Đã chấp nhận", tin được giữ chỗ |
| 6 | Mua | **Hồ sơ → Lịch sử giao dịch & đánh giá**, mở giao dịch | Chi tiết giao dịch, mục **Thanh toán** |
| 7 | Máy tính | `python scripts/demo/sandbox_pay.py` | "Đã trả 867.000 đ qua SANDBOX (gồm phí 17.000 đ)" |
| 8 | Mua | Bấm **Tải lại** ở trang giao dịch, rồi mở **Hồ sơ → Lịch sử thanh toán → Xem biên nhận** | "Thanh toán an toàn", "**Đang giữ hộ**", có phí và mã thanh toán |
| 9 | Mua | **Đề xuất lịch hẹn**: "10 phút nữa", địa điểm "Cổng trường UIT", tọa độ **Vị trí hiện tại của tôi** → **Gửi lịch hẹn** | "Chờ xác nhận" |
| 10 | Bán | **Đồng ý lịch hẹn** | "Đã chốt" trên cả hai máy |
| 11 | Cả hai | **Tôi đã đến** | "Cả hai bên đã check-in gần điểm hẹn" |
| 12 | Bán, rồi mua | **Tôi đã giao hàng**; máy mua tải lại → **Tôi đã nhận hàng** | "Hoàn tất" |
| 13 | Mua | Mở lại **Lịch sử thanh toán** | "**Đã giải ngân**" |
| 14 | Cả hai | Chọn 5 sao → **Gửi đánh giá**, mở **Hồ sơ** | Uy tín có thêm một giao dịch và một đánh giá |

Ở bước 9, hai máy phải cách nhau dưới 100 m, nên đặt cùng một tọa độ.

### Nối sang Admin Web

Trong **Tài chính → Chi trả → Tạo lô chi trả**, lô có hai khoản: 500.000 đ chuẩn bị sẵn và 850.000 đ vừa bán trên app, tổng 1.350.000 đ.

### Thêm: VietQR (nếu còn thời gian)

Với một giao dịch khác đã được chấp nhận và **chưa chạy `sandbox_pay.py`**: máy mua bấm **Chọn cách trả tiền → Chuyển khoản VietQR → Tạo mã QR**; máy bán mở **Xem thanh toán → Đã nhận tiền**. Số tài khoản là giả, **không quét để chuyển tiền thật**.

## 4. Điều cần tránh

- Sau bước 7, đừng mở **Chọn cách trả tiền**: màn đó báo "Bản ứng dụng này chưa hỗ trợ cách trả đó".
- Khi đã chọn Safe Payment thì phải trả tiền trước (bước 7): chưa trả thì app không hiện nút xác nhận giao, nhận.
- Đừng khóa người mua ở Admin Web trước khi xong phần app.
- Đừng đổi bán kính 2–4 km ở trang chủ: kết quả không đổi.

## 5. Sự cố

| Hiện tượng | Cách xử lý |
|---|---|
| App không kết nối được | Chạy lại hai lệnh `adb reverse`; mở http://localhost:8088/actuator/health trên máy tính |
| Không hiện ảnh | Thiếu `adb reverse tcp:9000 tcp:9000`, hoặc `DEMO_MINIO_PUBLIC_ENDPOINT` chưa là `http://localhost:9000` |
| Không có push | App phải ở nền, đã cho phép thông báo, và được build kèm `google-services.json`. Xem `docker logs nearby-demo-backend-1 2>&1 \| Select-String "FCM"` |
| `sandbox_pay.py` báo chưa có giao dịch | Người bán chưa chấp nhận, hoặc người mua đã tạo mã QR |
| `sandbox_pay.py` báo không kết nối được | Chưa đặt `$env:DEMO_API` trong cửa sổ đó |
| Check-in báo xa điểm hẹn | Đặt lại GPS hai máy cùng tọa độ |
| Hỏng dữ liệu | Chạy lại mục 2, đăng nhập lại trên app và đăng ký lại TOTP trên web |

Phương án dự phòng nếu app hỏng: `python scripts/demo/nearby_demo.py flow` chạy cùng luồng mua bán qua API.
