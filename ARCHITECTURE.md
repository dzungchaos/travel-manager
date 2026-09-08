# Luồng nghiệp vụ — web-app

Tài liệu này mô tả cách **web-app tự vận hành ở phía client**: màn hình nào → người dùng thao tác
gì → gọi hàm API nào (`src/api/*.js`) → state ở đâu cập nhật (Context/hook/component state) →
UI nào re-render theo. Đây là góc nhìn **frontend-only**, bổ sung cho `docs/ARCHITECTURE.md`
(vốn tập trung vào backend/kiến trúc toàn hệ thống) — sequence diagram ở tài liệu đó dừng lại ở
"Gateway trả response cho Client", còn tài liệu này đi tiếp từ điểm đó vào bên trong web-app.

Đọc kèm `CLAUDE.md` (chi tiết kỹ thuật riêng của repo này) và `docs/CLAUDE.md`/`docs/API.md`
(bối cảnh nghiệp vụ + chi tiết từng endpoint) khi cần tra cứu sâu hơn. Sơ đồ dùng Mermaid, cùng
phong cách với `docs/ARCHITECTURE.md` (sequence diagram cho luồng nhiều bước, flowchart cho
luồng có rẽ nhánh).

**Quy ước viết tắt participant dùng chung cho các sequence diagram dưới đây:** `U` = người dùng,
`UI` = trang/component đang thao tác, `Ctx` = React Context (`AuthContext`/`ThemeContext`),
`Hook`/`Hooks` = custom hook trong `src/hooks/`, `API` = hàm trong `src/api/*.js`, `AX` =
`axiosClient` (tầng interceptor dùng chung), `GW` = `gateway-service` (xem bên trong Gateway ở
`docs/ARCHITECTURE.md`).

## 1. Luồng xác thực (đăng nhập / silent refresh / 401 tự động làm mới / đăng xuất)

```mermaid
sequenceDiagram
    participant U as Người dùng
    participant UI as LoginPage / Header
    participant Ctx as AuthContext
    participant AX as axiosClient + tokenStore
    participant GW as gateway-service

    Note over Ctx: App khởi động — AuthProvider mount (App.jsx)
    Ctx->>AX: refreshTokens() — bootstrap, silent refresh
    AX->>GW: POST /api/v1/auth/refresh (cookie refreshToken httpOnly tự gửi kèm)
    alt Có cookie hợp lệ (đã đăng nhập trước đó, kể cả sau khi reload trang)
        GW-->>AX: 200 {accessToken mới} + Set-Cookie mới (rotation)
        AX->>AX: setAccessToken(token) [tokenStore, in-memory]
        Ctx->>AX: userApi.getMyProfile()
        AX->>GW: GET /api/v1/users/me (Bearer accessToken)
        GW-->>AX: 200 profile
        AX-->>Ctx: profile
        Ctx->>Ctx: setUser(profile), setIsLoading(false)
    else Không có cookie hợp lệ (lần đầu ghé, hoặc đã logout)
        GW-->>AX: 401
        Ctx->>Ctx: clearTokens(), setIsLoading(false) — user vẫn null
    end
    Ctx-->>UI: value = {user, isAuthenticated, isLoading}
    UI->>UI: ProtectedRoute: isLoading? hiện Spin : (isAuthenticated? Outlet : Navigate "/login")

    Note over U,GW: --- Đăng nhập thủ công ---
    U->>UI: nhập SĐT + mật khẩu, bấm "Đăng nhập"
    UI->>Ctx: login({phoneNumber, password})
    Ctx->>AX: authApi.login(...)
    AX->>GW: POST /api/v1/auth/login
    GW-->>AX: 200 {accessToken} + Set-Cookie refreshToken (httpOnly)
    AX->>AX: setAccessToken(token)
    Ctx->>AX: userApi.getMyProfile()
    AX->>GW: GET /api/v1/users/me
    GW-->>AX: 200 profile
    Ctx->>Ctx: setUser(profile) — giá trị context đổi
    Ctx-->>UI: user, isAuthenticated = true
    UI->>UI: navigate(location.state.from ?? "/trips", {replace: true})
    Note over UI: AppRouter re-render — ProtectedRoute cho qua,<br/>AppLayout hiện Header/Sidebar, TripListPage mount

    Note over U,GW: --- Access token hết hạn giữa phiên (không phải hành động của user) ---
    UI->>AX: bất kỳ request nào, vd GET /api/v1/trips
    AX->>GW: forward kèm Bearer accessToken cũ
    GW-->>AX: 401 (access token hết hạn)
    AX->>AX: response interceptor bắt 401<br/>(bỏ qua nếu là /auth/* hoặc request đã retry 1 lần)
    AX->>AX: refreshTokens() — dedupe qua 1 Promise in-flight duy nhất
    AX->>GW: POST /api/v1/auth/refresh (cookie)
    alt Refresh thành công
        GW-->>AX: 200 {accessToken mới}
        AX->>AX: setAccessToken(mới), gắn lại header, retry request gốc
        AX->>GW: GET /api/v1/trips (accessToken mới)
        GW-->>AX: 200 data
        AX-->>UI: data → setState trong hook đang gọi (vd useTrips) → re-render danh sách
    else Refresh cũng thất bại (cookie hết hạn/không hợp lệ)
        AX->>AX: clearTokens(), gọi onAuthFailure()
        AX->>Ctx: onAuthFailure handler đã đăng ký → setUser(null)
        Ctx-->>UI: isAuthenticated = false
        UI->>UI: ProtectedRoute → Navigate("/login")
    end

    Note over U,GW: --- Đăng xuất ---
    U->>UI: bấm "Đăng xuất" (menu dropdown ở Header)
    UI->>Ctx: logout()
    Ctx->>AX: authApi.logout()
    AX->>GW: POST /api/v1/auth/logout
    GW-->>AX: 200 (revoke refresh token + xóa cookie server-side)
    Ctx->>Ctx: clearTokens(), setUser(null) — best-effort, vẫn dọn state<br/>kể cả khi request logout lỗi mạng
    UI->>UI: navigate("/login")
```

**Vì sao `refreshTokens()` phải dùng chung 1 Promise in-flight**: refresh token phía backend là
dùng-một-lần (rotation) — nếu bootstrap effect và interceptor 401 cùng gọi refresh song song với
cùng 1 token cũ, lệnh gọi thứ 2 sẽ luôn thất bại 401 và khiến người dùng bị đăng xuất oan. Chi
tiết bug thật đã gặp (React StrictMode double-invoke effect) xem `README.md` mục "Bảo mật token".

## 2. Luồng chuyến đi + chi tiêu (tạo khoản chi, cập nhật dây chuyền qua nhiều tab)

Khi mở 1 chuyến đi, `TripDetailPage` tải song song mọi dữ liệu cần cho toàn bộ 5 tab cùng lúc:

```mermaid
flowchart TD
    Start(["Mở TripDetailPage — route /trips/:tripId"]) --> Effect["useEffect [tripId] chạy loadAll()"]
    Effect --> Parallel["Promise.all: getTrip + loadMembers + loadPlaces<br/>+ loadSettlement + loadNotes (song song)"]
    Parallel --> State["setTrip / setMembers / setPlaces / setSettlement / setNotes<br/>(guard bởi isMountedRef — bỏ qua nếu trang đã unmount<br/>hoặc tripId đã đổi trước khi Promise.all xong)"]
    State --> Render["Re-render: Card tiêu đề chuyến đi + Tabs<br/>(Thành viên / Chi tiêu / Địa điểm / Ghi chú / Công nợ)"]
    Render --> Expenses["useExpenses(tripId, filters) tự fetch riêng<br/>(hook độc lập, có AbortController + filter category/dateRange)"]
    Expenses --> RenderExpenses["Tab 'Chi tiêu' render ExpenseForm + ExpenseFilterBar + ExpenseList"]
```

Tạo 1 khoản chi mới là ví dụ rõ nhất của "cập nhật dây chuyền" — vì một khoản chi có thể vừa tạo
địa điểm mới vừa đổi công nợ, nên 3 phần dữ liệu được nạp lại cùng lúc, không chỉ danh sách chi tiêu:

```mermaid
sequenceDiagram
    participant U as Người dùng
    participant EF as ExpenseForm
    participant API as expenseApi
    participant GW as gateway-service
    participant TDP as TripDetailPage (state cha)
    participant Views as ExpenseList / PlaceList / SettlementSummary

    U->>EF: điền tên/số tiền/người trả/cách chia<br/>(tuỳ chọn gắn địa điểm có sẵn hoặc tạo mới), bấm "Thêm khoản chi"
    EF->>API: createExpense(tripId, {title, amount, currency, category?,<br/>paidBy, splits?/participantUserIds?, spentAt?, placeId?/newPlace?})
    API->>GW: POST /api/v1/trips/{tripId}/expenses
    GW-->>API: 201 ExpenseResponse
    API-->>EF: khoản chi vừa tạo
    EF->>EF: form.resetFields(), setSplitType("EQUAL"), setAttachPlace(false)
    EF->>TDP: onCreated() → handleExpenseCreated()
    TDP->>TDP: Promise.all([reloadExpenses(), loadPlaces(), loadSettlement()])
    Note over TDP: Không chỉ reload chi tiêu — 1 khoản chi mới có thể<br/>vừa tạo Place mới, vừa đổi công nợ (netting tính lại)
    TDP-->>Views: expenses/places/settlement mới → setState → re-render
    Views-->>U: Thấy khoản chi mới trong ExpenseList,<br/>địa điểm mới (nếu có) trong tab Địa điểm,<br/>công nợ cập nhật trong tab Công nợ
```

## 3. Luồng xác nhận đã thanh toán (Settlement payment confirmation, bổ sung 2026-09-08)

```mermaid
sequenceDiagram
    participant U as Người dùng (chủ nợ)
    participant SS as SettlementSummary
    participant API as tripApi
    participant GW as gateway-service
    participant TDP as TripDetailPage (state cha)

    Note over SS: Nút "Đã nhận" chỉ hiện ở dòng có tx.toUserId === user.id<br/>(người dùng hiện tại chính là người được nợ ở dòng đó)
    U->>SS: bấm "Đã nhận" (1 dòng) hoặc "Xác nhận đã nhận tất cả"
    SS->>SS: setConfirmingKey(key) — disable mọi nút xác nhận khác trong lúc chờ
    SS->>API: confirmSettlementPayment(tripId, fromUserId?)
    API->>GW: POST /api/v1/trips/{tripId}/settlement/payments {fromUserId?}
    Note over GW: toUserId luôn lấy từ JWT của người gọi, không nhận từ client<br/>— đây là toàn bộ cơ chế "chỉ chủ nợ mới xác nhận được"
    alt Thành công
        GW-->>API: 200 SettlementResponse (đã tính lại sau khi trừ phần vừa xác nhận)
        API-->>SS: settlement mới
        SS->>TDP: onUpdated(settlement mới)
        TDP->>TDP: setSettlement(settlement mới)
        TDP-->>SS: props.settlement mới → re-render
        SS-->>U: Dòng vừa xác nhận biến mất khỏi danh sách<br/>(hoặc số tiền giảm, tuỳ khoản nợ mới phát sinh sau đó)
    else Lỗi (mất mạng, hoặc backend từ chối)
        GW-->>API: lỗi (vd 4xx/5xx)
        API-->>SS: reject
        SS->>SS: message.error(...) — settlement giữ nguyên, không đổi state
    end
    SS->>SS: setConfirmingKey(null)
```

Xem `docs/ARCHITECTURE.md` §8 để hiểu vì sao việc xác nhận được cộng/trừ vào bước "tính net
balance" thay vì gắn lên 1 dòng giao dịch cụ thể (thuật toán netting sinh ra cặp from/to không ổn
định giữa các lần tính).

## 4. Luồng chi tiêu cá nhân (`FinancePage` — không offline-first, khác mobile-app)

```mermaid
sequenceDiagram
    participant U as Người dùng
    participant FP as FinancePage
    participant Hooks as useFinanceCategories / useFinanceTransactions / useFinanceSummary
    participant API as financeApi
    participant GW as gateway-service

    Note over FP: Mount lần đầu, hoặc đổi tháng / bộ lọc Thu-Chi / danh mục
    FP->>Hooks: 3 hook tự fetch song song, độc lập với nhau
    Hooks->>API: listCategories() / listTransactions({from,to,kind,categoryId}) / getSummary({from,to})
    API->>GW: GET /api/v1/finance/categories, /finance/transactions, /finance/summary
    GW-->>API: 200 dữ liệu tương ứng
    API-->>Hooks: categories / transactions / summary
    Hooks-->>FP: setState trong từng hook<br/>(guard bằng AbortController nếu tháng/bộ lọc đổi giữa lúc đang chờ)
    FP-->>U: Re-render: card tổng Thu/Chi/Còn lại theo từng loại tiền tệ,<br/>bảng giao dịch (TransactionTable), biểu đồ tỉ lệ theo danh mục (CategoryBreakdownChart)

    Note over U,GW: --- Thêm hoặc sửa 1 giao dịch ---
    U->>FP: bấm "Thêm giao dịch" (hoặc "Sửa" trên 1 dòng của bảng)
    FP->>FP: setFormOpen(true), setEditingTransaction(transaction hoặc null)
    U->>FP: điền form (loại Thu/Chi, số tiền, tiền tệ, danh mục, thời điểm, ghi chú), bấm Lưu
    FP->>API: createTransaction(...) hoặc updateTransaction(id, ...)
    API->>GW: POST hoặc PUT /api/v1/finance/transactions[/{id}]
    GW-->>API: 200/201 transaction
    API-->>FP: onSaved() → setFormOpen(false), refreshAll()
    FP->>Hooks: reloadTransactions() + reloadSummary()
    Hooks->>API: listTransactions(...) / getSummary(...) (gọi lại)
    API->>GW: GET lại 2 endpoint trên
    GW-->>API: 200 dữ liệu mới
    Hooks-->>FP: setState → re-render bảng giao dịch + card tổng + biểu đồ

    Note over FP: Khác mobile-app: không có bước SQLite / pending_sync / POST /finance/sync —<br/>web-app luôn gọi thẳng CRUD + /summary, không hoạt động khi mất mạng<br/>(xem docs/ARCHITECTURE.md §16.3 — quyết định có chủ đích, vì web không cần offline-first)
```

## 5. Ghi chú về cleanup / memory-leak trong các luồng trên

Mọi hook fetch-on-mount trong `src/hooks/` (`useTrips`, `useExpenses`, `useFinanceCategories`,
`useFinanceTransactions`, `useFinanceSummary`) và các trang tự fetch song song trong `useEffect`
(`TripDetailPage`, `FriendsPage`, `AuthContext`'s bootstrap) đều huỷ/bỏ qua request đang chạy khi
component unmount hoặc dependency đổi trước khi request cũ kịp trả lời — bằng `AbortController`
(cho các hook, truyền `signal` xuống `src/api/*.js`) hoặc một cờ `cancelled`/`isMountedRef` (cho
các trang có nhiều lệnh gọi song song dùng chung). Xem chi tiết từng file trong JSDoc tương ứng —
nguyên tắc chung ở `feedback_coding_principles.md` (kiểm soát memory leak, xem cả sang dự án khác).
