# JARVIS_HYBRID_AI

Ứng dụng AI trợ lý cá nhân dùng Kotlin, Compose Material 3 và C++ cho Android 12 trở lên, ABI arm64-v8a. Mặc định ngoại tuyến. Chọn Mô hình để nhập GGUF từ nguồn đáng tin cậy. Chọn Cài đặt để cấu hình dịch vụ trực tuyến. Không kèm trọng số LLM hoặc khóa dịch vụ.

Build bằng JDK 17, Android SDK 35, Build Tools 35.0.0, CMake 3.22.1 và NDK 27.3.13750724.

```sh
./gradlew :app:assembleDebug testDebugUnitTest
```
