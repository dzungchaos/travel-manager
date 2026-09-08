# CLAUDE.md — trip-service

> Đọc kèm `CLAUDE.md` tổng (repo `travel-manager/docs`) để nắm bối cảnh toàn hệ thống. File này chỉ tập trung chi tiết kỹ thuật riêng của repo Trip Service.

## 1. Vai trò của repo này

Quản lý: chuyến đi, thành viên chuyến đi, chi tiêu (kèm tính công nợ), địa điểm.

Service này **không tự quản lý User/Friendship** — khi cần thông tin người dùng (tên hiển thị, kiểm tra bạn bè hợp lệ trước khi thêm vào chuyến đi), gọi sang `user-service` qua REST (qua Gateway hoặc gọi thẳng nội bộ — quyết định và ghi rõ trong `application.yml`/code khi triển khai, khuyến nghị gọi thẳng nội bộ bằng `USER_SERVICE_BASE_URL` để giảm độ trễ, vì đây là giao tiếp service-to-service nội bộ chứ không phải client).

## 2. Công nghệ

- Java 21 (SDK 21.0.12), Spring Boot 4.1.0, Maven
- PostgreSQL — schema `trip_service`
- Redis — cache danh mục (category enum nếu cần), cache kết quả tính công nợ nếu muốn tối ưu (không bắt buộc ở bản đầu)
- `WebClient`/`RestTemplate` để gọi `user-service` khi cần validate/lấy thông tin user

## 3. Cấu trúc thư mục

```
trip-service/
├── pom.xml
├── README.md
├── CLAUDE.md
├── .gitignore
├── .env.example
├── src/
│   ├── main/
│   │   ├── java/com/selfutil/travelmanager/trip/
│   │   │   ├── TripServiceApplication.java
│   │   │   │
│   │   │   ├── config/
│   │   │   │   ├── SecurityConfig.java          # verify JWT (resource server), không tự phát hành token
│   │   │   │   ├── RedisConfig.java
│   │   │   │   └── WebClientConfig.java         # client gọi user-service
│   │   │   │
│   │   │   ├── controller/
│   │   │   │   ├── TripController.java          # CRUD chuyến đi, tìm kiếm, lọc theo thời gian
│   │   │   │   ├── TripMemberController.java    # thêm/xóa thành viên
│   │   │   │   ├── ExpenseController.java       # CRUD chi tiêu, lọc theo category/thời gian
│   │   │   │   ├── SettlementController.java    # GET công nợ đã tối giản của 1 chuyến đi
│   │   │   │   └── PlaceController.java         # CRUD địa điểm, lọc theo thời gian
│   │   │   │
│   │   │   ├── service/
│   │   │   │   ├── TripService.java
│   │   │   │   ├── TripMemberService.java
│   │   │   │   ├── ExpenseService.java
│   │   │   │   ├── ExpenseCategorySuggestionService.java  # rule-based gợi ý category theo tên khoản chi
│   │   │   │   ├── SettlementService.java               # thuật toán netting/debt simplification
│   │   │   │   ├── PlaceService.java
│   │   │   │   ├── CurrencyExchangeService.java          # quy đổi tỷ giá khi tổng hợp công nợ
│   │   │   │   └── UserServiceClient.java                # gọi sang user-service
│   │   │   │
│   │   │   ├── repository/
│   │   │   │   ├── TripRepository.java
│   │   │   │   ├── TripMemberRepository.java
│   │   │   │   ├── ExpenseRepository.java
│   │   │   │   ├── ExpenseSplitRepository.java
│   │   │   │   └── PlaceRepository.java
│   │   │   │
│   │   │   ├── entity/
│   │   │   │   ├── Trip.java
│   │   │   │   ├── TripMember.java
│   │   │   │   ├── Expense.java
│   │   │   │   ├── ExpenseSplit.java
│   │   │   │   ├── Place.java
│   │   │   │   └── enums/
│   │   │   │       ├── ExpenseCategory.java     # DICH_VU, AN_UONG, DI_LAI, VE_VAO_CONG, NOI_O, KHAC
│   │   │   │       └── PlaceSource.java         # MANUAL, EXPENSE
│   │   │   │
│   │   │   ├── dto/
│   │   │   │   ├── request/
│   │   │   │   │   ├── CreateTripRequest.java
│   │   │   │   │   ├── AddTripMemberRequest.java
│   │   │   │   │   ├── CreateExpenseRequest.java     # title, amount, currency, category?, paidBy, splits[], spentAt?, place?
│   │   │   │   │   ├── CreatePlaceRequest.java
│   │   │   │   │   └── TripFilterRequest.java        # name, startDate, endDate
│   │   │   │   └── response/
│   │   │   │       ├── TripResponse.java
│   │   │   │       ├── ExpenseResponse.java
│   │   │   │       ├── PlaceResponse.java
│   │   │   │       └── SettlementResponse.java       # danh sách giao dịch đề xuất: from, to, amount, currency
│   │   │   │
│   │   │   ├── exception/
│   │   │   │   ├── GlobalExceptionHandler.java
│   │   │   │   ├── TripNotFoundException.java
│   │   │   │   ├── TripMemberNotFoundException.java
│   │   │   │   └── InvalidExpenseSplitException.java   # tổng split không khớp amount
│   │   │   │
│   │   │   └── util/
│   │   │       └── CategoryKeywordMatcher.java   # bảng từ khóa -> category
│   │   │
│   │   └── resources/
│   │       ├── application.yml
│   │       ├── application-local.yml
│   │       ├── application-dev.yml
│   │       ├── category-keywords.yml             # danh sách từ khóa gợi ý phân loại, dễ chỉnh sửa không cần sửa code
│   │       └── db/migration/
│   │           ├── V1__create_trip_table.sql
│   │           ├── V2__create_trip_member_table.sql
│   │           ├── V3__create_place_table.sql
│   │           ├── V4__create_expense_table.sql
│   │           └── V5__create_expense_split_table.sql
│   │
│   └── test/
│       └── java/com/selfutil/travelmanager/trip/
│           ├── service/ExpenseServiceTest.java
│           ├── service/SettlementServiceTest.java        # test kỹ thuật toán netting
│           ├── service/ExpenseCategorySuggestionServiceTest.java
│           └── controller/ExpenseControllerIntegrationTest.java
└── docker-compose.local.yml
```

## 4. Biến môi trường cần thiết

```
DB_URL=jdbc:postgresql://localhost:5432/selfutil
DB_SCHEMA=trip_service
DB_USERNAME=
DB_PASSWORD=

REDIS_HOST=localhost
REDIS_PORT=6379

JWT_PUBLIC_KEY=        # public key RS256 tương ứng với private key ở user-service, chỉ để verify token (resource server) — xem user-service/README.md

USER_SERVICE_BASE_URL=http://localhost:8281

SERVER_PORT=8282
```

## 5. Nghiệp vụ cần triển khai (tham chiếu mục 6.3, 6.4, 6.5 trong CLAUDE.md tổng)

**Chuyến đi**
- `POST /api/v1/trips` — tạo chuyến đi.
- `GET /api/v1/trips?name=&startDate=&endDate=` — tìm kiếm theo tên + lọc theo khoảng thời gian.
- `POST /api/v1/trips/{tripId}/members` — thêm thành viên (input: `friendUserId`, service cần xác nhận đây đúng là bạn bè của người thêm — gọi `UserServiceClient` kiểm tra qua `user-service`).

**Chi tiêu**
- `POST /api/v1/trips/{tripId}/expenses`
  - Nếu `category` rỗng → gọi `ExpenseCategorySuggestionService` dựa trên `title`, nếu không khớp từ khóa nào → mặc định `KHAC`.
  - Nếu `spentAt` rỗng → dùng `Instant.now()`.
  - Validate tổng `splits[].amount` phải khớp `amount` nếu dùng chia tùy chỉnh; nếu chia đều thì tự tính chia đều cho các thành viên được chọn.
  - Nếu có `place` đính kèm dạng object mới (chưa có `placeId`) → tạo `Place` mới với `createdFrom = EXPENSE`, liên kết `placeId` vào expense.
- `GET /api/v1/trips/{tripId}/expenses?category=&fromDate=&toDate=` — lọc chi tiêu.
- `GET /api/v1/trips/{tripId}/settlement` — trả danh sách giao dịch đề xuất sau khi tối giản (thuật toán netting), có quy đổi tỷ giá về `default_currency` của chuyến đi nếu có chi tiêu nhiều loại tiền tệ.

**Địa điểm**
- `POST /api/v1/trips/{tripId}/places` — tạo thủ công (`createdFrom = MANUAL`).
- `GET /api/v1/trips/{tripId}/places?fromDate=&toDate=` — lọc theo thời gian tạo (hoặc thời gian expense liên kết nếu `createdFrom = EXPENSE`).

## 6. Nguyên tắc code

- `SettlementService`: viết thuật toán netting rõ ràng, có unit test với nhiều kịch bản (2 người, nhiều người, số dư bằng 0, số lẻ do làm tròn tiền tệ).
- `CurrencyExchangeService`: ở bản đầu có thể dùng bảng tỷ giá tĩnh cấu hình trong file/DB, chưa cần gọi API tỷ giá real-time — nhưng thiết kế interface để dễ thay bằng API thật sau này.
- `category-keywords.yml`: để riêng ngoài code, dễ chỉnh sửa từ khóa gợi ý phân loại mà không cần build lại (đọc lúc khởi động app).
- Mọi endpoint đều yêu cầu JWT hợp lệ (Gateway đã lọc, nhưng `trip-service` vẫn nên tự verify token ở tầng resource server, không tin tưởng hoàn toàn Gateway — phòng trường hợp gọi nhầm/test trực tiếp).
- Kiểm tra quyền: chỉ thành viên của chuyến đi mới được xem/sửa chi tiêu, địa điểm, công nợ của chuyến đi đó.

## 7. Tính năng bổ sung sau bản đầu (ngoài phạm vi CLAUDE.md gốc)

Người dùng bổ sung 2 yêu cầu nghiệp vụ core sau khi bản đầu đã hoàn thành (2026-08-22):

### 7.1. Ghi chú chuyến đi (Trip Notes)

Danh sách ghi chú tự do gắn với 1 chuyến đi — ví dụ link folder ảnh Google Photos, hoặc nhận xét ngắn kiểu "chuyến này vui". Không có cấu trúc gì hơn ngoài giới hạn độ dài (2000 ký tự) — không parse/validate URL, không phân loại loại ghi chú, vì mục tiêu chỉ là 1 sổ tay tự do cho nhóm.

- Bảng `trip_note` (migration `V7__create_trip_note_table.sql`): `id`, `trip_id` (FK → `trip`, `ON DELETE CASCADE`), `content`, `created_by`, `created_at`.
- `TripNoteController` (`/api/v1/trips/{tripId}/notes`): `POST` tạo, `GET` liệt kê (mới nhất trước), `DELETE /{noteId}` xóa.
- Quyền: giống Places/Expenses — **bất kỳ thành viên nào của chuyến đi** cũng được thêm/xem/xóa ghi chú (kể cả ghi chú không phải do mình tạo). Không có khái niệm "chủ sở hữu ghi chú" — nhất quán với triết lý ứng dụng gia đình/bạn bè <50 người, độ tin cậy cao, không cần kiểm soát quyền chi tiết (docs/CLAUDE.md).
- **UI**: đã thêm ở cả `web-app` (tab "Ghi chú" trong `TripDetailPage`, tự động nhận diện URL trong nội dung để hiển thị dạng link bấm được) và `mobile-app` (màn hình `TripNotesScreen` riêng, vào từ Card "Ghi chú" trong `TripDetailScreen`).

### 7.2. Xuất Excel/Google Sheet cho chi tiêu chuyến đi

Yêu cầu gốc của người dùng: nếu nhập link folder Google Drive thì xuất ra Google Sheet trong folder đó; nếu không thì tạo file Excel cho tải về.

**Đã triển khai (giai đoạn 1): xuất Excel.**
- `GET /api/v1/trips/{tripId}/expenses/export` (`ExpenseController` + `ExpenseExportService`) — trả file `.xlsx` (Apache POI, dependency `poi-ooxml`), tải trực tiếp qua `Content-Disposition: attachment`.
- File gồm 2 sheet: **"Chi tiêu"** (ngày, tên khoản chi, số tiền, tiền tệ, danh mục tiếng Việt, người trả, chi tiết chia tiền theo tên, địa điểm) và **"Công nợ"** (tái dùng `SettlementService` có sẵn — ai nợ ai, đã quy đổi về `defaultCurrency` của chuyến đi).
- Tên hiển thị người dùng lấy qua `UserServiceClient` (đã có cache Redis 10 phút).

**Đã quyết định không làm: xuất Google Sheet.** Bị chặn ban đầu vì cần tài khoản Google Cloud (service account hoặc OAuth) mà việc tạo tài khoản đó nằm ngoài khả năng của Claude Code — có chốt hướng dùng Service Account (2026-08-22 lần 1), nhưng sau đó người dùng quyết định (2026-08-22 lần 2) **không cần tính năng này nữa** — chỉ dùng Excel là đủ. Không có kế hoạch làm tiếp trừ khi người dùng yêu cầu lại.

**UI**: đã thêm ở cả `web-app` (nút "Xuất Excel" trong tab Chi tiêu của `TripDetailPage`, tải file qua Blob + thẻ `<a download>`) và `mobile-app` (nút "Xuất Excel" trong `ExpenseListScreen`, tải file qua `expo-file-system` rồi mở hộp thoại chia sẻ qua `expo-sharing` — RN không có cơ chế "tải về" kiểu trình duyệt).

### 7.3. Đánh dấu "đã trả nợ" (Settlement Payment) — bổ sung 2026-09-08

Trước bản này, `SettlementController` chỉ có `GET` — công nợ được tính lại từ đầu mỗi lần gọi (netting thuần, không lưu trạng thái). Người dùng yêu cầu thêm khả năng đánh dấu 1 khoản nợ (hoặc toàn bộ) là "đã trả".

**Vấn đề thiết kế cốt lõi**: thuật toán netting (`netBalances`) sinh ra tập giao dịch *tối giản*, không phải lịch sử nợ thật — cặp (from, to) của nó **không ổn định** giữa các lần tính lại (nếu chi tiêu thay đổi, thuật toán có thể ghép nợ theo cặp người hoàn toàn khác dù tổng nợ từng người không đổi). Vì vậy **không thể** gắn cờ "đã trả" trực tiếp lên 1 dòng giao dịch đã tính — dòng đó có thể không còn xuất hiện ở lần tính sau.

**Giải pháp**: bảng mới `settlement_payment` (migration `V8`) lưu các khoản thanh toán đã xác nhận (`trip_id`, `from_user_id`, `to_user_id`, `amount`, `confirmed_at`). Khi tính công nợ, `SettlementService` **net các khoản thanh toán này vào số dư tổng của từng người** (X trả Y một khoản → cộng vào số dư X, trừ khỏi số dư Y) **trước khi** chạy thuật toán netting — không net theo cặp (from,to) cụ thể. Cách này ổn định tuyệt đối trước mọi thay đổi cách ghép cặp của thuật toán, và nếu phát sinh chi tiêu mới sau khi đã xác nhận trả, khoản nợ mới sẽ xuất hiện lại đúng bằng phần chưa trả — đã kiểm chứng qua test sống (thêm chi tiêu 60, chia 30/30 sau khi đã trả hết nợ cũ, nợ mới hiện đúng 30, không bị lẫn với khoản đã trả).

- `POST /api/v1/trips/{tripId}/settlement/payments` — body `{ fromUserId? }`. `toUserId` **luôn** lấy từ JWT của người gọi, không bao giờ nhận từ client — đây chính là cơ chế đảm bảo **chỉ người được nợ (chủ nợ) mới xác nhận được**, không cần thêm tầng phân quyền riêng. Bỏ trống `fromUserId` → xác nhận **toàn bộ** khoản đang nợ người gọi trong chuyến đi đó (khớp yêu cầu "hoặc tất cả các mục"). Không có khoản nào để xác nhận → `400`.
- Trả về `SettlementResponse` đã tính lại, để client cập nhật UI ngay không cần gọi `GET` lần nữa.
- Không hỗ trợ trả một phần (partial payment) qua UI — mỗi lần xác nhận luôn là toàn bộ số tiền đang nợ tại thời điểm đó, giữ UX đơn giản (1 nút bấm, không cần nhập số tiền).
- **UI**: `web-app` (nút "Đã nhận" trên từng dòng `SettlementSummary`, chỉ hiện khi `tx.toUserId === user.id`; nút "Xác nhận đã nhận tất cả" khi có ≥2 khoản) và `mobile-app` (tương tự trong `SettlementScreen`).
