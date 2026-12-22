# Changelog

Nhật ký các thay đổi đáng chú ý trên toàn bộ hệ thống (đa repo). Chi tiết kỹ thuật đầy đủ nằm ở [ARCHITECTURE.md](./ARCHITECTURE.md) (§14, §15) và trong README/CLAUDE.md của từng repo — file này chỉ tóm tắt theo mốc thời gian để dễ tra cứu "cái gì đổi, khi nào, vì sao".

## 2026-08-23

### Migrate port 808x → 82xx

Đổi port mặc định của 3 service backend để tránh xung đột với các project khác trên cùng máy:

| Service | Port cũ | Port mới |
|---|---|---|
| gateway-service | 8080 | 8280 |
| user-service | 8081 | 8281 |
| trip-service | 8082 | 8282 |

Cập nhật `application.yml`, `.env`/`.env.example` (cả web-app, mobile-app), toàn bộ README/CLAUDE.md, `docs/API.md`, Postman collection.

### Bổ sung tài liệu kiến trúc & deploy

- **[ARCHITECTURE.md](./ARCHITECTURE.md)** (mới): sơ đồ kiến trúc tổng thể, sơ đồ triển khai, sơ đồ tuần tự cho từng luồng nghiệp vụ (auth/JWT, quên mật khẩu, tạo chuyến đi + thêm thành viên, tạo chi tiêu, tất toán công nợ, xuất Excel, tìm bạn qua SĐT, ghi chú chuyến đi), nguyên tắc bảo mật/phân quyền đã áp dụng.
- **[DEPLOYMENT.md](./DEPLOYMENT.md)** (mới): hướng dẫn deploy thủ công — bật 3 service + Redis + PostgreSQL + Cloudflare Tunnel (backend), deploy lên Vercel (web).

### Tự đánh giá bảo mật — phát hiện và vá 6 lỗ hổng

Toàn bộ đã được **verify thật qua API/Browser thật**, không chỉ dựa vào unit test. Xem `docs/ARCHITECTURE.md` §14–§15 để biết chi tiết kỹ thuật + cách verify từng mục.

**Đợt 1:**
1. **CSV/Formula Injection khi xuất Excel** (`trip-service`) — escape chuỗi người dùng nhập bắt đầu bằng `=`/`+`/`-`/`@` trong `ExpenseExportService`.
2. **Thiếu rate limit ở endpoint public** (`user-service`) — `RateLimitFilter` (Redis-backed, theo IP + path) cho `/auth/login`, `/register`, `/forgot-password`.
3. **Gateway không truyền IP client thật xuống downstream** (`gateway-service`) — `ProxyForwardingFilter` resolve và ghi đè `X-Forwarded-For` đáng tin cậy (ưu tiên `Cf-Connecting-Ip`), để rate limit theo IP hoạt động đúng.

**Đợt 2:**
4. **JWT chuyển từ HS256 (secret đối xứng dùng chung 3 service) sang RS256 (khóa bất đối xứng)** — chỉ `user-service` giữ private key; `trip-service`/`gateway-service` chỉ giữ public key để verify.
5. **`X-Admin-Key` so sánh constant-time + báo động Telegram khi sai** (`user-service`) — `MessageDigest.isEqual()` thay `String.equals()`, thêm rate limit cho `/admin/reset-password`, alert Telegram tức thời khi sai key.
6. **Refresh token chuyển từ `localStorage` sang cookie `httpOnly`** (`web-app` + `user-service`) — cookie `HttpOnly; Secure; SameSite=None`, thêm endpoint `/logout`, `/refresh` hỗ trợ cả cookie (web) lẫn JSON body (mobile-app, không đổi).

**Bug hạ tầng phát sinh khi verify đợt 2** (không phải 1 trong 6 lỗ hổng, nhưng chặn đường verify #6 nên phải vá kèm): `ProxyForwardingFilter` ở `gateway-service` dùng `RestClient` với `SimpleClientHttpRequestFactory` (`HttpURLConnection`) — request POST không có body (như `/auth/refresh` kiểu cookie-only) vẫn bị `HttpURLConnection` tự gắn `Content-Type: application/x-www-form-urlencoded`, khiến downstream từ chối với lỗi 500. Đổi sang `JdkClientHttpRequestFactory` (`java.net.http.HttpClient`) để loại bỏ hành vi ngầm này — ảnh hưởng mọi request không có body đi qua Gateway, không riêng `/refresh`.

**Ghi chú vận hành khi tự sinh khóa RS256 mới:** dùng đúng `openssl pkcs8 -topk8 -nocrypt -in private.pem -outform DER | base64 -w0`. Lệnh `openssl pkey -in private.pem -outform DER` (dùng thử ban đầu) có thể xuất PKCS1 DER trần mà OpenSSL tự đọc lại được nhưng Java `KeyFactory`/`PKCS8EncodedKeySpec` từ chối thẳng — xem `user-service/.env.example` và `docs/ARCHITECTURE.md` §15.

### Báo Telegram admin khi có tài khoản mới đăng ký

`user-service` giờ gửi thông báo Telegram ngay khi có người đăng ký tài khoản mới (best-effort, cùng cơ chế với thông báo quên mật khẩu). Đi kèm: thêm timeout tường minh (5s) cho `RestClient` gọi Telegram — verify thật phát hiện lần gọi Telegram đầu tiên sau khi service khởi động (cold TLS handshake) có thể vượt quá timeout 10s của Gateway, khiến client nhận `502` dù đăng ký đã thành công ở backend. Xem `docs/ARCHITECTURE.md` §4.1.

### Nút "Cấp lại mật khẩu" ngay trong tin nhắn Telegram

Tin nhắn thông báo "quên mật khẩu" giờ kèm 1 nút bấm — admin bấm là cấp lại mật khẩu ngay, mật khẩu mới hiện thẳng trong Telegram, không cần tự gọi API admin thủ công nữa (cách cũ vẫn còn, hoạt động song song). Nhận diện nút bấm qua long-polling `getUpdates` trong 1 thread nền của `user-service` (cố ý không dùng webhook, vì backend không phải lúc nào cũng chạy và webhook cần mở endpoint public mới). Có kiểm tra người bấm đúng là admin đã cấu hình trước khi xử lý. Đã verify thật: bấm nút thật trên Telegram, xác nhận DB cập nhật đúng. Xem `docs/ARCHITECTURE.md` §5.

## 2026-09-02

### Script tự động kiểm tra & khởi động lại hệ thống

Thêm `docs/check-system.bat` + `docs/start-all.bat` (kèm `.ps1` tương ứng và `run-service.ps1`) — double-click là kiểm tra/khởi động lại toàn bộ Redis, 3 service backend, Cloudflare Tunnel, và redeploy frontend Vercel nếu URL tunnel đổi, thay vì phải làm thủ công từng bước mỗi khi khởi động lại máy. Xem `docs/DEPLOYMENT.md` Phần 0.

**Bug phát hiện khi verify thật**: lần đầu viết `start-all.ps1`, cách khởi động mỗi service qua `Start-Process powershell -ArgumentList "-NoExit","-Command",$cmd` (nhồi toàn bộ các biến `.env` — bao gồm 2 khóa RS256 dài ~1600 ký tự — vào 1 chuỗi `-Command` duy nhất) khiến `user-service` không lên được, dù compile/chạy thủ công hoàn toàn bình thường; nghi do `Start-Process` dựng lại command-line sai khi chuỗi quá dài/có nhiều dấu nháy đơn lồng nhau. Sửa bằng cách tách thành `run-service.ps1` — mỗi service tự đọc `.env` của chính nó từ đĩa thay vì nhận giá trị qua tham số dòng lệnh, tránh hoàn toàn vấn đề dựng chuỗi.

## 2026-09-07

### Thêm `finance-service` — quản lý chi tiêu cá nhân (offline-first)

Repo/service thứ 6, port **8283**, schema riêng `finance_service` (chung database), tách bạch hoàn toàn với quản lý chuyến đi. Có: ghi thu/chi, danh mục tự định nghĩa (seed sẵn 10 danh mục cho user mới), lọc theo thời gian/loại/danh mục, thống kê theo tháng (tổng thu/chi/số dư theo từng loại tiền tệ + phân bổ theo danh mục kèm phần trăm), và endpoint `/sync` cho đồng bộ offline. Xem `docs/ARCHITECTURE.md` §16 và `finance-service/README.md`.

**Offline-first trên mobile**: UI đọc/ghi thẳng SQLite trên máy nên dùng được bình thường khi mất mạng; có mạng lại thì tự đồng bộ (nghe sự kiện NetInfo + khi app quay lại foreground + kéo để làm mới). Xung đột xử lý theo last-write-wins dựa trên đồng hồ client, còn watermark delta pull dùng đồng hồ server — tách 2 mốc thời gian này là điểm dễ sai nhất của thiết kế, lý do ghi rõ trong README của service.

**Bug thật phát hiện khi verify** (không lộ lúc compile/unit test): `(:param IS NULL OR cột = :param)` trong JPQL làm PostgreSQL sập với `could not determine data type of parameter` — đã đổi sang JPA Specification; và JSON hỏng trả 500 thay vì 400 — đã thêm handler riêng.

### Mobile: bảng màu mới + Night Mode

Thay theme mặc định trắng/xám bằng bảng màu teal dịu, có đủ 2 chế độ sáng/tối và tuỳ chọn **Hệ thống / Sáng / Tối** trong màn Hồ sơ (lựa chọn được lưu lại). Toàn bộ màu hardcode ở 14 file đã được thay bằng 3 component dùng chung `ErrorText` / `MutedText` / `EmptyState` — riêng khối báo lỗi trước đó bị copy-paste y hệt ở 9 màn hình. Xem `docs/ARCHITECTURE.md` §17.

### Mobile: vá lỗ hổng logout còn sót

`logout` trên mobile trước đây chỉ xoá token dưới máy, **không gọi `/auth/logout`** để revoke phía server — refresh token cũ vẫn sống tới 30 ngày sau khi người dùng đăng xuất (web-app đã vá từ 2026-08-23, mobile bị bỏ quên). Đã gọi đúng endpoint, và xoá luôn dữ liệu chi tiêu cá nhân lưu dưới máy khi đăng xuất để tài khoản sau không thấy dữ liệu của tài khoản trước.

### Rà soát code cũ theo nguyên tắc Clean Code/SOLID

Theo yêu cầu áp dụng Clean Code + SOLID + low coupling/high cohesion + chống memory leak cho cả code cũ:
- `AuthContext` (cả mobile): context value giờ được `useMemo` (trước đó tạo object mới mỗi lần render, ép mọi consumer render lại vô ích); thêm cờ `isMounted` để không set state sau khi unmount; `setOnAuthFailure(null)` khi unmount để interceptor axios ở tầng module không giữ closure trỏ vào component đã chết.
- Đảo ngược phụ thuộc `AuthContext` → `finance`: ban đầu cho auth gọi thẳng hàm xoá DB của finance, nhưng như vậy tầng lõi lại phụ thuộc vào một feature (và kéo cả native module của nó vào unit test của auth — làm test đang xanh bị đỏ). Sửa thành `FinanceProvider` tự theo dõi trạng thái đăng nhập.
- `FinanceContext`: gỡ listener NetInfo/AppState và abort request đang bay khi unmount.

### Quản lý chi tiêu cá nhân trên web

Cùng ngày, làm nốt phần web cho `finance-service` (mobile đã có trước đó): mục "Chi tiêu cá nhân" mới trong Sidebar (`web-app/src/pages/finance/`) — tab Giao dịch (bảng theo tháng, lọc theo loại/danh mục, thêm/sửa/xoá qua modal) và tab Thống kê (biểu đồ thanh tỉ lệ theo danh mục, không dùng thư viện chart mới), cộng Drawer quản lý danh mục. Xem `docs/ARCHITECTURE.md` §16.3.

Khác mobile ở một điểm thiết kế: web gọi thẳng các endpoint CRUD/`GET /summary` thay vì `/sync` (web không cần offline-first), và tab Thống kê để server tính thay vì tính lại bằng JS ở client — tránh bảo trì cùng một logic gộp nhóm/tính phần trăm ở 2 nơi.

Đã verify thật qua trình duyệt cả ở dev lẫn trên production (Vercel, qua đúng chuỗi Cloudflare Tunnel → Gateway → finance-service): đăng nhập, xem đúng tổng thu/chi/số dư, thêm/sửa/xoá giao dịch, lọc theo tháng (lần đầu test được query param `from`/`to` của `GET /transactions`, trước đó chưa có client nào gọi), thêm/sửa/xoá danh mục, thống kê đúng tỉ lệ phần trăm.

## 2026-09-08

### Mobile: build APK cài trực tiếp + cập nhật OTA qua EAS

Trước bản này, mobile-app chỉ chạy được qua Expo dev client (Metro). Thêm `eas.json` + cấu hình `expo-updates`/`runtimeVersion`/`updates.url` trong `app.json`, build APK qua `eas build` (cloud, không cần máy Mac lẫn Android SDK local), để từ giờ thay đổi thuần JS/asset chỉ cần `eas update` — không cần build/cài lại APK.

**2 bug thật phát hiện khi verify build APK** (không lộ khi chạy qua dev client):
1. Thư mục `android/` sinh ra từ lần chạy `expo run:android` cũ (dù đã gitignore, không nằm trong git) vẫn được đưa vào build EAS, khiến mọi thay đổi trong `app.json` (kể cả cấu hình `expo-updates`) bị bỏ qua hoàn toàn — build ra APK vẫn dùng đúng manifest cũ. Sửa bằng cách xoá hẳn thư mục này, để EAS luôn tự sinh native project mới từ `app.json` mỗi lần build (đúng thiết kế managed workflow ban đầu).
2. Đặt sai chỗ cấu hình cho phép gọi HTTP thường (không TLS) — khoá `android.usesCleartextTraffic` ở gốc `app.json` **không có tác dụng thật** (đã tưởng nhầm là field hợp lệ); Android mặc định chặn cleartext traffic ở bản release (khác dev client, vốn cho phép ngầm), khiến app cài xong không gọi được API dù đã đúng IP/mạng. Sửa đúng cách: qua plugin `expo-build-properties` (`android.usesCleartextTraffic` trong config của plugin đó). Đã verify bằng cách tải APK về, dùng `aapt dump xmltree` kiểm tra trực tiếp `AndroidManifest.xml` trước khi báo người dùng cài, tránh mất công cài đi cài lại nếu vẫn sai.

### Mobile: kết nối backend qua Tailscale thay vì IP LAN

Điện thoại test và PC chạy backend cùng cài Tailscale — đổi `EXPO_PUBLIC_GATEWAY_BASE_URL` sang IP Tailscale (`100.x.x.x`) thay vì IP LAN (`192.168.x.x`). Lợi ích ngoài việc tránh vướng Windows Firewall (adapter LAN của PC đang bị xếp loại **Public**, khiến Windows chặn hầu hết inbound dù có rule allow riêng cho Java): IP Tailscale cố định theo thiết bị, không đổi mỗi lần đổi Wi-Fi/khởi động lại router như IP LAN — đỡ phải sửa cấu hình lại mỗi lần gặp sự cố kết nối.

### Xác nhận "đã trả nợ" (Settlement Payment)

`trip-service` thêm khả năng đánh dấu công nợ đã thanh toán — theo từng khoản hoặc toàn bộ cùng lúc, **chỉ người được nợ mới xác nhận được** (lấy `toUserId` từ JWT, không nhận từ client). Vấn đề thiết kế chính: thuật toán netting sinh cặp (from,to) không ổn định giữa các lần tính (đổi chi tiêu có thể đổi cách ghép cặp dù tổng nợ mỗi người không đổi), nên khoản đã xác nhận được net vào **số dư tổng của từng người** trước khi chạy netting, không net theo cặp cụ thể — ổn định trước mọi thay đổi cách ghép cặp, và nợ mới phát sinh sau khi đã trả hết nợ cũ vẫn hiện đúng, không lẫn với khoản đã trả (bảng mới `settlement_payment`, xem `trip-service/CLAUDE.md` §7.3). Verify thật qua API (kịch bản trả một phần rồi phát sinh nợ mới) lẫn qua UI web (2 tài khoản test, xác nhận nút "Đã nhận" chỉ hiện đúng phía chủ nợ và cập nhật ngay không cần tải lại trang).

**UI**: `web-app` (`SettlementSummary.jsx`) và `mobile-app` (`SettlementScreen.tsx`) đều thêm nút xác nhận theo từng dòng + nút xác nhận tất cả khi có ≥2 khoản.

### Web: Night Mode + màu chủ đạo "xanh cốm"

`web-app` trước đó chưa có dark mode (chỉ mobile có từ 2026-09-07). Thêm `ThemeContext.jsx` (giữ trạng thái sáng/tối, mặc định theo `prefers-color-scheme`, lưu lựa chọn ở `localStorage`), nút bật/tắt ở Header, map sang `theme.darkAlgorithm`/`defaultAlgorithm` của antd. Đổi màu chủ đạo toàn app (cả web lẫn mobile) sang xanh cốm — `#6E9B4E` (light) / `#9ACB74` (dark) trên web, cùng seed màu với `mobile-app/src/theme/palette.ts`.

Rà lại theo yêu cầu chống hardcode màu đã chốt trước đó (2026-09-07, lúc đầu chỉ áp cho mobile): phát hiện và sửa 6 chỗ hardcode hex trên web (`Header.jsx` nền trắng cứng, `FinancePage.jsx`/`CategoryBreakdownChart.jsx` màu xanh lá/đỏ cứng, `ExpenseList.jsx`/`PlaceList.jsx`/`TripMemberPicker.jsx` màu xám `#999` cứng) — cùng dạng lỗi đã gặp ở mobile, giờ áp dụng luôn cho web. Xem `web-app/CLAUDE.md` §7.

## 2026-12-16

### Mobile: nâng cấp lên Expo SDK 58 (app 1.1.0)

`mobile-app` chuyển từ Expo SDK 57 (React Native 0.86.2, React 19.2.3) lên SDK 58.1.0 (React Native 0.88.1, React 19.3.0), mọi package do Expo quản lý theo đúng phiên bản SDK 58.1.0 quy định. Người dùng không thấy tính năng hay hành vi nào thay đổi. Xem [design doc](./superpowers/specs/2026-12-15-expo-sdk-58-upgrade-design.md).

**Vì sao nâng cả SDK một lần**: Dependabot nâng từng package riêng lẻ. PR #37 (chỉ nâng `react-native` lên 0.88.1) không cài được (`npm ci` lỗi), vì React Native 0.88.1 cần React `^19.3.0` trong khi SDK 57 ghim React 19.2.3. Trước đó các PR Dependabot #31, #33, #35 (đã merge) còn đưa module của SDK 58 (`expo-secure-store`, `expo-splash-screen`) và `@react-native-community/datetimepicker` 9.3.0 vào app SDK 57 mà không gì phát hiện ra: npm vẫn chấp nhận, còn CI không build app native. Để lần sau CI bắt được, thêm script `npm run build` (`expo export --platform android`): CI giờ bundle app trên mọi PR, kể cả PR của Dependabot.

**Phải cài APK mới**: `app.json` lên `version` `1.1.0` và `android.versionCode` `2`, nên runtime version thành `1.1.0`. Bản OTA (`eas update`) từ `main` giờ chỉ tới máy đã cài APK `1.1.0`. Máy còn APK `1.0.0` vẫn chạy bình thường (backend không đổi) nhưng **không nhận thêm bản OTA nào nữa**, vì `main` đã có native module mà các APK đó có thể không có; máy nào cần bản sửa lỗi thì cài APK `1.1.0`. Quy tắc từ giờ: đổi dependency native hoặc cấu hình native (`plugins` trong `app.json`) thì tăng `version` + `versionCode` và build APK mới trước lần `eas update` tiếp theo. Xem `mobile-app/README.md` mục "Build APK + cập nhật OTA".

**Thay đổi code**: chỉ một dòng. `ListEmptyComponent` trong `mobile-app/src/screens/trips/TripNotesScreen.tsx` đổi `null` thành `undefined`, vì type của React Native 0.87+ không nhận `null` nữa (hành vi không đổi). Thêm test `mobile-app/__tests__/context/ThemeContext.test.tsx` (viết và chạy xanh trên SDK 57 trước khi nâng cấp) ghim cách chế độ theme "Hệ thống" theo chế độ sáng/tối của máy, kể cả khi `useColorScheme()` trả về `null` (React Native 0.87+ có thể trả `null`) thì dùng theme sáng.

**Môi trường dev**: Node `^22.13`, `^24.3`, `^26` hoặc `>=27`; Expo Go bản hỗ trợ SDK 58 (hoặc bản build debug qua `npm run android`); build APK local cần Android Platform 37 + Build-Tools 37. Xem `mobile-app/README.md`.

**Đã verify** (PR #43): CI xanh cả 12 check, `bash pipeline/check-all.sh` pass ở máy local; `npm ci` từ đầu không cần `--force`/`--legacy-peer-deps`; `expo install --check` và `expo-doctor` 1.21.9 không báo lỗi; `npm run typecheck`, `npm test` (11 test) và `npm run build` đều pass; mọi phiên bản package lockfile thêm hoặc đổi đều phát hành trên npm trước 2026-12-01.

TODO(docs): kết quả cài APK lên điện thoại test (AC-5) và test OTA U1/U2 (AC-6) chưa được ghi trong PR #43; bổ sung vào đây khi đã chạy.

## 2026-12-22

### Xử lý 2 cảnh báo lỗ hổng: Tomcat (4 service backend) và `plist` (mobile-app)

4 service backend lên Spring Boot 4.2.1 (từ 4.2.0), kéo theo Tomcat 11.0.30 (từ 11.0.27). `mobile-app` ghim `plist` ở 5.0.1 (từ 3.1.1) qua `overrides` trong `package.json`. Người dùng không thấy tính năng hay hành vi nào thay đổi; không đổi API, không có migration. Xem [design doc](./superpowers/specs/2026-12-22-tomcat-plist-vulnerabilities-design.md).

**Mức ảnh hưởng thực tế**: không thấy lỗ hổng nào khai thác được trong hệ thống này.
- **CVE-2026-118028** (critical, Tomcat): lỗi nằm ở `RewriteValve`, không service nào cấu hình thành phần này.
- **CVE-2026-124078** (high, `plist`): báo động nhầm với bản 3.1.1. Cảnh báo tính mọi bản dưới 5.0.1, nhưng parser có lỗi chỉ xuất hiện từ bản 5.0.0.

**Backend phải khởi động lại mới chạy bản mới**: merge không đổi gì ở backend đang chạy. Làm theo bước 3 mục "Rollout" trong design doc, không dùng `docs/start-all.bat` hay `docs/check-system.bat`: `docs/start-all.ps1` còn trỏ tới thư mục cũ trên ổ `D:`.

**Mobile không cần APK mới hay bản OTA**: bundle Android trước và sau thay đổi giống hệt nhau.

**Khi nào bỏ `overrides`**: khi `simple-plist` chấp nhận `plist` 5.0.1 trở lên (bản 1.3.1 đang dùng vẫn đòi `^3.0.5`).

**Đã verify** (PR #55): CI xanh cả 12 check, `bash pipeline/check-all.sh` pass ở máy local. Trivy chạy local, với Maven repository đã có đủ dependency, không còn báo lỗ hổng nào; jar của cả 4 service chỉ chứa Tomcat 11.0.30. Riêng phần Tomcat chỉ được chứng minh ở máy local: job Trivy trên CI không thấy dependency Maven, còn `.grype.yaml` đang bỏ qua CVE-2026-118028.

TODO(docs): kết quả khởi động lại backend thật (AC-7) chưa có; bổ sung vào đây khi đã chạy.
