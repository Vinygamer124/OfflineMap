# Offline Map

Ứng dụng bản đồ **ngoại tuyến** cho Android — giao diện **Material 3** (sáng / tối / Material You) viết
lại hoàn toàn bằng Kotlin + Jetpack Compose, chạy trên lõi bản đồ native của
[CoMaps](https://codeberg.org/comaps/comaps) (vẽ bản đồ vector, tìm kiếm, dẫn đường, tải bản đồ).

## Có gì
- Bản đồ vector offline mượt (OpenGL/Vulkan của lõi CoMaps), style **sáng/tối** đồng bộ với giao diện
- Tìm kiếm offline (debounce, danh mục nhanh), trang thông tin địa điểm
- Chỉ đường: ô tô / đi bộ / xe đạp / công cộng; dẫn đường từng bước, giọng nói (TTS), dịch vụ nền
- Tải / cập nhật / xoá bản đồ theo quốc gia – tỉnh; lớp metro, đường đồng mức, outdoors
- Địa điểm đã lưu, cài đặt (giao diện, đơn vị, giọng nói, giữ màn hình sáng, nút zoom)
- Định vị không cần Google Play Services
- Icon thích ứng (adaptive + themed icon Android 13+), tiếng Việt / English

## Cấu trúc
```
android/app/          Ứng dụng mới (Compose M3) — package app.offlinemap
scripts/prepare.sh    Tải lõi CoMaps đúng commit (UPSTREAM_REF) + ghép app vào
.github/workflows/    CI build APK ký cố định
```
Lõi C++ (hàng trăm MB, nhiều submodule) **không nằm trong repo**: CI tải về đúng commit đã ghim.

## Build trên GitHub
1. Tạo repo, đẩy toàn bộ thư mục này lên nhánh `main`.
2. Tab **Actions → Build APK** tự chạy (lần đầu ~30–60 phút, các lần sau nhanh hơn nhờ cache).
3. Tải APK ở mục **Artifacts**. Đẩy tag `v1.0.0` để tự tạo **Release** kèm APK.

## Chữ ký cố định (GitHub Secrets)
Vào *Settings → Secrets and variables → Actions* và thêm:

| Secret | Nội dung |
|---|---|
| `OM_KEYSTORE_BASE64` | file keystore mã hoá base64 |
| `OM_KEYSTORE_PASSWORD` | mật khẩu keystore |
| `OM_KEY_ALIAS` | alias (mặc định `offlinemap`) |
| `OM_KEY_PASSWORD` | mật khẩu key |

Tạo keystore + in sẵn 4 giá trị: `scripts/keystore-to-secrets.sh`. **Giữ file keystore mãi mãi** — mất nó
là không thể cập nhật app đè lên bản cũ.

Chưa thêm secret thì CI dùng `android/app/offlinemap-fallback.keystore` (đã commit) nên chữ ký vẫn
cố định, nhưng khoá này công khai → chỉ để thử. Khi chuyển sang khoá riêng, cần gỡ bản cũ một lần.

## Nâng cấp lõi CoMaps
Sửa `UPSTREAM_REF` thành commit mới rồi chạy lại CI.

## Giấy phép
Apache-2.0 (xem `LICENSE`, `NOTICE`). Dữ liệu bản đồ © OpenStreetMap contributors (ODbL).
