# Deploy thủ công — travel-manager

Hướng dẫn từng bước để tự deploy toàn bộ hệ thống. Xem `docs/ARCHITECTURE.md` để hiểu **tại sao** kiến trúc lại thế này trước khi deploy, và README riêng của từng repo để biết chi tiết sâu (bug đã gặp, quyết định kỹ thuật...). Tài liệu này chỉ tổng hợp lại **quy trình thao tác**, không lặp lại giải thích kỹ thuật.

Có 2 phần độc lập: **Backend** (chạy trên PC cá nhân, không deploy cloud — xem lý do ở `docs/ARCHITECTURE.md` §3) và **Web** (deploy lên Vercel, free).

---

## Phần 0 — Script tự động kiểm tra & khởi động lại (bổ sung 2026-09-02)

Sau khi khởi động lại máy/đăng xuất Windows, toàn bộ Redis + 3 service + Cloudflare Tunnel đều tắt (đã verify thật — không tự sống sót qua reboot/sign-out). Thay vì làm thủ công từng bước ở Phần 1–2 mỗi lần, dùng 2 file trong chính thư mục `docs/` này:

- **`check-system.bat`** — kiểm tra PostgreSQL, Redis, cả 3 service, Cloudflare Tunnel, và frontend Vercel. Nếu tất cả đều ổn thì báo "OK" rồi dừng. Nếu có gì chưa chạy đúng, **tự động gọi `start-all.bat`** để khởi động lại + redeploy frontend nếu cần.
- **`start-all.bat`** — khởi động toàn bộ từ đầu: Redis → 3 service (chờ tới khi healthy) → Cloudflare Tunnel (giữ nguyên URL cũ nếu tunnel cũ vẫn còn sống, chỉ tạo tunnel mới khi cần) → cập nhật `VITE_GATEWAY_BASE_URL` trên Vercel + redeploy (chỉ khi URL tunnel đổi). An toàn để chạy lại nhiều lần — thành phần nào đã chạy sẽ tự bỏ qua, không khởi động trùng.

**Cách dùng:** double-click `check-system.bat` (hoặc `start-all.bat` nếu muốn bắt buộc khởi động lại toàn bộ). Cả 2 chỉ là wrapper `.bat` mỏng gọi `.ps1` cùng tên (`-ExecutionPolicy Bypass` sẵn trong wrapper nên không cần đổi policy PowerShell thủ công) — `run-service.ps1` là script con dùng chung để chạy từng service (tự đọc `.env` của chính service đó rồi gọi `mvn spring-boot:run`, ghi log ra `run.log` như bình thường).

**Lưu ý:**
- Postgres **không** được script tự khởi động (chạy như Windows Service, tự bật cùng máy) — nếu Postgres báo lỗi, phải bật thủ công qua `services.msc` (xem 1.1).
- URL tunnel hiện tại được lưu ở `docs/tunnel-url.txt` (tự sinh, không commit — đã thêm vào `.gitignore`) để script biết tunnel cũ còn sống hay không mà không cần hỏi lại Vercel.
- Mỗi service mở 1 cửa sổ PowerShell riêng (`-NoExit`) để dễ theo dõi — đóng cửa sổ đó là tắt luôn service tương ứng.
- Nếu cần debug sâu hơn, các bước thủ công chi tiết vẫn còn đầy đủ ở Phần 1–2 bên dưới.

---

## Phần 1 — Backend: bật 3 service + Redis + CSDL + Tunnel

### 1.0. Yêu cầu môi trường (chỉ cần làm 1 lần khi setup máy mới)

- Java 21 (SDK 21.0.12), Maven 3.9+
- PostgreSQL — native Windows service, ví dụ `postgresql-x64-17`, port **5433** (không phải 5432 mặc định)
- Redis — binary portable (`redis-server.exe`), **không dùng port 6379 mặc định nếu máy đã có Redis khác đang chạy** (xem 1.2)
- `cloudflared` (Cloudflare Tunnel client) — cài qua `winget install --id Cloudflare.cloudflared -e`
- File `.env` ở mỗi thư mục `user-service/`, `trip-service/`, `gateway-service/` (copy từ `.env.example`, điền giá trị thật — `JWT_PUBLIC_KEY` ở `trip-service`/`gateway-service` phải **giống hệt** public key tương ứng với `JWT_PRIVATE_KEY` ở `user-service`; xem `user-service/README.md` để sinh cặp khóa RS256, và `docs/ARCHITECTURE.md` §15)

### 1.1. Khởi động PostgreSQL

Chạy dưới dạng Windows Service, thường tự bật cùng máy. Kiểm tra:
```bash
psql -h localhost -p 5433 -U selfutil -d travel_manager -c "\dt user_service.*"
```
Nếu chưa chạy, bật qua Services (`services.msc`) → tìm `postgresql-x64-17` → Start.

### 1.2. Khởi động Redis riêng cho travel-manager

**Không dùng chung port Redis mặc định (6379)** nếu máy đang chạy Redis cho project khác — dùng 1 instance riêng ở port **6380**:
```bash
"C:\Users\dzung\tools\redis\redis-server.exe" "C:\Users\dzung\tools\redis-instances\travel-manager\redis-travel-manager.conf"
```
Kiểm tra:
```bash
"C:\Users\dzung\tools\redis\redis-cli.exe" -p 6380 ping   # phải trả "PONG"
```

### 1.3. Khởi động 3 service theo đúng thứ tự

Thứ tự không bắt buộc nghiêm ngặt (mỗi service tự retry kết nối), nhưng khuyến nghị theo thứ tự phụ thuộc để dễ debug nếu có lỗi:

```bash
# 1) user-service — không phụ thuộc service nào khác
cd user-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# 2) trip-service — gọi sang user-service khi cần (không bắt buộc lúc khởi động)
cd trip-service
mvn spring-boot:run -Dspring-boot.run.profiles=local

# 3) gateway-service — forward request tới cả 2 service trên
cd gateway-service
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

**Lưu ý:** Spring Boot không tự đọc file `.env` — phải export biến môi trường vào shell trước khi chạy `mvn spring-boot:run`. Ví dụ Git Bash:
```bash
set -a && source .env && set +a && mvn spring-boot:run -Dspring-boot.run.profiles=local
```

Port mặc định (đã đổi từ `808x` sang `82xx`, xem lý do ở cuối tài liệu):

| Service | Port |
|---|---|
| `gateway-service` | `8280` |
| `user-service` | `8281` |
| `trip-service` | `8282` |

### 1.4. Kiểm tra cả 3 service khỏe mạnh

```bash
curl http://localhost:8280/actuator/health   # gateway
curl http://localhost:8281/actuator/health   # user-service
curl http://localhost:8282/actuator/health   # trip-service
```
Mỗi lệnh nên trả `{"status":"UP",...}`.

**Smoke test thật qua Gateway** (không chỉ health check):
```bash
curl -X POST http://localhost:8280/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"phoneNumber":"<sđt user đã có>","password":"<mật khẩu>"}'
```
Nếu trả về `{"accessToken": "...", "refreshToken": "..."}` là routing + JWT + Postgres + Redis đều hoạt động đúng.

### 1.5. Lộ backend ra Internet (Cloudflare Tunnel)

Cần bước này nếu muốn **web-app đã deploy trên Vercel** hoặc thiết bị **không cùng mạng LAN** gọi được vào backend. Nếu chỉ dùng mobile-app trên điện thoại cùng WiFi, hoặc chỉ test local (`localhost`), có thể bỏ qua bước này.

```bash
"C:\Program Files (x86)\cloudflared\cloudflared.exe" tunnel --url http://localhost:8280
```
Lệnh in ra 1 URL dạng `https://<4-từ-ngẫu-nhiên>.trycloudflare.com` (quick tunnel, miễn phí, không cần tài khoản Cloudflare — nhưng **không có tên cố định**, đổi mỗi khi tiến trình `cloudflared` bị tắt/chạy lại).

**Quan trọng — điều gì làm URL tunnel đổi và điều gì không:**

| Hành động | URL tunnel có đổi? |
|---|---|
| Tắt/bật riêng 3 service Java (mục 1.3) | **Không** — `cloudflared` chỉ proxy tới `localhost:8280`, không quan tâm cổng đó có gì |
| Tắt/bật Redis | **Không** |
| Tắt máy hẳn, hoặc kill tiến trình `cloudflared` | **Có** — phải chạy lại lệnh trên, lấy URL mới |
| Bật VPN Cloudflare One Client (WARP) trên **cùng máy** đang chạy `cloudflared` | **Tunnel sập** (lỗi `530`/Error 1033) và **không tự phục hồi khi tắt WARP** — phải kill + chạy lại `cloudflared` để lấy URL mới. Không bật WARP cùng lúc với quick tunnel trên cùng 1 máy. |

Nếu URL tunnel đổi, phải làm tiếp 2 việc:
1. Thêm domain Vercel vào `CORS_ALLOWED_ORIGINS` trong `gateway-service/.env` nếu chưa có (thường chỉ cần làm 1 lần, domain Vercel ổn định không đổi), khởi động lại `gateway-service`.
2. Cập nhật `VITE_GATEWAY_BASE_URL` trên Vercel + deploy lại web-app — xem Phần 2 bên dưới.

### 1.6. Tắt backend (khi không dùng)

Tắt theo bất kỳ thứ tự nào, không cần đúng trình tự ngược:
```bash
# Tìm PID đang lắng nghe từng port rồi kill (Windows)
netstat -ano | findstr ":8280 :8281 :8282"
taskkill /PID <pid> /F
```
Không cần tắt `cloudflared` cùng lúc (xem bảng ở 1.5) — để nó chạy xuyên suốt nếu định bật lại backend sớm, tránh phải cập nhật lại Vercel mỗi lần.

---

## Phần 2 — Web: deploy web-app lên Vercel

### 2.0. Yêu cầu (chỉ cần làm 1 lần)

- Tài khoản Vercel (free tier) — đăng nhập qua `npx vercel login` (mở trình duyệt xác nhận). Trên Windows PowerShell, nếu gặp lỗi execution policy khi chạy `npx`, dùng `npx.cmd` thay thế.
- `web-app/vercel.json` đã có sẵn trong repo (rewrite mọi path về `index.html` — bắt buộc để React Router hoạt động đúng trên static hosting, thiếu file này thì refresh/navigate trực tiếp vào route như `/register` sẽ bị `404`).

### 2.1. Deploy lần đầu

```bash
cd web-app
npx vercel --prod --yes
```
Lệnh này tự phát hiện Vite, build, và tạo project mới trên Vercel nếu chưa có. Ghi lại URL production được cấp (dạng `https://<tên>.vercel.app`).

### 2.2. Cấu hình biến môi trường

`VITE_GATEWAY_BASE_URL` được **nhúng cứng vào code lúc build** (Vite inline env — khác với biến môi trường runtime thông thường), nên phải set trên Vercel **trước khi build**, và mỗi lần đổi giá trị phải build+deploy lại:

```bash
npx vercel env add VITE_GATEWAY_BASE_URL production --no-sensitive --value "<URL Gateway public — tunnel hoặc domain thật>" --yes
```
`--no-sensitive` bắt buộc với biến bắt đầu bằng `VITE_` trên Production (Vercel CLI ≥59.4 chặn "sensitive" visibility cho biến có prefix public framework).

### 2.3. Cập nhật `CORS_ALLOWED_ORIGINS` phía backend

Domain Vercel (`https://<tên>.vercel.app`) phải nằm trong `CORS_ALLOWED_ORIGINS` của `gateway-service/.env`, nếu không mọi request từ web sẽ bị trình duyệt chặn bởi CORS dù backend hoàn toàn khỏe mạnh. Domain này ổn định (không đổi theo mỗi lần deploy), nên thường chỉ cần thêm 1 lần.

### 2.4. Đổi URL backend sau này (khi tunnel restart)

```bash
npx vercel env rm VITE_GATEWAY_BASE_URL production --yes
npx vercel env add VITE_GATEWAY_BASE_URL production --no-sensitive --value "<URL tunnel mới>" --yes
npx vercel --prod --yes
```
Build này chạy local rồi upload, mất vài giây tới dưới 1 phút — không phải build nặng.

### 2.5. Verify sau khi deploy

Mở URL Vercel thật trên trình duyệt, thử đăng nhập bằng tài khoản đã có. Nếu lỗi ngay ở bước đăng nhập/đăng ký, 90% là do bước 2.2/2.4 chưa đúng (URL backend baked-in sai hoặc đã hết hạn) — không phải bug validate.

---

## Phụ lục — Vì sao đổi port từ `808x` sang `82xx`

Đổi ngày 2026-08-22 theo yêu cầu chủ dự án, tránh xung đột với các project/service khác trên cùng máy dev thường dùng dải cổng `808x` mặc định (Tomcat, các app Java phổ biến khác). Ảnh hưởng tới toàn bộ: `application.yml` mặc định của cả 3 service, `.env`/`.env.example` của cả 3 service, `web-app`/`mobile-app` (biến môi trường trỏ Gateway), toàn bộ README/CLAUDE.md/`docs/API.md`/Postman collection có ví dụ port. Xem lịch sử thay đổi trong từng repo nếu cần đối chiếu port cũ.
