# trip-service

Trip Service của hệ thống travel-manager: chuyến đi, thành viên chuyến đi, chi tiêu (kèm tính công nợ/netting), địa điểm.

Không tự quản lý User/Friendship — gọi thẳng sang `user-service` (nội bộ, không qua Gateway) để xác thực bạn bè khi thêm thành viên chuyến đi.

Xem thêm bối cảnh kỹ thuật đầy đủ tại [CLAUDE.md](./CLAUDE.md) và bối cảnh toàn hệ thống tại `docs/CLAUDE.md`.

## Yêu cầu

- Java 21 (SDK 21.0.12), Maven 3.9+
- PostgreSQL — **dùng chung 1 instance với user-service** (schema `trip_service`, database `travel_manager`, cùng role `selfutil`). Xem [user-service/README.md](../user-service/README.md) để setup instance này nếu chưa có.
- Redis — instance riêng cho travel-manager, **không dùng port 6379 mặc định** (port đó dùng cho project khác trên máy này). Chạy `redis-server.exe` với config `C:\Users\dzung\tools\redis-instances\travel-manager\redis-travel-manager.conf` → lắng nghe ở `localhost:6380`.
- `user-service` phải đang chạy (`localhost:8281` mặc định) để test các API cần validate bạn bè.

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

Mặc định service chạy ở `http://localhost:8282` (profile `local`). Flyway tự tạo schema `trip_service` và các bảng `trip`, `trip_member`, `place`, `expense`, `expense_split` khi khởi động lần đầu.

## Kiểm tra kết nối

```bash
curl http://localhost:8282/actuator/health
```

Response nên có `"status":"UP"` kèm `components.db.status: "UP"` (health-check riêng cho Redis đang tắt — cùng lý do đã ghi trong [user-service/README.md](../user-service/README.md), Spring Data Redis không parse được `INFO` output của bản `redis-server.exe` trên máy này).

```bash
psql -h localhost -p 5433 -U selfutil -d travel_manager -c "\dt trip_service.*"
```

## API

Tất cả endpoint dưới `/api/v1`, đều yêu cầu `Authorization: Bearer <access_token>` (JWT do user-service phát hành). Trừ khi ghi chú, chỉ **thành viên chuyến đi** mới truy cập được (người ngoài nhận 404, không phải 403 — tránh lộ sự tồn tại của chuyến đi).

**Chuyến đi**
- `POST /trips` — `{name, startDate, endDate, defaultCurrency}` → tự thêm người tạo làm thành viên đầu tiên (201)
- `GET /trips?name=&startDate=&endDate=` — tìm kiếm chuyến đi **của chính mình** (là thành viên), lọc theo tên + khoảng thời gian overlap
- `GET /trips/{tripId}` — chi tiết 1 chuyến đi

**Thành viên**
- `POST /trips/{tripId}/members` — `{friendUserId}` → chỉ thêm được nếu `friendUserId` là bạn bè của người gọi (gọi `GET /friends` bên user-service, forward JWT) (201)
- `GET /trips/{tripId}/members` — danh sách thành viên (kèm `displayName`/`avatarUrl` lấy từ user-service, cache Redis 10 phút)

**Địa điểm**
- `POST /trips/{tripId}/places` — tạo thủ công (`createdFrom=MANUAL`) (201)
- `GET /trips/{tripId}/places?fromDate=&toDate=` — lọc theo thời điểm tạo (địa điểm `createdFrom=EXPENSE` lọc theo `spentAt` của expense liên kết, không phải thời điểm tạo place)

**Chi tiêu**
- `POST /trips/{tripId}/expenses` — `{title, amount, currency, category?, paidBy, splits?[], participantUserIds?[], spentAt?, placeId?, newPlace?}` (201)
  - `category` rỗng → gợi ý tự động theo từ khóa (`category-keywords.yml`), không khớp → `KHAC`
  - `spentAt` rỗng → hiện tại
  - `splits` khác rỗng → chia tùy chỉnh, tổng phải khớp `amount` (400 nếu không khớp)
  - `splits` rỗng → chia đều cho `participantUserIds` (hoặc toàn bộ thành viên nếu cũng rỗng), cent lẻ do làm tròn chia cho người đầu tiên (theo userId) để tổng luôn khớp chính xác `amount`
  - `placeId` hoặc `newPlace` (không dùng cả hai) → liên kết địa điểm, `newPlace` tạo mới với `createdFrom=EXPENSE`
- `GET /trips/{tripId}/expenses?category=&fromDate=&toDate=` — lọc chi tiêu

**Công nợ**
- `GET /trips/{tripId}/settlement` → `{currency, transactions[{fromUserId, fromDisplayName, toUserId, toDisplayName, amount}]}` — netting tối giản số giao dịch, tự quy đổi tỷ giá tĩnh về `defaultCurrency` của chuyến đi nếu có chi tiêu khác tiền tệ

**Ghi chú chuyến đi** *(bổ sung 2026-08-22, xem CLAUDE.md §7.1)*
- `POST /trips/{tripId}/notes` — `{content}` (tối đa 2000 ký tự, tự do — link Google Photos, nhận xét ngắn...) (201)
- `GET /trips/{tripId}/notes` — danh sách, mới nhất trước
- `DELETE /trips/{tripId}/notes/{noteId}` — bất kỳ thành viên nào cũng xóa được, không riêng người tạo (204)

**Xuất file** *(bổ sung 2026-08-22, xem CLAUDE.md §7.2)*
- `GET /trips/{tripId}/expenses/export` — tải file Excel (`.xlsx`) gồm 2 sheet "Chi tiêu" và "Công nợ". Xuất Google Sheet (khi có link folder Drive) — **đã quyết định không làm**, chỉ Excel là đủ.

## Trạng thái hiện tại

- [x] **JWT chuyển sang RS256** (2026-08-23, vá lỗ hổng): service này giờ chỉ giữ public key để verify (không còn giữ secret có thể ký token giả). Verify thật: gọi endpoint bảo vệ qua Gateway bằng token do user-service (RS256) phát hành, xác nhận verify đúng. Xem `docs/ARCHITECTURE.md` §15.
- [x] **Vá CSV/Formula Injection ở xuất Excel** (2026-08-23): `ExpenseExportService` escape mọi chuỗi người dùng nhập bắt đầu bằng `=`/`+`/`-`/`@`. Verify thật: tạo khoản chi với title dạng công thức qua API thật, xuất Excel, kiểm tra XML bên trong file xác nhận đã escape. Xem `docs/ARCHITECTURE.md` §14.
- [x] Khung project Maven (Spring Boot 4.1.0, Java 21) + cấu hình theo profile (`local`, `dev`).
- [x] Entity/Repository cho `Trip`, `TripMember`, `Place`, `Expense`, `ExpenseSplit`, `TripNote` + Flyway migration (`V1`–`V7`).
- [x] Cấu hình nền: Security (JWT resource-server, verify-only bằng public key RS256), Redis, `RestClient` gọi sang user-service, `category-keywords.yml`.
- [x] Logic nghiệp vụ đầy đủ: chuyến đi (CRUD/tìm kiếm/lọc), thành viên (validate bạn bè qua user-service), chi tiêu (gợi ý category, chia tiền tùy chỉnh/tự động, liên kết địa điểm), công nợ (netting + quy đổi tỷ giá tĩnh), địa điểm (thủ công + lọc theo thời gian).
- [x] **Ghi chú chuyến đi** (2026-08-22): CRUD đơn giản, mọi thành viên đều thêm/xem/xóa được — xem CLAUDE.md §7.1.
- [x] **Xuất Excel chi tiêu** (2026-08-22): `GET /trips/{tripId}/expenses/export`, dùng Apache POI, 2 sheet (Chi tiêu + Công nợ). **Xuất Google Sheet: đã quyết định không làm** — xem CLAUDE.md §7.2.
- [x] Unit test (27 test, `mvn test` xanh): `SettlementServiceTest` (2 người, nhiều người, số dư 0, làm tròn tiền tệ), `ExpenseCategorySuggestionServiceTest`, `ExpenseServiceTest`, `TripNoteServiceTest`, `ExpenseExportServiceTest` (đọc lại file `.xlsx` sinh ra bằng POI, assert đúng nội dung từng sheet).
- [x] Verify thực tế **toàn bộ luồng cross-service**: chạy user-service + trip-service thật cùng lúc, 3 user thật kết bạn qua user-service → tạo chuyến đi → thêm bạn làm thành viên (chặn người không phải bạn bè) → tạo chi tiêu (chia đều/tùy chỉnh/gắn địa điểm mới) → verify settlement bằng tay khớp 100% với kết quả API → người ngoài không thấy được chuyến đi (404) → thêm/xóa ghi chú qua API thật (kể cả tiếng Việt có dấu) → tải file Excel qua API thật, mở lại bằng `unzip`/POI xác nhận đúng nội dung 2 sheet.

### Lưu ý kỹ thuật phát sinh khi verify

- **`V1`/`V4` dùng sai kiểu cột cho mã tiền tệ**: migration khai báo `CHAR(3)` (Postgres `bpchar`), nhưng entity JPA map field `String` này sang `VARCHAR` mặc định → Hibernate schema validation lỗi `wrong column type... found [bpchar], but expecting [varchar(3)]` khi khởi động. Đã fix bằng migration mới [V6__fix_currency_column_types.sql](./src/main/resources/db/migration/V6__fix_currency_column_types.sql) (không sửa lại `V1`/`V4` đã apply).
- **JPQL `(:param IS NULL OR field = :param)` vỡ trên Postgres khi filter rỗng thật sự**: compile/test-mock đều pass, nhưng gọi API thật với filter bỏ trống thì Postgres báo `could not determine data type of parameter $N` (SQLState 42P18) — driver không suy ra được kiểu dữ liệu cho bind parameter khi nó chỉ xuất hiện trong so sánh `IS NULL`. Đã chuyển `TripRepository.search` và `ExpenseRepository.filter` sang **JPA Specification** ([TripSpecifications](./src/main/java/com/selfutil/travelmanager/trip/repository/TripSpecifications.java), [ExpenseSpecifications](./src/main/java/com/selfutil/travelmanager/trip/repository/ExpenseSpecifications.java)) — mỗi filter tùy chọn chỉ được thêm vào khi có giá trị, không bao giờ bind `NULL` mơ hồ. Lưu ý phát sinh thêm: `Specification.and(null)` ở version này ném `IllegalArgumentException` thay vì coi như identity — factory method phải luôn trả về 1 `Specification` (không trả `null`), bản thân lambda bên trong trả `null` Predicate khi không cần filter.
- **Redis health indicator lỗi trên Windows redis-server** — đã tắt sẵn từ đầu (`management.health.redis.enabled: false`), cùng nguyên nhân đã ghi trong [user-service/README.md](../user-service/README.md).
- **`GlobalExceptionHandler` nuốt exception không log** + **`NoResourceFoundException` bị bắt nhầm thành 500 thay vì 404** — phát hiện khi verify gateway-service, cùng bug với user-service, fix tương tự (xem [user-service/README.md](../user-service/README.md)).

**Bài học chung (áp dụng cho gateway-service, đã xác nhận đúng khi làm gateway):** cả 2 bug Postgres ở trên (`V1`/`V4` currency type, JPQL `IS NULL`) đều compile sạch, unit test (mock) xanh, và chỉ lộ ra khi chạy thật với DB thật + gọi API thật. Luôn dành thời gian chạy end-to-end với dữ liệu thật trước khi coi một tính năng là xong.

**Lưu ý khi test thủ công qua Git Bash trên Windows với nội dung tiếng Việt:** truyền chuỗi có dấu trực tiếp qua `curl -d '{"name":"Đà Lạt"}'` (đối số dòng lệnh) có thể bị mangle encoding UTF-8 tùy codepage của `curl.exe`/terminal, khiến API trả `500 Invalid UTF-8 middle byte` — **đây không phải bug của API**, đã xác nhận lại bằng cách thử với chuỗi ASCII thì thành công ngay, và dùng `curl --data-binary @file.json` (file UTF-8 thật) cho các trường hợp có dấu thì cũng chạy đúng. Luôn dùng `--data-binary @file` khi test body có tiếng Việt qua Git Bash, đừng vội kết luận là lỗi API.
