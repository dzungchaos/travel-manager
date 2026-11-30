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

## Luồng nghiệp vụ chi tiết

Mọi luồng bên dưới đi qua chung một đường: **Client (web-app/mobile-app) → Gateway (`gateway-service`, port 8280) → user-service (port 8281)**. Gateway áp dụng 2 filter chính trước khi forward: `PublicRouteMatcher`/`JwtAuthGlobalFilter` (bỏ qua hoặc bắt buộc kiểm tra JWT tùy path) và `ProxyForwardingFilter` (forward request nguyên trạng, gắn `X-Forwarded-For` = IP thật của client — dùng bởi `RateLimitFilter`/`AdminKeyAuthFilter` ở service này qua `util.ClientIpResolver`). Các luồng dưới đây chỉ mô tả riêng phần từ Gateway trở đi mà user-service tham gia.

### 1. Đăng ký tài khoản

1. **Client**: người dùng điền số điện thoại + mật khẩu + tên hiển thị trên `RegisterPage.jsx` (web-app) / `RegisterScreen.tsx` (mobile-app), bấm "Đăng ký".
2. **Gateway**: `POST /api/v1/auth/register` khớp `PublicRouteMatcher` (prefix `/api/v1/auth/**`) → bỏ qua kiểm tra JWT → `ProxyForwardingFilter` forward tới user-service.
3. **User Service**: `AuthController.register` nhận `RegisterRequest` (đã validate: `phoneNumber` đúng regex, `password` 6–100 ký tự, `displayName` ≤ 100 ký tự) → gọi `AuthService.register`. Service kiểm tra `UserRepository.existsByPhoneNumber`; nếu trùng ném `DuplicatePhoneNumberException` (→ Gateway trả `409`). Nếu không trùng: băm mật khẩu bằng `PasswordEncoder` (BCrypt), tạo `User` mới, lưu qua `UserRepository.save`.
4. **Gọi ngoài**: `TelegramNotifierService.notifyNewRegistration` gửi tin nhắn cho admin qua Telegram Bot API `sendMessage` (best-effort — lỗi gửi không làm fail request đăng ký, chỉ log).
5. **DB/Redis**: ghi 1 dòng mới vào `user_service.users` (Postgres). `AuthService.issueTokens` sinh access token (RS256, `JwtTokenProvider`) và refresh token (`TokenService.issueRefreshToken` ghi `refresh_token:{token} → userId` + thêm vào set `user_refresh_tokens:{userId}` trong Redis, TTL 30 ngày).
6. **Response**: `AuthController.register` set cookie `refreshToken` (httpOnly, Secure, SameSite=None) rồi trả `201` với body `{accessToken, refreshToken}`.
7. **Client hiển thị**: lưu `accessToken` (memory/state), điều hướng vào màn hình chính (đã đăng nhập); web-app không cần tự lưu `refreshToken` (đã nằm trong cookie), mobile-app lưu `refreshToken` từ body vào `expo-secure-store`.

### 2. Đăng nhập

1. **Client**: người dùng nhập số điện thoại + mật khẩu trên `LoginPage.jsx`/`LoginScreen.tsx`, bấm "Đăng nhập".
2. **Gateway**: `POST /api/v1/auth/login` — public path, forward thẳng như trên.
3. **User Service**: `AuthController.login` → `AuthService.login`: tìm `User` theo `phoneNumber` (`UserRepository.findByPhoneNumber`); nếu không có hoặc `PasswordEncoder.matches` sai → ném `InvalidCredentialsException` với cùng một thông điệp chung chung cho cả 2 trường hợp (tránh lộ số điện thoại nào đã đăng ký) → Gateway trả `401`.
4. **Gọi ngoài**: không có.
5. **DB/Redis**: chỉ đọc `users` (Postgres) để xác thực; ghi refresh token mới vào Redis như luồng đăng ký (`TokenService.issueRefreshToken`).
6. **Response**: set cookie `refreshToken` + trả `200` với `{accessToken, refreshToken}`.
7. **Client hiển thị**: như luồng đăng ký — vào màn hình chính.

### 3. Quên mật khẩu (không OTP — báo admin qua Telegram)

Luồng này có 2 giai đoạn: người dùng tạo yêu cầu, và admin xử lý yêu cầu (2 cách: gọi API admin trực tiếp, hoặc bấm nút ngay trong Telegram).

**Giai đoạn A — Người dùng tạo yêu cầu:**
1. **Client**: người dùng bấm "Quên mật khẩu?" trên `LoginPage.jsx`/`LoginScreen.tsx`, chuyển sang `ForgotPasswordPage.jsx`/`ForgotPasswordScreen.tsx`, nhập số điện thoại.
2. **Gateway**: `POST /api/v1/auth/forgot-password` — public path, có `RateLimitFilter` giới hạn 3 lần/giờ theo IP ở phía user-service.
3. **User Service**: `AuthController.forgotPassword` → `PasswordResetService.createResetRequest`: kiểm tra `UserRepository.existsByPhoneNumber`, không tồn tại → `UserNotFoundException` (`404`). Tồn tại → sinh `requestId` (UUID).
4. **Gọi ngoài**: `TelegramNotifierService.notifyPasswordResetRequest` gửi tin nhắn Telegram cho admin, nội dung gồm số điện thoại/thời điểm/`requestId`, kèm **nút inline "🔁 Cấp lại mật khẩu"** (`callback_data = "reset_password:" + requestId`).
5. **DB/Redis**: ghi Redis hash `password_reset:{requestId} → {phoneNumber, status=PENDING, createdAt}`, TTL 24h (tự hết hạn nếu admin không xử lý).
6. **Response**: `202`, không có body.
7. **Client hiển thị**: thông báo "Yêu cầu đã được gửi, vui lòng chờ admin liên hệ lại" — không có xác nhận tức thời nào khác vì admin xử lý thủ công.

**Giai đoạn B1 — Admin xử lý qua API (Postman/curl, không qua Gateway JWT):**
1. **Client**: admin (không phải web-app/mobile-app) gọi trực tiếp `POST /api/v1/admin/reset-password` kèm header `X-Admin-Key`.
2. **Gateway**: forward nguyên trạng prefix `/api/v1/admin/**` (không tự áp JWT).
3. **User Service**: `AdminKeyAuthFilter` so khớp `X-Admin-Key` (constant-time) — sai/thiếu → `401` + `TelegramNotifierService.notifyAdminKeyMismatch` báo động admin qua Telegram. Đúng → `AdminController.resetPassword` → `PasswordResetService.resetPassword(phoneNumber, requestId)`: resolve số điện thoại (trực tiếp hoặc từ Redis hash theo `requestId`), sinh mật khẩu mới (`RandomPasswordGenerator.generate()`), băm, ghi đè `User.passwordHash`.
4. **Gọi ngoài**: không có (đây chính là hành động resolve, không tự gọi lại Telegram).
5. **DB/Redis**: `UPDATE user_service.users` (mật khẩu mới); `TokenService.revokeAllForUser` xóa toàn bộ refresh token cũ của user trong Redis; xóa key `password_reset:{requestId}` nếu resolve qua `requestId` (chống dùng lại).
6. **Response**: `200` với `{phoneNumber, newPassword}` (plain-text — chỉ admin thấy).
7. **Client hiển thị**: admin tự đọc kết quả trong Postman/curl và báo lại thủ công cho người dùng (điện thoại/nhắn tin ngoài app).

**Giai đoạn B2 — Admin bấm nút trong Telegram (không qua Gateway, không qua HTTP request nào từ admin):**
1. **"Client"**: admin bấm nút "🔁 Cấp lại mật khẩu" ngay trong ứng dụng Telegram trên điện thoại.
2. **Gateway**: không tham gia — đây là kết nối long-poll độc lập từ user-service ra thẳng Telegram Bot API.
3. **User Service**: `TelegramUpdatePoller` (thread nền `telegram-update-poller`, khởi động ở `@PostConstruct start()`, dừng sạch ở `@PreDestroy stop()`) đang long-poll `getUpdates` nhận được update chứa `callback_query` → `handleCallbackQuery`: kiểm tra `callback_data` đúng tiền tố reset-password, kiểm tra `from.id` khớp `TELEGRAM_ADMIN_CHAT_ID` (`isFromTrustedAdmin` — không khớp thì từ chối, trả popup "Không có quyền", không đổi gì) → gọi **đúng cùng một method** `PasswordResetService.resetPassword(null, requestId)` như Giai đoạn B1.
4. **Gọi ngoài**: `TelegramNotifierService.editMessageText` sửa tin nhắn gốc thành "✅ Đã cấp lại mật khẩu" kèm mật khẩu mới, và `answerCallbackQuery` tắt icon loading trên nút.
5. **DB/Redis**: giống hệt Giai đoạn B1 (UPDATE `users`, revoke refresh token, xóa Redis key request) — vì gọi chung 1 service method.
6. **Response**: không có HTTP response (đây không phải luồng HTTP) — kết quả thể hiện qua tin nhắn Telegram được sửa.
7. **Client hiển thị**: admin thấy ngay trong Telegram; nếu bấm lần 2 (double-press) hoặc request đã hết hạn, `resetPassword` ném exception → popup báo "Yêu cầu không tồn tại hoặc đã được xử lý", tin nhắn gốc giữ nguyên.

### 4. Đổi mật khẩu (khi đã đăng nhập)

1. **Client**: người dùng vào `ProfilePage.jsx`/`ProfileScreen.tsx`, mở form đổi mật khẩu, nhập mật khẩu cũ + mới.
2. **Gateway**: `PUT /api/v1/users/me/password` — cần JWT hợp lệ (`JwtAuthGlobalFilter` kiểm tra trước khi forward).
3. **User Service**: `JwtAuthenticationFilter` set `Authentication` từ token → `UserController.changePassword` lấy `userId` qua `AuthenticatedUserId.resolve` → `UserService.changePassword`: kiểm tra `oldPassword` khớp hash hiện tại (sai → `InvalidCredentialsException`, `401`), băm và ghi đè `newPassword`.
4. **Gọi ngoài**: không có.
5. **DB/Redis**: `UPDATE users.password_hash`; `TokenService.revokeAllForUser` xóa toàn bộ refresh token cũ (đăng xuất mọi thiết bị khác, buộc đăng nhập lại bằng mật khẩu mới).
6. **Response**: `204`, không có body.
7. **Client hiển thị**: thông báo đổi mật khẩu thành công; access token hiện tại của phiên đang dùng vẫn còn hiệu lực tới khi hết hạn tự nhiên (tối đa 30 phút — đánh đổi JWT stateless).

### 5. Cập nhật hồ sơ cá nhân

1. **Client**: người dùng sửa tên hiển thị/avatar URL trên `ProfilePage.jsx`/`ProfileScreen.tsx`, bấm "Lưu".
2. **Gateway**: `PUT /api/v1/users/me` — cần JWT.
3. **User Service**: `UserController.updateProfile` → `UserService.updateProfile`: load `User` hiện tại, ghi đè `displayName`/`avatarUrl`.
4. **Gọi ngoài**: không có.
5. **DB/Redis**: `UPDATE users.display_name, avatar_url` (Postgres); không đụng Redis.
6. **Response**: `200` với `UserProfileResponse` đầy đủ (kể cả `phoneNumber`, `createdAt`).
7. **Client hiển thị**: cập nhật tên/avatar hiển thị ở header/drawer ngay từ response, không cần gọi lại `GET /users/me`.

### 6. Bạn bè — tìm theo số điện thoại rồi gửi lời mời kết bạn

1. **Client**: người dùng mở `FriendsPage.jsx`/`FriendsScreen.tsx`, nhập số điện thoại vào ô tìm kiếm để thêm bạn.
2. **Gateway**: `GET /api/v1/users/search?phone=` (cần JWT) — tìm trước để xác nhận đúng người trước khi gửi lời mời.
3. **User Service**: `PublicUserController.searchByPhone` → `UserService.getPublicProfileByPhone` — không tìm thấy → `UserNotFoundException` (`404`).
4. **Gọi ngoài**: không có.
5. **DB/Redis**: chỉ đọc `users` theo `phone_number` (index unique).
6. **Response**: `200` với `PublicUserResponse` (`id`, `displayName`, `avatarUrl` — không có số điện thoại trong response, dù đầu vào là số điện thoại).
7. **Client hiển thị**: hiện tên/avatar để người dùng xác nhận đúng người, rồi bấm "Gửi lời mời kết bạn" →
   - **Client** gọi tiếp `POST /api/v1/friends/requests` với `{phoneNumber}`.
   - **Gateway**: forward (cần JWT).
   - **User Service**: `FriendController.sendRequest` → `FriendService.sendRequest`: resolve người nhận, chặn tự gửi cho chính mình, kiểm tra chưa tồn tại quan hệ nào ở cả 2 chiều (`FriendshipRepository.findByUserIdAndFriendId` gọi 2 lần) — nếu có rồi → `FriendshipException` (`409`, thông điệp khác nhau tùy đã là bạn hay đã có lời mời).
   - **DB/Redis**: `INSERT` 1 dòng `friendship` (status `PENDING`) vào Postgres.
   - **Response**: `201` với `FriendResponse` (mô tả người nhận, status `PENDING`).
   - **Client hiển thị**: đổi nút thành "Đã gửi lời mời", vô hiệu hóa gửi lại.

### 7. Bạn bè — chấp nhận lời mời

1. **Client**: người dùng mở tab "Lời mời kết bạn" trên `FriendsPage.jsx`/`FriendsScreen.tsx` (danh sách load từ `GET /api/v1/friends/requests` — xem luồng 9), bấm "Chấp nhận" trên 1 lời mời.
2. **Gateway**: `PUT /api/v1/friends/requests/{id}/accept` — cần JWT.
3. **User Service**: `FriendController.acceptRequest` → `FriendService.acceptRequest`: `findIncomingPending` xác nhận `{id}` là lời mời `PENDING` gửi *đến* người gọi (không phải do người gọi tự gửi) — sai điều kiện → `FriendRequestNotFoundException` (`404`). Đúng → đổi `status = ACCEPTED`.
4. **Gọi ngoài**: không có.
5. **DB/Redis**: `UPDATE friendship.status` (Postgres); không đụng Redis.
6. **Response**: `200` với `FriendResponse` (mô tả người gửi lời mời, status `ACCEPTED`).
7. **Client hiển thị**: xóa lời mời khỏi danh sách chờ, thêm người này vào danh sách bạn bè (hoặc gọi lại `GET /friends` để làm mới).

### 8. Bạn bè — từ chối lời mời

1. **Client**: bấm "Từ chối" trên 1 lời mời ở tab "Lời mời kết bạn".
2. **Gateway**: `PUT /api/v1/friends/requests/{id}/reject` — cần JWT.
3. **User Service**: `FriendController.rejectRequest` → `FriendService.rejectRequest`: cùng điều kiện `findIncomingPending` như luồng chấp nhận, nhưng **xóa hẳn dòng `friendship`** thay vì đổi status (không có status `REJECTED` — xem `FriendshipStatus`) — người gửi được phép gửi lại lời mời sau này.
4. **Gọi ngoài**: không có.
5. **DB/Redis**: `DELETE` dòng `friendship` khỏi Postgres.
6. **Response**: `204`, không có body.
7. **Client hiển thị**: xóa lời mời khỏi danh sách chờ.

### 9. Bạn bè — danh sách & tìm kiếm bạn bè

1. **Client**: `FriendsPage.jsx`/`FriendsScreen.tsx` load lần đầu, hoặc người dùng gõ vào ô tìm kiếm bạn bè để lọc (ví dụ trước khi thêm thành viên chuyến đi ở `trip-service`).
2. **Gateway**: `GET /api/v1/friends` (danh sách đầy đủ) hoặc `GET /api/v1/friends/search?name=` (lọc theo tên) — cả 2 cần JWT.
3. **User Service**: `FriendController.listFriends`/`searchFriends` → `FriendService.listFriends`/`searchFriends`: `FriendshipRepository.findAcceptedForUser` lấy mọi dòng `friendship` status `ACCEPTED` mà người gọi là 1 trong 2 phía (JPQL `OR` — bắt buộc vì quan hệ là hàng có hướng); `searchFriends` lọc thêm theo substring tên hiển thị (không phân biệt hoa/thường, xử lý trong bộ nhớ vì quy mô nhỏ).
4. **Gọi ngoài**: không có.
5. **DB/Redis**: chỉ đọc `friendship` + `users` (Postgres, để lấy tên/SĐT phía "người kia").
6. **Response**: `200` với danh sách `FriendResponse` (status luôn `ACCEPTED`).
7. **Client hiển thị**: render danh sách bạn bè (tên, avatar) — dùng để hiển thị trực tiếp, hoặc làm nguồn chọn thành viên khi tạo/thêm người vào chuyến đi.

### 10. Bạn bè — hủy kết bạn

1. **Client**: người dùng bấm "Hủy kết bạn" trên 1 người trong danh sách bạn bè ở `FriendsPage.jsx`/`FriendsScreen.tsx`.
2. **Gateway**: `DELETE /api/v1/friends/{id}` — cần JWT.
3. **User Service**: `FriendController.unfriend` → `FriendService.unfriend`: tìm dòng `friendship` status `ACCEPTED` mà người gọi là 1 trong 2 phía — không có → `FriendRequestNotFoundException` (`404`).
4. **Gọi ngoài**: không có.
5. **DB/Redis**: `DELETE` dòng `friendship` khỏi Postgres (không lưu vết đã từng là bạn).
6. **Response**: `204`, không có body.
7. **Client hiển thị**: xóa người này khỏi danh sách bạn bè hiển thị.

### 11. Làm mới access token (silent refresh)

1. **Client**: không do người dùng chủ động bấm — web-app tự gọi khi tải lại trang (khôi phục phiên từ cookie) hoặc trước khi access token hết hạn; mobile-app tương tự dựa trên refresh token lưu ở `expo-secure-store`.
2. **Gateway**: `POST /api/v1/auth/refresh` — public path (không cần access token hợp lệ, vì mục đích chính là *thay thế* nó).
3. **User Service**: `AuthController.refresh` resolve refresh token (ưu tiên cookie, sau đó body JSON) → `AuthService.refresh`: `TokenService.resolveUserId` tra Redis — không có/hết hạn → `InvalidTokenException` (`401`, client hiểu là "đã đăng xuất", điều hướng về màn hình login). Có → load `User`, **rotate**: revoke refresh token cũ (`TokenService.revoke`) *trước khi* issue cặp token mới (chống replay).
4. **Gọi ngoài**: không có.
5. **DB/Redis**: đọc `users` (Postgres, xác nhận tài khoản còn tồn tại); Redis: xóa token cũ + ghi token mới (như luồng đăng nhập).
6. **Response**: set lại cookie `refreshToken` mới + trả `200` với `{accessToken, refreshToken}` mới.
7. **Client hiển thị**: không có thay đổi giao diện trực tiếp — access token mới được dùng ngầm cho các request tiếp theo; nếu bước 3 thất bại, client điều hướng người dùng về màn hình đăng nhập.

### 12. Đăng xuất

1. **Client**: người dùng bấm "Đăng xuất" trên màn hình hồ sơ/menu.
2. **Gateway**: `POST /api/v1/auth/logout` — public path.
3. **User Service**: `AuthController.logout` resolve refresh token (cookie hoặc body, có thể không có) → nếu có, gọi `AuthService.logout` → `TokenService.revoke` (best-effort, refresh token không hợp lệ/đã hết hạn vẫn coi là thành công).
4. **Gọi ngoài**: không có.
5. **DB/Redis**: xóa key `refresh_token:{token}` khỏi Redis (và khỏi set `user_refresh_tokens:{userId}`); không đụng Postgres.
6. **Response**: xóa cookie `refreshToken` (max-age 0) + trả `204`.
7. **Client hiển thị**: xóa access token khỏi state/bộ nhớ, điều hướng về màn hình đăng nhập. Access token cũ (nếu ai đó đánh cắp được) vẫn kỹ thuật còn dùng được tới khi hết hạn tự nhiên — đánh đổi JWT stateless đã ghi nhận ở mục "Lưu ý kỹ thuật" bên dưới.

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
