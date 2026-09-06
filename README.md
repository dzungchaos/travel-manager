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
- [x] Unit test (9 test, `mvn test` xanh): `SyncServiceTest` (5 test cho các quy tắc merge), `SummaryServiceTest` (4 test)
- [x] **Verify thật end-to-end qua Gateway** — xem bên dưới

### Verify thực tế

Chạy thật cả 4 service + PostgreSQL, đăng nhập bằng tài khoản thật rồi kiểm tra qua Gateway: seed 10 danh mục mặc định → tạo giao dịch thu/chi (kể cả ghi chú tiếng Việt có dấu, xác nhận không mojibake) → chặn đúng khoản chi gán vào danh mục thu (400) → lọc theo `kind`/`categoryId` → thống kê đúng số (thu 20.000.000, chi 1.000.000, số dư 19.000.000, phần trăm danh mục 75%) → đẩy bản ghi tạo lúc offline (giữ nguyên UUID client sinh) → đẩy bản sửa **cũ hơn** và xác nhận server giữ bản của mình (last-write-wins) → delta pull không gửi lại dữ liệu cũ → replay xoá offline.

### Bug thật phát hiện qua verify (không lộ khi compile/unit test)

- **`(:param IS NULL OR cột = :param)` trong JPQL làm PostgreSQL sập** với lỗi `could not determine data type of parameter` — Postgres không suy được kiểu của tham số khi so sánh với `NULL`. Đã đổi sang **JPA Specification** (`TransactionSpecifications`): mỗi bộ lọc là một predicate riêng, bộ lọc không truyền thì không sinh SQL nào cả. Cách này còn dễ mở rộng hơn khi thêm bộ lọc mới.
- **JSON hỏng/sai encoding trả về 500 thay vì 400** — làm người debug đi soi server trong khi lỗi nằm ở payload. Đã thêm handler cho `HttpMessageNotReadableException`.
