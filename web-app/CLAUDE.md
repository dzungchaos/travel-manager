# CLAUDE.md — web-app

> Đọc kèm `CLAUDE.md` tổng (repo `travel-manager/docs`) để nắm bối cảnh toàn hệ thống. File này chỉ tập trung chi tiết kỹ thuật riêng của repo Web/Wap frontend. Xem [ARCHITECTURE.md](./ARCHITECTURE.md) (repo này) cho sơ đồ Mermaid chi tiết từng luồng nghiệp vụ ở phía client (màn hình → hành động → gọi API → cập nhật state → re-render).

## 1. Vai trò của repo này

Frontend web, responsive để dùng được cả trên desktop (web) và mobile browser (wap). Dùng chung 1 codebase.

Gọi API **duy nhất qua Gateway** (`GATEWAY_BASE_URL`), không gọi thẳng `user-service`/`trip-service`.

## 2. Công nghệ

- ReactJS (khuyến nghị nếu chưa quyết — hệ sinh thái lớn, dễ dùng chung pattern với React Native ở repo `mobile-app` sau này, ví dụ chia sẻ tư duy hook/state dù không share code trực tiếp giữa 2 repo)
- Build tool: Vite
- State management: React Context + hooks cho state đơn giản (auth, user hiện tại); cân nhắc thêm Zustand/Redux Toolkit nếu state phức tạp dần lên — không over-engineer ngay từ đầu vì quy mô nhỏ
- HTTP client: `axios` (dễ cấu hình interceptor cho refresh token)
- Routing: `react-router-dom`
- UI: chọn 1 bộ component nhẹ (ví dụ Ant Design hoặc Mantine) để tiết kiệm thời gian dựng giao diện — Claude Code có thể đề xuất cụ thể khi bắt đầu

## 3. Cấu trúc thư mục

```
web-app/
├── package.json
├── vite.config.js
├── README.md
├── CLAUDE.md
├── .gitignore
├── .env.example
├── index.html
├── public/
│   └── favicon.ico
├── src/
│   ├── main.jsx
│   ├── App.jsx
│   ├── router/
│   │   ├── AppRouter.jsx
│   │   └── ProtectedRoute.jsx          # chặn route cần đăng nhập
│   │
│   ├── api/
│   │   ├── axiosClient.js              # base URL Gateway + interceptor refresh token
│   │   ├── authApi.js
│   │   ├── userApi.js
│   │   ├── friendApi.js
│   │   ├── tripApi.js
│   │   ├── expenseApi.js
│   │   └── placeApi.js
│   │
│   ├── context/
│   │   └── AuthContext.jsx             # user hiện tại, access token, hàm login/logout
│   │
│   ├── pages/
│   │   ├── auth/
│   │   │   ├── LoginPage.jsx
│   │   │   ├── RegisterPage.jsx
│   │   │   └── ForgotPasswordPage.jsx  # chỉ có form nhập SĐT, hiển thị thông báo "đã gửi yêu cầu, đợi admin xử lý"
│   │   ├── profile/
│   │   │   ├── ProfilePage.jsx
│   │   │   └── ChangePasswordPage.jsx
│   │   ├── friends/
│   │   │   └── FriendsPage.jsx         # danh sách bạn bè, gửi/chấp nhận lời mời
│   │   ├── trips/
│   │   │   ├── TripListPage.jsx        # tìm kiếm + lọc theo thời gian
│   │   │   ├── TripDetailPage.jsx
│   │   │   ├── CreateTripPage.jsx
│   │   │   └── components/
│   │   │       ├── TripMemberPicker.jsx    # chọn thành viên từ danh sách bạn bè
│   │   │       ├── ExpenseList.jsx
│   │   │       ├── ExpenseForm.jsx         # có gợi ý category tự động khi gõ tên khoản chi
│   │   │       ├── ExpenseFilterBar.jsx    # lọc theo category + khoảng thời gian
│   │   │       ├── SettlementSummary.jsx   # bảng ai nợ ai
│   │   │       ├── PlaceList.jsx
│   │   │       ├── PlaceForm.jsx
│   │   │       └── PlaceFilterBar.jsx      # lọc theo khoảng thời gian
│   │   └── NotFoundPage.jsx
│   │
│   ├── components/
│   │   ├── layout/
│   │   │   ├── AppLayout.jsx
│   │   │   ├── Header.jsx
│   │   │   └── Sidebar.jsx
│   │   └── common/
│   │       ├── CurrencyInput.jsx
│   │       ├── DateRangePicker.jsx
│   │       └── LoadingSpinner.jsx
│   │
│   ├── hooks/
│   │   ├── useAuth.js
│   │   ├── useTrips.js
│   │   └── useExpenses.js
│   │
│   ├── utils/
│   │   ├── currencyFormatter.js
│   │   └── dateFormatter.js
│   │
│   └── styles/
│       └── global.css
│
└── tests/
    ├── setup.js
    └── pages/
        └── auth/LoginPage.test.jsx
```

## 4. Biến môi trường

```
VITE_GATEWAY_BASE_URL=http://localhost:8280
```

## 5. Luồng nghiệp vụ cần lưu ý khi build UI

- **Đăng nhập/refresh token:** interceptor của `axiosClient` tự động gọi `/api/v1/auth/refresh` khi access token hết hạn (401), retry lại request gốc; nếu refresh cũng thất bại → logout, chuyển về `LoginPage`.
- **Quên mật khẩu:** UI chỉ cần form nhập số điện thoại + màn hình xác nhận "yêu cầu đã được gửi, vui lòng chờ admin liên hệ lại" — **không có** bước nhập OTP hay link reset trong UI.
- **Tạo chuyến đi:** bước chọn thành viên phải gọi API tìm kiếm bạn bè (`friendApi.search`), không tự nhập tay số điện thoại người lạ.
- **Form chi tiêu (`ExpenseForm`):**
  - Khi người dùng gõ tên khoản chi, có thể gọi hàm gợi ý category (nếu backend hỗ trợ endpoint gợi ý riêng) hoặc chỉ cần để trống category và show kết quả gợi ý sau khi backend trả về khi submit — quyết định cụ thể tùy vào việc `trip-service` có expose endpoint suggest riêng hay không (mặc định: để backend tự gợi ý khi submit, FE hiển thị category được gợi ý kèm nút cho phép sửa).
  - `spentAt` mặc định là thời điểm hiện tại nhưng cho phép chọn lại qua date-time picker.
  - Cho phép bật/tắt "gắn địa điểm" — nếu bật, cho chọn địa điểm có sẵn hoặc nhập mới (tên + URL Google Maps).
- **Bảng công nợ (`SettlementSummary`):** hiển thị rõ đơn vị tiền tệ quy đổi, không chỉ số tiền trần trụi.
- **URL Google Maps của địa điểm:** hiển thị dạng link, click mở tab mới (`target="_blank" rel="noopener noreferrer"`), không cần nhúng bản đồ/iframe.

## 6. Nguyên tắc code

- Toàn bộ gọi API qua các file trong `src/api/`, không gọi `axios` trực tiếp trong component.
- Access token lưu trong memory (React Context/module-level, không phải `localStorage`); refresh token lưu ở cookie `httpOnly` do `user-service` set (2026-08-23) — không lưu token nào vào `localStorage`. Xem `README.md` mục "Bảo mật token" và `docs/ARCHITECTURE.md` §15.
- Responsive: test tối thiểu ở 2 breakpoint (mobile ~375px, desktop ~1280px).
- Không hardcode `GATEWAY_BASE_URL`, luôn đọc từ biến môi trường Vite (`import.meta.env.VITE_GATEWAY_BASE_URL`).

## 7. Night Mode & màu chủ đạo (bổ sung 2026-09-08)

- **Không hardcode màu** (`style={{ color: "#999" }}`, `background: "#fff"`...) — các giá trị cố định kiểu này *nhìn có vẻ đúng* ở light mode nhưng vô hình/sai lệch hoàn toàn ở dark mode (đã rà và sửa nhiều chỗ tồn đọng khi thêm Night Mode lần này: `Header.jsx`, `FinancePage.jsx`, `ExpenseList.jsx`, `PlaceList.jsx`, `TripMemberPicker.jsx`, `CategoryBreakdownChart.jsx`). Luôn dùng:
  - `<Typography.Text type="secondary">` cho chữ mờ/phụ, thay vì `style={{color:"#999"}}`.
  - `theme.useToken()` của antd (`token.colorPrimary`, `token.colorSuccess`, `token.colorError`, `token.colorBgContainer`, `token.colorFillSecondary`...) khi cần màu trong `style` inline — token này tự đổi giá trị theo `algorithm` đang active, không cần code if/else light-dark thủ công.
- **Cơ chế Night Mode**: `src/context/ThemeContext.jsx` giữ state `mode` (`"light" | "dark"`), mặc định đọc `prefers-color-scheme` hệ thống nếu chưa có lựa chọn lưu ở `localStorage` (key `themeMode`). `App.jsx` map `mode` sang `theme.darkAlgorithm`/`theme.defaultAlgorithm` của antd qua `ConfigProvider`. Nút bật/tắt (icon mặt trời/mặt trăng) đặt ở `Header.jsx`.
- **Vì sao không chỉ dùng CSS `prefers-color-scheme`**: cần nút bật/tắt thủ công (không phải mọi trình duyệt/OS đều báo đúng ý người dùng), nên `ThemeContext` là nguồn sự thật duy nhất — `<html data-theme="...">` được set song song để `global.css` (phần ngoài antd, ví dụ nền `<body>`) cũng đổi theo cùng 1 state, tránh 2 cơ chế theme lệch nhau.
- **Màu chủ đạo "xanh cốm"**: các hằng số dùng chung nằm ở `src/theme/brandColors.js` — `PRIMARY_LIGHT/DARK` (nút, link, `ConfigProvider`'s `theme.token.colorPrimary`), `BRAND_SURFACE_LIGHT/DARK` (nền Header + Sidebar — một mảng "khung thương hiệu" rõ màu bao quanh nội dung, không chỉ dừng ở nút bấm — sửa sau phản hồi 2026-09-08 rằng chỉ có nút đổi màu là chưa đủ rõ), `CANVAS_LIGHT/DARK` (nền `colorBgLayout` + biến CSS `--app-bg` ở `global.css`, thay cho nền trắng/xám mặc định). Cùng seed màu với `mobile-app/src/theme/palette.ts` (`primary`/`primaryContainer` ở đó ứng với `PRIMARY_*`/`BRAND_SURFACE_*` ở đây) để 2 nền tảng đồng nhất thương hiệu — đổi màu chủ đạo thì sửa cả 2 nơi.

## 8. Logo (bổ sung 2026-09-08)

Trước bản này chưa có logo/favicon nào (`public/` rỗng, `index.html` trỏ tới 1 `favicon.ico` không tồn tại). Đã thêm mark riêng — la bàn (chuyến đi) tựa vào 1 đồng xu "đ" (chi tiêu).

- **`src/components/common/Logo.jsx`**: vẽ mark bằng SVG thuần (không phải ảnh raster) — sắc nét ở mọi kích thước, nhận prop màu (`background`/`ring`/`needleDark`/`coin`/`coinText`) thay vì file ảnh cố định. Dùng ở `Header.jsx` và 3 trang auth (`LoginPage`, `RegisterPage`, `ForgotPasswordPage`).
- **`public/favicon.svg`**: cùng hình vẽ tay thành SVG tĩnh (không dùng chung code với `Logo.jsx` vì `index.html` không chạy qua React) — `index.html` trỏ `<link rel="icon" type="image/svg+xml">` tới đây. Sửa hình thì phải sửa cả 2 nơi (`Logo.jsx` và `favicon.svg`) cho khớp.
- Cùng seed hình với `mobile-app/scripts/generate-icons.js` (icon app Android) để thương hiệu nhất quán 2 nền tảng — sửa màu/hình thì sửa cả 3 chỗ.
