# Nhật ký triển khai

## 0.1.0 · Giai đoạn 1

- Chat Compose, nhập, chọn và xóa GGUF. Tải Qwen3 1.7B Q8_0 có kiểm tra SHA-256.
- llama.cpp b6500, ARM64 CPU, JNI, luồng UTF-8 và dừng suy luận.
- Streaming HTTPS qua OpenAI Chat Completions và Anthropic Messages. Xác nhận trước khi gửi. Android Keystore bảo vệ khóa theo endpoint.

## 0.2.0 · Giai đoạn 2

- Auto đánh giá độ phức tạp, kết nối, RAM, pin và trạng thái nhiệt. Hỏi trước khi gửi câu hiện tại.
- Room, Flow, AES-GCM, hồ sơ và truy xuất cục bộ theo cosine trên từ và cụm ba ký tự. Tóm tắt trích xuất, nhập và xuất JSON.
- Nhận giọng nói trên thiết bị và Android TTS cục bộ. Tùy thuộc gói giọng nói cài trên máy.

## 0.3.0 · Giai đoạn 3

- Kế hoạch tiếng Việt theo mẫu, kiểm tra tham số, hàng đợi, xác nhận từng bước và nhật ký.
- Intent Android cho trình duyệt, YouTube, ứng dụng, đồng hồ, lịch, bản đồ, soạn tin và email. WorkManager cho nhắc việc.
- Camera hệ thống, ảnh và PDF. OCR Việt, Anh, Nhật qua Tesseract, QR qua ZXing, phát hiện vật thể bằng EfficientDet Lite0 và LiteRT.

## 0.4.0 · Giai đoạn 4

- Quy trình theo giờ, hằng ngày, khi sạc hoặc khi nhận thông báo từ gói được chọn. Bật, tắt, sửa, xóa, thử và ghi nhật ký.
- Tiện ích tích hợp có công tắc và cấu hình thời gian. Trình chọn tài liệu Android.
- Developer Studio tô màu cú pháp, so sánh thay đổi, nạp và xuất ZIP có giới hạn, lưu tệp mã hóa và đọc GitHub qua token người dùng.
