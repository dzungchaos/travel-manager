# CLAUDE.md — user-service

> Đọc kèm `CLAUDE.md` tổng (repo `travel-manager/docs`) để nắm bối cảnh toàn hệ thống. File này chỉ tập trung chi tiết kỹ thuật riêng của repo User Service.

## 1. Vai trò của repo này

Quản lý: đăng ký/đăng nhập, đổi mật khẩu, quên mật khẩu (kết hợp Telegram Bot), thông tin cá nhân, bạn bè, phát hành/refresh JWT.

Đây là service duy nhất được phép:
- Đọc/ghi bảng `User`, `Friendship` (schema `user_service`).
- Gọi Telegram Bot API để báo admin khi có yêu cầu quên mật khẩu.
- Xử lý endpoint admin-only reset mật khẩu (bảo vệ bằng `X-Admin-Key`).

## 2. Công nghệ

- Java 21 (SDK 21.0.12), Spring Boot 4.1.0, Maven
- PostgreSQL — schema `user_service`
- Redis — lưu refresh token (kèm khả năng revoke), lưu `PasswordResetRequest` với TTL
- Spring Security + JJWT (hoặc thư viện JWT tương đương) để phát hành/verify token
- BCrypt (hoặc Argon2 qua Spring Security `PasswordEncoder`) để băm mật khẩu một chiều
- `RestTemplate`/`WebClient` để gọi Telegram Bot API (`https://api.telegram.org/bot<token>/sendMessage`)

## 3. Cấu trúc thư mục

```
user-service/
├── pom.xml
├── README.md
├── CLAUDE.md
├── .gitignore
├── .env.example
├── src/
│   ├── main/
│   │   ├── java/com/selfutil/travelmanager/user/
│   │   │   ├── UserServiceApplication.java
│   │   │   │
│   │   │   ├── config/
│   │   │   │   ├── SecurityConfig.java
│   │   │   │   ├── RedisConfig.java
│   │   │   │   └── TelegramConfig.java
│   │   │   │
│   │   │   ├── controller/
│   │   │   │   ├── AuthController.java          # /register, /login, /refresh, /forgot-password
│   │   │   │   ├── UserController.java          # thông tin cá nhân, đổi mật khẩu
│   │   │   │   ├── FriendController.java        # kết bạn, chấp nhận, từ chối, hủy kết bạn
│   │   │   │   └── AdminController.java         # /admin/reset-password (X-Admin-Key)
│   │   │   │
│   │   │   ├── service/
│   │   │   │   ├── AuthService.java
│   │   │   │   ├── UserService.java
│   │   │   │   ├── FriendService.java
│   │   │   │   ├── TokenService.java            # sinh/verify/revoke JWT, refresh token ở Redis
│   │   │   │   ├── PasswordResetService.java    # tạo request, xử lý reset, revoke token cũ
│   │   │   │   └── TelegramNotifierService.java # gửi thông báo tới admin
│   │   │   │
│   │   │   ├── repository/
│   │   │   │   ├── UserRepository.java
│   │   │   │   └── FriendshipRepository.java
│   │   │   │
│   │   │   ├── entity/
│   │   │   │   ├── User.java
│   │   │   │   └── Friendship.java
│   │   │   │
│   │   │   ├── dto/
│   │   │   │   ├── request/
│   │   │   │   │   ├── RegisterRequest.java
│   │   │   │   │   ├── LoginRequest.java
│   │   │   │   │   ├── ChangePasswordRequest.java
│   │   │   │   │   ├── ForgotPasswordRequest.java
│   │   │   │   │   ├── UpdateProfileRequest.java
│   │   │   │   │   └── FriendRequestDto.java
│   │   │   │   └── response/
│   │   │   │       ├── AuthResponse.java        # access_token, refresh_token
│   │   │   │       ├── UserProfileResponse.java
│   │   │   │       ├── FriendResponse.java
│   │   │   │       └── AdminResetPasswordResponse.java # trả mật khẩu mới plain-text
│   │   │   │
│   │   │   ├── security/
│   │   │   │   ├── JwtTokenProvider.java
│   │   │   │   └── AdminKeyAuthFilter.java
│   │   │   │
│   │   │   ├── exception/
│   │   │   │   ├── GlobalExceptionHandler.java
│   │   │   │   ├── UserNotFoundException.java
│   │   │   │   ├── InvalidCredentialsException.java
│   │   │   │   └── DuplicatePhoneNumberException.java
│   │   │   │
│   │   │   └── util/
│   │   │       └── RandomPasswordGenerator.java
│   │   │
│   │   └── resources/
│   │       ├── application.yml
│   │       ├── application-local.yml
│   │       ├── application-dev.yml
│   │       └── db/migration/                    # Flyway migration
│   │           ├── V1__create_user_table.sql
│   │           └── V2__create_friendship_table.sql
│   │
│   └── test/
│       └── java/com/selfutil/travelmanager/user/
│           ├── service/AuthServiceTest.java
│           ├── service/PasswordResetServiceTest.java
│           ├── service/FriendServiceTest.java
│           └── controller/AuthControllerIntegrationTest.java
└── docker-compose.local.yml   # (tùy chọn) tham khảo port
```

## 4. Biến môi trường cần thiết

```
DB_URL=jdbc:postgresql://localhost:5432/selfutil
DB_SCHEMA=user_service
DB_USERNAME=
DB_PASSWORD=

REDIS_HOST=localhost
REDIS_PORT=6379

JWT_PRIVATE_KEY=       # RSA private key (PKCS8 DER, base64 1 dòng) — chỉ service này giữ, dùng để ký RS256
JWT_PUBLIC_KEY=        # RSA public key (X509 DER, base64 1 dòng) — cũng cần dán vào trip-service/gateway-service để verify
JWT_ACCESS_TOKEN_EXPIRATION_MINUTES=30
JWT_REFRESH_TOKEN_EXPIRATION_DAYS=30

TELEGRAM_BOT_TOKEN=
TELEGRAM_ADMIN_CHAT_ID=

ADMIN_API_KEY=

SERVER_PORT=8281
```

## 5. Nghiệp vụ cần triển khai (tham chiếu mục 6.1, 6.2, 5 trong CLAUDE.md tổng)

- `POST /api/v1/auth/register` — số điện thoại + mật khẩu, băm mật khẩu trước khi lưu, kiểm tra trùng số điện thoại.
- `POST /api/v1/auth/login` — trả `access_token` + `refresh_token`.
- `POST /api/v1/auth/refresh` — cấp access token mới từ refresh token hợp lệ (kiểm tra trong Redis).
- `POST /api/v1/auth/forgot-password` — input số điện thoại → tạo `PasswordResetRequest` (Redis, có TTL, ví dụ 24h) → gọi `TelegramNotifierService` gửi tin nhắn cho admin.
- `POST /api/v1/admin/reset-password` — **bảo vệ bằng header `X-Admin-Key`** (so khớp `ADMIN_API_KEY`), input số điện thoại hoặc `request_id`, sinh mật khẩu mới random, băm, lưu, revoke toàn bộ refresh token cũ của user, trả mật khẩu mới dạng plain-text trong response.
- `PUT /api/v1/users/me/password` — đổi mật khẩu (yêu cầu mật khẩu cũ đúng).
- `GET /api/v1/users/me`, `PUT /api/v1/users/me` — xem/cập nhật thông tin cá nhân.
- `POST /api/v1/friends/requests` — gửi lời mời kết bạn (theo số điện thoại hoặc tên).
- `PUT /api/v1/friends/requests/{id}/accept`, `PUT /api/v1/friends/requests/{id}/reject`
- `GET /api/v1/friends` — danh sách bạn bè.
- `GET /api/v1/friends/search?name=` — tìm bạn bè theo tên (dùng khi thêm thành viên chuyến đi ở `trip-service` — trip-service sẽ gọi API này qua Gateway hoặc gọi thẳng nội bộ tùy quyết định khi triển khai; ghi rõ trong code cách nào được chọn).

## 6. Nguyên tắc code

- Mọi mật khẩu **không bao giờ** log ra console/log file, kể cả khi debug.
- `AdminResetPasswordResponse` chỉ trả về qua endpoint admin-only, không tái sử dụng DTO này ở endpoint public.
- Dùng Flyway để quản lý migration, không dùng `ddl-auto: update` ở môi trường thật (chỉ chấp nhận ở local khi mới bắt đầu, nhưng nên chuyển sang Flyway sớm).
- Viết test cho toàn bộ luồng quên mật khẩu (tạo request → hết hạn TTL → admin reset thành công/thất bại).
