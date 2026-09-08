# mobile-app

App Android của hệ thống travel-manager — React Native (Expo, managed workflow), TypeScript. Gọi API **duy nhất qua Gateway**, không gọi thẳng `user-service`/`trip-service`, giống `web-app`.

Xem thêm bối cảnh kỹ thuật đầy đủ tại [CLAUDE.md](./CLAUDE.md) và bối cảnh toàn hệ thống tại `docs/CLAUDE.md`.

## Quyết định kỹ thuật

- **Expo (managed workflow, SDK 57)** thay vì React Native CLI thuần — CLAUDE.md cho phép chọn 1 trong 2, ưu tiên tốc độ setup vì app không cần custom native module phức tạp ở giai đoạn này (`create-expo-app --template blank-typescript`).
- **UI kit: React Native Paper** — bộ component Material Design đầy đủ (TextInput, Button, Card, Menu, SegmentedButtons, Snackbar...), giúp dựng nhanh các màn hình tương đương `web-app` (antd).
- **Navigation**: `@react-navigation/native` với native-stack + bottom-tabs, đúng theo CLAUDE.md.
- **State**: React Context + hooks, đồng nhất tư duy với `web-app` (không share code, nhưng cùng pattern `AuthContext` + `useAuth`/`useTrips`/`useExpenses`).
- **Date/time picker**: `@react-native-community/datetimepicker` — chọn thay vì `react-native-paper-dates` để giảm số lượng dependency bên thứ 3 phải quản lý, dùng cho cả `DateRangePicker` (custom, ghép từ 2 `Button` + picker hiện theo kiểu imperative) lẫn `spentAt` trong form chi tiêu.
- **Biến môi trường**: dùng `EXPO_PUBLIC_*` (native support của Expo, đọc qua `process.env.EXPO_PUBLIC_...`) — **lệch với đề xuất `react-native-config`/`react-native-dotenv` của CLAUDE.md §4**, vì 2 thư viện đó dành cho bare React Native CLI workflow, không cần thiết (và không tương thích tốt) với Expo managed workflow đã chọn ở trên.

### Bảo mật token

- **Access token**: chỉ lưu trong bộ nhớ (biến module-level trong `tokenStore.ts`), mất khi app bị kill, được khôi phục qua bước "silent refresh" lúc khởi động (`AuthContext` bootstrap effect).
- **Refresh token**: lưu qua `expo-secure-store` — dùng Keychain (iOS) / Keystore (Android) của hệ điều hành, **không có rủi ro XSS như `localStorage` ở `web-app`**. Đây là điểm khác biệt tích cực so với web, không phải nợ kỹ thuật.
- Áp dụng đúng bài học từ `web-app`: mọi nơi refresh token (interceptor 401 lẫn bootstrap của `AuthContext`) đều dùng chung 1 hàm `refreshTokens()` (dedupe qua 1 promise in-flight duy nhất) thay vì gọi `authApi.refresh()` trực tiếp ở nhiều chỗ — tránh race condition với refresh token dùng-một-lần (single-use rotating) của backend. Fix này được áp dụng **chủ động ngay từ đầu** ở mobile-app, không phải phát hiện qua bug thật như ở `web-app`.

## Yêu cầu

- Node.js 22+, npm 10+
- Expo CLI (dùng qua `npx expo`, không cần cài global)
- `gateway-service` đang chạy — và qua đó là `user-service`/`trip-service`.
- Điện thoại Android thật (cùng mạng WiFi với máy chạy backend) hoặc Android Emulator, cài **Expo Go** để chạy thử. *(Xem mục "Trạng thái verify" bên dưới — máy dùng để phát triển hiện chưa có emulator/thiết bị sẵn sàng.)*

## Cấu hình & chạy

```bash
cp .env.example .env
npm install
npx expo start
```

Quét mã QR bằng app **Expo Go** trên điện thoại Android thật, hoặc bấm `a` để mở Android Emulator (nếu đã cài).

**Lưu ý quan trọng về mạng** (xem chi tiết trong `.env.example`): backend chạy trên PC, không phải trên điện thoại — `localhost` từ góc nhìn điện thoại thật là chính nó, không phải PC.
- Điện thoại thật (cùng WiFi với PC chạy backend): dùng IP LAN của PC, ví dụ `http://192.168.1.23:8280` (tìm bằng `ipconfig` trên PC).
- Android Emulator: dùng `http://10.0.2.2:8280` (alias đặc biệt trỏ về máy host).

```bash
npm run typecheck   # tsc --noEmit
npm run test        # Jest (jest-expo preset) + React Native Testing Library
```

## Build APK để cài thử trực tiếp (không qua Expo Go)

Managed workflow của Expo vẫn build được APK cài thử cục bộ, không bắt buộc phải dùng dịch vụ cloud (EAS Build, cần tài khoản Expo). Cách làm — sinh code native Android rồi build bằng Gradle local:

```bash
cp .env.example .env   # rồi sửa EXPO_PUBLIC_GATEWAY_BASE_URL thành IP LAN thật của máy chạy backend — xem mục 4
npx expo prebuild --platform android --no-install   # sinh thư mục android/ (gitignored, sinh lại được bất cứ lúc nào)
cd android
./gradlew.bat assembleRelease                        # KHÔNG dùng assembleDebug — xem lý do bên dưới
```

APK release ra ở `android/app/build/outputs/apk/release/app-release.apk` (~80MB). Cài trực tiếp bằng cách copy sang điện thoại rồi mở file (bật "Cài đặt từ nguồn không xác định"), hoặc `adb install app-release.apk` nếu điện thoại nối USB. Ký bằng debug keystore mặc định (`android/app/debug.keystore`) — đủ để cài thử, **không dùng để phát hành lên Play Store**.

**⚠️ Dùng `assembleRelease`, không dùng `assembleDebug`.** Build `debug` **không nhúng JS bundle vào APK** — app cài xong sẽ cố kết nối tới Metro dev server trên máy phát triển và báo lỗi "Unable to load script" nếu không có Metro đang chạy cùng mạng. Build `release` nhúng sẵn `assets/index.android.bundle`, chạy độc lập hoàn toàn không cần máy dev đang bật (chỉ cần backend đang chạy — xem cảnh báo mạng bên dưới).

**Yêu cầu máy build**: Android SDK (Platform 36 + Build-Tools 36 + NDK — Gradle tự tải nếu thiếu, cần internet + đã accept SDK license), JDK 21 (dùng chung với backend Java). Đường dẫn SDK khai trong `android/local.properties` (file này gitignored, tạo lại nếu mất: `sdk.dir=<đường dẫn Android SDK>`).

**⚠️ App cài xong vẫn cần backend đang chạy trên PC + điện thoại cùng mạng WiFi.** URL Gateway bị nhúng cứng vào bundle lúc build (đọc từ `.env` tại thời điểm chạy `gradlew`), không đổi được sau khi cài — đổi `.env` thì phải build lại APK mới. Nếu điện thoại không cùng mạng WiFi với PC, hoặc backend chưa bật (xem runbook trong `web-app/README.md`), app cài được nhưng mọi màn hình gọi API sẽ báo lỗi.

### Các lỗi đã gặp khi build lần đầu trên máy này (đều không phải lỗi code)

- **`ninja: ... fatal error: cannot open file '...avx512vldqintrin.h': unspecified system_category error`** khi build `react-native-screens`. Nguyên nhân: NDK được Gradle tự tải về **ngay trong cùng lần build** đó, trình biên dịch cố đọc 1 file header ngay lúc NDK vừa giải nén xong (transient — file đã tồn tại đầy đủ trên đĩa khi kiểm tra lại). Build lại lần 2 (không cần xóa gì) chạy qua ngay.
- **`ninja: error: ... Filename longer than 260 characters`** khi build `:app` ở `assembleRelease` (không xảy ra ở `assembleDebug`, vì tên thư mục `RelWithDebInfo` dài hơn `Debug` vài ký tự, vừa đủ vượt giới hạn 260 ký tự đường dẫn của Windows). CMake mirror nguyên path tuyệt đối của source file (`D:\Projects\...\node_modules\...`) vào trong thư mục build native — dự án này nằm ở path khá sâu nên bị vượt ngưỡng. **Đã fix trong `android/app/build.gradle`** bằng cách trỏ `externalNativeBuild.cmake.buildStagingDirectory` sang `C:/rnb` (path ngắn, ngoài project) thay vì dùng `.cxx` mặc định trong thư mục project. Không cần bật Windows Long Path (thay đổi cấp hệ thống) để fix việc này.
- **Đổi `.env` không tự động rebuild JS bundle**: Gradle cache task đóng gói bundle theo input là source code, không theo dõi `.env` là input — sửa `.env` rồi chạy lại `assembleRelease` có thể báo toàn bộ `UP-TO-DATE` và **giữ nguyên bundle cũ** (verify bằng cách unzip APK, kiểm tra `assets/index.android.bundle` có chứa giá trị `.env` mới chưa). Nếu đổi `.env`, xóa thư mục cache bundle trước khi build lại:
  ```bash
  rm -rf android/app/build/generated/assets/react android/app/build/generated/sourcemaps/react \
         android/app/build/intermediates/assets android/app/build/intermediates/compressed_assets \
         android/app/build/intermediates/sourcemaps
  ```

## Trạng thái hiện tại

- [x] **Quản lý chi tiêu cá nhân, offline-first** (2026-09-07): tab "Chi tiêu" riêng, tách bạch hoàn toàn với tab "Chuyến đi". Toàn bộ code nằm trong `src/features/finance/` (storage SQLite → sync → context → screens), backend là [finance-service](../finance-service/README.md).
  - **Dùng được khi mất mạng**: UI đọc/ghi thẳng SQLite trên máy, không bao giờ chờ mạng. Có mạng lại thì tự đồng bộ — nghe sự kiện NetInfo, khi app quay lại foreground, và khi kéo để làm mới. Thanh trạng thái nhỏ ở đầu màn hình cho biết đang offline / còn bao nhiêu thay đổi chờ đồng bộ.
  - Màn danh sách theo tháng (tổng thu/chi/số dư **theo từng loại tiền tệ**, không quy đổi), màn nhập giao dịch, màn thống kê (biểu đồ thanh tỉ lệ theo danh mục), màn quản lý danh mục.
  - Thống kê tính ở local từ **cùng nguồn dữ liệu** với màn danh sách (`financeSummary.ts` — hàm thuần, có unit test) nên hai màn không bao giờ lệch nhau và vẫn chạy khi offline.
  - Đăng xuất sẽ xoá dữ liệu chi tiêu dưới máy, tránh tài khoản sau thấy dữ liệu tài khoản trước.
- [x] **Bảng màu + Night Mode** (2026-09-07): thay theme mặc định trắng/xám bằng bảng màu teal dịu. Chọn **Hệ thống / Sáng / Tối** trong màn Hồ sơ, lựa chọn được lưu lại; chế độ "Hệ thống" bám theo Night Mode của Android và đổi ngay khi gạt công tắc. Toàn bộ token màu nằm ở `src/theme/palette.ts` (không import React/Paper nên bê sang dự án khác được).
- [x] **Vá lỗ hổng logout** (2026-09-07): trước đây chỉ xoá token dưới máy, **không gọi `/auth/logout`** để revoke phía server — refresh token cũ vẫn sống tới 30 ngày sau khi đăng xuất (web-app đã vá từ 2026-08-23, mobile bị bỏ quên).
- [x] Khung project Expo + TypeScript, navigation (`AppNavigator` → `AuthNavigator`/`MainNavigator` với 4 tab Chuyến đi/Chi tiêu/Bạn bè/Hồ sơ), `AuthContext` + `axiosClient` (async, refresh-token interceptor dedupe).
- [x] Đầy đủ màn hình theo CLAUDE.md: Auth (đăng nhập/đăng ký/quên mật khẩu, có validate client-side trường bắt buộc trước khi gọi API), Hồ sơ (xem/sửa, đổi mật khẩu, đăng xuất), Bạn bè (danh sách, gửi/chấp nhận/từ chối lời mời, hủy kết bạn), Chuyến đi (danh sách, tạo, chi tiết là màn hình hub dẫn tới Thành viên/Chi tiêu/Địa điểm/Công nợ), Chi tiêu (form đầy đủ chia đều/tùy chỉnh + gợi ý category + gắn địa điểm, lọc theo category/thời gian), Địa điểm (thêm + lọc theo thời gian, mở Google Maps qua `Linking.openURL()`), Công nợ (danh sách ai nợ ai, có đơn vị tiền tệ).
- [x] **Tìm bạn bè để thêm bằng số điện thoại** (theo yêu cầu chốt lại của người dùng, khác với đề xuất ban đầu của CLAUDE.md): `FriendsScreen` có modal "tìm rồi xác nhận" — nhập SĐT → Tìm kiếm → hiện tên người tìm được → Gửi lời mời để xác nhận. Dùng chung endpoint `GET /api/v1/users/search?phone=` mới thêm ở `user-service` (xem [user-service/README.md](../user-service/README.md)), cùng endpoint đã dùng lại ở `web-app`. Lưu ý đây là luồng **khác** với `TripMemberPicker` (tìm theo tên trong danh sách bạn bè hiện có để thêm vào chuyến đi) — 2 nhu cầu khác nhau nên giữ 2 API/luồng riêng.
- [x] **Ghi chú chuyến đi** (2026-08-22, ngoài phạm vi CLAUDE.md gốc): màn hình `TripNotesScreen` mới (vào từ Card "Ghi chú" trong `TripDetailScreen`) — thêm/xem/xóa ghi chú tự do. Bất kỳ thành viên nào cũng xóa được, không riêng người tạo (khớp API `trip-service`).
- [x] **Xuất Excel chi tiêu** (2026-08-22): nút "Xuất Excel" trong `ExpenseListScreen`. RN không có cơ chế "tải về" kiểu trình duyệt, nên dùng `expo-file-system` (`File.downloadFileAsync`) tải file vào cache, rồi `expo-sharing` mở hộp thoại chia sẻ để người dùng tự lưu vào Drive/Files/gửi email... Xuất Google Sheet — người dùng đã quyết định không cần, chỉ Excel là đủ.
- [x] `npm run typecheck` sạch (0 lỗi), `npm run test` xanh (3 test cho `LoginScreen`), `npx expo export --platform android` bundle thành công (Metro, 1175 module, không lỗi).

### Trạng thái verify

Máy dùng để phát triển phiên này **không có Android SDK cmdline-tools/system-images/AVD** sẵn sàng (`adb devices` rỗng, không có emulator nào được tạo), nên **chưa test được trực quan trên thiết bị/emulator thật** — quyết định có chủ đích của người dùng để ưu tiên hoàn thành code trước, verify trực quan sau. Đã verify ở mức có thể làm được mà không cần thiết bị:

- **Typecheck**: `npx tsc --noEmit` — 0 lỗi.
- **Bundle**: `npx expo export --platform android` — Metro bundle thành công, không lỗi resolve module/JSX/TypeScript.
- **Unit test**: `npm run test` — 3 test cho `LoginScreen` (render đúng field, validate lỗi khi submit form rỗng, gọi đúng API `authApi.login` với dữ liệu đã nhập) chạy qua Jest (`jest-expo` preset) + `@testing-library/react-native`, mock `authApi`/`userApi`/`expo-secure-store`.

**Việc còn lại cho người dùng**: cài Expo Go trên điện thoại Android thật (hoặc dựng Android Emulator), chạy `npx expo start`, và thao tác thử toàn bộ luồng nghiệp vụ thật (đăng ký/đăng nhập, kết bạn qua SĐT, tạo chuyến đi, thêm chi tiêu, xem công nợ, mở địa điểm qua Google Maps, đổi mật khẩu, đăng xuất/đăng nhập lại, kill app rồi mở lại để xác nhận session được khôi phục qua silent-refresh) — đúng tinh thần "test trên thiết bị thật trước khi coi 1 tính năng là xong" mà CLAUDE.md §6 yêu cầu, nhưng chưa thực hiện được ở phiên làm việc này do giới hạn môi trường.

### Nợ kỹ thuật đã biết

- Chưa test trên thiết bị/emulator thật (xem "Trạng thái verify" ở trên) — rủi ro lớn nhất là các khác biệt hành vi chỉ xuất hiện lúc chạy thật (tương tự các bug đã phát hiện ở backend/`web-app` khi test thật, ví dụ vấn đề định dạng ngày giờ của `@react-native-community/datetimepicker` trên Android thật, hành vi bàn phím/`KeyboardAvoidingView`, hiệu năng `FlatList` với dữ liệu lớn). **Đặc biệt cần test trên thiết bị thật cho tính năng Xuất Excel** (2026-08-22) — chỉ mới verify được ở mức typecheck/bundle, chưa verify trực quan `expo-sharing` thật sự mở đúng hộp thoại chia sẻ trên Android.
- **`expo-file-system` API v57 đổi hoàn toàn so với các bản trước**: `FileSystem.downloadAsync`/`FileSystem.cacheDirectory` (API cũ) giờ chỉ là stub "sẽ throw lúc runtime" ở top-level import — phải dùng API mới dạng class: `import { File, Paths } from "expo-file-system"`, `File.downloadFileAsync(url, Paths.cache, options)`. Có bản `expo-file-system/legacy` giữ API cũ nhưng đã deprecated. Xem `src/api/tripApi.ts` (`exportExpensesExcel`) để biết cách dùng đúng.
- Biến môi trường `EXPO_PUBLIC_GATEWAY_BASE_URL` cần đúng IP LAN của máy chạy backend, dễ nhầm khi đổi mạng WiFi hoặc đổi máy — xem `.env.example`.

### Build APK + cập nhật OTA (bổ sung 2026-09-08)

Dùng EAS (`eas build --profile production` build APK cài trực tiếp; `eas update --branch production --environment production` đẩy cập nhật JS/asset không cần cài lại APK — xem `eas.json`, `app.json` phần `updates`).

**Lỗi thật đã gặp, dễ lặp lại nếu không biết**: `eas update` **không đọc** block `env` trong build profile của `eas.json` (khác với `eas build`, có đọc) — nếu chỉ cấu hình `EXPO_PUBLIC_GATEWAY_BASE_URL` ở đó, mọi bản OTA sẽ build ra bundle **thiếu hẳn biến này**, khiến toàn bộ request API lỗi (hiện ra như "sai tài khoản/mật khẩu" dù nhập đúng, do lỗi mạng bị nuốt thành message mặc định — xem `src/utils/errorMessage.ts`). Cách đúng: khai báo qua EAS Environment Variables (`eas env:set --name EXPO_PUBLIC_GATEWAY_BASE_URL --value ... --environment production --visibility plaintext`, hoặc lệnh tương đương hiện hành — `env:create` đã deprecated), để cả `eas build` lẫn `eas update` cùng đọc từ 1 nguồn. Kiểm tra nhanh: `eas env:list --environment production`.

**Cách verify 1 bản OTA đã đúng biến môi trường trước khi báo người dùng cài/mở lại app** (tránh lặp lại đúng lỗi trên): sau `eas update`, thư mục `dist/_expo/static/js/android/*.hbc` chính là bundle vừa export — quét chuỗi ASCII trong đó tìm giá trị `EXPO_PUBLIC_GATEWAY_BASE_URL` mong đợi (bundle Hermes không có `strings` command sẵn trên Windows, dùng Python: `re.findall(rb'[\x20-\x7e]{6,}', data)`).
