# Changelog

Nhật ký các thay đổi đáng chú ý trên toàn bộ hệ thống (đa repo). Chi tiết kỹ thuật đầy đủ nằm ở [ARCHITECTURE.md](./ARCHITECTURE.md) (§14, §15) và trong README/CLAUDE.md của từng repo — file này chỉ tóm tắt theo mốc thời gian để dễ tra cứu "cái gì đổi, khi nào, vì sao".

## 2026-08-23

### Migrate port 808x → 82xx

Đổi port mặc định của 3 service backend để tránh xung đột với các project khác trên cùng máy:

| Service | Port cũ | Port mới |
|---|---|---|
| gateway-service | 8080 | 8280 |
| user-service | 8081 | 8281 |
| trip-service | 8082 | 8282 |

Cập nhật `application.yml`, `.env`/`.env.example` (cả web-app, mobile-app), toàn bộ README/CLAUDE.md, `docs/API.md`, Postman collection.

### Bổ sung tài liệu kiến trúc & deploy

- **[ARCHITECTURE.md](./ARCHITECTURE.md)** (mới): sơ đồ kiến trúc tổng thể, sơ đồ triển khai, sơ đồ tuần tự cho từng luồng nghiệp vụ (auth/JWT, quên mật khẩu, tạo chuyến đi + thêm thành viên, tạo chi tiêu, tất toán công nợ, xuất Excel, tìm bạn qua SĐT, ghi chú chuyến đi), nguyên tắc bảo mật/phân quyền đã áp dụng.
- **[DEPLOYMENT.md](./DEPLOYMENT.md)** (mới): hướng dẫn deploy thủ công — bật 3 service + Redis + PostgreSQL + Cloudflare Tunnel (backend), deploy lên Vercel (web).

### Tự đánh giá bảo mật — phát hiện và vá 6 lỗ hổng

Toàn bộ đã được **verify thật qua API/Browser thật**, không chỉ dựa vào unit test. Xem `docs/ARCHITECTURE.md` §14–§15 để biết chi tiết kỹ thuật + cách verify từng mục.

**Đợt 1:**
1. **CSV/Formula Injection khi xuất Excel** (`trip-service`) — escape chuỗi người dùng nhập bắt đầu bằng `=`/`+`/`-`/`@` trong `ExpenseExportService`.
2. **Thiếu rate limit ở endpoint public** (`user-service`) — `RateLimitFilter` (Redis-backed, theo IP + path) cho `/auth/login`, `/register`, `/forgot-password`.
3. **Gateway không truyền IP client thật xuống downstream** (`gateway-service`) — `ProxyForwardingFilter` resolve và ghi đè `X-Forwarded-For` đáng tin cậy (ưu tiên `Cf-Connecting-Ip`), để rate limit theo IP hoạt động đúng.

**Đợt 2:**
4. **JWT chuyển từ HS256 (secret đối xứng dùng chung 3 service) sang RS256 (khóa bất đối xứng)** — chỉ `user-service` giữ private key; `trip-service`/`gateway-service` chỉ giữ public key để verify.
5. **`X-Admin-Key` so sánh constant-time + báo động Telegram khi sai** (`user-service`) — `MessageDigest.isEqual()` thay `String.equals()`, thêm rate limit cho `/admin/reset-password`, alert Telegram tức thời khi sai key.
6. **Refresh token chuyển từ `localStorage` sang cookie `httpOnly`** (`web-app` + `user-service`) — cookie `HttpOnly; Secure; SameSite=None`, thêm endpoint `/logout`, `/refresh` hỗ trợ cả cookie (web) lẫn JSON body (mobile-app, không đổi).

**Bug hạ tầng phát sinh khi verify đợt 2** (không phải 1 trong 6 lỗ hổng, nhưng chặn đường verify #6 nên phải vá kèm): `ProxyForwardingFilter` ở `gateway-service` dùng `RestClient` với `SimpleClientHttpRequestFactory` (`HttpURLConnection`) — request POST không có body (như `/auth/refresh` kiểu cookie-only) vẫn bị `HttpURLConnection` tự gắn `Content-Type: application/x-www-form-urlencoded`, khiến downstream từ chối với lỗi 500. Đổi sang `JdkClientHttpRequestFactory` (`java.net.http.HttpClient`) để loại bỏ hành vi ngầm này — ảnh hưởng mọi request không có body đi qua Gateway, không riêng `/refresh`.

**Ghi chú vận hành khi tự sinh khóa RS256 mới:** dùng đúng `openssl pkcs8 -topk8 -nocrypt -in private.pem -outform DER | base64 -w0`. Lệnh `openssl pkey -in private.pem -outform DER` (dùng thử ban đầu) có thể xuất PKCS1 DER trần mà OpenSSL tự đọc lại được nhưng Java `KeyFactory`/`PKCS8EncodedKeySpec` từ chối thẳng — xem `user-service/.env.example` và `docs/ARCHITECTURE.md` §15.

### Báo Telegram admin khi có tài khoản mới đăng ký

`user-service` giờ gửi thông báo Telegram ngay khi có người đăng ký tài khoản mới (best-effort, cùng cơ chế với thông báo quên mật khẩu). Đi kèm: thêm timeout tường minh (5s) cho `RestClient` gọi Telegram — verify thật phát hiện lần gọi Telegram đầu tiên sau khi service khởi động (cold TLS handshake) có thể vượt quá timeout 10s của Gateway, khiến client nhận `502` dù đăng ký đã thành công ở backend. Xem `docs/ARCHITECTURE.md` §4.1.

### Nút "Cấp lại mật khẩu" ngay trong tin nhắn Telegram

Tin nhắn thông báo "quên mật khẩu" giờ kèm 1 nút bấm — admin bấm là cấp lại mật khẩu ngay, mật khẩu mới hiện thẳng trong Telegram, không cần tự gọi API admin thủ công nữa (cách cũ vẫn còn, hoạt động song song). Nhận diện nút bấm qua long-polling `getUpdates` trong 1 thread nền của `user-service` (cố ý không dùng webhook, vì backend không phải lúc nào cũng chạy và webhook cần mở endpoint public mới). Có kiểm tra người bấm đúng là admin đã cấu hình trước khi xử lý. Đã verify thật: bấm nút thật trên Telegram, xác nhận DB cập nhật đúng. Xem `docs/ARCHITECTURE.md` §5.

## 2026-09-02

### Script tự động kiểm tra & khởi động lại hệ thống

Thêm `docs/check-system.bat` + `docs/start-all.bat` (kèm `.ps1` tương ứng và `run-service.ps1`) — double-click là kiểm tra/khởi động lại toàn bộ Redis, 3 service backend, Cloudflare Tunnel, và redeploy frontend Vercel nếu URL tunnel đổi, thay vì phải làm thủ công từng bước mỗi khi khởi động lại máy. Xem `docs/DEPLOYMENT.md` Phần 0.

**Bug phát hiện khi verify thật**: lần đầu viết `start-all.ps1`, cách khởi động mỗi service qua `Start-Process powershell -ArgumentList "-NoExit","-Command",$cmd` (nhồi toàn bộ các biến `.env` — bao gồm 2 khóa RS256 dài ~1600 ký tự — vào 1 chuỗi `-Command` duy nhất) khiến `user-service` không lên được, dù compile/chạy thủ công hoàn toàn bình thường; nghi do `Start-Process` dựng lại command-line sai khi chuỗi quá dài/có nhiều dấu nháy đơn lồng nhau. Sửa bằng cách tách thành `run-service.ps1` — mỗi service tự đọc `.env` của chính nó từ đĩa thay vì nhận giá trị qua tham số dòng lệnh, tránh hoàn toàn vấn đề dựng chuỗi.
