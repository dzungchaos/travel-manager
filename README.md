# trip-service

Trip Service của hệ thống travel-manager: chuyến đi, thành viên chuyến đi, chi tiêu (kèm tính công nợ/netting), địa điểm, ghi chú chuyến đi, xuất Excel.

Không tự quản lý User/Friendship — gọi thẳng sang `user-service` (nội bộ, không qua Gateway) để xác thực bạn bè khi thêm thành viên chuyến đi, và để lấy tên hiển thị/avatar bất cứ khi nào cần hiển thị một user id.

Xem thêm bối cảnh kỹ thuật đầy đủ tại [CLAUDE.md](./CLAUDE.md) (đặc biệt §7.3 cho thiết kế thuật toán netting + xác nhận trả nợ) và bối cảnh toàn hệ thống tại `docs/CLAUDE.md` §6.3–§6.6.

## Yêu cầu

- Java 21 (SDK 21.0.12), Maven 3.9+
- PostgreSQL — **dùng chung 1 instance với user-service** (schema `trip_service`, database `travel_manager`, cùng role `selfutil`). Xem [user-service/README.md](../user-service/README.md) để setup instance này nếu chưa có.
- Redis — instance riêng cho travel-manager, **không dùng port 6379 mặc định** (port đó dùng cho project khác trên máy này). Chạy `redis-server.exe` với config `C:\Users\dzung\tools\redis-instances\travel-manager\redis-travel-manager.conf` → lắng nghe ở `localhost:6380`.
- `user-service` phải đang chạy (`localhost:8281` mặc định) để test các API cần validate bạn bè hoặc lấy tên hiển thị.

## Cấu hình biến môi trường

```bash
cp .env.example .env
```

Đặc biệt lưu ý: `JWT_PUBLIC_KEY` **phải giống hệt** public key tương ứng với private key đang dùng ở `user-service` (2026-08-23: đổi từ secret đối xứng `JWT_SECRET` sang cặp khóa RS256 — trip-service giờ chỉ giữ public key, không còn giữ secret có thể dùng để ký token). Xem `user-service/README.md` để biết cách sinh cặp khóa.

## Build & chạy

```bash
mvn clean install
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

Mặc định service chạy ở `http://localhost:8282` (profile `local`). Flyway tự tạo schema `trip_service` và các bảng `trip`, `trip_member`, `place`, `expense`, `expense_split`, `trip_note`, `settlement_payment` khi khởi động lần đầu (migrations `V1`–`V8`, xem `src/main/resources/db/migration/`).

## Kiểm tra kết nối

```bash
curl http://localhost:8282/actuator/health
```

Response nên có `"status":"UP"` kèm `components.db.status: "UP"` (health-check riêng cho Redis đang tắt — cùng lý do đã ghi trong [user-service/README.md](../user-service/README.md), Spring Data Redis không parse được `INFO` output của bản `redis-server.exe` trên máy này).

```bash
psql -h localhost -p 5433 -U selfutil -d travel_manager -c "\dt trip_service.*"
```

## Kiến trúc mã nguồn (tóm tắt theo layer)

| Layer | Package | Vai trò |
|---|---|---|
| controller | `controller/` | Nhận HTTP request, đọc `Authentication`/header, gọi service, map response |
| service | `service/` | Business logic — mỗi flow nghiệp vụ chính có 1 service riêng (xem bảng luồng nghiệp vụ dưới) |
| repository | `repository/` | Spring Data JPA — derived query hoặc `Specification` (tránh JPQL `IS NULL` lỗi trên Postgres, xem `TripSpecifications`) |
| entity | `entity/` | JPA entity ánh xạ 1-1 với bảng trong schema `trip_service` |
| dto | `dto/request`, `dto/response` | Hợp đồng request/response của API — tách biệt khỏi entity |
| exception | `exception/` | Domain exception + `GlobalExceptionHandler` map sang HTTP status |
| config | `config/` | `@ConfigurationProperties` + bean cấu hình (Security, Redis, RestClient) |
| security | `security/` | Xác thực JWT (resource-server, verify-only bằng RSA public key) |
| util | `util/` | Hàm thuần tái dùng được (không phụ thuộc Spring bean nào ngoài chính nó) |

Mọi Javadoc chi tiết (vai trò từng class, ý nghĩa từng field, thuật toán từng method) nằm trực tiếp trong mã nguồn — README này tập trung vào **luồng chạy end-to-end**, không lặp lại nội dung Javadoc.

## Luồng nghiệp vụ chi tiết

Quy ước chung cho mọi luồng dưới đây, trừ khi ghi chú khác:
- **Gateway**: mọi request đi qua `gateway-service` trước, Gateway xác thực JWT rồi forward nguyên trạng (method + path + body + header `Authorization`) tới trip-service — không đổi path, không đổi body. Bản thân trip-service **vẫn tự verify JWT lần nữa** qua `JwtAuthenticationFilter`/`JwtTokenVerifier` (không tin tưởng Gateway hoàn toàn — trip-service/CLAUDE.md §6).
- **Quyền truy cập**: hầu hết luồng đều bắt đầu bằng `TripAccessGuard.requireMembership(tripId, userId)` — kiểm tra chuyến đi tồn tại **và** người gọi là thành viên; sai 1 trong 2 điều kiện đều trả `404` giống nhau (không lộ sự tồn tại của chuyến đi cho người ngoài).
- **userId của người gọi**: luôn lấy từ JWT (`AuthUtils.currentUserId(authentication)`), không bao giờ nhận từ body/query — đây là cơ chế chống giả mạo danh tính xuyên suốt toàn bộ service.

---

### 1. Tạo chuyến đi

- **Client**: người dùng mở `CreateTripPage` (web-app) / `CreateTripScreen` (mobile-app), điền tên, ngày bắt đầu/kết thúc, đơn vị tiền tệ mặc định, bấm "Tạo chuyến đi".
- **Gọi API**: `POST /api/v1/trips`, body `{name, startDate, endDate, defaultCurrency}`.
- **trip-service xử lý**: `TripController.createTrip` → `TripService.createTrip(ownerId, request)`:
  1. Build entity `Trip` (currency chuẩn hoá chữ hoa), `INSERT` vào bảng `trip`.
  2. `INSERT` ngay 1 dòng vào `trip_member` với `userId = ownerId` — người tạo tự động là thành viên đầu tiên, không cần bước riêng.
- **Gọi service khác**: không.
- **DB**: `INSERT trip`, `INSERT trip_member` (2 câu lệnh, cùng 1 transaction Spring `@Transactional`).
- **Response**: `201` + `TripResponse` (`memberCount = 1`).
- **Client hiển thị**: điều hướng sang `TripDetailPage`/`TripDetailScreen` của chuyến vừa tạo, hoặc thêm ngay vào danh sách chuyến đi.

### 2. Tìm kiếm / xem danh sách chuyến đi

- **Client**: `TripListPage` (web-app) / `TripListScreen` (mobile-app) — load khi mở app, hoặc gõ ô tìm kiếm / chọn khoảng ngày.
- **Gọi API**: `GET /api/v1/trips?name=&startDate=&endDate=` (mọi param tùy chọn).
- **trip-service xử lý**: `TripController.search` → `TripService.search(userId, filter)`:
  - Build `Specification<Trip>` từ `TripSpecifications.memberIs(userId)` (luôn áp — chỉ tìm trong chuyến của chính mình) `.and(nameContains).and(overlaps)`.
  - Với mỗi trip khớp, đếm số thành viên riêng bằng `tripMemberRepository.findByTripId(...).size()`.
- **DB**: `SELECT trip` (theo specification, join ngầm qua subquery tới `trip_member` để lọc theo `memberIs`), `SELECT trip_member` (đếm số lượng, 1 query/trip).
- **Response**: `200` + `List<TripResponse>`.
- **Client hiển thị**: danh sách thẻ chuyến đi khớp bộ lọc.

### 3. Xem chi tiết 1 chuyến đi

- **Client**: mở `TripDetailPage`/`TripDetailScreen` từ danh sách.
- **Gọi API**: `GET /api/v1/trips/{tripId}`.
- **trip-service xử lý**: `TripController.getTrip` → `TripService.getTrip` → `TripAccessGuard.requireMembership` → đếm thành viên.
- **DB**: `SELECT trip`, `SELECT trip_member` (kiểm tra quyền + đếm).
- **Response**: `200` + `TripResponse`, hoặc `404` nếu không tồn tại/không phải thành viên.
- **Client hiển thị**: header chuyến đi + các tab (Thành viên, Chi tiêu, Địa điểm, Ghi chú, Công nợ).

### 4. Thêm thành viên

- **Client**: tab "Thành viên" trong `TripDetailPage` (component `TripMemberPicker`) / `TripDetailScreen` (mobile) — người dùng chọn 1 bạn từ danh sách bạn bè, bấm thêm.
- **Gọi API**: `POST /api/v1/trips/{tripId}/members`, body `{friendUserId}`.
- **trip-service xử lý**: `TripMemberController.addMember` → `TripMemberService.addMember(tripId, currentUserId, bearerToken, request)`:
  1. `TripAccessGuard.requireMembership` — người gọi phải đã là thành viên.
  2. `tripMemberRepository.existsByTripIdAndUserId` — nếu `friendUserId` đã là thành viên → `400`.
  3. **Gọi user-service**: `UserServiceClient.isFriend(bearerToken, friendUserId)` → `GET user-service/api/v1/friends` (forward nguyên JWT của người gọi) → kiểm tra `friendUserId` có trong danh sách bạn đã chấp nhận không. Gọi **trực tiếp mỗi lần** (không cache) vì đây là cổng xác thực quyền, không phải dữ liệu hiển thị.
  4. Không phải bạn bè → `NotFriendException` → `400`.
  5. `INSERT trip_member`.
  6. **Gọi user-service**: `UserServiceClient.getUser(bearerToken, friendUserId)` → `GET user-service/api/v1/users/{id}` (qua cache Redis 10 phút, key `user_cache:<id>`) lấy `displayName`/`avatarUrl` để trả về ngay trong response.
- **DB**: `SELECT trip`, `SELECT trip_member` (2 lần: quyền + trùng lặp), `INSERT trip_member`.
- **Response**: `201` + `TripMemberResponse`, hoặc `404`/`400` như trên.
- **Client hiển thị**: thêm dòng thành viên mới vào danh sách "Thành viên (N)".

### 4b. Xem danh sách thành viên

- **Client**: tự động khi mở tab "Thành viên" / màn hình chi tiết chuyến đi.
- **Gọi API**: `GET /api/v1/trips/{tripId}/members`.
- **trip-service xử lý**: `TripMemberController.listMembers` → `TripMemberService.listMembers` → `TripAccessGuard.requireMembership` → `SELECT trip_member WHERE trip_id`, với mỗi thành viên gọi `UserServiceClient.getUser` (mỗi id qua cache Redis, cache hit thì không tốn round-trip HTTP).
- **DB**: `SELECT trip`, `SELECT trip_member`.
- **Gọi service khác**: user-service `GET /api/v1/users/{id}` — 1 lần/thành viên chưa có trong cache.
- **Response**: `200` + `List<TripMemberResponse>`.
- **Client hiển thị**: danh sách thành viên kèm tên hiển thị + avatar.

### 5. Tạo chi tiêu (kèm gợi ý category tự động)

- **Client**: `ExpenseForm` trong tab "Chi tiêu" của `TripDetailPage` / `ExpenseFormScreen` (mobile) — nhập tên khoản chi, số tiền, tiền tệ, (tùy chọn) category, người trả, cách chia (chọn người tham gia hoặc nhập số tiền riêng từng người), (tùy chọn) thời gian chi, (tùy chọn) địa điểm.
- **Gọi API**: `POST /api/v1/trips/{tripId}/expenses`.
- **trip-service xử lý**: `ExpenseController.createExpense` → `ExpenseService.createExpense(tripId, userId, request)`:
  1. `TripAccessGuard.requireMembership`.
  2. `SELECT trip_member WHERE trip_id` → danh sách `memberIds`; validate `paidBy` phải nằm trong đó, nếu không → `InvalidExpenseSplitException` (`400`).
  3. **Gợi ý category** (chỉ khi `request.category()` rỗng): `ExpenseCategorySuggestionService.suggest(title)` → `CategoryKeywordMatcher.match` — so khớp từ khóa (đọc từ `category-keywords.yml`, đã nạp sẵn vào bộ nhớ lúc khởi động qua `CategoryKeywordsProperties`, **không** truy vấn DB/gọi service ngoài) → không khớp thì mặc định `KHAC`.
  4. **Gắn địa điểm** (nếu có): `placeId` có sẵn → `PlaceService.requirePlace` (`SELECT place`, lỗi `404` nếu không thuộc đúng trip); `newPlace` → `PlaceService.createFromExpense` (`INSERT place`, `createdFrom = EXPENSE`).
  5. `INSERT expense`.
  6. **Tính splits**: `splits[]` khác rỗng → chia tùy chỉnh, validate tổng khớp `amount` chính xác từng cent (không khớp → `InvalidExpenseSplitException`, `400`); ngược lại → chia đều cho `participantUserIds` (hoặc toàn bộ thành viên nếu cũng rỗng) — chia lấy phần nguyên xuống, cent lẻ do làm tròn được phân bổ tuần tự cho những người có `userId` nhỏ nhất, đảm bảo tổng splits luôn khớp `amount` tuyệt đối (xem Javadoc `ExpenseService.resolveEqualSplits` cho thuật toán đầy đủ).
  7. `INSERT expense_split` (nhiều dòng, `saveAll`).
- **Gọi service khác**: không (gợi ý category là tính toán cục bộ, không gọi user-service).
- **DB**: `SELECT trip`, `SELECT trip_member`, (tùy chọn `SELECT`/`INSERT place`), `INSERT expense`, `INSERT expense_split` (N dòng).
- **Response**: `201` + `ExpenseResponse` (gồm category đã resolve + toàn bộ splits).
- **Client hiển thị**: khoản chi mới xuất hiện đầu danh sách; category được gợi ý hiển thị kèm khả năng người dùng sửa lại thủ công (mặc định FE để backend tự gợi ý khi submit, theo web-app/CLAUDE.md §5).

### 6. Lọc / liệt kê chi tiêu

- **Client**: `ExpenseList` + `ExpenseFilterBar` trong tab "Chi tiêu" / `ExpenseListScreen` — khi mở tab hoặc đổi bộ lọc category/khoảng ngày.
- **Gọi API**: `GET /api/v1/trips/{tripId}/expenses?category=&fromDate=&toDate=` (mọi param tùy chọn).
- **trip-service xử lý**: `ExpenseController.filter` → `ExpenseService.filter` → `TripAccessGuard.requireMembership` → build `Specification<Expense>` (`ExpenseSpecifications.tripIs` luôn áp, `.and(categoryIs).and(spentBetween)`) → `expenseRepository.findAll(spec, sort spentAt DESC)` → với mỗi expense, `expenseSplitRepository.findByExpenseId` để lấy breakdown.
- **DB**: `SELECT trip`, `SELECT trip_member` (quyền), `SELECT expense` (theo specification), `SELECT expense_split` (1 query/expense).
- **Response**: `200` + `List<ExpenseResponse>`, mới nhất (`spentAt`) trước.
- **Client hiển thị**: danh sách chi tiêu khớp bộ lọc.

### 7. Xem công nợ (settlement)

- **Client**: tab "Công nợ" (`SettlementSummary`) trong `TripDetailPage` / `SettlementScreen` (mobile) — khi mở tab.
- **Gọi API**: `GET /api/v1/trips/{tripId}/settlement`.
- **trip-service xử lý**: `SettlementController.getSettlement` → `SettlementService.settle(tripId, userId, bearerToken)`:
  1. `TripAccessGuard.requireMembership`.
  2. `computeBalances`: với mỗi thành viên khởi tạo số dư 0; với mỗi `expense` trong trip, `CurrencyExchangeService.convert` quy đổi số tiền + từng split về `defaultCurrency` của trip (bảng tỷ giá tĩnh, tính toán thuần túy, không gọi mạng/DB ngoài) — người trả được cộng, mỗi người trong split bị trừ đúng phần quy đổi của họ.
  3. `applyConfirmedPayments`: `SELECT settlement_payment WHERE trip_id`, net từng khoản đã xác nhận vào số dư tổng (không theo cặp cụ thể — xem giải thích thuật toán đầy đủ trong Javadoc `SettlementService` và CLAUDE.md §7.3).
  4. `correctRoundingResidual`: dồn phần dư do làm tròn tiền tệ (nếu có) vào số dư có trị tuyệt đối lớn nhất, đảm bảo tổng số dư = 0 chính xác.
  5. `netBalances`: thuật toán netting tham lam — xếp người có số dư dương (chủ nợ) và âm (con nợ) giảm dần, ghép chủ nợ/con nợ lớn nhất với nhau lặp lại tới khi hết, sinh tối đa `N-1` giao dịch cho `N` người có số dư khác 0.
  6. `resolveDisplayNames`: gom mọi `userId` xuất hiện trong danh sách giao dịch (loại trùng), gọi `UserServiceClient.getUser` **đúng 1 lần cho mỗi user** thay vì mỗi lần xuất hiện trong giao dịch.
- **Gọi service khác**: user-service `GET /api/v1/users/{id}` — 1 lần/user distinct (qua cache Redis).
- **DB**: `SELECT trip`, `SELECT trip_member`, `SELECT expense`, `SELECT expense_split` (mỗi expense), `SELECT settlement_payment` — toàn bộ chỉ đọc.
- **Response**: `200` + `SettlementResponse {currency, transactions[]}`.
- **Client hiển thị**: bảng "ai nợ ai" đã quy đổi về `defaultCurrency`; nút "Đã nhận" chỉ hiện trên dòng mà `toUserId === user.id` hiện tại; nút "Xác nhận đã nhận tất cả" hiện khi có ≥2 khoản nợ về mình.

### 8. Xác nhận đã trả nợ — 1 khoản cụ thể

- **Client**: nút "Đã nhận" trên 1 dòng `SettlementSummary` / `SettlementScreen`.
- **Gọi API**: `POST /api/v1/trips/{tripId}/settlement/payments`, body `{fromUserId: <id người nợ>}`.
- **trip-service xử lý**: `SettlementController.confirmPayment` → `SettlementService.confirmPayment(tripId, callerId, fromUserId, bearerToken)`:
  1. `TripAccessGuard.requireMembership`. **`toUserId` luôn là `callerId`** lấy từ JWT — client không thể truyền `toUserId`, đây chính là cơ chế đảm bảo chỉ chủ nợ mới xác nhận được, không cần tầng phân quyền riêng.
  2. Tính lại settlement hiện tại, lọc còn giao dịch `to == callerId && from == fromUserId`. Rỗng → `IllegalArgumentException` ("Không có khoản nợ nào cần xác nhận") → `400`.
  3. `INSERT settlement_payment` (1 dòng: `fromUserId`, `toUserId = callerId`, `amount` = đúng số đang nợ, `confirmedAt = now`).
  4. Tính lại settlement lần nữa (đã net thêm khoản vừa xác nhận) → trả về ngay, client không cần gọi `GET` lại.
- **DB**: (như luồng xem công nợ, 2 lần — trước và sau khi ghi) + `INSERT settlement_payment`.
- **Gọi service khác**: user-service `GET /api/v1/users/{id}` (cho response mới).
- **Response**: `200` + `SettlementResponse` đã cập nhật — dòng vừa xác nhận biến mất (trừ khi có nợ mới phát sinh đúng bằng phần dư).
- **Client hiển thị**: bảng công nợ cập nhật ngay lập tức, dòng đã xác nhận biến mất khỏi danh sách.

### 9. Xác nhận đã trả nợ — toàn bộ cùng lúc

- **Client**: nút "Xác nhận đã nhận tất cả" trên `SettlementSummary` / `SettlementScreen`.
- **Gọi API**: `POST /api/v1/trips/{tripId}/settlement/payments`, body rỗng hoặc `{fromUserId: null}`.
- **trip-service xử lý**: giống luồng đơn lẻ ở trên, nhưng `fromUserId = null` → bước lọc không giới hạn theo `from`, khớp **mọi** giao dịch có `to == callerId` → `INSERT settlement_payment` nhiều dòng (1 dòng/giao dịch, cùng 1 transaction DB).
- **DB**: `INSERT settlement_payment` N dòng.
- **Response**: `200` + `SettlementResponse` — mọi khoản nợ về người gọi biến mất khỏi danh sách.
- **Client hiển thị**: toàn bộ dòng nợ về mình biến mất khỏi bảng cùng lúc.

### 10. Tạo địa điểm

- **Client**: `PlaceForm` trong tab "Địa điểm" / `PlaceFormScreen` (mobile) — nhập tên, ghi chú (tùy chọn), URL Google Maps.
- **Gọi API**: `POST /api/v1/trips/{tripId}/places`.
- **trip-service xử lý**: `PlaceController.createPlace` → `PlaceService.createPlace` → `TripAccessGuard.requireMembership` → `INSERT place` với `createdFrom = MANUAL`.
- **DB**: `INSERT place`.
- **Response**: `201` + `PlaceResponse`.
- **Client hiển thị**: thêm vào `PlaceList`.

(Địa điểm cũng được tạo gián tiếp qua luồng "Tạo chi tiêu" ở mục 5 khi người dùng đính kèm `newPlace` — khi đó `createdFrom = EXPENSE` và không đi qua endpoint này.)

### 11. Lọc / liệt kê địa điểm

- **Client**: `PlaceList` + `PlaceFilterBar` / `PlaceListScreen` — khi mở tab hoặc đổi khoảng ngày.
- **Gọi API**: `GET /api/v1/trips/{tripId}/places?fromDate=&toDate=`.
- **trip-service xử lý**: `PlaceController.filter` → `PlaceService.filter`:
  1. `TripAccessGuard.requireMembership`.
  2. `SELECT place WHERE trip_id` (toàn bộ, không lọc ở DB).
  3. `SELECT expense WHERE trip_id`, gom theo `placeId` → thời điểm `spentAt` sớm nhất nếu nhiều expense cùng gắn 1 địa điểm.
  4. Với mỗi place: nếu `createdFrom = EXPENSE` thì "thời điểm hiệu lực" để lọc là `spentAt` của expense liên kết (không phải `createdAt` của chính place đó); nếu `MANUAL` thì dùng `createdAt` của place — lọc theo `fromDate`/`toDate` trên thời điểm hiệu lực này, sắp xếp theo `createdAt` giảm dần.
- **DB**: `SELECT trip`, `SELECT trip_member`, `SELECT place`, `SELECT expense`.
- **Response**: `200` + `List<PlaceResponse>`.
- **Client hiển thị**: danh sách địa điểm khớp bộ lọc, mỗi item có link Google Maps bấm mở tab mới (`target="_blank"`).

### 12. Thêm ghi chú chuyến đi

- **Client**: `TripNoteForm` trong tab "Ghi chú" của `TripDetailPage` / `TripNotesScreen` (mobile).
- **Gọi API**: `POST /api/v1/trips/{tripId}/notes`, body `{content}` (tối đa 2000 ký tự, tự do — không parse/validate URL).
- **trip-service xử lý**: `TripNoteController.createNote` → `TripNoteService.createNote` → `TripAccessGuard.requireMembership` → `INSERT trip_note` (`createdBy = userId` — chỉ để hiển thị, không mang quyền gì đặc biệt).
- **DB**: `INSERT trip_note`.
- **Response**: `201` + `TripNoteResponse`.
- **Client hiển thị**: ghi chú mới thêm vào đầu danh sách; web-app tự nhận diện URL trong nội dung để hiển thị dạng link bấm được.

### 13. Xem danh sách ghi chú

- **Client**: tự động khi mở tab "Ghi chú" / `TripNotesScreen`.
- **Gọi API**: `GET /api/v1/trips/{tripId}/notes`.
- **trip-service xử lý**: `TripNoteController.listNotes` → `TripNoteService.listNotes` → `TripAccessGuard.requireMembership` → `SELECT trip_note WHERE trip_id ORDER BY created_at DESC`.
- **DB**: `SELECT trip_note`.
- **Response**: `200` + `List<TripNoteResponse>`, mới nhất trước.
- **Client hiển thị**: danh sách ghi chú.

### 14. Xóa ghi chú

- **Client**: nút xóa trên `TripNoteList` / `TripNotesScreen` — **bất kỳ thành viên nào** cũng xóa được, không riêng người tạo (nhất quán với triết lý không phân quyền chi tiết của app gia đình/bạn bè, docs/CLAUDE.md §8).
- **Gọi API**: `DELETE /api/v1/trips/{tripId}/notes/{noteId}`.
- **trip-service xử lý**: `TripNoteController.deleteNote` → `TripNoteService.deleteNote` → `TripAccessGuard.requireMembership` → `SELECT trip_note` theo id, lọc đúng `tripId` — không khớp (không tồn tại hoặc thuộc trip khác) → `TripNoteNotFoundException` (`404`) → `DELETE trip_note`.
- **DB**: `SELECT trip_note`, `DELETE trip_note`.
- **Response**: `204` không body.
- **Client hiển thị**: ghi chú biến mất khỏi danh sách ngay lập tức.

### 15. Xuất Excel chi tiêu + công nợ

- **Client**: nút "Xuất Excel" trong tab "Chi tiêu" của `TripDetailPage` (web-app) / `ExpenseListScreen` (mobile-app).
- **Gọi API**: `GET /api/v1/trips/{tripId}/expenses/export`.
- **trip-service xử lý**: `ExpenseController.exportExcel` → `ExpenseExportService.exportExcel(tripId, userId, bearerToken)`:
  1. `TripAccessGuard.requireMembership`.
  2. `SELECT expense WHERE trip_id` (sort `spentAt` tăng dần), `SELECT expense_split WHERE trip_id` (1 query JPQL qua subquery, xem Javadoc `ExpenseSplitRepository.findByTripId`), `SELECT place WHERE trip_id`.
  3. `resolveDisplayNames`: gom mọi `userId` xuất hiện (người trả + mọi người trong split) loại trùng, gọi `UserServiceClient.getUser` 1 lần/user (qua cache Redis).
  4. **Gọi lại `SettlementService.settle`** (tái sử dụng nguyên luồng ở mục 7) để lấy dữ liệu cho sheet "Công nợ" — đảm bảo file xuất ra luôn khớp 100% với màn hình xem công nợ trực tiếp, thay vì tính lại công nợ riêng một lần nữa.
  5. Dựng workbook 2 sheet bằng Apache POI: **"Chi tiêu"** (ngày, tên khoản chi, số tiền, tiền tệ, danh mục tiếng Việt, người trả, chi tiết chia tiền theo tên, địa điểm) và **"Công nợ"** (ai nợ ai, đã quy đổi tiền tệ). Mọi chuỗi do người dùng nhập (tên khoản chi, tên địa điểm, tên hiển thị) được `sanitizeForExcel` escape nếu bắt đầu bằng `=`/`+`/`-`/`@` để chống CSV/formula injection khi mở file bằng Excel.
- **Gọi service khác**: user-service `GET /api/v1/users/{id}` nhiều lần (giảm tải nhờ cache Redis; luồng công nợ ở bước 4 cũng tự gọi thêm cho các user trong danh sách giao dịch).
- **DB**: `SELECT` toàn bộ dữ liệu liên quan (expense, expense_split, place, trip_member, settlement_payment) — chỉ đọc, không ghi gì.
- **Response**: `200`, `Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`, `Content-Disposition: attachment; filename="chi-tieu-chuyen-di-{tripId}.xlsx"`, body = nội dung file nhị phân.
- **Client hiển thị**: web-app tải file qua Blob + thẻ `<a download>`; mobile-app lưu file qua `expo-file-system` rồi mở hộp thoại chia sẻ qua `expo-sharing` (React Native không có cơ chế "tải về" kiểu trình duyệt).

> **Chưa/không làm**: xuất trực tiếp ra Google Sheet trong 1 folder Google Drive do người dùng chỉ định — cần tài khoản Google Cloud (service account) mà việc tạo tài khoản đó nằm ngoài khả năng của Claude Code; người dùng đã quyết định (2026-08-22) không cần tính năng này nữa. Xem CLAUDE.md §7.2.

## API — tra cứu nhanh

Bảng dưới chỉ tóm tắt method + path; xem mục "Luồng nghiệp vụ chi tiết" ở trên cho hành vi đầy đủ, và Javadoc của từng controller/service cho chi tiết tham số/lỗi. Tất cả endpoint dưới `/api/v1`, đều yêu cầu `Authorization: Bearer <access_token>`. Trừ khi ghi chú, chỉ **thành viên chuyến đi** mới truy cập được (người ngoài nhận `404`, không phải `403`).

**Chuyến đi**
- `POST /trips` — tạo chuyến đi (201)
- `GET /trips?name=&startDate=&endDate=` — tìm kiếm chuyến đi của chính mình
- `GET /trips/{tripId}` — chi tiết 1 chuyến đi

**Thành viên**
- `POST /trips/{tripId}/members` — thêm thành viên, phải là bạn bè (201)
- `GET /trips/{tripId}/members` — danh sách thành viên

**Chi tiêu**
- `POST /trips/{tripId}/expenses` — tạo chi tiêu, gợi ý category tự động (201)
- `GET /trips/{tripId}/expenses?category=&fromDate=&toDate=` — lọc chi tiêu
- `GET /trips/{tripId}/expenses/export` — xuất Excel (2 sheet: Chi tiêu, Công nợ)

**Công nợ**
- `GET /trips/{tripId}/settlement` — công nợ đã netting, quy đổi tiền tệ
- `POST /trips/{tripId}/settlement/payments` — xác nhận đã trả (1 khoản hoặc toàn bộ), trả về settlement đã cập nhật (200)

**Địa điểm**
- `POST /trips/{tripId}/places` — tạo thủ công (201)
- `GET /trips/{tripId}/places?fromDate=&toDate=` — lọc theo thời gian hiệu lực

**Ghi chú chuyến đi**
- `POST /trips/{tripId}/notes` — tạo ghi chú (201)
- `GET /trips/{tripId}/notes` — danh sách, mới nhất trước
- `DELETE /trips/{tripId}/notes/{noteId}` — bất kỳ thành viên nào cũng xóa được (204)

## Trạng thái hiện tại

- [x] **JWT chuyển sang RS256** (2026-08-23, vá lỗ hổng): service này giờ chỉ giữ public key để verify (không còn giữ secret có thể ký token giả). Verify thật: gọi endpoint bảo vệ qua Gateway bằng token do user-service (RS256) phát hành, xác nhận verify đúng. Xem `docs/ARCHITECTURE.md` §15.
- [x] **Vá CSV/Formula Injection ở xuất Excel** (2026-08-23): `ExpenseExportService` escape mọi chuỗi người dùng nhập bắt đầu bằng `=`/`+`/`-`/`@`. Verify thật: tạo khoản chi với title dạng công thức qua API thật, xuất Excel, kiểm tra XML bên trong file xác nhận đã escape. Xem `docs/ARCHITECTURE.md` §14.
- [x] Khung project Maven (Spring Boot 4.1.0, Java 21) + cấu hình theo profile (`local`, `dev`).
- [x] Entity/Repository cho `Trip`, `TripMember`, `Place`, `Expense`, `ExpenseSplit`, `TripNote`, `SettlementPayment` + Flyway migration (`V1`–`V8`).
- [x] Cấu hình nền: Security (JWT resource-server, verify-only bằng public key RS256), Redis, `RestClient` gọi sang user-service, `category-keywords.yml`.
- [x] Logic nghiệp vụ đầy đủ: chuyến đi (CRUD/tìm kiếm/lọc), thành viên (validate bạn bè qua user-service), chi tiêu (gợi ý category, chia tiền tùy chỉnh/tự động, liên kết địa điểm), công nợ (netting + quy đổi tỷ giá tĩnh), địa điểm (thủ công + lọc theo thời gian).
- [x] **Ghi chú chuyến đi** (2026-08-22): CRUD đơn giản, mọi thành viên đều thêm/xem/xóa được — xem CLAUDE.md §7.1.
- [x] **Xuất Excel chi tiêu** (2026-08-22): `GET /trips/{tripId}/expenses/export`, dùng Apache POI, 2 sheet (Chi tiêu + Công nợ). **Xuất Google Sheet: đã quyết định không làm** — xem CLAUDE.md §7.2.
- [x] **Xác nhận đã trả nợ (settlement payment)** (2026-09-08): `POST /trips/{tripId}/settlement/payments`, xác nhận 1 khoản hoặc toàn bộ, chỉ chủ nợ mới xác nhận được (toUserId luôn lấy từ JWT). Netting theo số dư tổng, không theo cặp giao dịch cụ thể — xem CLAUDE.md §7.3 cho lý do thiết kế đầy đủ.
- [x] Unit test (`mvn test` xanh): `SettlementServiceTest` (2 người, nhiều người, số dư 0, làm tròn tiền tệ, xác nhận trả nợ đơn/toàn bộ), `ExpenseCategorySuggestionServiceTest`, `ExpenseServiceTest`, `TripNoteServiceTest`, `ExpenseExportServiceTest` (đọc lại file `.xlsx` sinh ra bằng POI, assert đúng nội dung từng sheet).
- [x] Verify thực tế **toàn bộ luồng cross-service**: chạy user-service + trip-service thật cùng lúc, 3 user thật kết bạn qua user-service → tạo chuyến đi → thêm bạn làm thành viên (chặn người không phải bạn bè) → tạo chi tiêu (chia đều/tùy chỉnh/gắn địa điểm mới) → verify settlement bằng tay khớp 100% với kết quả API → người ngoài không thấy được chuyến đi (404) → thêm/xóa ghi chú qua API thật (kể cả tiếng Việt có dấu) → tải file Excel qua API thật, mở lại bằng `unzip`/POI xác nhận đúng nội dung 2 sheet.
- [x] **Rà soát Clean Code/SOLID + bổ sung Javadoc đầy đủ cho toàn bộ `src/main/java`** (2026-09-08): gỡ 2 exception chết (`TripMemberNotFoundException`, `ExpenseNotFoundException` — khai báo và có handler nhưng không nơi nào `throw`) và 1 derived-query chết (`TripMemberRepository.findByTripIdAndUserId`); gom việc resolve display name trong `SettlementService.toResponse` thành 1 lượt duy nhất theo user id thay vì gọi lặp lại theo từng giao dịch, đồng nhất với cách `ExpenseExportService` đã làm.

### Lưu ý kỹ thuật phát sinh khi verify

- **`V1`/`V4` dùng sai kiểu cột cho mã tiền tệ**: migration khai báo `CHAR(3)` (Postgres `bpchar`), nhưng entity JPA map field `String` này sang `VARCHAR` mặc định → Hibernate schema validation lỗi `wrong column type... found [bpchar], but expecting [varchar(3)]` khi khởi động. Đã fix bằng migration mới [V6__fix_currency_column_types.sql](./src/main/resources/db/migration/V6__fix_currency_column_types.sql) (không sửa lại `V1`/`V4` đã apply).
- **JPQL `(:param IS NULL OR field = :param)` vỡ trên Postgres khi filter rỗng thật sự**: compile/test-mock đều pass, nhưng gọi API thật với filter bỏ trống thì Postgres báo `could not determine data type of parameter $N` (SQLState 42P18) — driver không suy ra được kiểu dữ liệu cho bind parameter khi nó chỉ xuất hiện trong so sánh `IS NULL`. Đã chuyển `TripRepository.search` và `ExpenseRepository.filter` sang **JPA Specification** ([TripSpecifications](./src/main/java/com/selfutil/travelmanager/trip/repository/TripSpecifications.java), [ExpenseSpecifications](./src/main/java/com/selfutil/travelmanager/trip/repository/ExpenseSpecifications.java)) — mỗi filter tùy chọn chỉ được thêm vào khi có giá trị, không bao giờ bind `NULL` mơ hồ. Lưu ý phát sinh thêm: `Specification.and(null)` ở version này ném `IllegalArgumentException` thay vì coi như identity — factory method phải luôn trả về 1 `Specification` (không trả `null`), bản thân lambda bên trong trả `null` Predicate khi không cần filter.
- **Redis health indicator lỗi trên Windows redis-server** — đã tắt sẵn từ đầu (`management.health.redis.enabled: false`), cùng nguyên nhân đã ghi trong [user-service/README.md](../user-service/README.md).
- **`GlobalExceptionHandler` nuốt exception không log** + **`NoResourceFoundException` bị bắt nhầm thành 500 thay vì 404** — phát hiện khi verify gateway-service, cùng bug với user-service, fix tương tự (xem [user-service/README.md](../user-service/README.md)).

**Bài học chung (áp dụng cho gateway-service, đã xác nhận đúng khi làm gateway):** cả 2 bug Postgres ở trên (`V1`/`V4` currency type, JPQL `IS NULL`) đều compile sạch, unit test (mock) xanh, và chỉ lộ ra khi chạy thật với DB thật + gọi API thật. Luôn dành thời gian chạy end-to-end với dữ liệu thật trước khi coi một tính năng là xong.

**Lưu ý khi test thủ công qua Git Bash trên Windows với nội dung tiếng Việt:** truyền chuỗi có dấu trực tiếp qua `curl -d '{"name":"Đà Lạt"}'` (đối số dòng lệnh) có thể bị mangle encoding UTF-8 tùy codepage của `curl.exe`/terminal, khiến API trả `500 Invalid UTF-8 middle byte` — **đây không phải bug của API**, đã xác nhận lại bằng cách thử với chuỗi ASCII thì thành công ngay, và dùng `curl --data-binary @file.json` (file UTF-8 thật) cho các trường hợp có dấu thì cũng chạy đúng. Luôn dùng `--data-binary @file` khi test body có tiếng Việt qua Git Bash, đừng vội kết luận là lỗi API.
