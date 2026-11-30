# Kiến trúc & Luồng hoạt động — travel-manager

Tài liệu này mô tả **cách hệ thống thực sự vận hành** (tổng hợp từ code thật, không phải spec lý thuyết). Xem `docs/CLAUDE.md` cho bối cảnh/yêu cầu nghiệp vụ gốc, `docs/API.md` cho chi tiết từng endpoint, `docs/DEPLOYMENT.md` cho hướng dẫn deploy thủ công.

## 1. Tổng quan

travel-manager là app quản lý chuyến đi nhóm + chia sẻ chi tiêu (kiểu Splitwise thu gọn) cho gia đình/bạn bè, quy mô <50 người dùng, kèm phần **quản lý chi tiêu cá nhân** tách riêng (§16). Gồm 6 repo độc lập:

| Repo | Vai trò | Port (local) |
|---|---|---|
| `gateway-service` | Điểm vào duy nhất cho mọi client — routing + xác thực JWT tập trung + CORS | `8280` |
| `user-service` | Đăng ký/đăng nhập, quên/đổi mật khẩu, hồ sơ, bạn bè, phát hành JWT | `8281` |
| `trip-service` | Chuyến đi, thành viên, chi tiêu, địa điểm, ghi chú, công nợ, xuất Excel | `8282` |
| `finance-service` | Chi tiêu cá nhân (thu/chi, danh mục, thống kê) + đồng bộ offline — §16 | `8283` |
| `web-app` | Frontend web/wap (React + Vite + antd), deploy lên Vercel | — |
| `mobile-app` | App Android (Expo/React Native), build APK cài trực tiếp | — |

## 2. Sơ đồ kiến trúc tổng thể

```mermaid
flowchart TB
    subgraph Clients["Client"]
        Web["web-app<br/>(React, deploy Vercel)"]
        Mobile["mobile-app<br/>(Expo/RN, APK Android)"]
    end

    subgraph Internet["Truy cập từ xa"]
        CFTunnel["Cloudflare Tunnel<br/>(quick tunnel, URL đổi mỗi lần restart)"]
    end

    subgraph Backend["Backend — chạy trên PC cá nhân"]
        Gateway["gateway-service : 8280<br/>(routing + JWT gatekeeper + CORS)"]
        UserSvc["user-service : 8281<br/>(auth, hồ sơ, bạn bè)"]
        TripSvc["trip-service : 8282<br/>(chuyến đi, chi tiêu, công nợ)"]
        FinSvc["finance-service : 8283<br/>(chi tiêu cá nhân, đồng bộ offline)"]
        Postgres[("PostgreSQL : 5433<br/>schema: user_service, trip_service, finance_service")]
        Redis[("Redis riêng : 6380<br/>refresh token, password-reset TTL, cache")]
    end

    subgraph External["Dịch vụ ngoài"]
        Telegram["Telegram Bot API<br/>(báo admin khi quên mật khẩu)"]
    end

    Web -- "HTTPS qua tunnel<br/>(khi test/dùng từ xa)" --> CFTunnel
    Web -. "localhost:8280<br/>(dev local)" .-> Gateway
    Mobile -- "HTTP qua LAN IP<br/>(cùng WiFi với PC)" --> Gateway
    CFTunnel --> Gateway

    Gateway -- "REST nội bộ" --> UserSvc
    Gateway -- "REST nội bộ" --> TripSvc
    Gateway -- "REST nội bộ" --> FinSvc
    TripSvc -- "REST nội bộ<br/>(validate bạn bè, lấy displayName)" --> UserSvc

    UserSvc --> Postgres
    TripSvc --> Postgres
    FinSvc --> Postgres
    UserSvc --> Redis
    TripSvc --> Redis
    UserSvc -- "sendMessage" --> Telegram
```

**Điểm quan trọng:**
- Client **không bao giờ** gọi thẳng `user-service`/`trip-service` — luôn qua `gateway-service`.
- `trip-service` gọi **thẳng** `user-service` (không qua Gateway) khi cần validate bạn bè hoặc lấy `displayName` — đây là giao tiếp nội bộ service-to-service, có cache Redis 10 phút phía `trip-service` để giảm tải.
- 1 PostgreSQL instance, 3 schema riêng (`user_service`, `trip_service`, `finance_service`) — không service nào query chéo schema, mọi liên kết chéo đi qua REST.
- `finance-service` không dùng Redis và không gọi service nào khác: nó chỉ cần DB của chính mình + public key để verify JWT.
- Redis dùng chung 1 instance nhưng cho nhiều mục đích khác nhau tùy service: refresh token (revocable, rotation), TTL của `PasswordResetRequest`, cache `displayName`/`avatarUrl` tra cứu từ `user-service`.

## 3. Kiến trúc triển khai thực tế hiện tại

```mermaid
flowchart LR
    Phone["Điện thoại<br/>(cùng WiFi)"] -- "http://LAN_IP:8280" --> PC
    Browser["Trình duyệt<br/>(bất kỳ đâu)"] -- HTTPS --> Vercel["Vercel<br/>web-app (static)"]
    Vercel -- "VITE_GATEWAY_BASE_URL<br/>(URL tunnel, nhúng lúc build)" --> CF["Cloudflare<br/>quick tunnel"]
    CF -- "http://localhost:8280" --> PC["PC cá nhân<br/>(gateway/user/trip-service + Postgres + Redis)"]

    style PC fill:#333,color:#fff
```

Đánh đổi đã chọn (xem `web-app/README.md` phần "Deploy"): frontend host trên Vercel (free, luôn online), backend **vẫn chạy local** trên PC cá nhân — không deploy backend lên cloud. Vì vậy app chỉ hoạt động khi PC đang bật + 3 service + tunnel đang chạy. `VITE_GATEWAY_BASE_URL`/`EXPO_PUBLIC_GATEWAY_BASE_URL` bị nhúng cứng lúc build (Vite/Metro inline env), nên đổi URL tunnel bắt buộc phải build lại + deploy lại web-app (mobile-app dùng LAN IP trực tiếp, không qua tunnel, nên không bị ảnh hưởng).

## 4. Luồng xác thực (Auth) & vòng đời JWT

```mermaid
sequenceDiagram
    participant C as Client (web/mobile)
    participant GW as gateway-service
    participant US as user-service
    participant R as Redis

    C->>GW: POST /api/v1/auth/login {phoneNumber, password}
    GW->>US: forward (route public, không cần JWT)
    US->>US: kiểm tra BCrypt password
    US->>R: lưu refresh token (rotation, revocable)
    US-->>GW: 200 {accessToken, refreshToken}
    GW-->>C: 200 {accessToken, refreshToken}
    Note over C: accessToken lưu memory-only<br/>refreshToken lưu localStorage (web)<br/>hoặc expo-secure-store (mobile)

    C->>GW: GET /api/v1/trips (Authorization: Bearer accessToken)
    GW->>GW: JwtAuthGlobalFilter verify chữ ký + hạn token
    alt Token hợp lệ
        GW->>US: forward kèm header Authorization gốc
        US-->>GW: 200 ...
        GW-->>C: 200 ...
    else Token hết hạn/không hợp lệ
        GW-->>C: 401
        Note over C: Interceptor axios tự gọi /auth/refresh<br/>(dùng chung 1 promise in-flight, tránh race<br/>vì refresh token dùng 1 lần)
        C->>GW: POST /api/v1/auth/refresh {refreshToken}
        GW->>US: forward
        US->>R: kiểm tra refresh token còn hợp lệ
        US->>R: revoke token cũ, lưu token mới (rotation)
        US-->>GW: 200 {accessToken mới, refreshToken mới}
        GW-->>C: 200 ...
        C->>GW: Retry request gốc với accessToken mới
    end
```

**Bài học rút ra trong quá trình xây dựng (đã fix chủ động ở cả web-app và mobile-app sau khi phát hiện bug thật ở web-app):** mọi nơi trong app cần refresh token đều phải dùng chung **1 hàm `refreshTokens()`** duy nhất (dedupe qua 1 Promise in-flight) — nếu có 2 nơi độc lập cùng gọi `/auth/refresh` (ví dụ: interceptor 401 và bootstrap silent-refresh lúc mở app) với cùng 1 refresh token cũ, do backend rotate token dùng-một-lần, lệnh gọi thứ 2 sẽ luôn thất bại 401 → user bị đăng xuất oan.

### 4.1 Thông báo Telegram khi có tài khoản mới đăng ký (bổ sung 2026-08-23)

`AuthService.register()` gọi `TelegramNotifierService.notifyNewRegistration(phoneNumber, displayName)` ngay sau khi lưu user mới thành công (best-effort, giống cách xử lý ở luồng quên mật khẩu §5 và cảnh báo sai `X-Admin-Key` §15 — lỗi gửi Telegram chỉ log, không làm fail request đăng ký).

`TelegramNotifierService`'s `RestClient` giờ có **timeout tường minh** (connect 5s, read 5s) — phát hiện qua verify thật: lần gọi Telegram đầu tiên sau khi service khởi động có thể mất hơn 10s (cold TLS handshake tới `api.telegram.org`), vượt quá timeout mặc định 10s của `ProxyForwardingFilter` ở Gateway, khiến client nhận `502` dù request đăng ký đã xử lý xong ở `user-service` (user vẫn được tạo trong DB). Thêm timeout ngắn để một lần gọi Telegram chậm/treo không bao giờ làm treo cả request `/register` (hoặc `/forgot-password`, dùng chung `RestClient` này).

## 5. Luồng quên mật khẩu (không dùng SMS/email OTP)

```mermaid
sequenceDiagram
    participant U as User (quên mật khẩu)
    participant GW as gateway-service
    participant US as user-service
    participant R as Redis
    participant TG as Telegram Bot API
    participant Admin as Admin (Telegram)

    U->>GW: POST /api/v1/auth/forgot-password {phoneNumber}
    GW->>US: forward (route public)
    US->>R: tạo PasswordResetRequest (TTL 24h)
    US->>TG: POST /bot{token}/sendMessage {chat_id, text, reply_markup: nút "🔁 Cấp lại mật khẩu"}
    TG-->>Admin: Tin nhắn thật "🔑 Yêu cầu quên mật khẩu..." kèm nút bấm
    US-->>GW: 202 Accepted (không lộ có tồn tại SĐT hay không)
    GW-->>U: 202

    Note over Admin: Admin chủ động liên hệ user ngoài luồng app (gọi điện, nhắn tin...)

    alt Admin bấm nút "Cấp lại mật khẩu" trong Telegram (2026-08-23)
        Admin->>TG: bấm nút (callback_query, data = requestId)
        US->>TG: (poll nền, đang chờ sẵn) GET /bot{token}/getUpdates
        TG-->>US: callback_query {from.id, message.chat.id, message.message_id, data}
        US->>US: kiểm tra from.id == TELEGRAM_ADMIN_CHAT_ID (chặn nếu không khớp)
        US->>US: sinh mật khẩu mới random, băm BCrypt (dùng chung PasswordResetService.resetPassword)
        US->>R: revoke toàn bộ refresh token cũ của user, xoá PasswordResetRequest (chặn bấm lại)
        US->>TG: POST /bot{token}/editMessageText {mật khẩu mới} + answerCallbackQuery
        TG-->>Admin: Tin nhắn sửa thành "✅ Đã cấp lại mật khẩu..." kèm mật khẩu mới
    else Admin gọi API admin thủ công (cách cũ, vẫn hoạt động song song)
        Admin->>US: POST /api/v1/admin/reset-password<br/>Header X-Admin-Key {phoneNumber hoặc requestId}
        Note over GW: Gateway KHÔNG áp JWT filter cho /api/v1/admin/**<br/>chỉ forward nguyên trạng — user-service tự gác cổng bằng X-Admin-Key
        US->>US: sinh mật khẩu mới random, băm BCrypt
        US->>R: revoke toàn bộ refresh token cũ của user
        US-->>Admin: 200 {phoneNumber, newPassword} (plain-text, chỉ admin thấy)
    end
    Note over Admin: Admin tự báo mật khẩu mới cho user (ngoài luồng app)
```

**Nút "Cấp lại mật khẩu" trong Telegram (bổ sung 2026-08-23):** `TelegramUpdatePoller` long-poll `getUpdates` liên tục trong 1 thread nền riêng (không dùng webhook) — cố ý, vì backend không phải lúc nào cũng chạy (xem `docs/DEPLOYMENT.md`) và webhook nghĩa là phải mở 1 endpoint public mới có thể kích hoạt reset mật khẩu, ngoài phạm vi JWT/X-Admin-Key hiện có; polling thì không cần mở endpoint nào cả. Khi có callback: kiểm tra `from.id` của người bấm khớp đúng `TELEGRAM_ADMIN_CHAT_ID` đã cấu hình (chặn nếu không khớp — phòng trường hợp token/chat bị lộ hoặc bot bị thêm vào nơi khác), rồi tái sử dụng nguyên `PasswordResetService.resetPassword()` — cùng logic, cùng validation với endpoint API admin thủ công. Bấm nút 2 lần hoặc bấm sau khi request đã bị xử lý qua API khác đều an toàn: `resetPassword()` xoá key Redis sau khi dùng, lần gọi thứ 2 sẽ ném `UserNotFoundException` và chỉ hiện popup báo lỗi, không reset lần nữa.

## 6. Luồng tạo chuyến đi + thêm thành viên (minh họa giao tiếp cross-service)

```mermaid
sequenceDiagram
    participant C as Client
    participant GW as gateway-service
    participant TS as trip-service
    participant US as user-service
    participant R as Redis

    C->>GW: POST /api/v1/trips {name, startDate, endDate, defaultCurrency}
    GW->>TS: forward
    TS->>TS: tạo Trip, tự thêm người tạo làm TripMember đầu tiên
    TS-->>GW: 201 TripResponse
    GW-->>C: 201

    C->>GW: POST /api/v1/trips/{tripId}/members {friendUserId}
    GW->>TS: forward (kèm Bearer token gốc)
    TS->>US: GET /api/v1/friends (gọi THẲNG, không qua Gateway,<br/>forward JWT của người gọi)
    alt user-service đã cache displayName/friendship gần đây
        Note over TS,R: Trip-service tự cache kết quả tra cứu user<br/>10 phút trong Redis, không phải cache của user-service
    end
    US-->>TS: 200 [FriendResponse...]
    alt friendUserId có trong danh sách bạn bè
        TS->>TS: tạo TripMember
        TS-->>GW: 201 TripMemberResponse
    else không phải bạn bè
        TS-->>GW: 400 "không phải bạn bè"
    end
    GW-->>C: response
```

## 7. Luồng tạo khoản chi (category tự động, chia tiền, gắn địa điểm)

```mermaid
flowchart TD
    Start(["POST /trips/{tripId}/expenses"]) --> CheckMember{Người gọi có phải<br/>thành viên chuyến đi?}
    CheckMember -- Không --> Err404["404 (không lộ tồn tại)"]
    CheckMember -- Có --> CheckCategory{category có<br/>được truyền?}
    CheckCategory -- Không --> Suggest["ExpenseCategorySuggestionService<br/>match từ khóa trong title<br/>(category-keywords.yml)<br/>không khớp → KHAC"]
    CheckCategory -- Có --> UseGiven["Dùng category đã truyền"]
    Suggest --> CheckSplit
    UseGiven --> CheckSplit{splits[] có<br/>được truyền?}
    CheckSplit -- Có --> CustomSplit["Chia tùy chỉnh<br/>validate tổng splits == amount<br/>(400 nếu lệch)"]
    CheckSplit -- Không --> EqualSplit["Chia đều cho participantUserIds<br/>(hoặc toàn bộ thành viên nếu rỗng)<br/>làm tròn xuống 2 chữ số + phân bổ<br/>cent lẻ cho người đầu (theo userId)<br/>để tổng luôn khớp chính xác amount"]
    CustomSplit --> CheckPlace
    EqualSplit --> CheckPlace{placeId hay<br/>newPlace?}
    CheckPlace -- placeId --> LinkExisting["Validate địa điểm thuộc<br/>đúng chuyến đi, liên kết"]
    CheckPlace -- newPlace --> CreateNew["Tạo Place mới<br/>createdFrom=EXPENSE"]
    CheckPlace -- Không có --> NoPlace["placeId = null"]
    LinkExisting --> Save
    CreateNew --> Save
    NoPlace --> Save["Lưu Expense + ExpenseSplit[]"]
    Save --> End(["201 ExpenseResponse"])
```

## 8. Luồng tính công nợ (Settlement — debt simplification)

```mermaid
flowchart TD
    Start(["GET /trips/{tripId}/settlement"]) --> Balances["Tính net balance từng thành viên:<br/>+amount cho người trả (paidBy)<br/>-amount cho từng người trong splits<br/>quy đổi tất cả về defaultCurrency<br/>của chuyến đi (CurrencyExchangeService)"]
    Balances --> Residual["Cộng dồn sai số làm tròn (nếu có)<br/>vào balance có |giá trị| lớn nhất<br/>để tổng luôn = 0 tuyệt đối"]
    Residual --> Netting["Thuật toán netting tham lam:<br/>lặp lại — ghép chủ nợ lớn nhất<br/>với con nợ lớn nhất, tạo 1 giao dịch<br/>settle phần nhỏ hơn giữa 2 bên,<br/>lặp tới khi hết"]
    Netting --> Names["Resolve displayName qua<br/>UserServiceClient (cache Redis)"]
    Names --> End(["200 SettlementResponse<br/>{currency, transactions[]}<br/>— số giao dịch tối giản nhất<br/>để tất toán công nợ nhóm"])
```

**Xác nhận đã trả (bổ sung 2026-09-08)**: `POST /trips/{tripId}/settlement/payments` (body `{fromUserId?}`) ghi 1 dòng vào bảng `settlement_payment`, với `toUserId` luôn lấy từ JWT của người gọi (không nhận từ client — đây chính là cơ chế "chỉ chủ nợ mới xác nhận được", không cần tầng phân quyền riêng). Bỏ trống `fromUserId` → xác nhận toàn bộ khoản đang nợ người gọi trong chuyến đi.

Điểm thiết kế quan trọng: bước "Netting" ở trên sinh ra cặp (from, to) **không ổn định** — đổi chi tiêu có thể đổi cách ghép cặp dù tổng nợ từng người không đổi, nên không thể gắn "đã trả" lên 1 dòng giao dịch đã tính. Payment đã xác nhận được cộng/trừ vào **bước "Tính net balance"** (net theo từng người, không theo cặp cụ thể) — tức là chạy lại đúng luồng trên nhưng balance ban đầu đã trừ phần đã trả, trước khi vào bước Netting. Nhờ vậy nợ mới phát sinh sau khi đã trả hết nợ cũ vẫn hiện đúng phần chênh lệch, không bị "che" bởi khoản đã xác nhận trước đó.

## 9. Luồng xuất Excel chi tiêu

```mermaid
sequenceDiagram
    participant C as Client
    participant GW as gateway-service
    participant TS as trip-service
    participant US as user-service

    C->>GW: GET /trips/{tripId}/expenses/export
    GW->>TS: forward
    TS->>TS: requireMembership(tripId, userId)
    TS->>TS: lấy toàn bộ Expense + ExpenseSplit + Place của chuyến đi
    TS->>US: resolve displayName cho từng userId liên quan (paidBy, split)
    TS->>TS: gọi lại SettlementService.settle() để lấy dữ liệu công nợ
    TS->>TS: build file .xlsx (Apache POI)<br/>Sheet 1 "Chi tiêu", Sheet 2 "Công nợ"
    TS-->>GW: 200 (Content-Type: .xlsx, Content-Disposition: attachment)
    GW-->>C: 200 file nhị phân
    Note over C: web-app: Blob + thẻ &lt;a download&gt;<br/>mobile-app: expo-file-system tải về cache,<br/>expo-sharing mở hộp thoại chia sẻ<br/>(RN không có "tải về" kiểu trình duyệt)
```

> **Xuất Google Sheet: đã cân nhắc rồi quyết định không làm** (2026-08-22) — ý tưởng ban đầu là nếu người dùng nhập link folder Google Drive thì xuất thẳng Google Sheet vào đó, cần tài khoản Google Cloud (service account) nên bị loại khỏi phạm vi. Xem `trip-service/CLAUDE.md` §7.2.

## 10. Luồng kết bạn qua số điện thoại

```mermaid
sequenceDiagram
    participant A as User A
    participant GW as gateway-service
    participant US as user-service
    participant B as User B

    A->>GW: GET /api/v1/users/search?phone=0900000002
    GW->>US: forward
    US-->>GW: 200 PublicUserResponse {id, displayName, avatarUrl}
    GW-->>A: 200
    Note over A: UI hiện tên tìm được, xác nhận trước khi gửi<br/>(không phải form nhập mù theo tên/SĐT lẫn lộn)

    A->>GW: POST /api/v1/friends/requests {phoneNumber}
    GW->>US: forward
    US-->>GW: 201 FriendResponse (status=PENDING)
    GW-->>A: 201

    B->>GW: GET /api/v1/friends/requests
    GW->>US: forward
    US-->>GW: 200 [...danh sách chờ...]
    B->>GW: PUT /api/v1/friends/requests/{id}/accept
    GW->>US: forward
    US-->>GW: 200 FriendResponse (status=ACCEPTED)
```

## 11. Ghi chú chuyến đi (Trip Notes)

Luồng đơn giản, không có cấu trúc/duyệt gì thêm — bất kỳ thành viên nào cũng thêm/xem/xóa được ghi chú của chuyến đi (link Google Photos, cảm nghĩ ngắn...), kể cả ghi chú không phải do mình tạo. Không có sequence diagram riêng vì chỉ là CRUD trực tiếp qua `trip-service` sau khi `requireMembership()` — xem `docs/API.md` §9.

## 12. Mô hình dữ liệu

Xem sơ đồ đầy đủ tại `docs/CLAUDE.md` §7 (schema PostgreSQL tham khảo cho cả 2 service) — không lặp lại ở đây để tránh 2 nguồn sự thật lệch nhau theo thời gian.

## 13. Nguyên tắc bảo mật/quyền truy cập đã áp dụng nhất quán

- Mọi lỗi "không có quyền/không tồn tại" đều trả **404**, không phải 403 — tránh lộ sự tồn tại của tài nguyên (chuyến đi, ghi chú...) cho người không phải thành viên.
- Route `/api/v1/admin/**` **không đi qua JWT filter** của Gateway — tự `user-service` gác cổng bằng header `X-Admin-Key`, tách biệt hoàn toàn khỏi luồng JWT thường.
- `trip-service` **tự verify JWT** ở tầng resource server dù Gateway đã lọc trước — không tin tưởng tuyệt đối Gateway, phòng trường hợp gọi nhầm/test trực tiếp vào service.
- Không phân quyền chi tiết trong phạm vi 1 chuyến đi (không có khái niệm "chủ sở hữu ghi chú/chi tiêu") — chủ đích đơn giản hóa cho app gia đình/bạn bè <50 người, độ tin cậy cao (xem `docs/CLAUDE.md` §1).

## 14. Các lỗ hổng đã vá (2026-08-23)

Phát hiện qua tự đánh giá bảo mật, đã vá và verify thật qua API thật (không chỉ unit test):

- **CSV/Formula Injection khi xuất Excel**: `ExpenseExportService` giờ escape mọi chuỗi do người dùng nhập (tên khoản chi, tên địa điểm, displayName) bắt đầu bằng `=`, `+`, `-`, `@` bằng cách thêm `'` phía trước — nếu không, mở file trong Excel/LibreOffice có thể tự chạy công thức độc hại (VD tên khoản chi `=cmd|'/c calc'!A1`). Verify: tạo khoản chi thật với title dạng công thức qua API thật, xuất Excel, kiểm tra trực tiếp trong `sharedStrings.xml` của file `.xlsx` xác nhận cell đã có `'` phía trước.
- **Không có rate limit ở các endpoint public**: thêm `RateLimitFilter` (Redis-backed, theo IP + path, fixed window) cho `/api/v1/auth/login` (10 lần/15 phút), `/register` (5 lần/giờ), `/forgot-password` (3 lần/giờ) — chặn brute-force mật khẩu và giảm khả năng khai thác hàng loạt lỗ hổng lộ số điện thoại đã đăng ký (mục dưới) mà không cần đổi UX của response 409. Verify: gọi `/auth/login` liên tục 11 lần qua Gateway thật, xác nhận 10 lần đầu qua (401 vì sai mật khẩu), lần 11 trả `429`.
- **Gateway giờ truyền `X-Forwarded-For` đáng tin cậy xuống downstream**: trước đây `user-service` sau Gateway chỉ thấy IP loopback của chính Gateway cho mọi request — rate limit theo IP sẽ vô nghĩa (mọi client bị tính chung 1 IP). `ProxyForwardingFilter` giờ tự resolve IP client thật (ưu tiên `Cf-Connecting-Ip` do Cloudflare Edge set khi qua Tunnel → `X-Forwarded-For` sẵn có → `remoteAddr`) và **ghi đè** header trước khi forward — không tin blind theo `X-Forwarded-For` do chính client gửi lên (tránh giả mạo IP để né rate limit).

## 15. Các lỗ hổng đã vá (2026-08-23, đợt 2)

- **JWT chuyển từ HS256 (secret đối xứng dùng chung) sang RS256 (khóa bất đối xứng)**: trước đây cả 3 service giữ chung 1 `JWT_SECRET` — lộ secret ở bất kỳ service nào (kể cả `trip-service`/`gateway-service`, vốn chỉ cần *verify* token chứ không cần *ký* token) đều cho phép giả mạo token của bất kỳ user nào. Giờ chỉ `user-service` giữ private key (PKCS8 DER, base64 1 dòng, ký `RS256`); `trip-service` và `gateway-service` chỉ giữ public key (X509 DER) để verify — lộ 1 trong 2 service ít giá trị hơn không còn cho phép giả mạo token. Khóa sinh bằng `openssl genpkey`; **lưu ý khi tự sinh khóa mới**: dùng đúng `openssl pkcs8 -topk8 -nocrypt -in private.pem -outform DER | base64 -w0` để lấy PKCS8 DER chuẩn — `openssl pkey -in private.pem -outform DER` (dùng ban đầu) có thể xuất ra cấu trúc PKCS1 trần (thiếu `AlgorithmIdentifier`) mà chính OpenSSL đọc lại được (lenient) nhưng `java.security.KeyFactory`/`PKCS8EncodedKeySpec` và Node `crypto.createPrivateKey({type:'pkcs8'})` từ chối thẳng (`algid parse error, not a sequence` / `wrong tag`) — đã tốn nhiều thời gian debug vì lỗi này. Verify: đăng nhập thật qua Gateway, xác nhận token có `"alg":"RS256"`, gọi thành công endpoint bảo vệ ở cả `user-service` lẫn `trip-service` (chứng minh `trip-service` verify đúng bằng public key).
- **`X-Admin-Key` giờ so sánh constant-time + báo động khi sai**: trước đây so khớp bằng `String.equals()` (có thể lộ thông tin qua timing attack) và sai key không để lại dấu vết nào. `AdminKeyAuthFilter` giờ dùng `MessageDigest.isEqual()` để so sánh, và khi sai key sẽ gọi `TelegramNotifierService.notifyAdminKeyMismatch()` gửi cảnh báo tức thời (kèm IP, endpoint, thời điểm) tới Telegram admin — bù đắp cho việc key này vẫn là secret tĩnh không xoay vòng. Endpoint `/api/v1/admin/reset-password` cũng được thêm vào `RateLimitFilter` (5 lần/giờ theo IP). Verify: gọi sai key nhiều lần qua Gateway thật, xác nhận 401 rồi `429` sau 5 lần; không thấy log lỗi gửi Telegram thất bại (tức là đã gửi thành công, do bot token đã cấu hình thật).
- **Refresh token chuyển từ `localStorage` sang cookie `httpOnly` (web-app)**: trước đây `web-app` lưu refresh token ở `localStorage`, nếu bị XSS thì kẻ tấn công lấy được refresh token và chiếm phiên vĩnh viễn (không chỉ access token hết hạn nhanh). Giờ `user-service` set refresh token qua `Set-Cookie` (`HttpOnly; Secure; SameSite=None; Path=/api/v1/auth`) ở `/register`, `/login`, `/refresh`; thêm endpoint `POST /logout` để revoke + xóa cookie. `/refresh` giờ nhận token từ **2 nguồn** (ưu tiên cookie, fallback JSON body) để tương thích cả web (cookie) lẫn mobile-app (JSON body qua `expo-secure-store`, không đổi). Gateway bật `Access-Control-Allow-Credentials: true`; `axiosClient` ở web-app dùng `withCredentials: true`. Verify qua Browser thật: `document.cookie` không chứa `refreshToken` sau khi login (xác nhận `HttpOnly` hoạt động); reload lại trang vẫn giữ phiên đăng nhập (silent refresh qua cookie, không có token nào ở client-side trước đó); gọi `/logout` xong thì cookie bị xóa (`Max-Age=0`) và refresh token cũ dùng lại trả `401`; xác nhận luồng JSON-body của mobile-app không bị ảnh hưởng.

**Lỗi phát sinh trong lúc verify (không thuộc 3 lỗ hổng trên, nhưng tìm thấy nhờ verify thật thay vì chỉ tin unit test)**: `ProxyForwardingFilter` (Gateway) dùng `RestClient` với `SimpleClientHttpRequestFactory` (`HttpURLConnection`) — request POST không có body (như `/auth/refresh` kiểu cookie-only) vẫn bị `HttpURLConnection` tự gắn `Content-Type: application/x-www-form-urlencoded`, khiến downstream (`@RequestBody(required = false)`) từ chối thẳng với lỗi 500. Đã đổi sang `JdkClientHttpRequestFactory` (`java.net.http.HttpClient`) — không có hành vi ngầm này. Đây là lỗi hạ tầng proxy chung, ảnh hưởng mọi request không có body đi qua Gateway, không riêng gì `/refresh`.

**Đã vá xong toàn bộ 6 lỗ hổng phát hiện qua đợt tự đánh giá bảo mật.**

## 16. Quản lý chi tiêu cá nhân (`finance-service`, bổ sung 2026-09-07)

Bounded context **thứ hai** của hệ thống, tách bạch hoàn toàn với quản lý chuyến đi: tiền chi tiêu hằng ngày của một người, không liên quan tới việc chia tiền với bạn bè trong chuyến đi. Repo riêng, port **8283**, schema riêng `finance_service` (chung database `travel_manager`).

Vì sao tách service thay vì thêm module vào `trip-service`: hai nghiệp vụ không dùng chung một bảng nào, vòng đời dữ liệu khác nhau (chi tiêu chuyến đi gắn với `trip`, chi tiêu cá nhân độc lập), và quan trọng nhất — `finance-service` phải phục vụ client **offline-first**, kéo theo một mô hình dữ liệu rất khác (UUID do client sinh, xoá mềm, 2 mốc thời gian). Nhét chung sẽ làm `trip-service` gánh những ràng buộc nó không cần.

```mermaid
flowchart LR
    subgraph Phone["mobile-app (offline-first)"]
        UI["Màn hình Chi tiêu"] --> SQL[("SQLite cục bộ<br/>(nguồn sự thật của UI)")]
        SQL <--> SYNC["financeSyncService"]
    end

    SYNC -->|"POST /api/v1/finance/sync<br/>(đẩy pending + kéo delta)"| GW["gateway-service :8280"]
    GW --> FIN["finance-service :8283"]
    FIN --> PG[("PostgreSQL<br/>schema finance_service")]

    NET["NetInfo: offline → online"] -.->|"tự kích hoạt"| SYNC
    APP["AppState: quay lại foreground"] -.->|"tự kích hoạt"| SYNC
```

**Điểm mấu chốt: UI luôn đọc/ghi SQLite, không bao giờ chờ mạng.** Nhờ vậy app hoạt động y hệt dù có mạng hay không, và màn thống kê luôn khớp với màn danh sách (cùng một nguồn dữ liệu, cùng một hàm `summarise` chạy local). Đồng bộ chạy nền và chỉ ảnh hưởng tới thanh trạng thái nhỏ ở đầu màn hình.

### 16.1 Luồng đồng bộ

```mermaid
sequenceDiagram
    participant U as Người dùng
    participant L as SQLite (local)
    participant S as financeSyncService
    participant F as finance-service

    U->>L: Thêm khoản chi (kể cả khi offline)
    Note over L: Lưu ngay với pending_sync = 1<br/>id là UUID do client sinh
    L-->>U: Hiện ngay trên danh sách

    Note over S: Khi có mạng lại / mở lại app / kéo để làm mới
    S->>L: Đọc các bản ghi pending + watermark lastSyncedAt
    S->>F: POST /sync {lastSyncedAt, categories[], transactions[]}
    F->>F: Merge từng bản ghi (last-write-wins theo client_updated_at)
    F-->>S: {syncedAt, các thay đổi kể từ lastSyncedAt}
    S->>L: Ghi kết quả + xoá cờ pending + lưu watermark<br/>(tất cả trong 1 transaction SQLite)
```

Chi tiết kỹ thuật (2 mốc thời gian, vì sao lấy `syncedAt` trước khi đọc, vì sao chọn last-write-wins) nằm ở `finance-service/README.md` — không lặp lại ở đây.

### 16.2 Những chỗ dễ sai đã xử lý

- **Không quy đổi tiền tệ.** Tổng thu/chi tính riêng cho từng loại tiền, vì service này không có nguồn tỷ giá; cộng 100 USD vào tổng VND sẽ ra một con số sai mà trông rất thuyết phục. (Khác `trip-service`: chuyến đi bắt buộc phải quy về 1 số để tất toán.)
- **Danh mục gắn với loại giao dịch.** Chặn ngay từ backend việc gán khoản chi vào danh mục thu — nếu lọt sẽ làm sai mọi báo cáo sau này. Form trên mobile cũng tự bỏ chọn danh mục không hợp lệ khi người dùng đổi Thu/Chi.
- **Xoá danh mục không viết lại lịch sử.** Giao dịch cũ vẫn trỏ tới danh mục đã xoá và vẫn hiện đúng tên trong báo cáo cũ; chỉ danh mục là biến mất khỏi danh sách chọn.
- **Ghi đè khi đồng bộ có điều kiện.** Khi ghi dữ liệu server về SQLite, bản ghi nào người dùng vừa sửa tiếp (còn cờ `pending_sync`) sẽ không bị đè — thay đổi đó sẽ đi trong lượt đồng bộ kế tiếp.

### 16.3 Giao diện web (bổ sung 2026-09-07, cùng ngày)

`web-app` cũng có mục "Chi tiêu cá nhân" (`src/pages/finance/`), nhưng **không** dùng `/sync` — web không cần offline-first như mobile, nên gọi thẳng các endpoint CRUD/`GET /summary` sẵn có (những endpoint này vốn được thiết kế "cho các client khác", đúng như dự tính ban đầu). Tab Thống kê gọi `/summary` của server thay vì tính lại bằng JS ở client như mobile-app (mobile phải tính local vì cần chạy được khi offline) — tránh phải bảo trì cùng 1 logic gộp nhóm/tính phần trăm ở 2 nơi.

## 17. Giao diện mobile: bảng màu + Night Mode (bổ sung 2026-09-07)

Trước đây `mobile-app` dùng thẳng theme mặc định của `react-native-paper` (trắng/xám) và rải rác màu hardcode (`#d32f2f`, `#666`, `#999`, `#1a73e8`) trong 14 file. Giờ:

- `src/theme/palette.ts` giữ **toàn bộ** token màu cho cả 2 chế độ sáng/tối (không import React hay Paper nên có thể bê nguyên sang dự án khác), `src/theme/index.ts` gắn nó vào cả `react-native-paper` lẫn `@react-navigation` từ **cùng một nguồn** để header không bao giờ lệch màu với nền bên dưới.
- `ThemeContext` cho chọn **Hệ thống / Sáng / Tối**, lưu lựa chọn qua `AsyncStorage`; chế độ "Hệ thống" bám theo Night Mode của Android và đổi ngay khi người dùng gạt công tắc.
- Màu hardcode được thay bằng 3 component dùng chung — `ErrorText`, `MutedText`, `EmptyState` — vừa hết trùng lặp (riêng khối báo lỗi đã bị copy-paste ở 9 màn hình), vừa tự đúng màu ở cả 2 chế độ. Đây cũng là lý do các màu xám cố định phải bỏ: trên nền tối chúng gần như vô hình.

## 18. Build APK cài trực tiếp + cập nhật OTA (mobile, bổ sung 2026-09-08)

`mobile-app` giờ build được file `.apk` cài trực tiếp lên máy Android thật (không cần Mac, không cần Android SDK cài local — build chạy trên cloud của EAS) qua `eas build --profile production`, và các thay đổi thuần JS/asset sau đó đẩy bằng `eas update` mà **không cần cài lại APK** — app tự kiểm tra bản mới mỗi lần mở (`expo-updates`, `runtimeVersion` gắn theo `version` trong `app.json`).

**2 bug thật phát hiện khi build APK thật** (dev client trước đó không lộ ra):
- **`android/` cũ sinh từ `expo run:android` trước đây** (dù đã gitignore) vẫn bị đưa vào build EAS, khiến mọi sửa `app.json` — kể cả cấu hình `expo-updates` — bị bỏ qua hoàn toàn. Xoá thư mục này để EAS luôn tự sinh native project mới từ `app.json` mỗi lần build.
- **`android.usesCleartextTraffic` ở gốc `app.json` không có tác dụng** — Android chặn HTTP thường (không TLS) mặc định ở bản release, khác dev client (cho phép ngầm). Phải cấu hình đúng qua plugin `expo-build-properties`. Xác minh bằng `aapt dump xmltree` trên APK tải về trước khi báo cài, tránh vòng lặp cài-thử-sai nhiều lần.

**Kết nối backend qua Tailscale**: điện thoại test + PC chạy backend cùng cài Tailscale, dùng IP Tailscale (`100.x.x.x`) thay LAN IP — vừa né được Windows Firewall (adapter LAN của PC bị xếp loại **Public**, chặn hầu hết inbound), vừa có IP cố định không đổi theo mạng Wi-Fi như LAN IP.

## 19. Web: Night Mode + màu chủ đạo xanh cốm (bổ sung 2026-09-08)

`web-app` trước đó chưa có dark mode. `src/context/ThemeContext.jsx` giữ trạng thái sáng/tối (mặc định theo `prefers-color-scheme`, lưu lựa chọn ở `localStorage`), `App.jsx` map sang `theme.darkAlgorithm`/`defaultAlgorithm` của antd qua `ConfigProvider`; `<html data-theme="...">` được set song song để phần ngoài antd (nền `<body>` ở `global.css`) đổi theo cùng 1 nguồn, tránh 2 cơ chế theme lệch nhau.

Màu chủ đạo đổi sang **xanh cốm** — `#6E9B4E` (light) / `#9ACB74` (dark) — cùng seed màu với `mobile-app/src/theme/palette.ts` để 2 nền tảng đồng nhất thương hiệu. Nhân dịp này rà lại toàn bộ web theo đúng nguyên tắc chống hardcode màu đã áp cho mobile từ 2026-09-07 (lúc đó chưa áp cho web) — sửa 6 chỗ hardcode hex (`Header.jsx`, `FinancePage.jsx`, `CategoryBreakdownChart.jsx`, `ExpenseList.jsx`, `PlaceList.jsx`, `TripMemberPicker.jsx`), thay bằng `theme.useToken()` hoặc `Typography.Text type="secondary"`.
