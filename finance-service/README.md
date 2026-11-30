# finance-service

Quản lý **chi tiêu cá nhân** (thu/chi hằng ngày) — tách bạch hoàn toàn với quản lý chuyến đi ở `trip-service`: khác bounded context, khác repo, khác schema. Chung 1 PostgreSQL database (`travel_manager`) nhưng schema riêng `finance_service`, đúng nguyên tắc ở `docs/CLAUDE.md` §4.2.

Điểm khác biệt lớn nhất so với 2 service kia: service này được thiết kế để phục vụ client **offline-first** — điện thoại ghi chi tiêu khi không có mạng, đồng bộ lên sau.

## Yêu cầu

- Java 21, Maven 3.9+
- PostgreSQL đang chạy ở port 5433 (dùng chung với các service khác)
- `JWT_PUBLIC_KEY` — dán y hệt giá trị của `user-service` (service này chỉ verify token, không ký)

## Cấu hình & chạy

```bash
cp .env.example .env    # điền JWT_PUBLIC_KEY từ user-service/.env
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

Mặc định chạy ở `http://localhost:8283`. Hoặc dùng `docs/start-all.bat` để bật cùng toàn bộ hệ thống.

```bash
curl http://localhost:8283/actuator/health
```

## API

Tất cả đều dưới `/api/v1/finance`, đi qua Gateway ở `http://localhost:8280`, yêu cầu `Authorization: Bearer <access_token>`.

**Danh mục**
- `GET /categories` — danh sách danh mục (lần gọi đầu tiên của mỗi user sẽ **tự seed 10 danh mục mặc định**)
- `POST /categories` — `{name, kind, icon}` → 201
- `PUT /categories/{id}`, `DELETE /categories/{id}` (xoá mềm)

**Giao dịch**
- `GET /transactions?from=&to=&kind=&categoryId=` — mọi bộ lọc đều tuỳ chọn
- `POST /transactions` — `{kind, amount, currency, categoryId?, occurredAt?, note?}` → 201
- `PUT /transactions/{id}`, `DELETE /transactions/{id}` (xoá mềm)

**Thống kê**
- `GET /summary?from=&to=` — tổng thu/chi/số dư **theo từng loại tiền tệ** + phân bổ theo danh mục kèm phần trăm

**Đồng bộ offline**
- `POST /sync` — đẩy thay đổi local + kéo thay đổi từ server trong 1 lượt. Xem mục dưới.

## Luồng nghiệp vụ chi tiết

Quy ước đọc: mỗi luồng theo đúng thứ tự **người dùng thao tác trên màn hình nào (Client) → gọi API nào → finance-service xử lý ra sao (class/method) → có gọi service khác không → DB đọc/ghi gì → trả lời về Client → Client hiển thị gì**. `finance-service` không gọi bất kỳ service nào khác (không Redis, không REST tới service khác — chỉ tự verify JWT tại chỗ bằng public key), nên bước "gọi service khác" ở mọi luồng dưới đây đều là "không".

Hai client gọi **hai bộ endpoint khác nhau cho cùng một dữ liệu**, đúng theo thiết kế của service này:
- **`web-app`** (`src/pages/finance/FinancePage.jsx`, không offline-first) gọi thẳng các endpoint CRUD/`summary` qua `src/api/financeApi.js`.
- **`mobile-app`** (`src/features/finance/`, offline-first) **chỉ gọi duy nhất `POST /sync`** qua `src/features/finance/api/financeApi.ts` — mọi thao tác người dùng trên mobile đều ghi/đọc SQLite cục bộ trước, `financeSyncService.ts` mới là thứ gọi mạng, chạy nền và độc lập với thao tác người dùng. Vì vậy các luồng CRUD dưới đây mô tả theo `web-app`; luồng sync riêng ở mục 4 mô tả cách mobile-app đưa cùng những thay đổi đó lên server.

### 1. Danh mục (Category)

**1.1 Xem danh sách danh mục (kèm tự seed lần đầu)**
1. Người dùng mở trang "Chi tiêu cá nhân" (`FinancePage`) trên web-app; hook `useFinanceCategories` chạy khi mount.
2. Client gọi `GET /api/v1/finance/categories` (`financeApi.listCategories`) qua Gateway, kèm `Authorization: Bearer <access_token>`.
3. `CategoryController.list` lấy `userId` từ JWT (`AuthUtils.currentUserId`) rồi gọi `CategoryService.listCategories(userId)`.
4. Service kiểm tra `CategoryRepository.existsByUserId(userId)`; nếu đây là lần đầu của user (kể cả danh mục đã xoá mềm cũng tính là "đã có"), gọi `DefaultCategoryProvider.createFor(userId)` sinh 10 danh mục mặc định rồi `categoryRepository.saveAll(...)` — **ghi DB**: 10 dòng `INSERT` vào `category`.
5. Đọc DB: `categoryRepository.findByUserIdAndDeletedAtIsNullOrderByNameAsc(userId)` — danh mục còn hiệu lực, sắp theo tên.
6. Trả về 200 với danh sách `CategoryResponse[]`.
7. Client hiển thị trong bộ lọc, form tạo/sửa giao dịch, và `CategoryManagerDrawer`.

**1.2 Tạo danh mục**
1. Người dùng mở `CategoryManagerDrawer`, điền tên/loại/icon, bấm "Thêm".
2. Client gọi `POST /api/v1/finance/categories` (`financeApi.createCategory`) với `{name, kind, icon}`.
3. `CategoryController.create` → `CategoryService.createCategory` sinh UUID mới, gán `userId`, gọi `apply(...)` (đặt `clientUpdatedAt = now`, copy field).
4. Ghi DB: `INSERT` 1 dòng vào `category` (qua `@PrePersist` của `SyncableEntity`, `updated_at`/`created_at` do server tự stamp).
5. Trả 201 với danh mục vừa tạo.
6. Client thêm ngay vào danh sách hiển thị trong drawer và các bộ chọn danh mục khác (sau khi `reloadCategories`).

**1.3 Sửa danh mục**
1. Người dùng sửa tên/loại/icon trong `CategoryManagerDrawer`, bấm "Lưu".
2. Client gọi `PUT /api/v1/finance/categories/{id}` với `{name, kind, icon}`.
3. `CategoryController.update` → `CategoryService.updateCategory` → `requireOwned` (404 nếu không thuộc user) → `apply(...)`.
4. Ghi DB: `UPDATE category` (bump `updated_at` qua `@PreUpdate`, bump `clientUpdatedAt` = thời điểm sửa online).
5. Trả 200 với danh mục đã cập nhật.
6. Client cập nhật dòng tương ứng trong danh sách.

**1.4 Xoá danh mục (mềm)**
1. Người dùng bấm "Xoá" trên một danh mục, xác nhận trong dialog.
2. Client gọi `DELETE /api/v1/finance/categories/{id}`.
3. `CategoryController.delete` → `CategoryService.deleteCategory` → `requireOwned`, rồi set `deletedAt = now()` (bỏ qua nếu đã xoá — idempotent).
4. Ghi DB: `UPDATE category SET deleted_at = ...` — **không** `DELETE` dòng, và **không** đụng tới các `money_transaction` đang trỏ tới danh mục này (chúng vẫn giữ `category_id` cũ, xem 16.2 trong `docs/ARCHITECTURE.md`).
5. Trả 204 không nội dung.
6. Client gỡ danh mục khỏi các bộ chọn; các giao dịch cũ vẫn hiển thị đúng tên danh mục cũ trong lịch sử/thống kê (vì `SummaryService` đọc `CategoryRepository.findByUserId` — không lọc `deletedAt`).

### 2. Giao dịch (MoneyTransaction)

**2.1 Xem/lọc danh sách giao dịch**
1. Người dùng mở tab "Giao dịch", hoặc đổi tháng/bộ lọc loại/danh mục qua `TransactionFilterBar`.
2. Client gọi `GET /api/v1/finance/transactions?from=&to=&kind=&categoryId=` (`financeApi.listTransactions`) — mọi filter tuỳ chọn.
3. `TransactionController.search` → `TransactionService.search` → `TransactionSpecifications.matching(...)` ghép các predicate (chỉ áp filter nào có giá trị).
4. Đọc DB: `SELECT` từ `money_transaction` qua Specification (luôn kèm `user_id = ? AND deleted_at IS NULL`), sắp `occurred_at DESC`.
5. Trả 200 với `TransactionResponse[]`.
6. Client render `TransactionTable`.

**2.2 Tạo giao dịch**
1. Người dùng bấm "Thêm giao dịch", điền form (`TransactionFormModal`): loại thu/chi, số tiền, tiền tệ, danh mục (tuỳ chọn, đã được form tự lọc theo đúng loại thu/chi), thời điểm, ghi chú.
2. Client gọi `POST /api/v1/finance/transactions` với `{kind, amount, currency, categoryId?, occurredAt?, note?}`.
3. `TransactionController.create` → `TransactionService.create` → `apply(...)`: nếu có `categoryId`, gọi `CategoryService.isUsableCategory(userId, categoryId, kind)` để chặn gán khoản chi vào danh mục thu (và ngược lại) — không hợp lệ thì ném `InvalidTransactionException` (400) **trước khi** chạm DB.
4. Ghi DB: `INSERT` vào `money_transaction`.
5. Trả 201 với giao dịch vừa tạo.
6. Client thêm dòng mới vào bảng, làm mới tổng số dư/thống kê (`refreshAll`).

**2.3 Sửa giao dịch**
1. Người dùng bấm "Sửa" trên một dòng giao dịch, chỉnh form, bấm "Lưu".
2. Client gọi `PUT /api/v1/finance/transactions/{id}` với cùng shape `TransactionRequest`.
3. `TransactionController.update` → `TransactionService.update` → `requireOwned` (404 nếu không thuộc user hoặc đã xoá) → `apply(...)` (cùng validation danh mục như tạo mới).
4. Ghi DB: `UPDATE money_transaction`.
5. Trả 200 với giao dịch đã cập nhật.
6. Client cập nhật dòng tương ứng, làm mới thống kê.

**2.4 Xoá giao dịch (mềm)**
1. Người dùng bấm "Xoá" trên một dòng, xác nhận.
2. Client gọi `DELETE /api/v1/finance/transactions/{id}`.
3. `TransactionController.delete` → `TransactionService.delete` → `requireOwned`, set `deletedAt = now()` (idempotent nếu đã xoá).
4. Ghi DB: `UPDATE money_transaction SET deleted_at = ...` (giữ lại để có thể replay sang thiết bị khác qua `/sync`).
5. Trả 204 không nội dung.
6. Client gỡ dòng khỏi bảng, làm mới thống kê.

### 3. Thống kê (Summary)

1. Người dùng mở tab "Thống kê", hoặc đổi tháng bằng bộ điều hướng tháng (`monthOffset`).
2. Client gọi `GET /api/v1/finance/summary?from=&to=` (`financeApi.getSummary`) — `from`/`to` là ranh giới tháng tính theo timezone trình duyệt.
3. `SummaryController.summary` → `SummaryService.summarise(userId, from, to)`.
4. Đọc DB: `MoneyTransactionRepository.findAll` qua `TransactionSpecifications.matching` (không lọc `kind`/`categoryId`, lấy cả kỳ) + `CategoryRepository.findByUserId` (lấy cả danh mục đã xoá, để còn tên hiển thị cho giao dịch cũ).
5. Tính toán **hoàn toàn trong Java** (không phải SQL `GROUP BY`): `totalsPerCurrency` cộng thu/chi/số dư riêng theo từng tiền tệ (không quy đổi — service này không có nguồn tỷ giá); `breakdown` gom theo (danh mục, loại, tiền tệ) rồi tính phần trăm trên tổng cùng loại+cùng tiền tệ.
6. Trả 200 với `{from, to, totals[], byCategory[]}`.
7. Client (web-app) vẽ thẻ tổng thu/chi/số dư theo từng tiền tệ và biểu đồ `CategoryBreakdownChart` (lọc tiếp theo Thu/Chi bằng state cục bộ `statsKind`).

> **mobile-app không gọi endpoint này.** Màn `StatisticsScreen` của mobile tính lại y hệt các quy tắc trên (`financeSummary.ts`) bằng JS, trên dữ liệu SQLite cục bộ — bắt buộc phải vậy để màn thống kê vẫn chạy được khi offline. Tránh trùng lặp logic là lý do web-app gọi `/summary` thay vì tự tính lại ở client — xem `docs/ARCHITECTURE.md` §16.3.

### 4. Đồng bộ offline (mobile-app) — push, pull, merge trong một round-trip

Đây là luồng duy nhất `mobile-app` dùng cho **mọi** thao tác đọc/ghi chi tiêu cá nhân — không có luồng CRUD trực tiếp nào từ mobile tới các endpoint ở mục 1–2.

1. **Người dùng thao tác trên mobile, kể cả khi không có mạng**: thêm/sửa/xoá danh mục (`CategoryManagerScreen`) hoặc giao dịch (`TransactionFormScreen`/`TransactionListScreen`). Mỗi thao tác ghi ngay vào SQLite cục bộ (`financeLocalStore.ts`) với `pendingSync = 1` và `id` là UUID sinh tại chỗ (`financeFactories.ts`) — màn hình đọc lại từ SQLite ngay lập tức, không chờ mạng.
2. **`financeSyncService.ts` tự kích hoạt** (không phải một nút người dùng bấm) khi: mạng chuyển từ mất sang có (`NetInfo`), app quay lại foreground (`AppState`), hoặc người dùng kéo để làm mới danh sách.
3. Client đọc từ SQLite: mọi dòng `pendingSync = 1` (danh mục + giao dịch) và watermark `lastSyncedAt` đã lưu từ lần đồng bộ trước (`null` nếu chưa từng đồng bộ).
4. Client gọi **`POST /api/v1/finance/sync`** (`financeApi.sync`, endpoint duy nhất mobile gọi) với `{lastSyncedAt, categories[], transactions[]}` — mỗi thay đổi mang **toàn bộ state hiện tại** (không phải diff) kèm `updatedAt` (giờ thiết bị lúc sửa) và `deletedAt`.
5. `SyncController.sync` → `SyncService.sync(userId, request)`, chạy trong **một transaction DB duy nhất**:
   - Kiểm tra tổng số thay đổi ≤ `MAX_CHANGES_PER_REQUEST` (1000), quá thì 400 và không ghi gì.
   - **Merge từng danh mục** (`applyCategoryChanges`): với mỗi thay đổi, so `clientUpdatedAt` gửi lên với `clientUpdatedAt` đang lưu trên server (nếu dòng đã tồn tại) — server thắng nếu bản server không cũ hơn (last-write-wins); ngược lại ghi đè, `updatedAt` do `@PrePersist`/`@PreUpdate` của `SyncableEntity` tự stamp bằng giờ server (không lấy từ client).
   - **Merge từng giao dịch** (`applyTransactionChanges`): cùng thuật toán, cộng thêm bước `resolveCategoryId` — nếu `categoryId` gửi lên không phải danh mục còn sống, thuộc đúng user, và đúng loại thu/chi, server âm thầm hạ về `null` (chưa phân loại) thay vì từ chối cả lượt đồng bộ, giữ đúng quy tắc "khoản chi không được gán danh mục thu" mà `TransactionService` đã chặn ở đường CRUD (xem mục Đã sửa bên dưới).
   - **Đọc DB (pull)**: `categoryRepository.findByUserIdAndUpdatedAtGreaterThan` + `transactionRepository.findByUserIdAndUpdatedAtGreaterThan`, mốc so sánh là `since = lastSyncedAt` (hoặc `Instant.EPOCH` nếu `null`) — bao gồm cả các dòng vừa merge ở bước trên, để thiết bị biết được phiên bản server nếu chính nó vừa thua một xung đột.
   - `syncedAt = Instant.now()` được lấy **trước** khi chạy 2 query pull ở trên (không phải sau) — xem lý do ở mục "Cơ chế đồng bộ offline" bên dưới.
6. Trả 200 với `{syncedAt, categories[], transactions[]}`.
7. Client (`financeSyncService.ts`), trong **một transaction SQLite**: ghi các bản ghi server trả về vào local store (bỏ qua dòng nào cục bộ vẫn đang `pendingSync = 1`, vì thay đổi đó sẽ đi trong lượt kế tiếp — tránh mất sửa đổi người dùng vừa gõ xong trong lúc đồng bộ), xoá cờ `pendingSync` khỏi các dòng vừa đẩy thành công, lưu `syncedAt` làm `lastSyncedAt` mới.
8. Client hiển thị: danh sách/thống kê **không đổi giao diện** ở bước này — chúng đã hiển thị đúng ngay từ bước 1 (đọc SQLite); đồng bộ chỉ ảnh hưởng một thanh trạng thái nhỏ ở đầu màn hình.

> **Seed danh mục mặc định cho cả 2 nhánh:** logic seed (mục 1.1) nằm ở `CategoryService.ensureDefaultCategoriesSeeded` — được gọi từ cả `listCategories` (nhánh CRUD, web-app dùng) **và** từ `SyncService.sync` ngay trước khi chạy pull (nhánh `/sync`, mobile-app dùng). Trước đây chỉ `listCategories` gọi tới, nên người dùng **chỉ dùng mobile, chưa từng mở web-app**, không bao giờ được tự tạo 10 danh mục mặc định — phát hiện khi rà soát coding-principles 2026-09-08, đã sửa (xem mục bug bên dưới).

## Cơ chế đồng bộ offline (phần cốt lõi)

Thiết kế xoay quanh 3 quyết định:

1. **Khoá chính là UUID do client sinh.** Một bản ghi tạo lúc offline đã có sẵn danh tính cuối cùng, nên khi đồng bộ chỉ cần upsert — không phải "tạo rồi sửa lại id ở local".
2. **Xoá mềm (`deleted_at`).** Xoá lúc offline phải replay được lên server rồi sang các thiết bị khác; xoá cứng thì không còn gì để replay và bản ghi sẽ "sống lại" ở lần kéo dữ liệu sau.
3. **Hai mốc thời gian tách bạch** — đây là chỗ dễ sai nhất:
   - `updated_at` **luôn là đồng hồ server**, dùng làm watermark cho delta pull. Nếu lưu đồng hồ của điện thoại vào đây, một máy lệch giờ có thể ghi bản ghi ở tương lai/quá khứ và làm nó vô hình với mọi thiết bị khác.
   - `client_updated_at` là lúc người dùng sửa trên máy, **chỉ** dùng để phân xử last-write-wins.

**Quy tắc xử lý xung đột: last-write-wins theo `client_updated_at`.** Đây là lựa chọn phù hợp chứ không phải làm cho nhanh: dữ liệu thuộc về đúng 1 người, nên xung đột thật chỉ xảy ra khi chính người đó sửa cùng một bản ghi trên 2 máy mà ít nhất 1 máy đang offline. Giải pháp phức tạp hơn (merge theo field, vector clock) tốn nhiều công mà vẫn cần con người quyết định khi hoà.

Toàn bộ 1 lượt đồng bộ chạy trong **1 transaction**, và `syncedAt` được lấy **trước** khi đọc dữ liệu trả về (lấy sau sẽ có nguy cơ bỏ sót vĩnh viễn bản ghi do thiết bị khác ghi xen vào; lấy trước thì tệ nhất chỉ là gửi lại bản ghi client đã có — vô hại vì merge idempotent).

## Trạng thái hiện tại

- [x] Entity/Repository + Flyway migration `V1` (schema `finance_service`)
- [x] CRUD danh mục + giao dịch, seed danh mục mặc định cho user mới
- [x] Validation: chặn gán khoản chi vào danh mục thu (và ngược lại) — nếu lọt sẽ làm sai mọi báo cáo về sau
- [x] Thống kê theo tháng: tổng thu/chi/số dư theo từng tiền tệ + phân bổ theo danh mục
- [x] Endpoint `/sync` với last-write-wins, delta pull, replay xoá mềm
- [x] Unit test (11 test, `mvn test` xanh): `SyncServiceTest` (7 test cho các quy tắc merge, gồm cả test danh mục sai loại bị hạ về "chưa phân loại" khi đẩy qua `/sync`), `SummaryServiceTest` (4 test)
- [x] **Verify thật end-to-end qua Gateway** — xem bên dưới

### Verify thực tế

Chạy thật cả 4 service + PostgreSQL, đăng nhập bằng tài khoản thật rồi kiểm tra qua Gateway: seed 10 danh mục mặc định → tạo giao dịch thu/chi (kể cả ghi chú tiếng Việt có dấu, xác nhận không mojibake) → chặn đúng khoản chi gán vào danh mục thu (400) → lọc theo `kind`/`categoryId` → thống kê đúng số (thu 20.000.000, chi 1.000.000, số dư 19.000.000, phần trăm danh mục 75%) → đẩy bản ghi tạo lúc offline (giữ nguyên UUID client sinh) → đẩy bản sửa **cũ hơn** và xác nhận server giữ bản của mình (last-write-wins) → delta pull không gửi lại dữ liệu cũ → replay xoá offline.

### Bug thật phát hiện qua verify (không lộ khi compile/unit test)

- **`(:param IS NULL OR cột = :param)` trong JPQL làm PostgreSQL sập** với lỗi `could not determine data type of parameter` — Postgres không suy được kiểu của tham số khi so sánh với `NULL`. Đã đổi sang **JPA Specification** (`TransactionSpecifications`): mỗi bộ lọc là một predicate riêng, bộ lọc không truyền thì không sinh SQL nào cả. Cách này còn dễ mở rộng hơn khi thêm bộ lọc mới.
- **JSON hỏng/sai encoding trả về 500 thay vì 400** — làm người debug đi soi server trong khi lỗi nằm ở payload. Đã thêm handler cho `HttpMessageNotReadableException`.

### Bug phát hiện qua rà soát coding-principles (2026-09-08)

- **`/sync` không chặn khoản chi gán vào danh mục thu, dù `/transactions` (CRUD) đã chặn.** `CategoryService.isUsableCategory` được viết sẵn để dùng ở nhiều nơi (Javadoc cũ đã ghi "exposed for TransactionService's validation"), nhưng `SyncService.applyTransactionChanges` merge thẳng `categoryId` từ client mà không gọi nó — một client lỗi hoặc cũ có thể lách qua đường `/sync` để tạo đúng tình huống mà README này (và `docs/ARCHITECTURE.md` §16.2) khẳng định là bị chặn "ngay từ backend". Đã sửa: `SyncService` giờ tiêm `CategoryService` và gọi `isUsableCategory` cho mỗi giao dịch được đẩy lên; nếu danh mục không hợp lệ cho đúng loại thu/chi, hạ `categoryId` về `null` (chưa phân loại) thay vì từ chối cả lượt đồng bộ — nhất quán với cách một `categoryId` không tồn tại (dangling, do 2 bản ghi đồng bộ lệch thứ tự) đã được dung nạp từ trước. Có test hồi quy `sync_pushedTransactionWithKindMismatchedCategory_isDowngradedToUncategorised` trong `SyncServiceTest`.
- **Danh mục mặc định không tự seed cho người dùng chỉ dùng mobile-app.** Logic seed chỉ nằm trong `CategoryService.listCategories` (nhánh `GET /categories`, web-app gọi); `SyncService`'s pull đọc thẳng repository, không đi qua đó. Đã tách seed thành `CategoryService.ensureDefaultCategoriesSeeded` (idempotent, dùng chung) và gọi nó ở đầu `SyncService.sync` (trước khi đọc pull) — xem lưu ý cuối mục 4 ở trên.
