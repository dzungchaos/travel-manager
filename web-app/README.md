# web-app

Frontend web/wap của hệ thống travel-manager — React + Vite, responsive dùng chung 1 codebase cho desktop và mobile browser. Gọi API **duy nhất qua Gateway**, không gọi thẳng `user-service`/`trip-service`.

Xem thêm bối cảnh kỹ thuật đầy đủ tại [CLAUDE.md](./CLAUDE.md), sơ đồ luồng nghiệp vụ chính
(màn hình → hành động → API → state → re-render) tại [ARCHITECTURE.md](./ARCHITECTURE.md), và
bối cảnh toàn hệ thống tại `docs/CLAUDE.md`/`docs/ARCHITECTURE.md`.

## Quyết định kỹ thuật

- **UI library: Ant Design (antd v6)** — bộ component đầy đủ (Form, Table/List, DatePicker, Modal...), tài liệu tốt, ổn định, phù hợp tốc độ dựng giao diện cho các trang quản lý (chuyến đi, chi tiêu, công nợ) mà CLAUDE.md mô tả.
- **State management**: React Context (`AuthContext`) + hook, chưa dùng Redux/Zustand — đúng khuyến nghị "không over-engineer" của CLAUDE.md ở quy mô nhỏ này.
- **HTTP client**: `axios` với interceptor tự refresh token khi access token hết hạn (401), gộp các request 401 đồng thời thành 1 lần gọi refresh duy nhất, logout nếu refresh cũng thất bại.

### Bảo mật token

- **Access token**: chỉ lưu trong bộ nhớ (biến module-level, không phải React state để tránh mọi component tự re-render không cần thiết) — mất khi reload trang, nhưng được khôi phục lại qua bước "silent refresh" lúc app khởi động.
- **Refresh token**: (2026-08-23, vá lỗ hổng) lưu ở cookie `HttpOnly; Secure; SameSite=None` do `user-service` set — không còn ở `localStorage`, JS không đọc/ghi được nên an toàn trước XSS lấy cắp refresh token (khác với access token, vốn đã ngắn hạn và chỉ ở bộ nhớ). `axiosClient` dùng `withCredentials: true` trên mọi request để cookie round-trip đúng; `AuthContext` không còn cách nào kiểm tra "có refresh token hay không" ở client-side (cookie vô hình với JS) — bootstrap lúc khởi động luôn thử gọi `/auth/refresh`, thất bại (401) nếu không có cookie hợp lệ. `logout()` giờ gọi `POST /auth/logout` (revoke + xóa cookie server-side) thay vì chỉ xóa state client-side. Verify thật qua Browser: `document.cookie` không chứa `refreshToken` sau khi login; reload trang nhiều lần vẫn giữ phiên; logout xong thì refresh token cũ dùng lại trả 401. Xem `docs/ARCHITECTURE.md` §15.

## Yêu cầu

- Node.js 22+, npm 10+
- `gateway-service` đang chạy (`localhost:8280` mặc định) — và qua đó là `user-service`/`trip-service`.

## Deploy (truy cập từ xa)

Frontend đã được deploy lên **Vercel** (free tier), truy cập được từ bất kỳ đâu:

**https://web-app-zeta-lime-19.vercel.app**

Backend (`gateway-service` + `user-service` + `trip-service` + Postgres + Redis) **vẫn chạy trên máy cá nhân**, không deploy lên cloud (ngoài phạm vi đã thống nhất — xem lựa chọn "chỉ frontend + tunnel về backend local"). Để lộ Gateway ra Internet, dùng **Cloudflare Tunnel** (quick tunnel, miễn phí, không cần tài khoản):

```bash
"C:\Program Files (x86)\cloudflared\cloudflared.exe" tunnel --url http://localhost:8280
```

Lệnh này in ra 1 URL dạng `https://<4-từ-ngẫu-nhiên>.trycloudflare.com` — đây là địa chỉ public trỏ về `localhost:8280` trên máy bạn.

**`vercel.json`** (thêm 2026-08-22) rewrite mọi path về `index.html` — bắt buộc để React Router hoạt động đúng trên Vercel. Thiếu file này, mọi navigate trực tiếp/refresh vào 1 route không phải `/` (VD `/register`, `/trips/5`) trả về `404: NOT_FOUND` từ Vercel (static hosting không tự biết route đó là client-side, phải rewrite thủ công).

### ⚠️ Giới hạn quan trọng của cách làm này

- **App chỉ hoạt động khi máy bạn đang bật** và cả 3 service backend + tunnel đang chạy. Tắt máy/tắt service = app không gọi được API (frontend vẫn load được vì nó nằm trên Vercel, nhưng mọi request đều lỗi).
- **URL tunnel chỉ đổi khi chính tiến trình `cloudflared` bị tắt/chạy lại** — không phải mỗi khi tắt/bật backend. `cloudflared` chỉ là proxy trỏ tới `localhost:8280`, không quan tâm cổng đó có gì đang chạy hay không, nên **tắt/bật 3 service Java + Redis không ảnh hưởng URL, miễn là để `cloudflared` chạy xuyên suốt** (verify thật 2026-08-22: tắt `gateway-service`, tunnel trả `502`; bật lại, tunnel tự phục hồi `200` với cùng 1 URL, không cần đổi gì trên Vercel). Chỉ khi nào **máy tắt hẳn/`cloudflared` bị kill** thì mới cần chạy lại `cloudflared` → URL mới → lặp lại bước 5 của runbook dưới.
- Nếu muốn URL cố định vĩnh viễn (kể cả khi `cloudflared` phải khởi động lại), cần 1 trong 2: (a) tài khoản Cloudflare free + named tunnel gắn với 1 domain, hoặc (b) tài khoản ngrok free (có 1 static domain miễn phí/tài khoản). Cả 2 đều cần tự đăng ký tài khoản.
- **⚠️ Cloudflare One Client (WARP) trên máy chạy `cloudflared` sẽ làm sập tunnel** — xác nhận thật (2026-08-22): bật WARP trên máy này khiến tunnel báo lỗi `530`/Error 1033 ("Cloudflare Tunnel error... unable to resolve it") ngay lập tức, do WARP chiếm quyền định tuyến mạng làm gián đoạn control-stream connection mà `cloudflared` đang giữ với Cloudflare Edge. **Tắt WARP đi không tự phục hồi được** — log cho thấy `cloudflared` cứ retry dial QUIC liên tục mà không kết nối lại được, và tên miền quick-tunnel bị Cloudflare deregister (`nslookup` báo "Non-existent domain") dù DNS chung của máy vẫn bình thường. Cách khắc phục duy nhất verify được: **kill hẳn tiến trình `cloudflared` và chạy lại** (→ nhận URL tunnel mới → làm lại bước 5 cập nhật Vercel). Không dùng WARP trên máy này cùng lúc với `cloudflared` chạy quick tunnel.

### Runbook tắt/bật backend hàng ngày (tunnel vẫn đang chạy — trường hợp phổ biến nhất)

Nếu `cloudflared` **không** bị tắt (chỉ tắt/bật riêng backend để đỡ tốn RAM/CPU khi không dùng), chỉ cần lặp lại bước 1–2 dưới đây — **bỏ qua bước 3–5**, vì URL tunnel không đổi khi backend tắt/bật (verify thật 2026-08-22, xem cảnh báo phía trên).

1. Khởi động instance Redis **riêng cho travel-manager** (nếu đã tắt):
   ```bash
   "C:\Users\dzung\tools\redis\redis-server.exe" "C:\Users\dzung\tools\redis-instances\travel-manager\redis-travel-manager.conf"
   ```
2. Ở mỗi thư mục `user-service/`, `trip-service/`, `gateway-service/`:
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=local
   ```
   (nhớ export biến môi trường từ `.env` vào shell trước khi chạy — Spring Boot không tự đọc `.env`)

### Runbook đầy đủ (sau khi tắt máy hẳn, hoặc `cloudflared` bị kill)

Khi này URL tunnel **sẽ đổi**, cần làm đủ cả 5 bước:

1. Đảm bảo Postgres (port 5433) đang chạy, và khởi động instance Redis riêng cho travel-manager (lệnh ở trên). Instance này chạy ở **port 6380**, dữ liệu lưu riêng ở `C:\Users\dzung\tools\redis-instances\travel-manager\`, không đụng tới Redis port 6379 đang dùng cho project khác. `.env` của `user-service`/`trip-service` đã trỏ `REDIS_PORT=6380` (không phải service nào cần sửa lại, trừ khi bạn xoá `.env` và tạo lại từ `.env.example` — lúc đó nhớ đổi `REDIS_PORT` từ 6379 mặc định sang 6380).
2. Ở mỗi thư mục `user-service/`, `trip-service/`, `gateway-service/`: đảm bảo có file `.env` (xem `.env.example` từng repo), rồi chạy `mvn spring-boot:run -Dspring-boot.run.profiles=local`.
3. Chạy Cloudflare Tunnel trỏ về `gateway-service` (lệnh ở trên), copy URL mới in ra.
4. Cập nhật `CORS_ALLOWED_ORIGINS` trong `gateway-service/.env` — thêm domain Vercel (`https://web-app-zeta-lime-19.vercel.app`) nếu chưa có, rồi khởi động lại `gateway-service`.
5. Cập nhật biến môi trường `VITE_GATEWAY_BASE_URL` trên Vercel về URL tunnel mới:
   ```bash
   npx vercel env rm VITE_GATEWAY_BASE_URL production --yes
   npx vercel env add VITE_GATEWAY_BASE_URL production --no-sensitive --value "<URL tunnel mới>" --yes
   npx vercel --prod --yes                                # build lại để nhúng URL mới (Vite inline env lúc build)
   ```
   Lưu ý: `--no-sensitive` **bắt buộc** với biến bắt đầu bằng `VITE_` trên Production/Preview (Vercel CLI ≥59.4 chặn "sensitive" visibility cho các biến có prefix public framework) — thiếu cờ này lệnh `env add` sẽ báo lỗi `invalid_visibility`.

**⚠️ Quên bước này = app trên Vercel không gọi API được, mọi thao tác (đăng ký, đăng nhập...) lỗi âm thầm.** Đã xảy ra thật (2026-08-22): tunnel cũ chết sau khi máy khởi động lại, quên cập nhật URL mới trên Vercel → người dùng báo "đăng ký thất bại liên tục" dù backend hoàn toàn khỏe mạnh. Luôn làm đủ cả 5 bước, không chỉ bật lại backend.

## Cấu hình & chạy

```bash
cp .env.example .env
npm install
npm run dev
```

Mặc định chạy ở `http://localhost:5173`.

```bash
npm run build      # build production vào dist/
npm run preview    # xem thử bản build
npm run test       # chạy test (Vitest + React Testing Library)
```

## Responsive

Đã test tối thiểu ở 2 breakpoint: mobile (~375px, sidebar tự thu gọn nhờ `Layout.Sider breakpoint="lg"`) và desktop (~1280px, nội dung căn giữa max-width 1100px).

## Trạng thái hiện tại

- [x] **Quản lý chi tiêu cá nhân** (2026-09-07): mục "Chi tiêu cá nhân" mới trong Sidebar (`src/pages/finance/`) — tab Giao dịch (bảng theo tháng, lọc theo loại/danh mục, thêm/sửa/xoá) và tab Thống kê (biểu đồ thanh tỉ lệ theo danh mục), cộng Drawer quản lý danh mục. Gọi thẳng các endpoint CRUD/summary của [finance-service](../finance-service/README.md) — **không** qua `/sync` như mobile-app, vì web không cần offline-first. Tab Thống kê gọi `GET /summary` của server thay vì tính lại ở client, tránh trùng lặp logic gộp nhóm với mobile-app (server đã có sẵn và đã test). Đã verify thật qua trình duyệt trên cả dev lẫn production (Vercel).
- [x] **Refresh token chuyển sang cookie `httpOnly`** (2026-08-23, vá lỗ hổng) — xem mục "Bảo mật token" ở trên và `docs/ARCHITECTURE.md` §15.
- [x] Khung project Vite + React 19 + antd v6, routing (`react-router-dom`), `AuthContext` + `axiosClient` với refresh-token interceptor.
- [x] Đầy đủ trang theo CLAUDE.md: Auth (đăng nhập/đăng ký/quên mật khẩu), Hồ sơ (xem/sửa, đổi mật khẩu), Bạn bè (danh sách, gửi/chấp nhận/từ chối lời mời, hủy kết bạn), Chuyến đi (tìm kiếm/lọc, tạo, chi tiết), và trong trang chi tiết chuyến đi: Thành viên (tìm bạn bè để thêm), Chi tiêu (form đầy đủ chia đều/tùy chỉnh + gợi ý category + gắn địa điểm, lọc theo category/thời gian), Địa điểm (thêm + lọc theo thời gian), Công nợ (bảng ai nợ ai, có đơn vị tiền tệ).
- [x] **Ghi chú chuyến đi** (2026-08-22, ngoài phạm vi CLAUDE.md gốc): tab "Ghi chú" mới trong `TripDetailPage` — thêm/xem/xóa ghi chú tự do (link Google Photos, nhận xét ngắn...), URL trong nội dung tự động hiển thị dạng link bấm được. Bất kỳ thành viên nào cũng xóa được, không riêng người tạo (khớp API `trip-service`).
- [x] **Xuất Excel chi tiêu** (2026-08-22): nút "Xuất Excel" trong tab Chi tiêu, tải file `.xlsx` (2 sheet: Chi tiêu + Công nợ) trực tiếp qua trình duyệt (`axios responseType: "blob"` + thẻ `<a download>`). Xuất Google Sheet — người dùng đã quyết định không cần, chỉ Excel là đủ.
- [x] **Gửi lời mời kết bạn tìm theo số điện thoại kiểu "tìm rồi xác nhận"**: gõ SĐT → bấm Tìm kiếm → hiện tên người tìm được → bấm Gửi lời mời để xác nhận (thay vì form nhập mù theo tên/SĐT lẫn lộn ban đầu). Cần thêm endpoint mới `GET /api/v1/users/search?phone=` ở user-service (xem [user-service/README.md](../user-service/README.md)).
- [x] `npm run build` sạch, `npm run test` xanh (3 test cho `LoginPage`).
- [x] Verify thực tế qua trình duyệt thật với Gateway + user-service + trip-service đang chạy — xem bên dưới.

### Verify thực tế qua trình duyệt

Đã chạy cả 4 backend service thật (Postgres/Redis/user-service/trip-service/gateway-service) + `npm run dev`, thao tác qua UI thật (không mock) để test toàn bộ luồng: đăng ký → tự động đăng nhập → gửi/chấp nhận lời mời kết bạn (2 tài khoản thật) → tạo chuyến đi → tìm bạn bè và thêm làm thành viên → tạo khoản chi (category tự động gợi ý "Ăn uống" đúng, chia đều 2 người đúng 50/50) → xem công nợ (tính đúng số tiền, đúng người nợ ai) → tạo địa điểm thủ công (link Google Maps mở tab mới đúng chuẩn `target="_blank" rel="noopener noreferrer"`) → cập nhật hồ sơ (header re-render đúng) → đăng xuất → xác nhận route bảo vệ redirect về login khi chưa đăng nhập → đăng nhập lại → reload trang nhiều lần xác nhận session được khôi phục đúng qua silent-refresh.

**1 bug thật phát hiện qua test UI (không lộ khi build/unit test):** `AuthContext.bootstrap()` gọi `authApi.refresh()` trực tiếp thay vì qua cơ chế gộp request (`refreshTokens()`) mà `axiosClient`'s response interceptor dùng. Backend refresh token dùng one-time rotation (mỗi lần refresh sẽ revoke token cũ) — khi React StrictMode (dev mode) double-invoke effect, 2 lệnh gọi refresh song song cùng dùng 1 token cũ khiến lệnh thứ 2 luôn thất bại 401, dẫn tới bị đăng xuất ngay sau khi reload trang. Sửa bằng cách đưa `bootstrap()` dùng chung `refreshTokens()` đã export từ `axiosClient.js` (đảm bảo mọi nơi trong app chỉ có tối đa 1 lệnh refresh in-flight tại một thời điểm). Verify lại: reload trang nhiều lần liên tiếp, session luôn được giữ nguyên.

**Verify riêng cho Ghi chú + Xuất Excel (2026-08-22):** đăng nhập thật, mở tab Ghi chú → thêm ghi chú có chứa URL (`https://photos.google.com/...`) → xác nhận URL hiển thị dạng link bấm được, phần text còn lại vẫn là text thường → xóa ghi chú → danh sách cập nhật đúng ngay. Bấm "Xuất Excel" → request `GET /expenses/export` trả `200`, đúng `Content-Type` `.xlsx`, trình duyệt kích hoạt tải file qua `<a download>`. Không phát sinh bug mới.

### Nợ kỹ thuật đã biết

- **`antd List` component đã deprecated** trong antd v6 (cảnh báo console, khuyến nghị chuyển sang `Listy` — component mới, ra mắt cùng bản 6.6.0). `List` vẫn hoạt động đầy đủ chức năng, chỉ là warning, không phải lỗi. Chưa migrate ngay vì `Listy` còn quá mới (thiếu tài liệu/ví dụ migrate rõ ràng tại thời điểm viết) — ưu tiên ổn định hơn bám theo API vừa ra mắt, cùng tinh thần thận trọng đã áp dụng với `spring-cloud-starter-gateway` ở `gateway-service`. Cần theo dõi và migrate khi `Listy` ổn định hơn.
- ~~**Bảo mật lưu token**~~ — đã vá 2026-08-23, xem mục "Bảo mật token" ở trên.
