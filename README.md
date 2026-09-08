# gateway-service

API Gateway của hệ thống travel-manager: điểm vào duy nhất cho mọi client (web/wap/mobile). Client tuyệt đối không gọi trực tiếp `user-service`, `trip-service` hay `finance-service`.

Trách nhiệm: định tuyến request tới đúng service đích, xác thực JWT cho route cần đăng nhập, cho qua route public/admin, xử lý CORS tập trung. **Không chứa business logic.**

Xem thêm bối cảnh kỹ thuật đầy đủ tại [CLAUDE.md](./CLAUDE.md) và bối cảnh toàn hệ thống tại `docs/CLAUDE.md`.

## Quyết định kiến trúc: không dùng `spring-cloud-starter-gateway`

`CLAUDE.md` gốc đề xuất `spring-cloud-starter-gateway` "hoặc tương đương". Bản Spring Cloud Gateway tương thích Spring Boot 4.1.0 (Spring Cloud 2025.1.x / Spring Cloud Gateway 5.0.x) là release rất mới tại thời điểm viết (patch mới nhất cách đây 1 ngày), tài liệu API chính thức còn thiếu ví dụ cụ thể và nhiều trang 404. Để tránh lặp lại kiểu rủi ro tương thích đã gặp với Flyway/Jackson ở user-service/trip-service, tôi chọn **tự viết reverse-proxy nhẹ bằng Spring MVC thuần** (Servlet `Filter` + `RestClient`) — cùng pattern JWT filter đã dùng ổn định ở 2 service kia, không phụ thuộc thêm 1 release train riêng (Spring Cloud), dễ kiểm soát/debug hơn cho quy mô hệ thống này (vài route, không cần circuit breaker/rate limit/service discovery).

Cơ chế: 3 Servlet Filter chạy tuần tự (mỗi filter là 1 class riêng, xem package `filter/`) —
1. **`CorsFilter`** (đăng ký bởi `CorsConfig.corsFilter`, order 0) — CORS tập trung, chạy trước cả JWT để preflight `OPTIONS` không bị chặn.
2. **`JwtAuthGlobalFilter`** (order 1) — chặn request thiếu/sai JWT ở route cần đăng nhập (401), route public/admin cho qua thẳng.
3. **`ProxyForwardingFilter`** (order 2) — forward nguyên trạng (method, header, body, cookie) tới `user-service`/`trip-service`/`finance-service` theo `RouteConfig`, trả nguyên response về client (kể cả `Set-Cookie`).

Cũng **không dùng Redis** dù `CLAUDE.md` liệt kê — mục đích duy nhất được ghi là "kiểm tra access token có bị revoke hay không (**nếu áp dụng** blacklist)", nhưng hệ thống hiện tại không có blacklist access token (chỉ user-service revoke refresh token, tự kiểm tra ở chính nó). Thêm Redis + config không dùng tới là hạ tầng chết, nên bỏ qua; có thể bổ sung sau nếu thực sự cần blacklist access token. Hệ quả trực tiếp: `JwtValidator.isValid` chỉ kiểm tra chữ ký + hạn token, **không** kiểm tra token có bị thu hồi hay không — xem mục "Luồng xác thực JWT" bên dưới.

## Yêu cầu

- Java 21 (SDK 21.0.12), Maven 3.9+
- `user-service` (`localhost:8281`), `trip-service` (`localhost:8282`) và `finance-service` (`localhost:8283`) đang chạy.
- Không cần PostgreSQL/Redis riêng — Gateway không lưu business data.

## Cấu hình biến môi trường

```bash
cp .env.example .env
```

`JWT_PUBLIC_KEY` **phải giống hệt** public key tương ứng với private key đang dùng ở user-service (2026-08-23: đổi từ secret đối xứng `JWT_SECRET` sang cặp khóa RS256 — Gateway giờ chỉ giữ public key để verify, không tự phát hành, và không còn giữ bất kỳ giá trị nào có thể dùng để ký token giả).

`PROXY_CONNECT_TIMEOUT_MS`/`PROXY_READ_TIMEOUT_MS` (tùy chọn, mặc định 3000/10000) tinh chỉnh timeout của `RestClient` dùng để gọi downstream — xem `ProxyProperties`. Toàn bộ biến môi trường khác xem `.env.example`.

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
| `/api/v1/trips/**` (bao gồm members/expenses/places/notes/settlement) | trip-service | Có |
| `/api/v1/finance/**` | finance-service | Có |
| `/api/v1/**` còn lại (users, friends) | user-service | Có |
| Ngoài `/api/v1/**` (vd `/actuator/health`) | không proxy — Gateway tự xử lý | — |

---

## Luồng nghiệp vụ

Gateway không có business logic riêng, nên "nghiệp vụ" ở đây là các luồng **routing + auth gatekeeping** mà mọi request đi qua. Dưới đây mô tả từng luồng theo format: **thao tác trên Client → gọi API nào → Gateway xử lý ra sao (class/method) → có gọi downstream không, gọi thế nào → response → Client hiển thị gì.**

### A. Luồng xác thực JWT (`JwtAuthGlobalFilter`)

Áp dụng cho **mọi** request tới Gateway, bất kể route protected hay public — đây là nghiệp vụ trung tâm nhất của repo này.

#### A.1 — Request tới route cần đăng nhập, token hợp lệ (happy path)

1. **Client**: người dùng đã đăng nhập, mở màn hình cần dữ liệu cá nhân — ví dụ màn hình **Hồ sơ cá nhân**, **Danh sách chuyến đi**, hay tab **Chi tiêu cá nhân**. Client tự gắn header `Authorization: Bearer <accessToken>` (access token lưu ở bộ nhớ/`expo-secure-store` tùy nền tảng) vào mọi request tới route protected.
2. **Client gọi API**: ví dụ `GET /api/v1/users/me`, `GET /api/v1/trips`, `GET /api/v1/finance/summary` (base URL là Gateway, không phải service đích).
3. **Gateway xử lý**:
   - `CorsFilter` (order 0) cho qua (không phải preflight).
   - `JwtAuthGlobalFilter.doFilterInternal` (order 1): `PublicRouteMatcher.isPublic(path)` trả `false` (route không nằm trong danh sách public) → đọc header `Authorization`, tách token sau prefix `"Bearer "` → gọi `JwtValidator.isValid(token)`.
   - `JwtValidator.isValid`: `Jwts.parser().verifyWith(publicKey)...parseSignedClaims(token)` — verify chữ ký RS256 bằng public key (`JwtProperties`) + kiểm tra hạn token (claim `exp` trong JWT). **Không** kiểm tra token có bị thu hồi/blacklist hay không (Gateway không dùng Redis — xem phần "Quyết định kiến trúc" ở trên); việc thu hồi phiên chỉ áp dụng ở tầng refresh token bên `user-service`.
   - Token hợp lệ → log `"{method} {path} -> authenticated"` → `filterChain.doFilter(...)` chuyển tiếp cho `ProxyForwardingFilter` (xem luồng B bên dưới).
4. **Gọi downstream**: không xảy ra trong filter này — việc forward thực sự do `ProxyForwardingFilter` đảm nhiệm ở bước kế tiếp trong cùng filter chain.
5. **Response**: response cuối cùng là response mà `ProxyForwardingFilter` nhận được từ downstream (xem luồng B).
6. **Client hiển thị**: dữ liệu tương ứng (hồ sơ, danh sách chuyến đi, tổng hợp chi tiêu...).

#### A.2 — Request tới route cần đăng nhập, thiếu/sai token (lỗi 401)

1. **Client**: access token đã hết hạn (thường 15–30 phút, `docs/CLAUDE.md` §4.1) hoặc chưa từng đăng nhập nhưng gọi nhầm route protected, hoặc header bị format sai (thiếu prefix `"Bearer "`).
2. **Client gọi API**: bất kỳ route protected nào, ví dụ `GET /api/v1/users/me` — thiếu header `Authorization`, hoặc có nhưng token hết hạn/sai chữ ký.
3. **Gateway xử lý**: `JwtAuthGlobalFilter.doFilterInternal`:
   - Thiếu header hoặc header không có prefix `"Bearer "` → log `"... -> 401 (missing bearer token)"` → `GlobalExceptionHandler.writeError(response, 401, "Thiếu access token")` → **dừng ngay**, không gọi `filterChain.doFilter`.
   - Có header nhưng `JwtValidator.isValid` trả `false` (hết hạn/sai chữ ký/malformed) → log `"... -> 401 (invalid or expired token)"` → `writeError(response, 401, "Access token không hợp lệ hoặc đã hết hạn")` → dừng.
   - Cả 2 trường hợp: request **không bao giờ tới** `ProxyForwardingFilter`, tức downstream service không hề nhận được request này — đúng vai trò "gatekeeper".
4. **Gọi downstream**: không có.
5. **Response**: `401 Unauthorized`, body JSON thống nhất (`ErrorResponse`: `timestamp`, `status`, `error`, `message`).
6. **Client hiển thị**: interceptor phía client (axios ở web-app, tương đương ở mobile-app) bắt lỗi 401 này, tự động gọi luồng refresh token (xem luồng D) rồi retry; nếu refresh cũng thất bại thì client tự đăng xuất, điều hướng về màn hình **Đăng nhập**.

#### A.3 — Request tới route public (bypass JWT hoàn toàn)

1. **Client**: người dùng thao tác ở màn hình **Đăng ký**, **Đăng nhập**, hoặc **Quên mật khẩu** — chưa có access token, hoặc cố tình không gửi kèm.
2. **Client gọi API**: `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `POST /api/v1/auth/forgot-password`, `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout`.
3. **Gateway xử lý**: `PublicRouteMatcher.isPublic(path)` trả `true` (path bắt đầu bằng `/api/v1/auth/`) → `JwtAuthGlobalFilter` log `"... -> public, no JWT required"` → `filterChain.doFilter(...)` ngay, **không** đọc/kiểm tra header `Authorization` dù có hay không.
4. **Gọi downstream**: `ProxyForwardingFilter` forward sang `user-service` (xem luồng B.1).
5. **Response**: theo response thật của `user-service` (ví dụ `201` kèm `AuthResponse` cho `/register`/`/login`).
6. **Client hiển thị**: chuyển vào màn hình chính sau đăng nhập/đăng ký thành công, hoặc thông báo lỗi (sai mật khẩu, số điện thoại đã tồn tại...) lấy nguyên từ body downstream.

#### A.4 — Request tới route admin-only (bypass JWT, ủy quyền cho service đích)

1. **Client**: **không phải web-app/mobile-app** — đây là API nội bộ chỉ admin (chủ dự án) gọi trực tiếp bằng `curl`/Postman sau khi nhận thông báo Telegram (`docs/CLAUDE.md` §5), không có màn hình UI tương ứng.
2. **Client gọi API**: `POST /api/v1/admin/reset-password` kèm header `X-Admin-Key`.
3. **Gateway xử lý**: `PublicRouteMatcher.isPublic` trả `true` cho prefix `/api/v1/admin/` → Gateway **cố tình không** tự áp JWT ở đây (`gateway-service/CLAUDE.md` §1) — việc xác thực `X-Admin-Key` là trách nhiệm của `user-service`, Gateway chỉ đóng vai trò forward nguyên trạng.
4. **Gọi downstream**: `ProxyForwardingFilter` forward tới `user-service`, header `X-Admin-Key` được copy nguyên vẹn (không nằm trong `SKIP_REQUEST_HEADERS`).
5. **Response**: `200` kèm mật khẩu mới dạng plain-text nếu `X-Admin-Key` đúng, hoặc lỗi xác thực do `user-service` tự trả (Gateway không diễn giải lại).
6. **Client hiển thị**: không áp dụng (admin tự đọc kết quả `curl`, không qua UI).

### B. Luồng định tuyến/proxy theo từng downstream service (`ProxyForwardingFilter` + `RouteConfig`)

Chạy sau `JwtAuthGlobalFilter` trong cùng filter chain, cho mọi request đã qua được luồng A (public hoặc đã xác thực).

#### B.1 — Proxy tới `user-service`

1. **Client**: ví dụ màn hình **Hồ sơ cá nhân** (gọi `GET/PUT /api/v1/users/me`), màn hình **Danh sách bạn bè** (`GET /api/v1/friends`), màn hình **Tìm bạn bè** (`GET /api/v1/users/search?phone=`).
2. **Client gọi API**: bất kỳ path nào **không** khớp `/api/v1/trips` và **không** khớp `/api/v1/finance` (ví dụ trên) — đây là nhánh mặc định (catch-all) của `RouteConfig.resolveTargetBaseUrl`.
3. **Gateway xử lý**: `ProxyForwardingFilter.doFilterInternal` —
   - `RouteConfig.resolveTargetBaseUrl(path)`: không khớp `/api/v1/trips` hay `/api/v1/finance` nhưng khớp `/api/v1/` → trả `userServiceBaseUrl` (`http://localhost:8281` mặc định).
   - Dựng `URI` đích = `userServiceBaseUrl + path + "?" + queryString` (nếu có).
   - Đọc toàn bộ body request vào `byte[]`.
   - `copyRequestHeaders`: copy mọi header trừ `SKIP_REQUEST_HEADERS` (`host`, `content-length`, `connection`, `transfer-encoding`, `x-forwarded-for`), rồi tự set `X-Forwarded-For` = `resolveClientIp(request)` (ưu tiên `Cf-Connecting-Ip` → hop đầu của `X-Forwarded-For` sẵn có → `remoteAddr`).
   - Gắn body vào request (chỉ khi body không rỗng, để tránh set nhầm `Content-Type` — xem `ProxyClientConfig`), gọi qua `proxyRestClient` (bean cấu hình bởi `ProxyClientConfig` + timeout từ `ProxyProperties`).
4. **Gọi downstream**: HTTP request thật tới `user-service` tại `USER_SERVICE_BASE_URL`, method/header/body giữ nguyên.
5. **Response**: `copyResponseHeaders` copy mọi header downstream trả về (trừ `content-length`/`connection`/`transfer-encoding`) và ghi `byte[]` body nguyên vẹn vào response — Gateway **không** phân tích hay biến đổi nội dung.
6. **Client hiển thị**: dữ liệu hồ sơ/bạn bè lấy trực tiếp từ response `user-service`, hiển thị y hệt như thể client gọi thẳng `user-service` (Gateway trong suốt về mặt dữ liệu).

#### B.2 — Proxy tới `trip-service`

1. **Client**: màn hình **Danh sách chuyến đi** (`GET/POST /api/v1/trips`), **Chi tiết chuyến đi**, **Chi tiêu chuyến đi** (`/api/v1/trips/{tripId}/expenses`), **Địa điểm** (`/places`), **Ghi chú chuyến đi** (`/notes`), **Công nợ/Settlement** (`/settlement`), **Xuất Excel** (`/expenses/export`).
2. **Client gọi API**: mọi path khớp prefix `/api/v1/trips` (kiểm tra **đầu tiên**, trước cả finance, trong `RouteConfig.resolveTargetBaseUrl`).
3. **Gateway xử lý**: giống hệt thuật toán ở B.1, chỉ khác `targetBaseUrl` = `tripServiceBaseUrl` (`http://localhost:8282` mặc định). Đáng chú ý: endpoint xuất Excel (`GET /api/v1/trips/{tripId}/expenses/export`) trả file nhị phân kèm `Content-Disposition: attachment` — header này không nằm trong `SKIP_RESPONSE_HEADERS` nên được forward nguyên vẹn, trình duyệt/app phía client vẫn nhận diện đúng là file tải về.
4. **Gọi downstream**: HTTP request thật tới `trip-service` tại `TRIP_SERVICE_BASE_URL`.
5. **Response**: forward nguyên trạng (JSON cho hầu hết endpoint, hoặc file `.xlsx` nhị phân cho export).
6. **Client hiển thị**: danh sách/chi tiết chuyến đi, chi tiêu, địa điểm, bảng công nợ đã tối giản, hoặc kích hoạt tải file Excel về máy.

#### B.3 — Proxy tới `finance-service`

1. **Client**: tab **Chi tiêu cá nhân** ở cả web-app (`src/pages/finance/`) lẫn mobile-app — quản lý thu/chi hằng ngày của riêng một người dùng, tách biệt hoàn toàn với chi tiêu chuyến đi (bounded context riêng, `docs/ARCHITECTURE.md` §16).
2. **Client gọi API**: mọi path khớp prefix `/api/v1/finance` (kiểm tra **sau** `/api/v1/trips`, **trước** nhánh catch-all user-service, trong `RouteConfig.resolveTargetBaseUrl`) — ví dụ CRUD chi tiêu cá nhân, `GET /api/v1/finance/summary` (web-app dùng trực tiếp), hoặc `POST /api/v1/finance/sync` (mobile-app dùng để đồng bộ offline-first, đẩy thay đổi cục bộ + kéo delta từ server).
3. **Gateway xử lý**: giống hệt thuật toán B.1, `targetBaseUrl` = `financeServiceBaseUrl` (`http://localhost:8283` mặc định).
4. **Gọi downstream**: HTTP request thật tới `finance-service` tại `FINANCE_SERVICE_BASE_URL`. Lưu ý: `finance-service` không gọi ngược sang service nào khác và không dùng Redis (`docs/ARCHITECTURE.md` §4.2/§66) — Gateway chỉ đơn thuần là 1 hop trung chuyển, không có tương tác đặc biệt nào khác với luồng B.1/B.2.
5. **Response**: forward nguyên trạng.
6. **Client hiển thị**: web-app hiển thị trực tiếp danh sách/summary từ response; mobile-app ghi kết quả sync vào SQLite cục bộ rồi UI đọc lại từ SQLite (không đọc thẳng response mạng — xem `docs/ARCHITECTURE.md` §16 để biết chi tiết cơ chế offline-first, không thuộc phạm vi Gateway).

#### B.4 — Route không khớp downstream nào (404)

1. **Client**: gọi nhầm path (typo), hoặc dùng version API cũ/không tồn tại.
2. **Client gọi API**: bất kỳ path nào **không** bắt đầu bằng `/api/v1/` nhưng vẫn lọt qua (thực ra hiếm xảy ra vì `shouldNotFilter` đã loại các path ngoài `/api/v1/**` khỏi filter này — trường hợp thực tế xảy ra là path dạng `/api/v2/...` hoặc thiếu segment).
3. **Gateway xử lý**: `RouteConfig.resolveTargetBaseUrl(path)` trả `null` (không khớp bất kỳ prefix nào) → `ProxyForwardingFilter` gọi `GlobalExceptionHandler.writeError(response, 404, "Không tìm thấy route cho " + path)` → dừng, không gọi downstream nào.
4. **Gọi downstream**: không có.
5. **Response**: `404 Not Found`, body `ErrorResponse`.
6. **Client hiển thị**: thông báo lỗi chung ("Không tìm thấy") — trường hợp này thường là bug ở phía client (gọi sai URL) nên hiếm khi cố ý xử lý riêng ở UI.

#### B.5 — Downstream service không phản hồi (502)

1. **Client**: gọi bình thường một route hợp lệ, nhưng service đích (`user-service`/`trip-service`/`finance-service`) đang tắt, crash, hoặc mạng bị timeout.
2. **Client gọi API**: bất kỳ route protected/public nào đã tới được `ProxyForwardingFilter`.
3. **Gateway xử lý**: `proxyRestClient` ném `ResourceAccessException` (connection refused, hoặc vượt quá `connectTimeoutMs`/`readTimeoutMs` cấu hình ở `ProxyProperties`) → `catch (ResourceAccessException e)` → log cảnh báo `"... -> 502 (downstream ... unreachable: ...)"` → `GlobalExceptionHandler.writeError(response, 502, "Không thể kết nối tới service đích")`.
4. **Gọi downstream**: có gọi nhưng thất bại ở tầng transport (không nhận được response).
5. **Response**: `502 Bad Gateway`, body `ErrorResponse` — **không** lộ chi tiết lỗi kỹ thuật (connection refused, stack trace...) ra ngoài, chỉ log phía server.
6. **Client hiển thị**: thông báo lỗi chung dạng "Không thể kết nối máy chủ, thử lại sau" (tùy UI từng client tự diễn giải mã 502).

### C. Luồng CORS preflight (`CorsConfig`)

1. **Client**: trình duyệt (web-app) tự động gửi request `OPTIONS` trước một request "không đơn giản" (có header tùy chỉnh như `Authorization`, hoặc method không phải GET/HEAD/POST-form) — không phải do code người dùng chủ động gọi, mà do cơ chế CORS chuẩn của browser.
2. **Client gọi API**: `OPTIONS <bất kỳ path nào>` kèm header `Origin`, `Access-Control-Request-Method`, `Access-Control-Request-Headers` — **không** kèm `Authorization`.
3. **Gateway xử lý**: `CorsFilter` (order 0, đăng ký bởi `CorsConfig.corsFilter`) chạy **trước** `JwtAuthGlobalFilter`, tự trả lời preflight dựa trên `CorsProperties.allowedOrigins` (allowlist origin cụ thể, không dùng wildcard) + `Access-Control-Allow-Credentials: true` (bắt buộc để cookie refresh-token gửi/nhận được cross-origin — xem luồng D). Preflight **không** bao giờ chạm tới `JwtAuthGlobalFilter` hay `ProxyForwardingFilter`.
4. **Gọi downstream**: không có — preflight luôn được Gateway tự trả lời, không forward.
5. **Response**: `200` (hoặc lỗi CORS nếu `Origin` không nằm trong allowlist) kèm các header `Access-Control-Allow-*`.
6. **Client hiển thị**: không hiển thị gì trực tiếp — nếu preflight thành công, browser mới cho phép request thật (ví dụ `GET /api/v1/users/me`) tiếp tục gửi đi, tiếp nối vào luồng A/B ở trên; nếu thất bại, browser chặn hẳn request thật và ném lỗi CORS ở console, UI thường hiển thị lỗi mạng chung chung.

### D. Luồng xử lý cookie refresh-token

Refresh token của **web-app** được `user-service` quản lý qua cookie `HttpOnly; Secure; SameSite=None; Path=/api/v1/auth` (đổi từ `localStorage` — vá lỗ hổng XSS, `docs/ARCHITECTURE.md` §14). Gateway **không tự sinh, không đọc, không kiểm tra** cookie này — vai trò của Gateway thuần túy là "trong suốt" với cookie: bật đúng cấu hình CORS để browser chịu gửi/nhận cookie cross-origin, và forward header `Cookie`/`Set-Cookie` nguyên vẹn hai chiều. (Mobile-app không dùng cookie — refresh token lưu ở `expo-secure-store` và gửi qua JSON body, không đi qua luồng cookie này.)

#### D.1 — Đăng nhập/Đăng ký: user-service set cookie, Gateway forward nguyên vẹn

1. **Client**: người dùng nhập số điện thoại + mật khẩu ở màn hình **Đăng nhập** (hoặc **Đăng ký**), bấm submit. `axiosClient` ở web-app gọi với `withCredentials: true` (bắt buộc để browser chấp nhận `Set-Cookie` cross-origin).
2. **Client gọi API**: `POST /api/v1/auth/login` (hoặc `/register`).
3. **Gateway xử lý**: theo luồng A.3 (public route, bypass JWT) → B.1 (`ProxyForwardingFilter` forward tới `user-service`). Điểm mấu chốt: `copyResponseHeaders` **không** loại bỏ `Set-Cookie` khỏi `SKIP_RESPONSE_HEADERS`, nên header này được copy nguyên vẹn từ response `user-service` sang response trả về client.
4. **Gọi downstream**: `user-service` tạo access token + refresh token, lưu refresh token ở Redis (revocable), trả `Set-Cookie: refreshToken=...; HttpOnly; Secure; SameSite=None; Path=/api/v1/auth` + body JSON chứa `accessToken`.
5. **Response**: Gateway trả nguyên `Set-Cookie` + body `{ accessToken, refreshToken }` (refreshToken trong body vẫn được giữ để tương thích mobile-app, dù web-app sẽ ưu tiên đọc từ cookie).
6. **Client hiển thị**: browser tự lưu cookie `HttpOnly` (JS phía client **không** đọc được `document.cookie` chứa refreshToken — đã verify thật, xem `docs/ARCHITECTURE.md` §14); web-app điều hướng vào màn hình chính, access token lưu ở bộ nhớ (không lưu refresh token thủ công).

#### D.2 — Silent refresh: Client gửi cookie lên, không cần biết giá trị token

1. **Client**: access token hết hạn (hoặc web-app vừa reload trang, cần khôi phục phiên đăng nhập mà không có access token nào ở client-side) — interceptor axios tự động gọi refresh, dùng chung 1 Promise in-flight để tránh gọi trùng (refresh token dùng 1 lần, gọi trùng sẽ khiến lần gọi thứ 2 thất bại — `docs/ARCHITECTURE.md` dòng 119).
2. **Client gọi API**: `POST /api/v1/auth/refresh` — web-app gọi **không kèm body** (browser tự đính kèm cookie `Cookie: refreshToken=...` vì cùng `Path=/api/v1/auth` và `withCredentials: true`); mobile-app gọi **kèm body JSON** `{ refreshToken }` lấy từ `expo-secure-store`.
3. **Gateway xử lý**: luồng A.3 (public) → B.1. Đây chính là request đã gây ra bug thật mô tả ở mục "Bug đã fix" bên dưới — request từ web-app **không có body** (`content-length: 0`), nên `ProxyForwardingFilter` phải cố tình **không** gắn `Content-Type` khi `requestBody.length == 0` (xem Javadoc `ProxyClientConfig.proxyRestClient`), nếu không downstream sẽ từ chối request với lỗi 500 giả (Content-Type sai do `HttpURLConnection` tự gắn ngầm). Header `Cookie` được `copyRequestHeaders` forward nguyên vẹn sang `user-service`.
4. **Gọi downstream**: `user-service` đọc token ưu tiên từ cookie, fallback JSON body nếu không có cookie → kiểm tra Redis còn hợp lệ không → nếu hợp lệ: rotate (revoke token cũ, phát token mới), set lại `Set-Cookie` mới; nếu không hợp lệ (đã dùng, đã revoke, hết hạn): trả `401`.
5. **Response**: Gateway forward nguyên `Set-Cookie` mới (nếu thành công) hoặc `401` (nếu thất bại) về client.
6. **Client hiển thị**: thành công → access token mới lưu lại ở bộ nhớ, request gốc (đã 401 trước đó) được retry, người dùng **không nhận ra** có refresh xảy ra; thất bại → interceptor tự đăng xuất, điều hướng về màn hình **Đăng nhập**.

#### D.3 — Đăng xuất: user-service revoke + xóa cookie

1. **Client**: người dùng bấm **Đăng xuất** ở màn hình Hồ sơ/Cài đặt.
2. **Client gọi API**: `POST /api/v1/auth/logout`.
3. **Gateway xử lý**: luồng A.3 (public, path khớp `/api/v1/auth/`) → B.1.
4. **Gọi downstream**: `user-service` revoke refresh token trong Redis, trả `Set-Cookie` với `Max-Age=0` để xóa cookie phía browser.
5. **Response**: Gateway forward nguyên `Set-Cookie` xóa cookie + status thành công về client.
6. **Client hiển thị**: xóa access token khỏi bộ nhớ, điều hướng về màn hình **Đăng nhập**; nếu refresh token cũ bị dùng lại sau đó (ví dụ tab khác chưa kịp cập nhật) sẽ nhận `401` do đã bị revoke.

---

## Kiểm tra

```bash
curl http://localhost:8280/actuator/health
curl -X POST http://localhost:8280/api/v1/auth/login -H "Content-Type: application/json" -d '{"phoneNumber":"...","password":"..."}'
curl http://localhost:8280/api/v1/users/me -H "Authorization: Bearer <token>"
curl http://localhost:8280/api/v1/finance/summary -H "Authorization: Bearer <token>"
```

## Trạng thái hiện tại

- [x] **JWT chuyển sang RS256** (2026-08-23, vá lỗ hổng): Gateway giờ chỉ giữ public key để verify token, không còn giữ secret đối xứng dùng chung với 2 service kia. Xem `docs/ARCHITECTURE.md` §15.
- [x] **`Access-Control-Allow-Credentials: true`** (2026-08-23, đi kèm vá refresh token cookie ở user-service): bắt buộc để browser gửi/nhận cookie `httpOnly` chứa refresh token — không tương thích với CORS wildcard origin, nhưng Gateway vốn đã dùng allowlist origin cụ thể nên không ảnh hưởng. Xem `docs/ARCHITECTURE.md` §15.
- [x] **Truyền `X-Forwarded-For` đáng tin cậy xuống downstream** (2026-08-23, vá lỗ hổng): `ProxyForwardingFilter` tự resolve IP client thật (ưu tiên `Cf-Connecting-Ip` từ Cloudflare Edge → `X-Forwarded-For` sẵn có → `remoteAddr`) và ghi đè header trước khi forward — trước đây `user-service` chỉ thấy IP loopback của Gateway, khiến rate limit theo IP vô nghĩa. Xem `docs/ARCHITECTURE.md` §14.
- [x] **Định tuyến sang `finance-service`** (bổ sung cùng đợt `finance-service` ra đời, `docs/ARCHITECTURE.md` §16): `RouteConfig` thêm prefix `/api/v1/finance/**`, kiểm tra trước nhánh catch-all user-service.
- [x] Khung project + reverse-proxy hoàn chỉnh (routing, JWT gatekeeping, CORS, xử lý lỗi downstream đồng nhất).
- [x] Unit test (14 test): `RouteConfigTest` (định tuyến đúng prefix, gồm cả finance-service), `JwtAuthGlobalFilterTest` (token hợp lệ/hết hạn-sai chữ ký/thiếu token/route public), `ProxyForwardingFilterTest` (thuật toán resolve client IP).
- [x] Verify thực tế: chạy cả 3 service cùng lúc, test qua Gateway toàn bộ luồng — register (public) → login → xem profile (protected, forward user-service) → tạo chuyến đi (protected, forward trip-service) → admin reset-password (bypass JWT, user-service tự chặn bằng `X-Admin-Key`) → route không tồn tại (404) → token thiếu/sai (401 ngay tại Gateway, không tới service đích).
- [x] **Rà soát code + tài liệu hóa toàn bộ (2026-09-08)**: audit theo chuẩn Clean Code/SOLID/chống memory leak (không tìm thấy leak — không có thread/scheduler/listener nào cần cleanup, mọi bean đều là singleton immutable, thread-safe) + bổ sung Javadoc đầy đủ mọi class/field/method. Sửa 2 vấn đề cụ thể tìm thấy trong lúc audit:
  - `ProxyClientConfig` hardcode timeout kết nối/đọc (3s/10s) thay vì đọc từ config, không nhất quán với toàn bộ phần còn lại của Gateway (mọi giá trị môi trường-hóa khác đều qua `@ConfigurationProperties`) — tách ra `ProxyProperties` (`proxy.connect-timeout-ms`/`proxy.read-timeout-ms`, env `PROXY_CONNECT_TIMEOUT_MS`/`PROXY_READ_TIMEOUT_MS`, giữ nguyên default 3000/10000 nên hành vi không đổi).
  - `RouteConfigTest` bị lỗi biên dịch từ trước (constructor 2 tham số trong khi `RouteConfig` đã có 3 field từ khi thêm `financeServiceBaseUrl`) khiến `mvn test` fail toàn bộ — cập nhật lại constructor 3 tham số + thêm test case cho prefix `/api/v1/finance`.

### Bug thật phát hiện qua verify thực tế (không lộ khi compile/unit test)

- **`ProxyForwardingFilter` cướp luôn `/actuator/health` của chính Gateway**: ban đầu filter chạy trên MỌI request, kể cả path không thuộc `/api/v1/**`, khiến `/actuator/health` bị coi là "route không tìm thấy" (404) thay vì được Spring Boot tự xử lý. Fix bằng `shouldNotFilter()` chỉ can thiệp path bắt đầu bằng `/api/v1/`.
- **`GlobalExceptionHandler` ở user-service/trip-service nuốt exception không log**: khiến một lỗi 500 hoàn toàn không để lại dấu vết gì trong log, không thể debug được nguyên nhân gốc. Đã thêm `log.error("Unhandled exception", ex)` vào handler catch-all `Exception.class` ở cả 2 service — nhờ vậy mới phát hiện ra 2 bug tiếp theo:
  - **Redis bị dừng ngoài ý muốn** (không phải do Gateway) khiến mọi API cần Redis (issue refresh token khi register/login) trả 500. Chỉ cần khởi động lại `redis-server.exe`.
  - **`NoResourceFoundException` (Spring ném khi path không khớp handler nào) bị handler catch-all bắt nhầm thành 500** thay vì 404 đúng nghĩa — lỗi này tồn tại ở cả user-service và trip-service từ trước, chỉ lộ ra khi test path không tồn tại qua Gateway. Đã thêm handler riêng cho `NoResourceFoundException` → 404 ở cả 2 service.
- **`ProxyForwardingFilter` gắn nhầm `Content-Type` cho request không có body** (phát hiện 2026-08-23 khi verify endpoint `/auth/refresh` kiểu cookie-only, không gửi body — xem luồng D.2 ở trên): `RestClient` dùng `SimpleClientHttpRequestFactory` (`HttpURLConnection`) tự gắn `Content-Type: application/x-www-form-urlencoded` cho MỌI POST có `doOutput=true`, kể cả khi 0 byte được ghi — khiến downstream nhận header content-type giả và từ chối thẳng với `HttpMediaTypeNotSupportedException` (500). Đổi sang `JdkClientHttpRequestFactory` (`java.net.http.HttpClient`) để loại bỏ hành vi ngầm này. Ảnh hưởng mọi request không có body đi qua Gateway, không riêng `/refresh`. Xem `docs/ARCHITECTURE.md` §15.

**Bài học tiếp tục xác nhận qua gateway-service:** hầu hết bug thật đều chỉ lộ ra khi 3 service chạy thật cùng lúc và gọi API thật — không có bug nào trong số này bị compile hay unit test (mock) bắt được. (Ngoại lệ: `RouteConfigTest` bị lỗi biên dịch lại là trường hợp ngược — một bug mà lẽ ra unit test đã bắt được ngay, nếu `mvn test` được chạy lại sau khi thêm `finance-service`.)
