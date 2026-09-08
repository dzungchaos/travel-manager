# CLAUDE.md — mobile-app

> Đọc kèm `CLAUDE.md` tổng (repo `travel-manager/docs`) để nắm bối cảnh toàn hệ thống. File này chỉ tập trung chi tiết kỹ thuật riêng của repo Mobile (Android, React Native).

## 1. Vai trò của repo này

App Android bằng React Native. **iOS chưa làm ở giai đoạn này** (không có môi trường Xcode) — nhưng nên tránh dùng thư viện/API chỉ chạy được trên Android thuần túy nếu không cần thiết, để dễ bật lại iOS sau này (React Native đã giúp phần lớn việc này tự nhiên, chỉ cần lưu ý khi chọn native module bên thứ 3).

Gọi API **duy nhất qua Gateway**, giống `web-app`.

## 2. Công nghệ

- React Native (khuyến nghị dùng React Native CLI hoặc Expo — nếu ưu tiên tốc độ setup và không cần custom native module phức tạp ở giai đoạn đầu, Expo sẽ nhanh hơn; nếu dự đoán sẽ cần tích hợp native sâu, dùng React Native CLI thuần. Quyết định cụ thể nên chốt trước khi Claude Code khởi tạo project, vì ảnh hưởng toàn bộ cấu trúc thư mục bên dưới)
- HTTP client: `axios`
- Navigation: `@react-navigation/native`
- State: React Context + hooks (đồng nhất cách tiếp cận với `web-app` dù không share code)
- Lưu trữ token trên thiết bị: `react-native-keychain` hoặc `@react-native-async-storage/async-storage` (khuyến nghị `keychain` cho refresh token vì bảo mật hơn, `AsyncStorage` chấp nhận được cho access token ngắn hạn)

## 3. Cấu trúc thư mục (giả định dùng React Native CLI; nếu dùng Expo, cấu trúc `App.js`/`app.json` sẽ khác đôi chút nhưng phần `src/` giữ nguyên tư duy)

```
mobile-app/
├── package.json
├── metro.config.js
├── babel.config.js
├── README.md
├── CLAUDE.md
├── .gitignore
├── .env.example
├── index.js
├── App.tsx
├── android/                          # project Android native (generated, ít khi sửa tay)
├── src/
│   ├── navigation/
│   │   ├── AppNavigator.tsx
│   │   ├── AuthNavigator.tsx          # Login, Register, ForgotPassword
│   │   └── MainNavigator.tsx          # Tab: Trips, Friends, Profile
│   │
│   ├── api/
│   │   ├── axiosClient.ts             # base URL Gateway + interceptor refresh token
│   │   ├── authApi.ts
│   │   ├── userApi.ts
│   │   ├── friendApi.ts
│   │   ├── tripApi.ts
│   │   ├── expenseApi.ts
│   │   └── placeApi.ts
│   │
│   ├── context/
│   │   └── AuthContext.tsx
│   │
│   ├── screens/
│   │   ├── auth/
│   │   │   ├── LoginScreen.tsx
│   │   │   ├── RegisterScreen.tsx
│   │   │   └── ForgotPasswordScreen.tsx
│   │   ├── profile/
│   │   │   ├── ProfileScreen.tsx
│   │   │   └── ChangePasswordScreen.tsx
│   │   ├── friends/
│   │   │   └── FriendsScreen.tsx
│   │   └── trips/
│   │       ├── TripListScreen.tsx
│   │       ├── TripDetailScreen.tsx
│   │       ├── CreateTripScreen.tsx
│   │       ├── ExpenseListScreen.tsx
│   │       ├── ExpenseFormScreen.tsx
│   │       ├── PlaceListScreen.tsx
│   │       ├── PlaceFormScreen.tsx
│   │       └── SettlementScreen.tsx
│   │
│   ├── components/
│   │   ├── common/
│   │   │   ├── CurrencyInput.tsx
│   │   │   ├── DateRangePicker.tsx
│   │   │   └── LoadingSpinner.tsx
│   │   └── trip/
│   │       ├── TripMemberPicker.tsx
│   │       ├── ExpenseCard.tsx
│   │       ├── ExpenseFilterBar.tsx
│   │       ├── PlaceCard.tsx
│   │       └── PlaceFilterBar.tsx
│   │
│   ├── hooks/
│   │   ├── useAuth.ts
│   │   ├── useTrips.ts
│   │   └── useExpenses.ts
│   │
│   ├── storage/
│   │   └── secureStorage.ts            # wrapper cho keychain/AsyncStorage
│   │
│   └── utils/
│       ├── currencyFormatter.ts
│       └── dateFormatter.ts
│
└── __tests__/
    └── screens/
        └── auth/LoginScreen.test.tsx
```

## 4. Biến môi trường

React Native không đọc `.env` runtime như web — dùng `react-native-config` hoặc `react-native-dotenv` để inject lúc build:

```
GATEWAY_BASE_URL=http://<IP_LAN_cua_may_chay_backend>:8280
```

**Lưu ý quan trọng:** vì backend chạy trên PC cá nhân (không phải `localhost` từ góc nhìn điện thoại thật), khi test trên thiết bị Android thật cần dùng **IP LAN của máy chạy backend** (ví dụ `192.168.x.x:8280`), không dùng `localhost`. Nếu test trên Android Emulator, dùng `10.0.2.2:8280` để trỏ về máy host. Ghi rõ điều này trong `README.md` của repo để tránh nhầm lẫn khi setup.

## 5. Luồng nghiệp vụ cần lưu ý (tương tự `web-app`, khác biệt về UI native)

- Đăng nhập/refresh token: interceptor `axiosClient` tự refresh khi 401.
- Quên mật khẩu: chỉ có form nhập số điện thoại + màn hình xác nhận chờ admin — không có bước OTP.
- Tạo chuyến đi: chọn thành viên từ danh sách bạn bè qua API tìm kiếm.
- Form chi tiêu: giống `web-app` — category mặc định "Khác" nếu không chọn, gợi ý tự động từ backend, `spentAt` mặc định hiện tại nhưng cho sửa qua date-time picker native.
- Địa điểm: URL Google Maps dùng `Linking.openURL()` của React Native để mở app Google Maps (nếu có cài) hoặc trình duyệt.

## 6. Nguyên tắc code

- Toàn bộ gọi API qua `src/api/`, không gọi `axios` trực tiếp trong screen/component.
- Refresh token lưu qua `secureStorage.ts` (keychain), không lưu plain trong `AsyncStorage` nếu tránh được.
- Test trên Android thật + emulator trước khi coi 1 tính năng là "xong" — do khác biệt về network config (mục 4).
- Không hardcode `GATEWAY_BASE_URL`, đọc qua `react-native-config`.

### 6.1 Bổ sung 2026-09-07 (áp dụng cho code mới và khi sửa code cũ)

- **Không hardcode màu.** Mọi màu lấy từ `useAppTheme().colors`; token màu chỉ khai báo ở `src/theme/palette.ts`. Màu cố định sẽ hỏng ở Night Mode (các màu xám `#666`/`#999` cũ gần như vô hình trên nền tối).
- **Cleanup mọi thứ đăng ký trong `useEffect`** — listener (NetInfo, AppState), timer, subscription, và abort request đang bay. Provider sống suốt vòng đời app nên rò rỉ ở đây không bao giờ tự khỏi.
- **`useMemo` cho context value.** Không có nó thì object đổi identity mỗi lần render và ép mọi consumer render lại vô ích.
- **Tầng lõi không phụ thuộc vào feature.** `AuthContext`/`axiosClient` không được import từ `src/features/**`; nếu một feature cần phản ứng với việc đăng xuất thì tự nó theo dõi trạng thái auth (như `FinanceProvider` đang làm). Làm ngược lại thì mỗi feature thêm vào sau đều bị đấu dây vào luồng logout, và unit test của auth sẽ kéo theo cả native module của feature đó.
- **Feature lớn đặt trong `src/features/<tên>/`** với đủ tầng riêng (storage/api/sync/screens), thay vì rải vào `src/screens` + `src/api` chung — xem `src/features/finance/` làm mẫu.

### 6.2 Bổ sung 2026-09-08

- **Header + tab bar dùng `colors.primaryContainer`, không phải `colors.surface`.** Phản hồi thật: chỉ có nút bấm đổi màu xanh cốm là chưa đủ rõ, nền vẫn trắng. `toNavigationTheme` ở `src/theme/index.ts` map `card` (react-navigation dùng chung token này cho cả header lẫn tab bar) sang `primaryContainer` để 2 khu vực đó thành 1 "khung thương hiệu" rõ màu bao quanh nội dung — nội dung bên trong (Card/Surface) vẫn giữ `colors.surface` trắng để dễ đọc dữ liệu.
- **Ripple của `tabBarButton` phải set tường minh, không dùng mặc định của react-navigation.** Ripple mặc định (`borderless: true`, không set màu) không bị cắt gọn theo item — tràn sang tab bên cạnh mỗi lần bấm (lỗi thật, tái hiện ổn định, phát hiện 2026-09-08). `MainNavigator.tsx` tự truyền `tabBarButton` dùng `Pressable` với `android_ripple={{ color: colors.primary + "33", borderless: false }}` + `overflow: "hidden"`.

### 6.3 Logo/icon app (bổ sung 2026-09-08)

Trước bản này `icon.png` là icon mặc định của template Expo (còn nguyên khung lưới thiết kế, chưa từng được thay) và không có splash screen nào được cấu hình. Đã thêm bộ nhận diện riêng — la bàn (chuyến đi) tựa vào 1 đồng xu "đ" (chi tiêu), cùng seed hình với `web-app/src/components/common/Logo.jsx` + `web-app/public/favicon.svg` để 2 nền tảng đọc là 1 thương hiệu.

- **`scripts/generate-icons.js`** (cần `sharp`, đã thêm `devDependency`) là **nguồn sinh duy nhất** cho mọi asset raster trong `assets/` (`icon.png`, `android-icon-foreground/monochrome.png`, `splash-icon.png`, `favicon.png`, `logo.png`) — sửa hình/màu thì sửa file này rồi chạy `node scripts/generate-icons.js`, không sửa tay file PNG.
- `android-icon-foreground.png` cố tình vẽ trong vòng tròn bán kính ~338px quanh tâm 1024×1024 (66% "safe zone" của Android adaptive icon) để không bị cắt bởi mask hình tròn/squircle tùy launcher — xem comment trong script.
- `adaptiveIcon` giờ chỉ dùng `backgroundColor` (xanh cốm), bỏ hẳn `backgroundImage` — đơn giản hơn, không cần thêm 1 asset ảnh chỉ để tô màu phẳng.
- **Icon app + splash là cấu hình native** (`app.json`), khác với theme/màu trong JS — đổi xong **phải build lại APK** (`eas build`), không đẩy qua `eas update` (OTA) được, xem `README.md` phần "Build APK + cập nhật OTA".
- Đã dùng `logo.png` (bản trong suốt, không nền) hiển thị trên `LoginScreen.tsx` — ảnh JS `require()` nên phần này (khác icon/splash) đẩy được qua OTA bình thường nếu chỉnh sửa sau này.

### 6.4 `DateTimePicker` trên Android: không dùng `mode="datetime"` (bổ sung 2026-09-09)

`mode="datetime"` của `@react-native-community/datetimepicker` **chỉ được thư viện hỗ trợ trên iOS** (ghi rõ trong README của thư viện — Android không có dialog ngày+giờ gộp ở tầng native). `src/components/common/DateRangePicker.tsx` từng dùng component khai báo (`<DateTimePicker mode="datetime">`) cho cả 2 nền tảng — trên Android việc này **treo cứng app** (màn hình xám hoàn toàn, không back được, phải kill app), lỗi thật do người dùng phát hiện khi lọc theo khoảng ngày ở tab Chi tiêu/Địa điểm.

Đã sửa theo đúng khuyến nghị của thư viện cho Android: dùng API mệnh lệnh `DateTimePickerAndroid.open()` thay vì mount component khai báo, và nối 2 dialog (ngày rồi tới giờ) thay vì xin 1 `mode` không tồn tại trên nền tảng đó. iOS vẫn giữ component khai báo với `mode="datetime"` như cũ (hoạt động đúng, thư viện hỗ trợ chính thức).

**Rút ra**: `tsc` không bắt được lỗi này vì type của prop `mode` không tách theo nền tảng (không có lỗi biên dịch dù dùng sai) — khi thêm picker mới, đọc kỹ phần "chỉ hỗ trợ trên X" trong README của thư viện thay vì tin vào type hợp lệ ở TypeScript.
