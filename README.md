# gateway-service

API Gateway của hệ thống travel-manager: điểm vào duy nhất cho mọi client (web/wap/mobile). Client tuyệt đối không gọi trực tiếp `user-service` hay `trip-service`.

Trách nhiệm: định tuyến request tới đúng service đích, xác thực JWT cho route cần đăng nhập, cho qua route public/admin, xử lý CORS tập trung. **Không chứa business logic.**

Xem thêm bối cảnh kỹ thuật đầy đủ tại [CLAUDE.md](./CLAUDE.md) và bối cảnh toàn hệ thống tại `docs/CLAUDE.md`.

## Quyết định kiến trúc: không dùng `spring-cloud-starter-gateway`

`CLAUDE.md` gốc đề xuất `spring-cloud-starter-gateway` "hoặc tương đương". Bản Spring Cloud Gateway tương thích Spring Boot 4.1.0 (Spring Cloud 2025.1.x / Spring Cloud Gateway 5.0.x) là release rất mới tại thời điểm viết (patch mới nhất cách đây 1 ngày), tài liệu API chính thức còn thiếu ví dụ cụ thể và nhiều trang 404. Để tránh lặp lại kiểu rủi ro tương thích đã gặp với Flyway/Jackson ở user-service/trip-service, tôi chọn **tự viết reverse-proxy nhẹ bằng Spring MVC thuần** (Servlet `Filter` + `RestClient`) — cùng pattern JWT filter đã dùng ổn định ở 2 service kia, không phụ thuộc thêm 1 release train riêng (Spring Cloud), dễ kiểm soát/debug hơn cho quy mô hệ thống này (vài route, không cần circuit breaker/rate limit/service discovery).

Cơ chế: 2 Servlet Filter chạy tuần tự —
1. **`CorsFilter`** (order 0) — CORS tập trung, chạy trước cả JWT để preflight `OPTIONS` không bị chặn.
2. **`JwtAuthGlobalFilter`** (order 1) — chặn request thiếu/sai JWT ở route cần đăng nhập (401), route public/admin cho qua thẳng.
3. **`ProxyForwardingFilter`** (order 2) — forward nguyên trạng (method, header, body) tới `user-service` hoặc `trip-service` theo `RouteConfig`, trả nguyên response về client.

Cũng **không dùng Redis** dù `CLAUDE.md` liệt kê — mục đích duy nhất được ghi là "kiểm tra access token có bị revoke hay không (**nếu áp dụng** blacklist)", nhưng hệ thống hiện tại không có blacklist access token (chỉ user-service revoke refresh token, tự kiểm tra ở chính nó). Thêm Redis + config không dùng tới là hạ tầng chết, nên bỏ qua; có thể bổ sung sau nếu thực sự cần blacklist access token.

## Yêu cầu

- Java 21 (SDK 21.0.12), Maven 3.9+
- `user-service` (`localhost:8281`) và `trip-service` (`localhost:8282`) đang chạy.
- Không cần PostgreSQL/Redis riêng — Gateway không lưu business data.

## Cấu hình biến môi trường

```bash
cp .env.example .env
```

`JWT_PUBLIC_KEY` **phải giống hệt** public key tương ứng với private key đang dùng ở user-service (2026-08-23: đổi từ secret đối xứng `JWT_SECRET` sang cặp khóa RS256 — Gateway giờ chỉ giữ public key để verify, không tự phát hành, và không còn giữ bất kỳ giá trị nào có thể dùng để ký token giả).

## Build & chạy

```bash
mvn clean install
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

Mặc định chạy ở `http://localhost:8280`.

## Bảng định tuyến (`RouteConfig`)

| Path prefix | Forward tới | Cần JWT? |
|---|---|---|
| `/api/v1/auth/**` | user-service | Không |
| `/api/v1/admin/**` | user-service | Không (user-service tự kiểm tra `X-Admin-Key`) |
| `/api/v1/trips/**` (bao gồm members/expenses/places/settlement) | trip-service | Có |
| `/api/v1/**` còn lại (users, friends) | user-service | Có |
| Ngoài `/api/v1/**` (vd `/actuator/health`) | không proxy — Gateway tự xử lý | — |

## Kiểm tra

```bash
curl http://localhost:8280/actuator/health
curl -X POST http://localhost:8280/api/v1/auth/login -H "Content-Type: application/json" -d '{"phoneNumber":"...","password":"..."}'
curl http://localhost:8280/api/v1/users/me -H "Authorization: Bearer <token>"
```

## Trạng thái hiện tại

- [x] **JWT chuyển sang RS256** (2026-08-23, vá lỗ hổng): Gateway giờ chỉ giữ public key để verify token, không còn giữ secret đối xứng dùng chung với 2 service kia. Xem `docs/ARCHITECTURE.md` §15.
- [x] **`Access-Control-Allow-Credentials: true`** (2026-08-23, đi kèm vá refresh token cookie ở user-service): bắt buộc để browser gửi/nhận cookie `httpOnly` chứa refresh token — không tương thích với CORS wildcard origin, nhưng Gateway vốn đã dùng allowlist origin cụ thể nên không ảnh hưởng. Xem `docs/ARCHITECTURE.md` §15.
- [x] **Truyền `X-Forwarded-For` đáng tin cậy xuống downstream** (2026-08-23, vá lỗ hổng): `ProxyForwardingFilter` tự resolve IP client thật (ưu tiên `Cf-Connecting-Ip` từ Cloudflare Edge → `X-Forwarded-For` sẵn có → `remoteAddr`) và ghi đè header trước khi forward — trước đây `user-service` chỉ thấy IP loopback của Gateway, khiến rate limit theo IP vô nghĩa. Xem `docs/ARCHITECTURE.md` §14.
- [x] Khung project + reverse-proxy hoàn chỉnh (routing, JWT gatekeeping, CORS, xử lý lỗi downstream đồng nhất).
- [x] Unit test (10 test): `RouteConfigTest` (định tuyến đúng prefix), `JwtAuthGlobalFilterTest` (token hợp lệ/hết hạn-sai chữ ký/thiếu token/route public — đúng yêu cầu CLAUDE.md).
- [x] Verify thực tế: chạy cả 3 service cùng lúc, test qua Gateway toàn bộ luồng — register (public) → login → xem profile (protected, forward user-service) → tạo chuyến đi (protected, forward trip-service) → admin reset-password (bypass JWT, user-service tự chặn bằng `X-Admin-Key`) → route không tồn tại (404) → token thiếu/sai (401 ngay tại Gateway, không tới service đích).

### Bug thật phát hiện qua verify thực tế (không lộ khi compile/unit test)

- **`ProxyForwardingFilter` cướp luôn `/actuator/health` của chính Gateway**: ban đầu filter chạy trên MỌI request, kể cả path không thuộc `/api/v1/**`, khiến `/actuator/health` bị coi là "route không tìm thấy" (404) thay vì được Spring Boot tự xử lý. Fix bằng `shouldNotFilter()` chỉ can thiệp path bắt đầu bằng `/api/v1/`.
- **`GlobalExceptionHandler` ở user-service/trip-service nuốt exception không log**: khiến một lỗi 500 hoàn toàn không để lại dấu vết gì trong log, không thể debug được nguyên nhân gốc. Đã thêm `log.error("Unhandled exception", ex)` vào handler catch-all `Exception.class` ở cả 2 service — nhờ vậy mới phát hiện ra 2 bug tiếp theo:
  - **Redis bị dừng ngoài ý muốn** (không phải do Gateway) khiến mọi API cần Redis (issue refresh token khi register/login) trả 500. Chỉ cần khởi động lại `redis-server.exe`.
  - **`NoResourceFoundException` (Spring ném khi path không khớp handler nào) bị handler catch-all bắt nhầm thành 500** thay vì 404 đúng nghĩa — lỗi này tồn tại ở cả user-service và trip-service từ trước, chỉ lộ ra khi test path không tồn tại qua Gateway. Đã thêm handler riêng cho `NoResourceFoundException` → 404 ở cả 2 service.
- **`ProxyForwardingFilter` gắn nhầm `Content-Type` cho request không có body** (phát hiện 2026-08-23 khi verify endpoint `/auth/refresh` kiểu cookie-only, không gửi body): `RestClient` dùng `SimpleClientHttpRequestFactory` (`HttpURLConnection`) tự gắn `Content-Type: application/x-www-form-urlencoded` cho MỌI POST có `doOutput=true`, kể cả khi 0 byte được ghi — khiến downstream nhận header content-type giả và từ chối thẳng với `HttpMediaTypeNotSupportedException` (500). Đổi sang `JdkClientHttpRequestFactory` (`java.net.http.HttpClient`) để loại bỏ hành vi ngầm này. Ảnh hưởng mọi request không có body đi qua Gateway, không riêng `/refresh`. Xem `docs/ARCHITECTURE.md` §15.

**Bài học tiếp tục xác nhận qua gateway-service:** hầu hết bug thật đều chỉ lộ ra khi 3 service chạy thật cùng lúc và gọi API thật — không có bug nào trong số này bị compile hay unit test (mock) bắt được.
