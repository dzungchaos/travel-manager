# CLAUDE.md — Travel Journal & Group Expense Tracker

Tài liệu này cung cấp bối cảnh cho Claude Code khi làm việc trên bất kỳ repo nào thuộc hệ thống này. Đọc kỹ trước khi sinh code.

> **Tài liệu liên quan** (bổ sung 2026-08-22): [ARCHITECTURE.md](./ARCHITECTURE.md) mô tả cách hệ thống *thực sự* vận hành — sơ đồ kiến trúc, sơ đồ tuần tự từng luồng nghiệp vụ, tổng hợp từ code thật. [DEPLOYMENT.md](./DEPLOYMENT.md) hướng dẫn deploy thủ công backend + web. [API.md](./API.md) mô tả từng endpoint kèm `curl` mẫu, đi cùng [postman/travel-manager.postman_collection.json](./postman/travel-manager.postman_collection.json). [CHANGELOG.md](./CHANGELOG.md) (bổ sung 2026-08-23) tóm tắt các thay đổi lớn theo mốc thời gian trên toàn hệ thống.

## 1. Bối cảnh dự án

Ứng dụng nội bộ dùng cho **gia đình và bạn bè** của chủ dự án, quy mô **dưới 50 người dùng**. Chức năng chính: quản lý chuyến đi nhóm, chia sẻ chi tiêu (kiểu Splitwise thu gọn), và lưu địa điểm đã ghé/dự định ghé trong chuyến đi.

Không cần CMS. Khi cần can thiệp dữ liệu, admin (chủ dự án) sẽ:
- Truy vấn trực tiếp PostgreSQL/Redis.
- Hoặc gọi trực tiếp API nội bộ dành riêng cho admin.

Ưu tiên thiết kế: **đơn giản, dễ tự vận hành trên máy cá nhân**, không tối ưu cho scale lớn.

## 2. Quản lý mã nguồn — Polyrepo

GitLab group: **`selfutil`**. Tất cả repo thuộc dự án **`travel-manager`** trong group này: **`https://gitlab.com/selfutil/travel-manager`**

Cấu trúc dự kiến (mỗi dòng là 1 repo riêng trong group):

| Repo | Vai trò |
|---|---|
| `travel-manager/gateway-service` | API Gateway (Spring Boot) |
| `travel-manager/user-service` | User Service (Spring Boot) |
| `travel-manager/trip-service` | Trip Service (Spring Boot) |
| `travel-manager/web-app` | Web/Wap frontend (React hoặc Vue) |
| `travel-manager/mobile-app` | Android app (React Native) |
| `travel-manager/docs` (tùy chọn) | Tài liệu chung, file spec này, ERD, Postman collection... |

Mỗi repo backend/frontend nên có `CLAUDE.md` riêng trong repo đó, kế thừa bối cảnh từ tài liệu này nhưng đi sâu vào chi tiết kỹ thuật của riêng repo (cấu trúc thư mục, lệnh chạy, convention code...).

Vì polyrepo, các service giao tiếp với nhau **hoàn toàn qua HTTP (REST)**, không share code trực tiếp giữa các repo (không dùng chung thư viện nội bộ dạng monorepo package). Nếu cần share DTO/contract, cân nhắc định nghĩa OpenAPI spec riêng cho từng service và generate client khi cần, thay vì share source code.

## 3. Nền tảng mục tiêu

| Nền tảng | Công nghệ | Trạng thái |
|---|---|---|
| Web / Wap (responsive) | ReactJS hoặc VueJS | Ưu tiên giai đoạn đầu |
| Android | React Native | Ưu tiên giai đoạn đầu |
| iOS | — | **Chưa làm** (không có môi trường Xcode). Thiết kế API trung lập để dễ bổ sung sau. |

## 4. Kiến trúc hệ thống

### 4.1 Tổng quan
- Backend chạy **trực tiếp trên PC cá nhân** của admin (có thể chuyển cloud sau, không cần thiết kế multi-region/multi-cloud ngay).
- 3 service Spring Boot độc lập, mỗi service = 1 repo:
  1. **Gateway Service** — điểm vào duy nhất cho client. Client tuyệt đối không gọi trực tiếp User Service/Trip Service.
  2. **User Service** — đăng ký, đăng nhập, quên/đổi mật khẩu, thông tin cá nhân, bạn bè.
  3. **Trip Service** — chuyến đi, thành viên chuyến đi, chi tiêu, địa điểm.
- **Giao tiếp Gateway ↔ Service:** REST nội bộ (HTTP). Gateway xác thực JWT trước khi forward xuống service, đóng vai trò reverse proxy + auth gatekeeper.
- **Xác thực:** JWT access token + refresh token.
  - Access token: hạn ngắn (gợi ý 15–30 phút).
  - Refresh token: hạn dài hơn (gợi ý 7–30 ngày), lưu ở Redis để revoke được (khi đổi mật khẩu, logout, reset mật khẩu do admin thực hiện).
  - Endpoint public không cần access token: đăng ký, đăng nhập, quên mật khẩu, refresh token.

### 4.2 Công nghệ Backend (áp dụng cho cả 3 service)
- Java 21 (SDK 21.0.12)
- Spring Boot 4.1.0
- Build: Maven
- Database: PostgreSQL (local)
- Cache: Redis (local) — refresh token, dữ liệu tra cứu nhiều/ít đổi

**Ranh giới dữ liệu:** dùng chung 1 PostgreSQL instance nhưng **tách schema theo service** (`user_service`, `trip_service`) để giữ ranh giới rõ ràng, tránh 1 service query trực tiếp bảng của service khác — giao tiếp cross-service luôn qua REST API, không qua DB chung.

### 4.3 Công nghệ Frontend
- Web/Wap: React hoặc Vue, responsive, dùng chung 1 codebase cho web và wap.
- Android: React Native.
- Toàn bộ gọi API qua Gateway, không gọi thẳng service.

## 5. Cơ chế "Quên mật khẩu" (không dùng email/SMS OTP)

1. Người dùng nhấn "Quên mật khẩu", nhập số điện thoại.
2. User Service tạo yêu cầu reset (gợi ý lưu ở Redis kèm TTL để tự hết hạn nếu admin không xử lý kịp).
3. Hệ thống gửi thông báo tới **Telegram Bot** của admin (Telegram Bot API `sendMessage` tới `chat_id` cố định) — nội dung: số điện thoại, thời điểm yêu cầu, `request_id`.
4. Admin thấy thông báo trên Telegram (điện thoại Samsung), chủ động gọi **API admin riêng** để reset mật khẩu cho người dùng đó.
5. API reset mật khẩu (admin-only):
   - Input: số điện thoại hoặc `request_id`.
   - Sinh mật khẩu mới ngẫu nhiên, băm một chiều, ghi đè mật khẩu cũ.
   - **Trả về mật khẩu mới dạng plain-text trong response** (chỉ admin thấy) để admin gửi lại thủ công cho người dùng.
   - Revoke toàn bộ refresh token cũ của người dùng đó trong Redis.
6. **Bảo vệ API admin:** không public qua flow thường của Gateway. Dùng header `X-Admin-Key` so khớp giá trị cấu hình trong biến môi trường (không hardcode). Có thể giới hạn thêm chỉ cho phép gọi từ localhost/mạng nội bộ.

## 6. Nghiệp vụ lõi

### 6.1 Người dùng & Xác thực (User Service)
- Đăng ký: **số điện thoại + mật khẩu** (không OTP, không email).
- Đăng nhập: số điện thoại + mật khẩu → access token + refresh token.
- Đổi mật khẩu: cần mật khẩu cũ + mật khẩu mới (đã đăng nhập).
- Quên mật khẩu: theo mục 5.
- Mật khẩu **băm một chiều** (BCrypt/Argon2), không thể giải mã ngược, admin không xem được mật khẩu gốc.
- Cập nhật thông tin cá nhân: tên hiển thị, avatar (nếu có), thông tin liên hệ khác.

### 6.2 Bạn bè (User Service)
- Gửi lời mời kết bạn theo số điện thoại hoặc tên hiển thị.
- Chấp nhận / từ chối lời mời.
- Xem danh sách bạn bè, hủy kết bạn.
- Danh sách bạn bè dùng để tìm kiếm & thêm thành viên khi tạo chuyến đi.

### 6.3 Quản lý Chuyến đi (Trip Service)
- Tạo chuyến đi: tên, ngày bắt đầu, ngày kết thúc, đơn vị tiền tệ mặc định.
- Thêm thành viên: chọn từ danh sách bạn bè (tìm kiếm theo tên).
- Tìm kiếm chuyến đi theo tên.
- Lọc danh sách chuyến đi theo khoảng thời gian (start_date/end_date).

### 6.4 Chi tiêu (Trip Service)
- Ghi nhận khoản chi trong 1 chuyến đi:
  - Tên khoản chi.
  - Số tiền + loại tiền tệ (**hỗ trợ đa tiền tệ** — có chuyến đi nước ngoài).
  - Người trả (`paid_by`).
  - Cách chia: **chia đều** hoặc **chia tùy chỉnh** (số tiền riêng từng người).
  - **Phân loại:** Dịch vụ / Ăn uống / Đi lại / Vé vào cổng / Nơi ở / Khác.
    - Không chọn → mặc định **"Khác"**.
    - **Gợi ý phân loại tự động** dựa trên từ khóa trong tên khoản chi (rule-based, ví dụ "taxi"/"grab" → Đi lại; "khách sạn"/"homestay" → Nơi ở). Người dùng luôn sửa được.
  - **Thời gian chi tiêu (`spent_at`):** chọn được; bỏ trống → mặc định thời điểm hiện tại lúc tạo.
  - **Địa điểm liên kết (tùy chọn):** gắn địa điểm có sẵn hoặc tạo mới ngay lúc nhập chi tiêu.
- Tính công nợ giữa thành viên (ai nợ ai), **tối giản số giao dịch cần thanh toán** (thuật toán debt simplification/netting), quy đổi tỷ giá khi tổng hợp về 1 đơn vị tiền tệ chung để hiển thị.
- **Xác nhận đã trả nợ** (bổ sung 2026-09-08): chỉ **người được nợ** mới xác nhận được (theo từng khoản hoặc toàn bộ cùng lúc) — xem chi tiết thiết kế ở `trip-service/CLAUDE.md` §7.3.
- **Lọc chi tiêu** theo: loại khoản chi (category), khoảng thời gian chi (`spent_at`).

### 6.5 Địa điểm (Trip Service)
- Hai cách tạo:
  1. Thủ công từ mục Địa điểm của chuyến đi.
  2. Từ khoản chi tiêu (gắn kèm địa điểm khi nhập/sửa chi tiêu).
- Thông tin: tên, ghi chú (tùy chọn), **URL Google Maps** (bấm vào điều hướng sang Google Maps, không cần lưu lat/lng riêng). Không lưu ảnh.
- **Lọc địa điểm** theo khoảng thời gian (thời điểm tạo, hoặc thời điểm khoản chi liên kết nếu tạo từ chi tiêu).

### 6.6 Ghi chú chuyến đi & Xuất file (Trip Service) — bổ sung 2026-08-22

- **Ghi chú chuyến đi**: mỗi chuyến đi có 1 danh sách ghi chú tự do (text, tối đa 2000 ký tự) — ví dụ link folder ảnh Google Photos, hoặc nhận xét ngắn ("chuyến này vui"). Không có cấu trúc/phân loại gì thêm. Bất kỳ thành viên nào của chuyến đi cũng thêm/xem/xóa được (nhất quán với nguyên tắc không phân quyền chi tiết ở mục 8).
- **Xuất chi tiêu ra file Excel**: người dùng có thể xuất toàn bộ chi tiêu + công nợ của 1 chuyến đi ra file `.xlsx` để tải về máy, lưu trữ/chia sẻ ngoài app. Đã triển khai đầy đủ ở backend lẫn UI (web-app, mobile-app).
  - **Đã cân nhắc rồi quyết định không làm**: xuất trực tiếp ra Google Sheet trong 1 folder Google Drive do người dùng chỉ định. Ý tưởng ban đầu cần tài khoản Google Cloud (service account) để gọi Google Sheets/Drive API — người dùng đã quyết định (2026-08-22) không cần tính năng này nữa, chỉ dùng Excel là đủ. Xem `trip-service/CLAUDE.md` §7.2.

## 7. Mô hình dữ liệu tham khảo (PostgreSQL)

```
-- Schema: user_service
User
- id (PK)
- phone_number (unique)
- password_hash
- display_name
- avatar_url (nullable)
- created_at, updated_at

Friendship
- id (PK)
- user_id (FK -> User)
- friend_id (FK -> User)
- status (enum: pending, accepted)
- created_at, updated_at

PasswordResetRequest   -- hoặc lưu ở Redis với TTL thay vì bảng riêng
- id (PK)
- phone_number
- status (enum: pending, resolved, expired)
- created_at

-- Redis (user_service)
RefreshToken
- key: refresh_token hoặc user_id
- value: metadata (user_id, expires_at, device info nếu cần)

-- Schema: trip_service
Trip
- id (PK)
- name
- start_date, end_date
- default_currency
- owner_id (tham chiếu logic tới User.id bên user_service)
- created_at, updated_at

TripMember
- id (PK)
- trip_id (FK -> Trip)
- user_id (tham chiếu logic tới user_service)
- joined_at

Expense
- id (PK)
- trip_id (FK -> Trip)
- title
- amount
- currency
- category (enum: DICH_VU, AN_UONG, DI_LAI, VE_VAO_CONG, NOI_O, KHAC)
- paid_by (tham chiếu TripMember/user_id)
- spent_at (datetime, default = now())
- place_id (FK -> Place, nullable)
- created_at, updated_at

ExpenseSplit
- id (PK)
- expense_id (FK -> Expense)
- user_id (tham chiếu TripMember/user_id)
- amount

Place
- id (PK)
- trip_id (FK -> Trip)
- name
- note (nullable)
- google_maps_url
- created_from (enum: MANUAL, EXPENSE)
- created_at, updated_at

TripNote
- id (PK)
- trip_id (FK -> Trip)
- content
- created_by (tham chiếu logic tới User.id bên user_service)
- created_at

SettlementPayment   -- bổ sung 2026-09-08, xem trip-service/CLAUDE.md §7.3
- id (PK)
- trip_id (FK -> Trip, ON DELETE CASCADE)
- from_user_id (tham chiếu logic tới user_service — người đã trả)
- to_user_id (tham chiếu logic tới user_service — người xác nhận đã nhận)
- amount
- confirmed_at
```

## 8. Việc KHÔNG cần làm ở giai đoạn này

- Không CMS/trang quản trị riêng.
- Không gửi email/SMS OTP.
- Không build iOS.
- Không thiết kế cho tải cao / multi-region / auto-scaling.
- Không có chức năng đăng bài nhật ký kiểu mạng xã hội (đã loại khỏi phạm vi).
- Không lưu ảnh cho địa điểm.
- Không cần phân quyền phức tạp (chỉ: user thường, và admin thao tác qua DB/API nội bộ khi cần).

## 9. Nguyên tắc khi Claude Code sinh code

- Mỗi repo là 1 service/app độc lập, có `README.md` hướng dẫn chạy local (cài PostgreSQL, Redis, biến môi trường cần thiết, lệnh build/run).
- Cấu hình nhạy cảm (JWT secret, Telegram Bot token, Admin API key, DB credentials) đọc từ biến môi trường/`application.yml` theo profile (`local`, `dev`) — **không hardcode**.
- API thiết kế REST, có versioning đơn giản (`/api/v1/...`).
- Tránh gắn cứng logic vào hạ tầng local (đường dẫn tuyệt đối, cấu hình chỉ chạy được trên máy admin) — tham số hóa qua config để dễ chuyển cloud sau này.
- Giao tiếp giữa các service (trong polyrepo) chỉ qua REST API — không import code, không share database trực tiếp giữa 2 schema.
- Khi sinh code cho 1 repo cụ thể, ưu tiên đọc thêm `CLAUDE.md` riêng của repo đó (nếu có) để lấy chi tiết kỹ thuật, coi tài liệu này là bối cảnh nền/toàn cục.
