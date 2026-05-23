# Cài Đặt Môi Trường Phát Triển

Hướng dẫn từng bước cho macOS để chạy được dự án ChấmBài lần đầu.

## 1. JDK 17 (cần thiết)

Dự án này dùng AGP 8.7 — yêu cầu JDK 17. Bạn có sẵn JDK 11; cần upgrade.

### Cách dễ nhất: dùng Homebrew

```bash
# Cài Homebrew nếu chưa có
/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"

# Cài Temurin JDK 17 (Eclipse Adoptium)
brew install --cask temurin@17

# Verify
/usr/libexec/java_home -v 17
```

### Cách thay thế: tải từ Adoptium

Vào https://adoptium.net/temurin/releases/?version=17 → tải bản macOS tương
ứng kiến trúc máy (Apple Silicon: `aarch64`, Intel: `x64`) → cài như app
bình thường.

## 2. Android Studio

Tải từ https://developer.android.com/studio (~1 GB).

Sau khi cài và mở lần đầu, Android Studio sẽ tự hỏi:
1. **Standard installation** — chọn cái này (auto cài Android SDK)
2. Chấp nhận license
3. Đợi tải SDK Platform 35 + Build Tools (~5 GB)

## 3. Trỏ Android Studio vào JDK 17

1. Mở Android Studio → Settings (⌘,) → Build, Execution, Deployment →
   Build Tools → Gradle
2. Mục **Gradle JDK**: chọn JDK 17 vừa cài (Temurin 17)
3. Apply → OK

## 4. Mở project lần đầu

1. File → Open → chọn folder `~/Desktop/Dung_Folder/Projects/cham-bai-app`
2. Android Studio bắt đầu Gradle Sync — đợi 5-10 phút lần đầu (tải các
   dependency: Compose, OpenCV, CameraX, iText)
3. Khi sync xong, status bar dưới hiển thị "Gradle build finished" — OK

### Nếu sync fail

Mở Terminal trong Android Studio (View → Tool Windows → Terminal):

```bash
./gradlew --refresh-dependencies build
```

Lỗi phổ biến:

| Lỗi | Sửa |
|---|---|
| "Unsupported class file major version" | Bạn vẫn đang dùng JDK 11 — quay lại bước 3 |
| "Could not resolve com.github.quickbirdstudios:opencv" | Thêm JitPack vào `dependencyResolutionManagement.repositories` (đã có sẵn) |
| OOM khi build | Tăng `org.gradle.jvmargs=-Xmx6g` trong `gradle.properties` |
| "SDK location not found" | Tạo file `local.properties` ở root, thêm: `sdk.dir=/Users/YOUR_USER/Library/Android/sdk` |

## 5. Tạo emulator hoặc kết nối điện thoại thật

### Option A: Emulator

Tools → Device Manager → Create Device → chọn **Pixel 6** với system image
**API 34** (Android 14). Click ▶ Run.

### Option B: Điện thoại thật (khuyến nghị cho test camera)

1. Trên điện thoại: Settings → About phone → tap "Build number" 7 lần để
   bật Developer Options
2. Settings → Developer Options → bật **USB debugging**
3. Cắm dây USB vào Mac → điện thoại hỏi "Allow USB debugging?" → OK
4. Trong Android Studio, dropdown device sẽ hiện điện thoại của bạn → chọn
   → click ▶ Run

## 6. Verify build

Build đầu tiên mất 3-5 phút. Khi xong, app **ChấmBài** mở trên thiết bị:
- Home screen liệt kê 3 chức năng
- Tap "Chấm trắc nghiệm" → mở screen với hướng dẫn (camera capture chưa làm — Sprint 2)
- Tap "Thư viện phiếu BGD" → list templates (PDF placeholder cho đến khi
  bạn drop file thật vào `feature_phieu_library/src/main/assets/templates/`)
- Tap "Trộn đề + Xuất PDF" → form cấu hình

## 7. Bước tiếp theo

- Drop các file PDF chuẩn BGD vào `feature_phieu_library/src/main/assets/templates/`
  (xem `docs/PHIEU_SOURCES.md`)
- Implement camera capture trong `feature_omr` (Sprint 2)
- Tự thêm Question Bank cộng đồng (Sprint 3)

## Troubleshooting

**App build OK nhưng crash ngay khi mở:**

Logcat thường báo `OpenCVLoader.initLocal() returned false`. OpenCV không
load — khả năng cao thiếu native lib cho ABI của thiết bị. Check:

```bash
./gradlew :app:dependencies | grep opencv
```

Nếu không thấy `opencv-android` resolved → sync lại Gradle.

**ProGuard strip Compose:**

Đã có rule trong `app/proguard-rules.pro`. Nếu vẫn fail trên release build,
thêm: `-keep class * extends androidx.compose.runtime.* { *; }`
