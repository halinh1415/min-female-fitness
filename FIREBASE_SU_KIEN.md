# Cài đặt Firebase Remote Config cho sale, thử thách và giao diện lễ (Min Female)

Vào Firebase Console > Remote Config > Add parameter > kiểu JSON (hoặc String) > Publish changes.

## Đợt Giáng sinh – Năm mới 2026/27: KHÔNG cần cài gì
Cả 3 khoá để trống (hoặc không tạo) thì bản mới tự chạy:
- Sale 50% (thẻ ảnh lễ + vé ưu đãi tự hiện 1 lần/ngày): 24/12/2026 → hết 06/01/2027.
  Trong đợt, hạn ưu đãi PROMO_END_TIME được kéo tới hết đợt nên Flash Sale / vé / paywall B đều bán gói yearly-special-50-off.
- Thử thách 21 ngày: mời tham gia 26/12/2026 → hết 31/01/2027 (ngày tập = ngày đủ điều kiện streak)
- Giao diện lễ (dải ảnh + lời chào + tuyết): 20/12/2026 → hết 06/01/2027

Ngày "end" là ngày KHÔNG còn chạy (end 2027-01-07 = chạy hết 06/01). Ngày theo giờ máy người dùng.

## 1. season_promo — đợt sale 50%
Giảm cố định 50% (gói yearly-special-50-off trên Google Play).
```json
{"enabled": true, "start": "2027-02-10", "end": "2027-02-20",
 "image": "https://activewell.uk/.../tet.webp",
 "text": {"en": {"badge": "🧧 Lunar New Year", "title": "New Year Gift: Premium 50% Off", "card_title": "50% Off Premium",
                 "subtitle": "Every workout, every program, ad-free — for the whole year.", "cta": "Claim 50% off", "card_cta": "See offer"},
          "vi": {"badge": "🧧 Tết Nguyên Đán", "title": "Lì xì đầu năm: Premium giảm 50%", "card_title": "Premium giảm 50%",
                 "subtitle": "…", "cta": "Nhận ưu đãi 50%", "card_cta": "Xem ưu đãi"}}}
```
- Tắt ngay: `{"enabled": false}`
- Thiếu ngôn ngữ nào thì dùng "en"; không có "text" thì dùng chữ Giáng sinh có sẵn trong app.
- Ảnh: link https, tỉ lệ 16:9 (khoảng 1080×608, webp). Không có hoặc lỗi thì dùng ảnh có sẵn.

## 2. event_challenge — thử thách theo sự kiện
```json
{"enabled": true, "id": "tet2027", "start": "2027-02-01", "end": "2027-02-28", "days": 7,
 "programs": [4, 5, 6],
 "text": {"en": {"badge": "🧧 Lunar New Year", "title": "7-Day Spring Challenge", "subtitle": "…"},
          "vi": {"badge": "🧧 Tết 2027", "title": "Thử thách 7 ngày đón xuân", "subtitle": "…"}}}
```
- PHẢI đổi "id" khi làm thử thách mới (id mới = tiến độ mới; giữ id cũ thì người đã xong sẽ không thấy).
- "days": 3–60. "programs" (id bài trong default.json) không bắt buộc: bỏ đi thì app tự chọn bài đơn miễn phí, dễ trước khó sau.
- start/end là thời gian MỜI tham gia; ai đã tham gia vẫn thấy thẻ tới khi xong.

## 3. season_theme — giao diện lễ
```json
{"enabled": true, "start": "2027-02-05", "end": "2027-02-15", "snow": false,
 "image": "https://activewell.uk/.../tet_banner.webp",
 "greetings": [{"until": "2027-02-15", "text": {"en": "🧧 Happy Lunar New Year", "vi": "🧧 Chúc mừng năm mới"}}]}
```
- "snow": true/false (tuyết rơi 8 giây lúc mở app). Tết thì nên false.
- "greetings": theo thứ tự, lời chào đầu tiên có "until" sau hôm nay sẽ hiện.
- Ảnh dải ngang khoảng 1080×470, phần bên phải có hoạ tiết, bên trái tối để đè chữ.

## 4. paywall_promo_* — chỉ cho bản CŨ đang trên store (không bắt buộc)
Bản cũ không có season_promo. Muốn bản cũ cũng giảm 50% ngay khi mở paywall trong dịp lễ:
paywall_promo_open_count = 1, paywall_promo_min_days = 0, paywall_promo_cooldown_days = 0, paywall_promo_max_per_month = 0
Hết dịp: xoá 4 khoá này (app quay về giá trị mặc định).

## Kiểm tra sau khi Publish
App lấy Remote Config lúc mở; app lấy lại tối đa mỗi 1 giờ, nên người dùng thấy thay đổi ở lần mở app tiếp theo.
