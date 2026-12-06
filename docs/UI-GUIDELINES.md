# Quy ước giao diện KARGO

Tài liệu này là nguồn duy nhất về giao diện của dự án (Spring Boot MVC + Thymeleaf). Đọc hết mục 1 đến 4 trước khi viết template đầu tiên; mục 5 trở đi dùng để tra cứu khi làm từng màn hình.

Code tham chiếu đã có sẵn trong repo, mọi ví dụ ở đây lấy từ đó:

| File | Nội dung |
| --- | --- |
| `static/css/tokens.css` | Toàn bộ biến màu, chữ, khoảng cách, bo góc, chuyển động |
| `static/css/base.css` | Reset, thang chữ, focus, tiện ích (`.num`, `.code`, `.visually-hidden`, `.icon`) |
| `static/css/components.css` | Logo, nút, form, thẻ, bảng, badge trạng thái, alert, menu thả |
| `static/css/layout.css` | Khung trang làm việc: sidebar, header, nội dung |
| `static/css/public.css` | Riêng trang công khai: landing, tra cứu |
| `static/js/app.js` | Mở/đóng sidebar trên màn hình nhỏ, đóng menu thả |
| `templates/layout/base.html`, `header.html`, `sidebar.html` | Khung dùng chung cho mọi dashboard |
| `templates/layout/public.html` | Khung trang công khai (head, header, footer) |
| `templates/fragments/icons.html` | Bộ icon SVG và logo |
| `templates/fragments/status-badge.html` | Badge 13 trạng thái đơn |
| `templates/index.html` | Landing `/` |
| `templates/tracking/result.html` | Kết quả tra cứu `/tracking?code=` |

---

## 1. Định hướng

**Ý tưởng:** KARGO là hành trình của một kiện hàng, và thứ đi theo kiện hàng suốt hành trình là **nhãn vận đơn**. Họa tiết lặp lại trong giao diện lấy từ nhãn: viền răng cưa, mã vạch, đường kẻ đứt nét chia ô Từ/Đến, mã vận đơn in chữ đơn cách (monospace).

| Chế độ | Dùng cho | Nền | Cảm giác |
| --- | --- | --- | --- |
| Công khai | `/`, `/tracking`, `/login`, trang lỗi | Navy mực `--ink-900` xen giấy nhãn `--paper` | Tự tin, chữ lớn, nhiều khoảng thở |
| Làm việc | Mọi màn hình sau đăng nhập | `--surface-page`, sidebar navy mực | Dày thông tin, đọc số nhanh, ít trang trí |

**Nguyên tắc:**

1. Màu cobalt `--accent` dùng cho **một hành động chính mỗi màn hình** và mục đang chọn. Không tô cobalt nhiều chỗ.
2. Đường kẻ, viền, nhãn phải mang thông tin. Không thêm số thứ tự, nhãn nhỏ phía trên tiêu đề hay đường kẻ chỉ để trang trí.
3. Hiệu ứng (nghiêng phiếu, vệt quét mã vạch, đường tuyến nền hero) chỉ có ở trang công khai.
4. Màu không bao giờ là cách duy nhất để truyền đạt: trạng thái luôn có chữ, lỗi luôn có câu giải thích.
5. Không emoji. Icon chỉ lấy từ `fragments/icons.html`.

---

## 2. Token (`static/css/tokens.css`)

**Không viết mã màu hex ngoài `tokens.css`.** Ngoại lệ duy nhất: `#fff` cho chữ trên nền màu đậm và `rgba()` cho bóng, lớp phủ. Cần màu mới thì thêm biến vào `tokens.css` qua pull request.

### 2.1 Màu

| Biến | Giá trị | Dùng cho |
| --- | --- | --- |
| `--ink-900` | `#0b1626` | Chữ chính, nền sidebar, nền hero công khai |
| `--ink-800` / `--ink-700` | `#13233a` / `#1d3352` | Hover / mục đang chọn trên nền tối |
| `--ink-500` | `#51627a` | Chữ phụ trên nền sáng (`--text-muted`) |
| `--ink-300` / `--ink-100` | `#a9b4c3` / `#e6ebf2` | Chữ phụ / chữ chính trên nền tối |
| `--paper`, `--paper-deep`, `--paper-line` | `#f6f4ef`, `#ece8df`, `#d9d4c8` | Giấy nhãn: nền công khai, vé tra cứu, đường kẻ đứt |
| `--accent` | `#1f5bff` | Nút chính, link, mục đang chọn (chữ trắng trên nền này đạt 5.2:1) |
| `--accent-on-dark` | `#8eaaff` | Điểm nhấn, link trên nền tối |
| `--surface-page` / `--surface-card` / `--surface-subtle` | `#f3f5f8` / `#fff` / `#eef1f5` | Nền trang / thẻ / header bảng |
| `--border` / `--border-strong` | `#dfe4ea` / `#c3cbd6` | Viền thẻ, kẻ bảng / viền input, nút phụ |
| `--success`, `--warning`, `--danger` | `#1e7a52`, `#9a5404`, `#b42318` | Chữ ngữ nghĩa, mỗi màu có bản `-soft` làm nền |

Tương phản tối thiểu: chữ thường 4.5:1, chữ lớn và viền thành phần 3:1. Không dùng `--accent-on-dark` làm chữ trên nền sáng.

### 2.2 Chữ

| Vai trò | Font | Dùng cho |
| --- | --- | --- |
| Display | **Archivo** (dãn ngang 105 đến 125%, đậm 600 đến 800) | Tiêu đề trang, tiêu đề khối, con số lớn, logo |
| Body | **Be Vietnam Pro** (400, 500, 600) | Mọi thứ còn lại |
| Mono | `--font-mono` (font hệ thống) | Mã vận đơn, mã chuyến, biển số |

Cả Archivo và Be Vietnam Pro đều có đủ dấu tiếng Việt. Hiện font tải từ Google Fonts (đã ghi `shortcut:` trong `layout/base.html` và `layout/public.html`); trước buổi demo không có mạng, tự host `woff2` trong `static/vendor/fonts/`.

| Bậc | Biến | Cỡ | Dùng cho |
| --- | --- | --- | --- |
| display | `--fs-display` | `clamp(2.5rem, 6vw, 4.75rem)` | Chỉ tiêu đề hero landing |
| h1 | `--fs-h1` | 28px | Tiêu đề trang làm việc |
| h2 | `--fs-h2` | 20px | Tiêu đề khối, modal |
| h3 | `--fs-h3` | 17px | Tiêu đề thẻ nhỏ |
| body | `--fs-body` | 15px | Nội dung, dòng bảng |
| small | `--fs-small` | 13px | Chú thích, helper text |
| caption | `--fs-caption` | 12px | Nhãn nhóm menu, badge |

Chiều cao dòng 1.6 cho nội dung, 1.2 cho tiêu đề; một dòng văn bản tối đa khoảng 70 ký tự. Chữ viết hoa đầu câu (sentence case), **không viết IN HOA** cho tiêu đề, nút, nhãn; ngoại lệ duy nhất là nhãn ô trên phiếu vận đơn ở landing (`.waybill__label`), vì nó mô phỏng nhãn in thật. Số tiền, số lượng trong bảng dùng class `.num` (căn phải, `tabular-nums`).

### 2.3 Khoảng cách, bo góc, bóng, chuyển động

- Khoảng cách bậc 4px: `--space-1` (4) đến `--space-9` (96). Không dùng số lẻ như 10px, 18px.
- Bo góc: nút và input `--radius-control` (4px), thẻ và modal `--radius-card` (6px), badge `--radius-pill`. Không bo lớn hơn.
- Bóng: thẻ không có bóng, chỉ viền `--border`. Chỉ menu thả, modal, ngăn kéo sidebar dùng `--shadow-pop`.
- Chuyển động: `--dur-fast` (150ms) cho hover, `--dur-base` (220ms) cho mở/đóng, đường cong `--ease-out`. Mọi chuyển động tự tắt khi người dùng bật `prefers-reduced-motion` (đã xử lý trong `base.css`).

---

## 3. Quy ước đặt tên

### 3.1 CSS

| Thành phần | Quy ước | Ví dụ |
| --- | --- | --- |
| Class | `kebab-case`, theo BEM: `khoi__phan-tu--bien-the` | `.sidebar__link`, `.btn--primary`, `.badge--out-for-delivery` |
| Trạng thái do JS hoặc server bật | tiền tố `is-` | `.is-active`, `.is-nav-open`, `.is-invalid`, `.is-loading` |
| Nền tối | class `on-dark` trên khối cha | `<section class="hero on-dark">` |
| Biến CSS | `--nhom-ten` | `--ink-900`, `--space-4`, `--radius-card` |
| Hook cho JS | thuộc tính `data-*`, không dùng class để JS bám vào | `data-nav-toggle` |
| Id | `kebab-case`, chỉ dùng cho `label for`, `aria-*`, anchor | `tracking-code`, `nav-sender` |

Không viết `style=""` inline trong template. Cần kiểu mới thì thêm class vào file CSS của module hoặc vào `components.css` qua pull request.

### 3.2 Template và Java (nhắc lại từ README)

- Template, thư mục template: chữ thường, `kebab-case` (`order/change-requests/list.html`).
- Khóa menu sidebar: `<mã vai trò>-<tài nguyên>` (`snd-orders`, `dsp-trips`, `acc-cod`).
- Model attribute và field DTO: `camelCase` (`currentUser`, `statusLabel`). Enum trạng thái: `UPPER_SNAKE_CASE` (`OUT_FOR_DELIVERY`), class badge tương ứng `badge--out-for-delivery`.

---

## 4. Khung trang làm việc

```
┌───────────┬──────────────────────────────────────────────────────┐
│ KARGO     │ [≡] Tiêu đề trang   [Tìm mã vận đơn]   (chuông) (user) │  header 60px
│           ├──────────────────────────────────────────────────────┤
│ nhóm menu │ page-header: h1, mô tả        [Phụ] [Hành động chính] │
│ theo vai  │                                                      │
│ trò       │ nội dung (tối đa 1280px, padding 32px)               │
│ 256px     │                                                      │
└───────────┴──────────────────────────────────────────────────────┘
```

### 4.1 Dùng layout

Mỗi trang làm việc chỉ viết phần nội dung, đặt trong `<section>`:

```html
<html th:replace="~{layout/base :: page('Đơn hàng', 'snd-orders', ~{::section})}" xmlns:th="http://www.thymeleaf.org">
<body>
<section>
  <header class="page-header">
    <div>
      <h1>Đơn hàng</h1>
      <p class="page-header__meta">Đơn của bạn trong 30 ngày gần nhất</p>
    </div>
    <div class="btn-group">
      <a class="btn btn--secondary" th:href="@{/orders/import}">Nhập Excel</a>
      <a class="btn btn--primary" th:href="@{/orders/new}">Tạo đơn</a>
    </div>
  </header>
  <!-- nội dung -->
</section>
</body>
</html>
```

Tham số của `page(title, active, content)`:

- `title`: tiêu đề tab trình duyệt và tiêu đề trên header.
- `active`: khóa menu đang chọn, phải trùng với khóa trong `layout/sidebar.html`.
- `content`: phần nội dung, thường là `~{::section}`.

### 4.2 Sidebar (`layout/sidebar.html`)

- Mỗi vai trò một nhóm, bọc bằng `sec:authorize="hasRole('...')"`. **Không** ẩn menu bằng CSS; quyền thật vẫn do Spring Security kiểm tra ở server. Khi dự án chưa thêm `spring-boot-starter-security` và `thymeleaf-extras-springsecurity6`, mọi nhóm đều hiện.
- Thêm mục menu bằng một dòng: `<li th:replace="~{layout/sidebar :: item('khoa', '/duong-dan', 'i-icon', 'Nhãn')}"></li>`.
- Mục đang chọn: nền `--ink-700`, vạch trái `--accent-on-dark`, có `aria-current="page"`.
- Dưới 992px sidebar thành ngăn kéo, mở bằng nút menu trên header, đóng bằng `Esc` hoặc bấm ra ngoài (`app.js`).

| Vai trò | Nhóm menu (khóa) |
| --- | --- |
| `SENDER` | Tổng quan `snd-dashboard`, Đơn hàng `snd-orders`, Tạo đơn `snd-order-new`, Yêu cầu đổi, hủy `snd-change`, Khiếu nại `snd-complaints`, Hồ sơ và địa chỉ `snd-profile` |
| `DISPATCHER` | Điều phối: Tổng quan `dsp-dashboard`, Đơn chờ xác nhận `dsp-orders`, Chuyến `dsp-trips`, Duyệt đổi, hủy đơn `dsp-change`, Sự cố `dsp-incidents`, Quét nhập, xuất bưu cục `exe-scan`. Nguồn lực: Tài xế và shipper `dsp-staff`, Phương tiện `dsp-vehicles`, Lịch làm việc `dsp-schedules` |
| `DRIVER`, `SHIPPER` | Chuyến của tôi `exe-trips`, COD cần nộp `exe-cod`, Lịch và nghỉ phép `exe-schedule`, Phiếu lương `exe-payslips` |
| `ACCOUNTANT` | Tổng quan `acc-dashboard`, Bảng giá và phụ phí `acc-pricing`, COD và đối soát `acc-cod`, Công nợ phải thu `acc-receivables`, Thù lao `acc-payroll`, Xác minh ngân hàng `acc-bank` |
| `ADMIN` | Tổng quan `adm-dashboard`, Bưu cục và vùng `adm-hubs`, Hợp đồng `adm-contracts`, Khiếu nại `adm-complaints`, Tài khoản và phân quyền `adm-users` |

Đường dẫn trong sidebar là dự kiến. Ai làm controller nào thì sửa `href` của mục đó cho khớp.

### 4.3 Header (`layout/header.html`)

Header đọc các model attribute sau. Nên đặt chung cho mọi trang bằng một `@ControllerAdvice` (phần nền tảng chung); thiếu attribute nào thì header hiện giá trị mặc định:

| Attribute | Kiểu | Hiển thị |
| --- | --- | --- |
| `currentUser` | có `fullName`, `initials`, `roleLabel` | Ô người dùng góc phải |
| `currentHubName` | `String` | Dòng phụ dưới tiêu đề (Dispatcher, nhân viên bưu cục) |
| `unreadNotificationCount` | `Integer` | Chấm đỏ trên chuông thông báo |

Ô tìm mã vận đơn gửi `GET /orders/search?code=`. Menu người dùng gồm Thông tin tài khoản, Đổi mật khẩu, Đăng xuất (`POST /logout`, `th:action` tự chèn CSRF).

### 4.4 Màn hình điện thoại

Màn hình tài xế, shipper và quét mã (`EXE-1` đến `EXE-4`) thiết kế mobile-first: nút `btn--lg`, vùng chạm tối thiểu 44x44px, thao tác được bằng một tay. Dưới 640px header ẩn ô tìm kiếm và tên người dùng.

---

## 5. Thành phần

### 5.1 Nút

Mỗi màn hình **tối đa một `btn--primary`**. Nhãn nút là động từ cụ thể, không mũi tên, không "OK", "Submit": "Tạo đơn", "Xác nhận đơn", "Chốt kỳ đối soát". Thông báo kết quả dùng lại đúng động từ đó: nút "Hủy đơn" thì thông báo là "Đã hủy đơn".

| Class | Khi dùng |
| --- | --- |
| `btn btn--primary` | Hành động chính duy nhất |
| `btn btn--secondary` | Hành động phụ, nút "Quay lại" cuối form |
| `btn btn--ghost` | Hành động trong dòng bảng: "Xem", "Sửa" |
| `btn btn--danger` | Hành động không hoàn tác: xóa, hủy, luôn qua modal xác nhận |
| `btn btn--icon` | Nút chỉ có icon, **bắt buộc** có `aria-label` |
| `btn--sm` / `btn--lg` / `btn--block` | Cao 32px / 48px / rộng hết khối |

Trạng thái: hover, active, `:focus-visible` (vòng focus cobalt), `disabled` và `.is-loading` (mờ 45%, khóa bấm). Khi submit form POST, thêm `.is-loading` để chống bấm đúp.

Vị trí: trong `page-header`, nhóm nút căn phải, nút chính ở ngoài cùng bên phải. Cuối form: nút chính bên trái, nút phụ ngay sau nó (`.form-actions`).

### 5.2 Form

```html
<div class="field">
  <label class="field__label" for="receiver-phone">Số điện thoại người nhận<span class="field__required" aria-hidden="true">*</span></label>
  <input class="input" th:classappend="${#fields.hasErrors('receiverPhone')} ? 'is-invalid'"
         id="receiver-phone" th:field="*{receiverPhone}" required aria-describedby="receiver-phone-error">
  <p class="field__error" id="receiver-phone-error" th:errors="*{receiverPhone}"></p>
</div>
```

- Nhãn nằm **trên** ô nhập. Trường bắt buộc có `*` màu `--danger` và thuộc tính `required`.
- Form dài chia `.form-section`, mỗi phần có `h2` ("Người nhận", "Hàng hóa", "Dịch vụ"); trường đặt trong `.form-grid`.
- Luồng **Post/Redirect/Get**: thành công thì `redirect:` kèm flash message; lỗi `@Valid` thì trả lại form, lỗi hiện dưới từng ô, thêm một `alert--danger` tổng ở đầu form.
- Luôn dùng `th:action` để Thymeleaf tự chèn token CSRF.
- Số tiền nhập bằng `inputmode="numeric"`, server nhận `BigDecimal`.

### 5.3 Bảng

- `.card > .table-wrap > table.table`. Header bảng nền `--surface-subtle`, chữ nhỏ, không in hoa. Không kẻ dọc, không tô xen kẽ dòng.
- Cột tiền, số lượng, trọng lượng dùng `.num`. Mã vận đơn dùng `.code`. Dòng tổng nằm trong `tfoot` (tự in đậm, có kẻ trên 2px).
- Cột hành động cuối cùng tối đa hai `btn--ghost btn--sm`; nhiều hơn thì gom vào menu thả `.dropdown`.
- Trên bảng: ô tìm kiếm và bộ lọc. Dưới bảng: phân trang "Hiển thị 21 đến 40 trong 138 đơn".
- Không có dữ liệu thì dùng `.empty-state`: một câu giải thích và một nút hành động ("Chưa có đơn nào trong khoảng thời gian này." kèm nút "Tạo đơn").

### 5.4 Badge trạng thái đơn

Luôn dùng fragment, không tự viết class badge:

```html
<span th:replace="~{fragments/status-badge :: status(${order.statusCode}, ${order.statusLabel})}"></span>
```

| Enum `OrderStatus` | Chữ hiển thị | Nhóm màu |
| --- | --- | --- |
| `DRAFT`, `WAITING_CONFIRMATION` | Nháp, Chờ xác nhận | Trung tính |
| `CONFIRMED`, `ASSIGNED_TO_TRIP` | Đã xác nhận, Đã phân chuyến | Cobalt nhạt |
| `PICKED_UP`, `AT_HUB`, `OUT_FOR_DELIVERY` | Đã lấy hàng, Tại bưu cục, Đang giao | Giấy nhãn |
| `AWAITING_REDELIVERY` | Chờ giao lại | Cảnh báo |
| `RETURNING` | Đang hoàn | Nguy hiểm |
| `DELIVERED` | Đã giao | Thành công, có viền (kết thúc) |
| `RETURNED`, `REJECTED` | Đã hoàn, Bị từ chối | Nguy hiểm, có viền (kết thúc) |
| `CANCELLED` | Đã hủy | Mờ, có viền (kết thúc) |

Bốn trạng thái kết thúc có viền để phân biệt với trạng thái còn chạy. Dùng tên enum đúng như bảng thì CSS tự khớp.

### 5.5 Thông báo

`alert` + một trong `alert--success`, `alert--warning`, `alert--danger` (mặc định là thông tin). Nội dung nói **chuyện gì xảy ra và cách sửa**, không xin lỗi chung chung:

- Đúng: "Tổng trọng lượng 1.240 kg vượt tải trọng xe 1.000 kg. Bỏ bớt đơn hoặc chọn xe lớn hơn."
- Sai: "Có lỗi xảy ra, vui lòng thử lại."

Vùng thông báo xuất hiện sau thao tác dùng `role="status"` (thành công) hoặc `role="alert"` (lỗi).

### 5.6 Modal xác nhận

Bắt buộc cho thao tác không hoàn tác hoặc khóa dữ liệu: hủy đơn (có ô lý do), từ chối đơn (có ô lý do), chốt kỳ đối soát, chốt kỳ lương, phát hành bảng giá, tái phân công (có ô lý do), khóa tài khoản (có ô lý do). Nội dung nói rõ hậu quả ("Sau khi chốt, kỳ này không sửa được."). Nút xác nhận mang đúng tên hành động, nút còn lại là "Giữ nguyên". Modal giữ focus bên trong, đóng bằng `Esc`, trả focus về nút đã mở nó.

### 5.7 Chỉ số và biểu đồ (dashboard `*-D`)

- Hàng chỉ số dùng `.stat` (`.stat__label` và `.stat__value`), không icon, không gradient.
- Màu biểu đồ Chart.js theo thứ tự: `--accent`, `--ink-900`, `--success`, `--warning`, `--danger`. Tối đa 5 màu, không dùng biểu đồ tròn, trục và lưới màu `--border`, trục luôn có đơn vị.
- Nút "Xuất Excel" là `btn--secondary` ở `page-header`.

---

## 6. Trang công khai

### 6.1 Landing `/` (`templates/index.html`)

Spring Boot tự phục vụ `templates/index.html` làm trang chào, **không** tạo thêm `@GetMapping("/")`. Bố cục:

1. Header navy: logo, neo tới các khối, nút "Đăng nhập".
2. Hero: tiêu đề lớn bên trái; bên phải là **phiếu vận đơn**, cũng chính là form tra cứu (`GET /tracking?code=`). Phiếu nghiêng 1.5 độ, thẳng lại khi rê chuột hoặc focus; khi focus ô nhập, một vệt quét chạy qua mã vạch. Đây là điểm nhấn duy nhất của trang.
3. Hành trình năm chặng (đường đứt nét nối các điểm dừng).
4. Dành cho doanh nghiệp (danh sách hai cột, tiêu đề dính khi cuộn).
5. Dành cho người nhận (vé tra cứu minh họa, có nhãn "Minh họa").
6. Liên hệ: các ô `[Điền ...]` màu cảnh báo là **chỗ trống cần điền thông tin thật**, không bịa số liệu.

Giọng văn: câu ngắn, động từ rõ, nói sự thật về quy trình (quét mã mỗi chặng, giao tối đa ba lần, đối soát theo kỳ). Không dùng số liệu, logo khách hàng hay lời chứng thực không có thật.

### 6.2 Tra cứu `/tracking` (`templates/tracking/result.html`, EXE-5)

Controller cần đặt các model attribute ghi ở đầu file template (`code`, `tracking`, `rateLimited`). Trang có ba trạng thái:

| Trạng thái | Điều kiện | Hiển thị |
| --- | --- | --- |
| Có kết quả | `tracking != null` | Vé: mã vận đơn, badge, Từ/Đến, số điện thoại đã che, timeline mới nhất trước |
| Không thấy | `tracking == null`, `code` không rỗng | "Không tìm thấy mã ... Kiểm tra lại mã in ngay dưới mã QR trên nhãn kiện hàng." |
| Quá giới hạn | `rateLimited == true` | "Bạn tra cứu quá nhiều lần. Thử lại sau vài phút." |

Bảo mật hiển thị: số điện thoại dạng `09•• ••• 421`, địa chỉ chỉ tới tỉnh và xã/phường. `GET /tracking` không có `code` thì redirect về `/#tracking-code`.

### 6.3 Đăng nhập và trang lỗi

Dùng `layout/public :: page`. Đăng nhập: một khối giấy nhãn rộng 400px trên nền navy, hai trường, một nút `btn--primary btn--lg btn--block` "Đăng nhập"; sai thông tin thì hiện `alert--danger` "Sai tên đăng nhập hoặc mật khẩu.". Trang `403`, `404`, `500` cùng phong cách, mỗi trang một câu giải thích và một liên kết quay lại.

---

## 7. Quy ước Thymeleaf

- Không đưa entity ra view, luôn dùng DTO (`OrderView`, `TrackingView`).
- Chuỗi giao diện viết tiếng Việt trực tiếp trong template (dự án chỉ có một ngôn ngữ). Nhãn trạng thái lấy từ DTO hoặc enum, không lặp lại trong nhiều template.
- Tiền: `${#numbers.formatDecimal(amount, 0, 'POINT', 0, 'COMMA')} + ' ₫'` cho ra `12.450.000 ₫`. Thời gian: `${#temporals.format(time, 'HH:mm dd/MM/yyyy')}`.
- URL luôn qua `@{...}`, không nối chuỗi.
- Icon: `<svg class="icon" aria-hidden="true"><use href="#i-box"/></svg>`. Danh sách icon xem `fragments/icons.html`; thêm icon mới vào đó, nét 1.75px, khung 24px.
- JavaScript nằm trong `static/js`, nạp bằng `defer`. Không viết JS inline có `[[` trong template (Thymeleaf hiểu là biểu thức). Dữ liệu từ server truyền qua `data-*`.

---

## 8. Truy cập (bắt buộc mọi màn hình)

- Dùng đúng phần tử: `header`, `nav`, `main`, `table` cho dữ liệu bảng, `button` cho hành động, `a` cho điều hướng.
- Mỗi trang có link "Bỏ qua đến nội dung chính" (đã có trong layout) và một `h1`.
- Mọi input có `label` (`for` khớp `id`); lỗi gắn bằng `aria-describedby`.
- Mọi phần tử tương tác có focus nhìn thấy được; thứ tự Tab theo thứ tự đọc.
- Hỗ trợ từ 360px chiều rộng; chữ không nhỏ hơn 12px.

---

## 9. Kiểm tra trước khi mở pull request

- [ ] Tối đa một `btn--primary` trên màn hình.
- [ ] Không có mã hex ngoài `tokens.css`, không có `style=""` inline.
- [ ] Trang dùng `layout/base :: page` với khóa `active` đúng.
- [ ] Badge trạng thái dùng `fragments/status-badge`.
- [ ] Bảng có trạng thái rỗng, phân trang, tìm kiếm; cột tiền dùng `.num`.
- [ ] Form có lỗi từng trường và đi theo PRG.
- [ ] Thao tác được hoàn toàn bằng bàn phím.
- [ ] Đã xem ở 360px, 768px và 1280px.

Phần dùng chung (`static/css/*`, `static/js/app.js`, `templates/layout/*`, `templates/fragments/*`) chỉ thay đổi qua pull request có người review.
