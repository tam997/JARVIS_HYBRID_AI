# Nhật ký triển khai

## 0.1.0 · Giai đoạn 1

- Chat Compose, nhập, chọn và xóa GGUF. Tải Qwen3 1.7B Q8_0 có kiểm tra SHA-256.
- llama.cpp b6500, ARM64 CPU, JNI, luồng UTF-8 và dừng suy luận.
- Streaming HTTPS qua OpenAI Chat Completions và Anthropic Messages. Xác nhận trước khi gửi. Android Keystore bảo vệ khóa theo endpoint.
