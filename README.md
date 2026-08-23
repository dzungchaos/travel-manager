# user-service

User Service của hệ thống travel-manager: đăng ký/đăng nhập, quên/đổi mật khẩu (qua Telegram Bot cho admin), thông tin cá nhân, bạn bè, phát hành/refresh JWT.

Xem thêm bối cảnh kỹ thuật đầy đủ tại [CLAUDE.md](./CLAUDE.md) và bối cảnh toàn hệ thống tại `docs/CLAUDE.md`.

## Yêu cầu

- Java 21 (SDK 21.0.12)
- Maven 3.9+
- PostgreSQL 17 chạy native trên máy (Windows service) — **một instance dùng chung cho toàn hệ thống** (user-service + trip-service), tách theo schema. Không dùng Docker cho Postgres vì kiến trúc dùng chung 1 instance (xem `docs/CLAUDE.md` §4.2).
- Redis chạy native trên máy (`redis-server.exe`) — hoặc container Redis trong [docker-compose.local.yml](./docker-compose.local.yml) nếu bạn thích dùng Docker.

### Setup Postgres trên máy dev hiện tại

Instance PostgreSQL 17 chạy ở **cổng 5433** (không phải 5432 mặc định — cổng 5432 trên máy này đang bị một Postgres portable khác chiếm). Role `selfutil` (password `selfutil`) và database `travel_manager` (owner `selfutil`) đã được tạo sẵn:

```bash
psql -h localhost -p 5433 -U selfutil -d travel_manager
```

Nếu setup lại từ đầu trên máy khác, tạo role + database bằng superuser:

```sql
CREATE ROLE selfutil LOGIN PASSWORD 'selfutil';
CREATE DATABASE travel_manager OWNER selfutil;
```

Schema `user_service` sẽ được Flyway tự tạo khi ứng dụng khởi động (`create-schemas: true`).

### Setup Redis

Trên máy dev hiện tại, `redis-server.exe` đã có sẵn ở `C:\Users\dzung\tools\redis` và chạy ở `localhost:6379` (không cần password). Nếu cần khởi động lại:

```bash
"C:\Users\dzung\tools\redis\redis-server.exe" "C:\Users\dzung\tools\redis\redis.windows.conf"
```

Kiểm tra nhanh bằng `redis-cli`:

```bash
"C:\Users\dzung\tools\redis\redis-cli.exe" -h localhost -p 6379 PING
```

> Lưu ý: đã thử cài Memurai Developer (Redis-compatible Windows service) qua winget nhưng installer báo lỗi "port is in use" — vì `redis-server.exe` đã chiếm cổng 6379. Không cần Memurai nữa.

> **Known issue:** `/actuator/health` disable health-check riêng cho Redis (`management.health.redis.enabled: false` trong [application.yml](./src/main/resources/application.yml)) vì Spring Data Redis 4.1.0 parse output lệnh `INFO` của bản `redis-server.exe` này bằng `java.util.Properties` và bị lỗi `Malformed \uxxxx encoding` (một field trong `INFO` chứa dấu `\`). Kết nối Redis thực tế không bị ảnh hưởng — đã verify trực tiếp qua `redis-cli PING/SET/GET`.

## Cấu hình biến môi trường

Copy `.env.example` thành `.env` (hoặc set biến môi trường trực tiếp) và điền các giá trị còn thiếu, đặc biệt:

- `JWT_PRIVATE_KEY`, `JWT_PUBLIC_KEY` — bắt buộc, cặp khóa RSA (RS256) dùng để ký JWT (2026-08-23: đổi từ 1 secret đối xứng `JWT_SECRET` dùng chung 3 service sang cặp khóa bất đối xứng — chỉ service này giữ private key). Sinh cặp khóa mới:
  ```bash
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem
  openssl pkcs8 -topk8 -nocrypt -in private.pem -outform DER | base64 -w0   # → JWT_PRIVATE_KEY
  openssl pkey -in private.pem -pubout -outform DER | base64 -w0           # → JWT_PUBLIC_KEY (dán cả vào trip-service/.env, gateway-service/.env)
  ```
  **Lưu ý:** dùng đúng `openssl pkcs8 -topk8 -nocrypt ... -outform DER`, không dùng `openssl pkey ... -outform DER` — lệnh `pkey` từng xuất ra PKCS1 DER trần (không có `AlgorithmIdentifier`) mà OpenSSL tự đọc lại được nhưng Java `KeyFactory`/`PKCS8EncodedKeySpec` từ chối (`algid parse error, not a sequence`). Xem `docs/ARCHITECTURE.md` §15.
- `ADMIN_API_KEY` — bắt buộc, dùng để bảo vệ endpoint `/api/v1/admin/**` qua header `X-Admin-Key` (so sánh constant-time, sai key sẽ báo động qua Telegram — xem mục "Trạng thái hiện tại").
- `TELEGRAM_BOT_TOKEN`, `TELEGRAM_ADMIN_CHAT_ID` — cần cho luồng quên mật khẩu (có thể để trống ở giai đoạn khung project).

```bash
cp .env.example .env
```

> Lưu ý: Spring Boot không tự đọc file `.env`. Khi chạy local, export các biến vào shell trước khi chạy `mvn spring-boot:run`, hoặc cấu hình IDE đọc file `.env`.

## Build & chạy

```bash
mvn clean install
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

Mặc định service chạy ở `http://localhost:8281` (profile `local`).

## Kiểm tra kết nối PostgreSQL/Redis

Sau khi ứng dụng khởi động thành công (Flyway đã chạy migration `V1__create_user_table.sql`, `V2__create_friendship_table.sql`), kiểm tra:

```bash
curl http://localhost:8281/actuator/health
```

Response nên có `"status":"UP"` kèm `components.db.status: "UP"` (health-check riêng cho Redis đang tắt, xem "Known issue" ở mục Setup Redis).

Kiểm tra schema/bảng đã được tạo đúng bằng `psql`:

```bash
psql -h localhost -p 5433 -U selfutil -d travel_manager -c "\dt user_service.*"
```

## API

Tất cả endpoint dưới `/api/v1`. Trừ `/auth/**` và `/admin/**`, các endpoint còn lại yêu cầu header `Authorization: Bearer <access_token>`.

**Auth**
- `POST /auth/register` — `{phoneNumber, password, displayName}` → `{accessToken, refreshToken}` (201); báo Telegram admin ngay khi có tài khoản mới (best-effort, xem `docs/ARCHITECTURE.md` §4.1)
- `POST /auth/login` — `{phoneNumber, password}` → `{accessToken, refreshToken}`
- `POST /auth/refresh` — nhận refresh token từ cookie `httpOnly` (web-app) hoặc body `{refreshToken}` (mobile-app, ưu tiên cookie nếu có cả hai) → cặp token mới (refresh token cũ bị revoke — rotation); response luôn set lại cookie
- `POST /auth/logout` — (2026-08-23) revoke refresh token (từ cookie hoặc body) + xóa cookie → 204
- `POST /auth/forgot-password` — `{phoneNumber}` → 202, tạo request ở Redis (TTL 24h) + báo Telegram admin kèm nút "🔁 Cấp lại mật khẩu" (bấm để cấp lại ngay trong Telegram, xem `docs/ARCHITECTURE.md` §5)

**Hồ sơ cá nhân**
- `GET /users/me`, `PUT /users/me` — xem/cập nhật `displayName`, `avatarUrl`
- `PUT /users/me/password` — `{oldPassword, newPassword}` → 204, revoke toàn bộ refresh token cũ
- `GET /users/{id}` — public profile của user khác (`id`, `displayName`, `avatarUrl`, không có `phoneNumber`) — dùng bởi trip-service (forward JWT của caller) để hiển thị tên thành viên/công nợ, không yêu cầu phải là bạn bè
- `GET /users/search?phone=` — tra public profile theo số điện thoại chính xác — dùng bởi web-app/mobile-app cho luồng "tìm theo SĐT để gửi lời mời kết bạn" (tìm trước, xác nhận tên, rồi mới gửi `POST /friends/requests`)

**Bạn bè**
- `POST /friends/requests` — `{phoneNumber}` hoặc `{displayName}` → gửi lời mời (201)
- `GET /friends/requests` — danh sách lời mời đang chờ (người khác gửi cho mình)
- `PUT /friends/requests/{id}/accept`, `PUT /friends/requests/{id}/reject`
- `GET /friends` — danh sách bạn bè đã chấp nhận
- `GET /friends/search?name=` — tìm trong danh sách bạn bè theo tên (dùng khi thêm thành viên chuyến đi)
- `DELETE /friends/{id}` — hủy kết bạn

**Admin** (header `X-Admin-Key`, không dùng JWT)
- `POST /admin/reset-password` — `{phoneNumber}` hoặc `{requestId}` → mật khẩu mới plain-text, revoke toàn bộ refresh token cũ

## Trạng thái hiện tại

- [x] **Nút "Cấp lại mật khẩu" ngay trong tin nhắn Telegram** (2026-08-23): `TelegramUpdatePoller` long-poll `getUpdates` trong 1 thread nền (không dùng webhook — không cần mở endpoint public mới). Bấm nút gọi lại đúng `PasswordResetService.resetPassword()` hiện có, có kiểm tra `from.id` khớp `TELEGRAM_ADMIN_CHAT_ID` trước khi xử lý, và an toàn nếu bấm 2 lần (request đã dùng sẽ báo lỗi qua popup, không reset lại). **Verify thật**: kích hoạt `/forgot-password` thật, bấm nút thật trên Telegram, xác nhận tin nhắn đổi thành "✅ Đã cấp lại mật khẩu" kèm mật khẩu mới, DB cập nhật đúng (kiểm tra qua log `UPDATE user_service.users`). Xem `docs/ARCHITECTURE.md` §5.
- [x] **Báo Telegram admin khi có tài khoản mới đăng ký** (2026-08-23): `AuthService.register()` gọi `TelegramNotifierService.notifyNewRegistration()` (best-effort, không làm fail request nếu gửi thất bại). Đi kèm: thêm timeout tường minh (connect/read 5s) cho `RestClient` gọi Telegram — phát hiện qua verify thật rằng lần gọi đầu tiên (cold TLS handshake) có thể vượt quá timeout 10s của Gateway, gây `502` giả (request thực ra đã thành công). Xem `docs/ARCHITECTURE.md` §4.1.
- [x] **JWT chuyển sang RS256** (2026-08-23, vá lỗ hổng): chỉ service này giữ private key để ký; `trip-service`/`gateway-service` chỉ giữ public key để verify. Verify thật: login qua Gateway, token có `"alg":"RS256"`, gọi thành công endpoint bảo vệ ở cả `trip-service`. Xem `docs/ARCHITECTURE.md` §15.
- [x] **`X-Admin-Key` so sánh constant-time + báo động Telegram khi sai** (2026-08-23, vá lỗ hổng): `MessageDigest.isEqual()` thay cho `String.equals()`; sai key gọi `TelegramNotifierService.notifyAdminKeyMismatch()`; thêm rate limit 5 lần/giờ cho `/admin/reset-password`. Verify thật qua Gateway. Xem `docs/ARCHITECTURE.md` §15.
- [x] **Refresh token chuyển sang cookie `httpOnly`** (2026-08-23, vá lỗ hổng): `/register`, `/login`, `/refresh` set cookie `refreshToken` (`HttpOnly; Secure; SameSite=None`); thêm `/logout`. `/refresh` nhận cả cookie (web) lẫn JSON body (mobile). Verify thật qua Browser: `document.cookie` không lộ token, reload giữ phiên qua silent refresh, logout xóa cookie + revoke token. Xem `docs/ARCHITECTURE.md` §15.
- [x] **Rate limiting cho endpoint public** (2026-08-23, vá lỗ hổng): `RateLimitFilter` (Redis-backed, theo IP + path) cho `/auth/login` (10/15 phút), `/register` (5/giờ), `/forgot-password` (3/giờ). Verify thật qua Gateway: gọi liên tục, xác nhận 429 đúng ngưỡng. Xem `docs/ARCHITECTURE.md` §14.
- [x] Khung project Maven (Spring Boot 4.1.0, Java 21) + cấu hình theo profile (`local`, `dev`).
- [x] Entity/Repository cho `User`, `Friendship` + Flyway migration (`V1`–`V3`).
- [x] Cấu hình nền: Security (stateless, BCrypt), JWT (access token) + refresh token ở Redis (revocable, rotation), admin key filter.
- [x] Logic nghiệp vụ đầy đủ: Auth (register/login/refresh), quên mật khẩu + Telegram + admin reset, hồ sơ cá nhân, bạn bè (gửi/chấp nhận/từ chối/danh sách/tìm kiếm/hủy kết bạn).
- [x] Unit test (27 test, `mvn test` xanh) cho `AuthService`, `PasswordResetService` (bao gồm luồng TTL hết hạn), `FriendService`.
- [x] Verify thực tế toàn bộ API qua curl với PostgreSQL 17 + Redis thật trên máy dev (không chỉ mock).
- [x] **Telegram Bot thông báo quên mật khẩu: đã cấu hình thật và verify** (2026-08-22) — `TELEGRAM_BOT_TOKEN`/`TELEGRAM_ADMIN_CHAT_ID` trong `.env` của máy dev này trỏ tới bot + tài khoản Telegram cá nhân của admin. Test bằng cách gọi `POST /api/v1/auth/forgot-password` thật qua Gateway, admin xác nhận nhận được tin nhắn Telegram thật. **Không commit giá trị thật của 2 biến này** — `.env` đã gitignored, `.env.example` chỉ để trống làm mẫu.

### Lưu ý kỹ thuật phát sinh khi verify (Spring Boot 4.1.0)

- **Flyway không tự chạy chỉ với `flyway-core`**: Spring Boot 4 tách autoconfiguration Flyway ra module riêng `spring-boot-flyway`, chỉ được kích hoạt khi có dependency `org.springframework.boot:spring-boot-starter-flyway` (đã cập nhật trong [pom.xml](./pom.xml)). Pattern này áp dụng chung cho SB4 — nhiều autoconfiguration đã tách thành module riêng theo tính năng (`spring-boot-hibernate`, `spring-boot-jdbc`,...), cần dùng đúng starter tương ứng thay vì chỉ thêm thư viện gốc.
- **Redis health indicator lỗi trên Windows redis-server** — xem "Known issue" ở mục Setup Redis.
- **`V2` migration dùng sai case cho `CHECK` constraint**: `chk_friendship_status` ban đầu chỉ chấp nhận `'pending'/'accepted'` (chữ thường) nhưng entity JPA (`@Enumerated(EnumType.STRING)`) ghi `'PENDING'/'ACCEPTED'` (chữ hoa) → mọi insert/update đều bị Postgres từ chối. Phát hiện khi test thật qua curl (unit test có mock DB nên không bắt được lỗi này). Đã fix bằng migration mới [V3__fix_friendship_status_case.sql](./src/main/resources/db/migration/V3__fix_friendship_status_case.sql) thay vì sửa `V2` đã apply.
- **Access token (JWT) không revoke được tức thời**: đổi mật khẩu / admin reset chỉ revoke refresh token ở Redis; access token cũ vẫn dùng được tới khi hết hạn tự nhiên (mặc định 30 phút, `JWT_ACCESS_TOKEN_EXPIRATION_MINUTES`). Đây là đánh đổi chuẩn của JWT stateless, không phải bug — chấp nhận được với cửa sổ ngắn 30 phút cho quy mô app này.
- **`GlobalExceptionHandler` nuốt exception không log** (phát hiện khi verify gateway-service): handler catch-all `Exception.class` chỉ trả 500 mà không log gì, khiến lỗi thật (vd Redis mất kết nối) không để lại dấu vết. Đã thêm `log.error("Unhandled exception", ex)`.
- **`NoResourceFoundException` (Spring ném khi path không khớp handler nào) bị catch-all bắt nhầm thành 500** thay vì 404. Đã thêm handler riêng map sang 404.
