# API Reference — travel-manager

Mô tả toàn bộ REST API của hệ thống, tổng hợp từ code thật của `user-service` và `trip-service` (không phải spec lý thuyết). Mọi client (web/wap/mobile) gọi **duy nhất qua Gateway** — không gọi thẳng 2 service này.

- **Base URL (local)**: `http://localhost:8280`
- **Base URL (khi bật Cloudflare Tunnel)**: xem `web-app/README.md` — đổi mỗi lần tunnel khởi động lại.
- Tất cả request/response body đều là JSON.
- Endpoint cần đăng nhập gửi header: `Authorization: Bearer <accessToken>`.

Xem thêm bản Postman Collection sẵn sàng import tại [postman/travel-manager.postman_collection.json](postman/travel-manager.postman_collection.json).

## Định tuyến & xác thực tại Gateway

| Path prefix | Forward tới | Cần JWT? |
|---|---|---|
| `/api/v1/auth/**` | user-service | Không |
| `/api/v1/admin/**` | user-service | Không (gateway chỉ forward nguyên trạng; user-service tự kiểm tra header `X-Admin-Key`) |
| `/api/v1/users/**` | user-service | Có |
| `/api/v1/friends/**` | user-service | Có |
| `/api/v1/trips/**` (bao gồm `/members`, `/expenses`, `/places`, `/settlement`) | trip-service | Có |

---

## 1. Auth (`/api/v1/auth`) — user-service, không cần JWT

### `POST /api/v1/auth/register`
Đăng ký tài khoản mới.

**Body**
```json
{
  "phoneNumber": "0900000001",
  "password": "secret123",
  "displayName": "Nguyễn Văn A"
}
```
- `phoneNumber`: bắt buộc, regex `^[0-9+][0-9]{7,14}$`, phải chưa tồn tại.
- `password`: bắt buộc, 6–100 ký tự.
- `displayName`: bắt buộc, tối đa 100 ký tự.

**Response `201`**
```json
{ "accessToken": "...", "refreshToken": "..." }
```

```bash
curl -X POST http://localhost:8280/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"phoneNumber":"0900000001","password":"secret123","displayName":"Nguyễn Văn A"}'
```

### `POST /api/v1/auth/login`
**Body**: `{ "phoneNumber": "...", "password": "..." }` → **Response `200`**: `AuthResponse` (như trên).

```bash
curl -X POST http://localhost:8280/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"phoneNumber":"0900000001","password":"secret123"}'
```

### `POST /api/v1/auth/refresh`
Refresh token dùng 1 lần (rotate) — mỗi lần refresh trả về accessToken + refreshToken **mới**, refreshToken cũ bị thu hồi.

**Body**: `{ "refreshToken": "..." }` → **Response `200`**: `AuthResponse`.

```bash
curl -X POST http://localhost:8280/api/v1/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"<refresh_token>"}'
```

### `POST /api/v1/auth/forgot-password`
Không có luồng OTP — chỉ tạo yêu cầu (TTL trong Redis) và báo admin qua Telegram Bot.

**Body**: `{ "phoneNumber": "..." }` → **Response `202`**, không có body.

```bash
curl -X POST http://localhost:8280/api/v1/auth/forgot-password \
  -H "Content-Type: application/json" \
  -d '{"phoneNumber":"0900000001"}'
```

---

## 2. Users (`/api/v1/users`) — user-service, **cần JWT**

### `GET /api/v1/users/me`
Thông tin cá nhân của chính mình.

**Response `200`**
```json
{ "id": 1, "phoneNumber": "0900000001", "displayName": "Nguyễn Văn A", "avatarUrl": null, "createdAt": "2026-08-21T10:00:00Z" }
```

```bash
curl http://localhost:8280/api/v1/users/me \
  -H "Authorization: Bearer <accessToken>"
```

### `PUT /api/v1/users/me`
Cập nhật hồ sơ.

**Body**: `{ "displayName": "Tên mới", "avatarUrl": "https://..." }` (`displayName` bắt buộc, `avatarUrl` tùy chọn, tối đa 500 ký tự) → **Response `200`**: `UserProfileResponse`.

```bash
curl -X PUT http://localhost:8280/api/v1/users/me \
  -H "Authorization: Bearer <accessToken>" -H "Content-Type: application/json" \
  -d '{"displayName":"Tên mới","avatarUrl":null}'
```

### `PUT /api/v1/users/me/password`
Đổi mật khẩu (yêu cầu đúng mật khẩu cũ).

**Body**: `{ "oldPassword": "...", "newPassword": "..." }` (`newPassword` 6–100 ký tự) → **Response `204`**, không có body.

```bash
curl -X PUT http://localhost:8280/api/v1/users/me/password \
  -H "Authorization: Bearer <accessToken>" -H "Content-Type: application/json" \
  -d '{"oldPassword":"secret123","newPassword":"newsecret456"}'
```

### `GET /api/v1/users/{id}`
Xem hồ sơ công khai của người dùng khác (không lộ số điện thoại).

**Response `200`**: `{ "id": 2, "displayName": "...", "avatarUrl": null }`

```bash
curl http://localhost:8280/api/v1/users/2 \
  -H "Authorization: Bearer <accessToken>"
```

### `GET /api/v1/users/search?phone=`
Tìm người dùng theo **số điện thoại chính xác** — dùng cho luồng "tìm để gửi lời mời kết bạn".

**Response `200`**: `PublicUserResponse` (như trên).

```bash
curl "http://localhost:8280/api/v1/users/search?phone=0900000002" \
  -H "Authorization: Bearer <accessToken>"
```

---

## 3. Friends (`/api/v1/friends`) — user-service, **cần JWT**

### `GET /api/v1/friends`
Danh sách bạn bè đã chấp nhận.

```bash
curl http://localhost:8280/api/v1/friends \
  -H "Authorization: Bearer <accessToken>"
```

### `GET /api/v1/friends/search?name=`
Tìm trong danh sách bạn bè hiện có theo tên — dùng khi thêm thành viên vào chuyến đi (khác với `/users/search?phone=` ở trên, vốn dùng để tìm người lạ để gửi lời mời).

```bash
curl "http://localhost:8280/api/v1/friends/search?name=Anh" \
  -H "Authorization: Bearer <accessToken>"
```

### `GET /api/v1/friends/requests`
Danh sách lời mời kết bạn đang chờ (gửi đến mình).

```bash
curl http://localhost:8280/api/v1/friends/requests \
  -H "Authorization: Bearer <accessToken>"
```

### `POST /api/v1/friends/requests`
Gửi lời mời kết bạn — theo `phoneNumber` (ưu tiên) hoặc `displayName`.

**Body**: `{ "phoneNumber": "0900000002" }` → **Response `201`**
```json
{ "friendshipId": 5, "userId": 2, "displayName": "...", "phoneNumber": "0900000002", "status": "PENDING" }
```

```bash
curl -X POST http://localhost:8280/api/v1/friends/requests \
  -H "Authorization: Bearer <accessToken>" -H "Content-Type: application/json" \
  -d '{"phoneNumber":"0900000002"}'
```

### `PUT /api/v1/friends/requests/{id}/accept`
Chấp nhận lời mời (`{id}` = `friendshipId`) → **Response `200`**: `FriendResponse` (status `ACCEPTED`).

```bash
curl -X PUT http://localhost:8280/api/v1/friends/requests/5/accept \
  -H "Authorization: Bearer <accessToken>"
```

### `PUT /api/v1/friends/requests/{id}/reject`
Từ chối lời mời → **Response `204`**.

```bash
curl -X PUT http://localhost:8280/api/v1/friends/requests/5/reject \
  -H "Authorization: Bearer <accessToken>"
```

### `DELETE /api/v1/friends/{id}`
Hủy kết bạn (`{id}` = `friendshipId`) → **Response `204`**.

```bash
curl -X DELETE http://localhost:8280/api/v1/friends/5 \
  -H "Authorization: Bearer <accessToken>"
```

---

## 4. Admin (`/api/v1/admin`) — user-service, xác thực bằng `X-Admin-Key`, **không dùng JWT**

Gateway chỉ forward nguyên trạng, không tự áp JWT filter cho prefix này.

### `POST /api/v1/admin/reset-password`
Reset mật khẩu cho người dùng quên mật khẩu — cần `phoneNumber` hoặc `requestId` (ít nhất 1 trong 2).

**Response `200`**: `{ "phoneNumber": "0900000001", "newPassword": "aB3xY9kP" }` — mật khẩu mới dạng plain-text, admin tự báo lại cho người dùng.

```bash
curl -X POST http://localhost:8280/api/v1/admin/reset-password \
  -H "X-Admin-Key: <ADMIN_API_KEY>" -H "Content-Type: application/json" \
  -d '{"phoneNumber":"0900000001"}'
```

---

## 5. Trips (`/api/v1/trips`) — trip-service, **cần JWT**

### `POST /api/v1/trips`
Tạo chuyến đi mới (người tạo tự động là thành viên đầu tiên).

**Body**
```json
{ "name": "Đà Lạt 2026", "startDate": "2026-09-01", "endDate": "2026-09-05", "defaultCurrency": "VND" }
```
`defaultCurrency`: mã 3 ký tự (VD `VND`, `USD`).

**Response `201`**
```json
{ "id": 1, "name": "Đà Lạt 2026", "startDate": "2026-09-01", "endDate": "2026-09-05", "defaultCurrency": "VND", "ownerId": 1, "memberCount": 1, "createdAt": "2026-08-22T09:00:00Z" }
```

```bash
curl -X POST http://localhost:8280/api/v1/trips \
  -H "Authorization: Bearer <accessToken>" -H "Content-Type: application/json" \
  -d '{"name":"Đà Lạt 2026","startDate":"2026-09-01","endDate":"2026-09-05","defaultCurrency":"VND"}'
```

### `GET /api/v1/trips?name=&startDate=&endDate=`
Tìm kiếm/lọc chuyến đi (chỉ trong các chuyến mình là thành viên). Tất cả query param tùy chọn.

```bash
curl "http://localhost:8280/api/v1/trips?name=Đà+Lạt&startDate=2026-01-01&endDate=2026-12-31" \
  -H "Authorization: Bearer <accessToken>"
```

### `GET /api/v1/trips/{tripId}`
Chi tiết 1 chuyến đi.

```bash
curl http://localhost:8280/api/v1/trips/1 \
  -H "Authorization: Bearer <accessToken>"
```

---

## 6. Trip Members (`/api/v1/trips/{tripId}/members`) — trip-service, **cần JWT**

### `POST /api/v1/trips/{tripId}/members`
Thêm thành viên — `friendUserId` **phải** là bạn bè đã chấp nhận của người gọi (trip-service gọi ngược sang user-service kiểm tra).

**Body**: `{ "friendUserId": 2 }` → **Response `201`**
```json
{ "userId": 2, "displayName": "...", "avatarUrl": null, "joinedAt": "2026-08-22T09:05:00Z" }
```

```bash
curl -X POST http://localhost:8280/api/v1/trips/1/members \
  -H "Authorization: Bearer <accessToken>" -H "Content-Type: application/json" \
  -d '{"friendUserId":2}'
```

### `GET /api/v1/trips/{tripId}/members`
Danh sách thành viên.

```bash
curl http://localhost:8280/api/v1/trips/1/members \
  -H "Authorization: Bearer <accessToken>"
```

---

## 7. Expenses (`/api/v1/trips/{tripId}/expenses`) — trip-service, **cần JWT**

### `POST /api/v1/trips/{tripId}/expenses`
Tạo khoản chi. Nhiều field tùy chọn với fallback:
- `category` bỏ trống → tự động gợi ý từ `title` theo từ khóa (`category-keywords.yml`), không khớp thì mặc định `KHAC`.
- `spentAt` bỏ trống → dùng thời điểm hiện tại.
- Chia đều: truyền `participantUserIds` (bỏ trống `splits`) — hệ thống tự chia đều `amount`.
- Chia tùy chỉnh: truyền `splits` (bỏ trống `participantUserIds`) — tổng `splits[].amount` phải khớp `amount`.
- Gắn địa điểm: **tối đa 1 trong 2** — `placeId` (địa điểm có sẵn) hoặc `newPlace` (tạo mới, `createdFrom=EXPENSE`).
- Giá trị hợp lệ của `category`: `DICH_VU`, `AN_UONG`, `DI_LAI`, `VE_VAO_CONG`, `NOI_O`, `KHAC`.

**Body — ví dụ chia đều**
```json
{
  "title": "Ăn tối nhà hàng",
  "amount": 500000,
  "currency": "VND",
  "paidBy": 1,
  "participantUserIds": [1, 2, 3]
}
```

**Body — ví dụ chia tùy chỉnh + gắn địa điểm mới**
```json
{
  "title": "Thuê xe máy",
  "amount": 300000,
  "currency": "VND",
  "category": "DI_LAI",
  "paidBy": 1,
  "splits": [{ "userId": 1, "amount": 150000 }, { "userId": 2, "amount": 150000 }],
  "spentAt": "2026-09-02T08:00:00Z",
  "newPlace": { "name": "Tiệm cho thuê xe ABC", "googleMapsUrl": "https://maps.google.com/?q=..." }
}
```

**Response `201`**
```json
{
  "id": 10, "tripId": 1, "title": "Ăn tối nhà hàng", "amount": 500000, "currency": "VND",
  "category": "AN_UONG", "paidBy": 1, "spentAt": "2026-08-22T12:00:00Z", "placeId": null,
  "splits": [{ "userId": 1, "amount": 166667 }, { "userId": 2, "amount": 166667 }, { "userId": 3, "amount": 166666 }],
  "createdAt": "2026-08-22T12:00:00Z"
}
```

```bash
curl -X POST http://localhost:8280/api/v1/trips/1/expenses \
  -H "Authorization: Bearer <accessToken>" -H "Content-Type: application/json" \
  -d '{"title":"Ăn tối nhà hàng","amount":500000,"currency":"VND","paidBy":1,"participantUserIds":[1,2,3]}'
```

### `GET /api/v1/trips/{tripId}/expenses?category=&fromDate=&toDate=`
Lọc chi tiêu. `fromDate`/`toDate` là ISO-8601 datetime (`Instant`, VD `2026-09-01T00:00:00Z`), `category` là 1 trong 6 giá trị enum ở trên. Tất cả tùy chọn.

```bash
curl "http://localhost:8280/api/v1/trips/1/expenses?category=AN_UONG&fromDate=2026-09-01T00:00:00Z&toDate=2026-09-05T23:59:59Z" \
  -H "Authorization: Bearer <accessToken>"
```

---

## 8. Places (`/api/v1/trips/{tripId}/places`) — trip-service, **cần JWT**

### `POST /api/v1/trips/{tripId}/places`
Tạo địa điểm thủ công (`createdFrom=MANUAL`).

**Body**: `{ "name": "Hồ Xuân Hương", "note": "Đi dạo buổi sáng", "googleMapsUrl": "https://maps.google.com/?q=..." }` (`note` tùy chọn) → **Response `201`**
```json
{ "id": 3, "tripId": 1, "name": "Hồ Xuân Hương", "note": "Đi dạo buổi sáng", "googleMapsUrl": "https://maps.google.com/?q=...", "createdFrom": "MANUAL", "createdAt": "2026-08-22T09:10:00Z" }
```

```bash
curl -X POST http://localhost:8280/api/v1/trips/1/places \
  -H "Authorization: Bearer <accessToken>" -H "Content-Type: application/json" \
  -d '{"name":"Hồ Xuân Hương","note":"Đi dạo buổi sáng","googleMapsUrl":"https://maps.google.com/?q=..."}'
```

### `GET /api/v1/trips/{tripId}/places?fromDate=&toDate=`
Lọc theo thời gian tạo. Tùy chọn.

```bash
curl "http://localhost:8280/api/v1/trips/1/places?fromDate=2026-09-01T00:00:00Z&toDate=2026-09-05T23:59:59Z" \
  -H "Authorization: Bearer <accessToken>"
```

---

## 9. Trip Notes (`/api/v1/trips/{tripId}/notes`) — trip-service, **cần JWT**

Ghi chú tự do gắn với chuyến đi — ví dụ link folder ảnh Google Photos, hoặc nhận xét ngắn ("chuyến này vui"). Không có cấu trúc gì hơn ngoài giới hạn 2000 ký tự. **Bất kỳ thành viên nào** của chuyến đi cũng thêm/xem/xóa được, không riêng người tạo ghi chú.

### `POST /api/v1/trips/{tripId}/notes`
**Body**: `{ "content": "Link ảnh: https://photos.google.com/..." }` → **Response `201`**
```json
{ "id": 1, "tripId": 1, "content": "Link ảnh: https://photos.google.com/...", "createdBy": 1, "createdAt": "2026-08-22T09:00:00Z" }
```

```bash
curl -X POST http://localhost:8280/api/v1/trips/1/notes \
  -H "Authorization: Bearer <accessToken>" -H "Content-Type: application/json" \
  -d '{"content":"Link ảnh: https://photos.google.com/..."}'
```

### `GET /api/v1/trips/{tripId}/notes`
Danh sách ghi chú, mới nhất trước.

```bash
curl http://localhost:8280/api/v1/trips/1/notes \
  -H "Authorization: Bearer <accessToken>"
```

### `DELETE /api/v1/trips/{tripId}/notes/{noteId}`
→ **Response `204`**.

```bash
curl -X DELETE http://localhost:8280/api/v1/trips/1/notes/1 \
  -H "Authorization: Bearer <accessToken>"
```

---

## 10. Export (`/api/v1/trips/{tripId}/expenses/export`) — trip-service, **cần JWT**

### `GET /api/v1/trips/{tripId}/expenses/export`
Xuất chi tiêu ra file **Excel (`.xlsx`)**, tải trực tiếp về máy (`Content-Disposition: attachment`). File gồm 2 sheet:
- **"Chi tiêu"**: ngày, tên khoản chi, số tiền, tiền tệ, danh mục (nhãn tiếng Việt), người trả, chi tiết chia tiền theo tên, địa điểm.
- **"Công nợ"**: kết quả `SettlementService` — ai nợ ai, đã quy đổi về `defaultCurrency` của chuyến đi.

> **Xuất Google Sheet: đã quyết định không làm.** Ý tưởng ban đầu — nếu người dùng nhập link folder Google Drive thì xuất Google Sheet vào folder đó thay vì tải Excel — cần tài khoản Google Cloud (service account) mà Claude Code không thể tự tạo. Sau khi cân nhắc, người dùng quyết định chỉ cần Excel là đủ (2026-08-22). Xem `trip-service/CLAUDE.md` §7.2.

```bash
curl http://localhost:8280/api/v1/trips/1/expenses/export \
  -H "Authorization: Bearer <accessToken>" \
  -o chi-tieu-chuyen-di-1.xlsx
```

---

## 11. Settlement (`/api/v1/trips/{tripId}/settlement`) — trip-service, **cần JWT**

### `GET /api/v1/trips/{tripId}/settlement`
Bảng công nợ đã tối giản (thuật toán netting), quy đổi về `defaultCurrency` của chuyến đi.

**Response `200`**
```json
{
  "currency": "VND",
  "transactions": [
    { "fromUserId": 3, "fromDisplayName": "Trần Thị C", "toUserId": 1, "toDisplayName": "Nguyễn Văn A", "amount": 166666 }
  ]
}
```

```bash
curl http://localhost:8280/api/v1/trips/1/settlement \
  -H "Authorization: Bearer <accessToken>"
```
