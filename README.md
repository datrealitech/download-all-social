# SaveKit – series app tải video (Android native)

Một codebase Kotlin + Jetpack Compose, build ra nhiều app trong cùng series bằng product flavor.
Người dùng dán liên kết (hoặc bấm **Chia sẻ → app**) là tải được video về thư viện.
Người dùng miễn phí thấy quảng cáo; mua Premium một lần để gỡ quảng cáo và mở thêm tính năng.

## Các app trong series

| Flavor | Tên | Nền tảng nhận | ffmpeg |
|---|---|---|---|
| `universal` | SaveKit | Tất cả (TikTok, Instagram, Facebook, X, Pinterest, Reddit, Snapchat, Vimeo, …) | có |
| `tiktok` | SaveKit TT | TikTok, Douyin | không |
| `instagram` | SaveKit IG | Instagram | không |
| `facebook` | SaveKit FB | Facebook | không |
| `twitter` | SaveKit X | X / Twitter | không |

Thêm một app mới = thêm một dòng vào danh sách `brands` trong `app/build.gradle.kts`
(tên, nền tảng, màu nhấn, có đóng gói ffmpeg hay không). Mỗi flavor có `applicationId`,
icon, màu và bộ id AdMob riêng.

## Build

```bash
./gradlew :app:assembleUniversalDebug     # APK debug, tách theo ABI
./gradlew :app:bundleUniversalRelease     # AAB để đưa lên Play (chạy riêng, không gộp với assemble)
./gradlew :app:assembleTiktokRelease      # app khác trong series
```

Cần JDK 17+, Android SDK platform 37.2. Ký bản release: tạo `keystore.properties` ở thư mục gốc
với `storeFile`, `storePassword`, `keyAlias`, `keyPassword` (file này đã nằm trong `.gitignore`).

## Việc cần làm trước khi phát hành

1. **AdMob**: chép `ads.properties.example` thành `ads.properties`, điền id thật cho từng flavor.
   Thiếu id nào thì dùng id test của Google. Bản debug luôn dùng id test.
2. **Premium**: tạo sản phẩm in-app (one-time) với id `premium_lifetime` trong Play Console cho từng app.
3. **Package/tên**: đổi `dev.realitech.downloader` và tên "SaveKit" nếu muốn thương hiệu khác.
4. **Chính sách**: thêm link chính sách quyền riêng tư vào trang Store; cấu hình thông điệp đồng ý
   (GDPR) trong AdMob → Privacy & messaging.

## Lưu ý quan trọng

- **YouTube bị tắt mặc định** (`allowYoutube=false` trong `gradle.properties`) vì Google Play cấm
  app tải video YouTube. Chỉ bật khi phát hành ngoài Play.
- Tên có chứa thương hiệu bên thứ ba ("for TikTok"…) dễ bị Play từ chối; vì vậy các flavor dùng
  tên trung tính (SaveKit TT, IG, FB, X).
- Chỉ tải được nội dung công khai. Bài đăng riêng tư/cần đăng nhập sẽ báo lỗi rõ ràng.
- Premium được xác thực phía client qua Play Billing. Nếu cần chống gian lận, hãy thêm xác thực
  purchase token ở server.

## Độ phủ nền tảng

Đo bằng chính bộ lệnh của app trên các link thử công khai (chạy từ máy chủ, không đăng nhập):

| Kết quả | Nền tảng |
|---|---|
| Tải được ngay | TikTok, Instagram, X, Bluesky, Dailymotion, Tumblr, Bilibili\*, VK, Weibo, Imgur, 9GAG, Kick, Odysee, Loom, Medal |
| Thường đòi đăng nhập | Reddit, Facebook, LinkedIn, Vimeo, Douyin, Pinterest, một phần Instagram/TikTok |
| Engine chưa hỗ trợ | Threads, Snapchat, Likee, Xiaohongshu, Rumble |

\* Bilibili cần ffmpeg, nên chỉ chạy ở bản `universal`.

Khi một trang đòi đăng nhập, app hiện nút **Đăng nhập**: người dùng đăng nhập ngay trên trang đó trong
app, rồi link được thử lại với phiên đăng nhập ấy. App không thấy mật khẩu; cookie phiên chỉ lưu trên
thiết bị (`core/SiteLogins.kt`) và xóa được trong Cài đặt. Hãy nêu điều này trong chính sách quyền riêng tư.

## Kiến trúc

```
core/      Platform (nhận diện nền tảng theo host), Brand (cấu hình flavor), Links
engine/    Engine (bọc yt-dlp: lấy thông tin, tải, tự cập nhật), MediaSaver (MediaStore / thư mục riêng tư)
download/  DownloadService (foreground service, hàng đợi nằm trong Room), DownloadRepository
data/      Room (lịch sử tải), DataStore (cài đặt)
ads/       AdsManager (UMP consent, native + banner + interstitial có giới hạn tần suất)
billing/   BillingManager (mua một lần, khôi phục, cache quyền lợi khi offline)
ui/        Compose: Onboarding, Home, Downloads, Premium, Settings
```

**Engine tải**: dùng [yt-dlp](https://github.com/yt-dlp/yt-dlp) qua `youtubedl-android`. Đây là cách
duy nhất thực tế để hỗ trợ "mọi nền tảng": các trang đổi cấu trúc hàng tuần, và yt-dlp có thể
**tự cập nhật ngay trong app** (tự động mỗi 24 giờ, hoặc bấm trong Cài đặt) mà không cần phát hành
bản mới. Đổi lại APK nặng hơn (~45 MB mỗi ABI, ~58 MB với ffmpeg ở bản release).

**Quảng cáo (người dùng miễn phí)**
- Thẻ native trên màn hình chính, banner ở màn hình Tệp đã tải.
- Interstitial sau khi bắt đầu tải: không hiện ở lần tải đầu tiên, tối đa mỗi 2 lần tải, cách nhau ≥ 90 giây.
- Premium: không tải bất kỳ quảng cáo nào.

**Premium (trả một lần)**: không quảng cáo · tải cả bài đăng nhiều ảnh/video trong một chạm ·
thư mục riêng tư ẩn khỏi thư viện ảnh.

Giao diện có tiếng Anh và tiếng Việt, theo chế độ sáng/tối của hệ thống.
