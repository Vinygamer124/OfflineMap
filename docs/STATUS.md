# Trạng thái dự án (trung thực)

**Chưa được biên dịch.** Mã được viết dựa trên việc đọc API của `android/sdk` trong CoMaps, kiểm tra cú pháp
Kotlin bằng parser, nhưng chưa chạy Gradle/NDK (môi trường soạn thảo không có Android SDK). Lần chạy CI đầu
tiên rất có thể cần sửa vài lỗi biên dịch nhỏ — gửi log lỗi là sửa được ngay.

## Đã làm
- Giao diện mới Compose Material 3 trên lõi CoMaps (MapView + MapController nhúng qua AndroidView)
- Ký cố định qua GitHub Secrets (+ khoá dự phòng), icon, CI, README

## Chưa làm (so với CoMaps đầy đủ)
- Chỉnh sửa OSM, Android Auto, ghi track GPS, nhập/xuất KML, đường dẫn tuỳ chọn tránh đường, widget
  làn đường / biển báo, màn hình chi tiết địa điểm đầy đủ (giờ mở cửa, liên hệ, wiki...)
- **Thuật toán dẫn đường chưa được sửa**: vẫn là bộ định tuyến C++ gốc của CoMaps (A*/bidirectional trên
  chỉ mục mwm). Tối ưu ở mức ứng dụng: debounce tìm kiếm, build chỉ arm64, R8 bật, không dịch vụ thừa.
  Muốn tối ưu sâu hơn phải sửa `libs/routing` và đo benchmark trên thiết bị thật.
