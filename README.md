# JARVIS_HYBRID_AI

Ứng dụng AI trợ lý cá nhân dùng Kotlin, Compose Material 3 và C++ cho Android 12 trở lên, ABI arm64-v8a. Mặc định ngoại tuyến. Chọn Mô hình để nhập GGUF từ nguồn đáng tin cậy. Chọn Cài đặt để cấu hình dịch vụ trực tuyến. Không kèm trọng số LLM hoặc khóa dịch vụ.

Build bằng JDK 17, Android SDK 35, Build Tools 35.0.0, CMake 3.22.1 và NDK 27.3.13750724.

```sh
./gradlew :app:assembleDebug testDebugUnitTest
```

## JARVIS 0.2.0 cho Android ARM64

Cài đè APK có cùng chữ ký để giữ dữ liệu. Không kèm trọng số AI. Chỉ dùng tệp từ nguồn đáng tin cậy và tuân theo giấy phép từng mô hình. Khi nhập, ứng dụng tạo bản sao trong bộ nhớ riêng nên cần đủ chỗ trống.

- **Chat.** Chọn Mô hình → Nhập GGUF, dùng một mô hình văn bản Instruct tương thích với llama.cpp rồi chọn Offline. Có thể tiếp tục tải Qwen3 trong ứng dụng.
- **Code và game.** Mô tả game hoặc đoạn mã cần viết. Khi AI trả về một khối mã hoàn chỉnh, mở lại Code và game để chỉnh sửa trong Studio hoặc xuất game có thẻ HTML. Kiểm tra mã trước khi mở. Nếu mô hình trả lời dở, giảm độ phức tạp.
- **Vẽ và sửa ảnh.** Bắt đầu với một checkpoint SD 1.5 đầy đủ dạng Safetensors, chẳng hạn [v1-5-pruned-emaonly](https://huggingface.co/stable-diffusion-v1-5/stable-diffusion-v1-5). Hoặc chọn FLUX.1 và nhập bốn tệp tương thích gồm trọng số diffusion Schnell hoặc Dev, CLIP-L, T5 XXL và VAE (ae). Chọn lại tệp đã nhập trong từng ô để tránh sao chép thêm. Không dùng FLUX Fill, LoRA hay tệp chat làm checkpoint. Nên thử 256 px trước. Chọn ảnh gốc để vẽ lại toàn ảnh với mức thay đổi mong muốn. Lưu PNG sau khi hoàn tất. Chạy CPU có thể rất chậm và nóng máy.
- **RAM.** Cài đặt 1–20 GB theo đơn vị thập phân áp dụng cho tiến trình suy luận cục bộ. Ứng dụng kiểm tra sơ bộ dung lượng trọng số và RAM trống, rồi lấy mẫu RSS mỗi 100 ms để dừng khi vượt ngưỡng. Đây là giới hạn phần mềm, không đặt trước RAM hoặc bảo đảm đỉnh tức thời. Android có thể dừng tiến trình sớm hơn.

### Biên dịch và kiểm thử

Bản Linux cần Bash, curl, tar, sha256sum, và bộ công cụ Android nêu trên. Khi build lần đầu, painter/fetch.sh tải hai bản mã nguồn cố định từ GitHub và xác minh SHA-256. Các tệp tải về ở trong build/paintsrc. Các bài kiểm thử Robolectric cần ghi được vào thư mục người dùng Java và truy cập Maven Central.

```sh
./gradlew :app:assembleDebug testDebugUnitTest :app:lintDebug
```

Kiểm tra hai chế độ vẽ bằng JNI trên máy chủ Linux có JDK 17, CMake và Ninja trong PATH. Thay biến SD15 bằng đường dẫn tới checkpoint.

```sh
bash painter/fetch.sh
cmake -S painter -B build/art-test -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build build/art-test --target jarvisart -j2
javac -d build/art-test tests/host/art/ArtService.java
java -cp build/art-test -Djava.library.path=build/art-test vn.jarvis.app.ArtService "$SD15"
```
