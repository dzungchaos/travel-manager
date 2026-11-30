# CLAUDE.md — gateway-service

> Đọc kèm `CLAUDE.md` tổng (repo `travel-manager/docs`) để nắm bối cảnh toàn hệ thống. File này chỉ tập trung chi tiết kỹ thuật riêng của repo Gateway.

## 1. Vai trò của repo này

Điểm vào duy nhất (single entry point) cho mọi client (web/wap/mobile). Client **tuyệt đối không** gọi trực tiếp `user-service` hay `trip-service`.

Trách nhiệm:
- Định tuyến (routing) request tới `user-service` hoặc `trip-service` tương ứng.
- Xác thực JWT access token cho các route cần đăng nhập.
- Cho qua (không cần token) các route public: đăng ký, đăng nhập, quên mật khẩu, refresh token.
- Chặn hoàn toàn route admin-only khỏi luồng public (route admin gọi trực tiếp vào service tương ứng qua header `X-Admin-Key`, không qua Gateway — hoặc nếu có đi qua Gateway thì Gateway chỉ forward, không tự ý xác thực JWT cho route này).
- Xử lý CORS tập trung tại đây (client chỉ cần gọi 1 domain/port duy nhất).

## 2. Công nghệ

- Java 21 (SDK 21.0.12)
- Spring Boot 4.1.0 (dùng `spring-cloud-starter-gateway` hoặc tương đương cho routing — Claude Code lựa chọn bản phù hợp với Spring Boot 4.1.0 khi setup, kiểm tra tính tương thích trước khi thêm dependency)
- Build: Maven
- Redis: dùng để xác thực refresh token / kiểm tra access token có bị revoke hay không (nếu áp dụng blacklist)
- Không có database riêng — Gateway không lưu business data.

## 3. Cấu trúc thư mục

```
gateway-service/
├── pom.xml
├── README.md
├── CLAUDE.md
├── .gitignore
├── .env.example
├── src/
│   ├── main/
│   │   ├── java/com/selfutil/travelmanager/gateway/
│   │   │   ├── GatewayApplication.java
│   │   │   ├── config/
│   │   │   │   ├── RouteConfig.java          # Khai báo route -> user-service / trip-service
│   │   │   │   ├── CorsConfig.java
│   │   │   │   └── RedisConfig.java
│   │   │   ├── filter/
│   │   │   │   ├── JwtAuthGlobalFilter.java  # Filter xác thực access token
│   │   │   │   └── PublicRouteMatcher.java   # Danh sách route không cần token
│   │   │   ├── security/
│   │   │   │   └── JwtValidator.java         # Verify chữ ký + hạn token
│   │   │   ├── exception/
│   │   │   │   └── GlobalExceptionHandler.java
│   │   │   └── dto/
│   │   │       └── ErrorResponse.java
│   │   └── resources/
│   │       ├── application.yml
│   │       ├── application-local.yml
│   │       └── application-dev.yml
│   └── test/
│       └── java/com/selfutil/travelmanager/gateway/
│           ├── filter/JwtAuthGlobalFilterTest.java
│           └── config/RouteConfigTest.java
└── docker-compose.local.yml   # (tùy chọn) chỉ để tham khảo port, KHÔNG bắt buộc dùng Docker
```

## 4. Cấu hình quan trọng (`application.yml` theo profile `local`)

Biến môi trường cần có trong `.env` / export trước khi chạy (không hardcode trong code hay commit `.env` thật, chỉ commit `.env.example`):

```
JWT_PUBLIC_KEY=        # public key RS256 tương ứng với private key ở user-service, chỉ để verify token — xem user-service/README.md
JWT_ACCESS_TOKEN_EXPIRATION_MINUTES=30
USER_SERVICE_BASE_URL=http://localhost:8281
TRIP_SERVICE_BASE_URL=http://localhost:8282
REDIS_HOST=localhost
REDIS_PORT=6379
SERVER_PORT=8280
```

## 5. Danh sách route dự kiến (để Claude Code khởi tạo `RouteConfig`)

| Path prefix | Forward tới | Cần JWT? |
|---|---|---|
| `/api/v1/auth/**` (đăng ký, đăng nhập, quên mật khẩu, refresh) | user-service | Không |
| `/api/v1/users/**` (thông tin cá nhân, đổi mật khẩu) | user-service | Có |
| `/api/v1/friends/**` | user-service | Có |
| `/api/v1/trips/**` | trip-service | Có |
| `/api/v1/trips/{tripId}/expenses/**` | trip-service | Có |
| `/api/v1/trips/{tripId}/places/**` | trip-service | Có |

Route admin-only (reset mật khẩu) **không** đi qua prefix `/api/v1/auth/**` public — đề xuất tách riêng `/api/v1/admin/**`, Gateway forward nguyên trạng tới `user-service`, không tự áp JWT filter, để `user-service` tự kiểm tra `X-Admin-Key`.

## 6. Nguyên tắc code

- Không chứa business logic (không validate nghiệp vụ chi tiêu, không thao tác DB nghiệp vụ) — chỉ routing + auth gatekeeping.
- Log đủ để debug: mỗi request log ra path, service đích, có token hay không, response status.
- Xử lý lỗi khi service đích không phản hồi (timeout, connection refused) → trả lỗi rõ ràng dạng JSON thống nhất (`ErrorResponse`), không để lộ stack trace.
- Viết test cho `JwtAuthGlobalFilter` (token hợp lệ / hết hạn / sai chữ ký / thiếu token ở route cần auth).
