# Đặc tả giao diện: Logistics Management System (Meridian)

Tài liệu này dành cho Agent thực hiện giao diện của dự án **Spring Boot MVC + Thymeleaf + PostgreSQL**. Đọc hết các phần 1 đến 4 trước khi viết bất kỳ template nào. Phần 5 trở đi dùng như tài liệu tra cứu khi làm từng màn hình.

Tham chiếu trực quan: file `index.html` (landing page Meridian) đã được duyệt. Mọi màu, font, giọng văn trong tài liệu này lấy từ đó.

---

## 1. Định hướng thiết kế

**Ý tưởng cốt lõi:** logistics là hành trình có điểm đi và điểm đến. Giao diện có hai "chế độ" cùng một bảng màu:

| Chế độ | Dùng cho | Nền | Cảm giác |
| --- | --- | --- | --- |
| Công khai (tối, điện ảnh) | Landing `/`, đăng nhập, tra cứu vận đơn `/tracking` | Mực đêm `#050a12` | Sang trọng, tối giản, nhiều khoảng thở |
| Làm việc (sáng, rõ ràng) | Mọi màn hình sau đăng nhập | Xám trắng `#f4f5f7`, sidebar mực đêm | Dễ đọc số liệu, thao tác nhanh, ít trang trí |

**Nguyên tắc:**

1. Màu vàng đồng (brass) là dấu nhận diện. Chỉ dùng cho **một hành động chính mỗi màn hình** và các điểm nhấn nhỏ. Không tô vàng nhiều chỗ.
2. Cấu trúc (đường kẻ, viền, nhãn) phải mang thông tin. Không thêm đường kẻ, số thứ tự, nhãn nhỏ phía trên tiêu đề chỉ để trang trí.
3. Màn hình làm việc ưu tiên mật độ thông tin và tốc độ. Hiệu ứng điện ảnh (3D, blur, grain) **chỉ** dành cho nhóm công khai.
4. Màu không bao giờ là cách duy nhất truyền đạt ý nghĩa. Trạng thái luôn có chữ.
5. Không dùng emoji trong giao diện.

---

## 2. Token thiết kế

### 2.1 Bảng màu thương hiệu

| Tên | Hex | Dùng cho |
| --- | --- | --- |
| `ink` | `#050a12` | Nền trang công khai, sidebar, chữ chính trên nền sáng |
| `deep` | `#0a1623` | Nền thẻ, topbar tối, hover sidebar |
| `harbor` | `#12303a` | Nền phụ xanh biển, mục sidebar đang chọn |
| `brass` | `#c9a45c` | Nút chính, điểm nhấn, FR code |
| `champagne` | `#e9d3a2` | Hover nút chính trên nền tối, link trên nền tối |
| `pearl` | `#f1ece1` | Chữ chính trên nền tối |
| `mist` | `#9aa7b4` | Chữ phụ trên nền tối |
| `oxblood` | `#8a2433` | Nguy hiểm, hủy, lỗi, trạng thái ngoại lệ |

### 2.2 Màu ngữ nghĩa cho màn hình làm việc

| Token | Hex | Ghi chú |
| --- | --- | --- |
| `--surface-page` | `#f4f5f7` | Nền trang |
| `--surface-card` | `#ffffff` | Thẻ, bảng, form |
| `--surface-subtle` | `#eef0f3` | Header bảng, vùng phụ |
| `--border` | `#e2e5ea` | Viền thẻ, đường kẻ bảng |
| `--border-strong` | `#c4cad3` | Viền input, nút phụ |
| `--text` | `#0f1722` | Chữ chính |
| `--text-muted` | `#5b6675` | Chữ phụ, chú thích |
| `--success` | `#2f6b57` | Thành công |
| `--warning` | `#a8650f` | Cảnh báo, sắp hết hạn |
| `--danger` | `#8a2433` | Lỗi, hủy, xóa |
| `--info` | `#1d4f6e` | Thông tin, link trên nền sáng |

Tỷ lệ tương phản tối thiểu: chữ thường 4.5:1, chữ lớn và thành phần giao diện 3:1. Chữ `ink` trên nền `brass` đạt khoảng 8:1.

### 2.3 Chữ

| Vai trò | Font | Dùng cho |
| --- | --- | --- |
| Display | **Newsreader** (300 đến 500) | Tiêu đề trang, tiêu đề phần, con số lớn |
| Body | **Be Vietnam Pro** (300, 400, 500, 600) | Mọi thứ còn lại: bảng, form, nút, menu |

Cả hai đều hỗ trợ đầy đủ dấu tiếng Việt. **Phải tự host** file `woff2` (subset `latin` + `vietnamese`) trong `static/vendor/fonts/` thay vì gọi Google Fonts, để chạy được khi mất mạng.

Thang chữ (rem, gốc 16px):

| Bậc | Cỡ | Font | Dùng cho |
| --- | --- | --- | --- |
| `display` | `clamp(2.5rem, 7vw, 6rem)` | Newsreader 200 | Chỉ ở landing |
| `h1` | `2rem` | Newsreader 400 | Tiêu đề trang làm việc |
| `h2` | `1.5rem` | Newsreader 400 | Tiêu đề khối, tiêu đề modal |
| `h3` | `1.125rem` | Be Vietnam Pro 600 | Tiêu đề thẻ nhỏ |
| `body` | `0.9375rem` (15px) | Be Vietnam Pro 400 | Nội dung chính, dòng bảng |
| `small` | `0.8125rem` | Be Vietnam Pro 400 | Chú thích, helper text |
| `label` | `0.875rem` | Be Vietnam Pro 500 | Nhãn form |

Quy tắc: chiều cao dòng 1.6 cho nội dung, 1.2 cho tiêu đề. Độ dài dòng văn bản tối đa 70 ký tự. **Không dùng chữ IN HOA** cho nhãn, nút, tiêu đề. Mọi chuỗi dùng sentence case. Số tiền và số lượng trong bảng dùng `font-variant-numeric: tabular-nums` và căn phải.

### 2.4 Khoảng cách, bo góc, đổ bóng

- Đơn vị cơ sở 4px: `4, 8, 12, 16, 24, 32, 48, 64`.
- Bo góc: nút và input `2px`, thẻ và modal `4px`, badge `999px`. **Không** dùng bo góc lớn (8px trở lên).
- Đổ bóng: thẻ không đổ bóng, chỉ dùng viền `--border`. Chỉ modal và dropdown có `0 8px 32px rgba(5,10,18,.18)`.
- Gradient chỉ dùng ở nhóm công khai.

### 2.5 File token (`static/css/tokens.css`)

Agent tạo file này đầu tiên. Mọi CSS khác chỉ được tham chiếu biến, không viết hex trực tiếp.

```css
:root {
  /* thương hiệu */
  --ink: #050a12; --deep: #0a1623; --harbor: #12303a;
  --brass: #c9a45c; --champagne: #e9d3a2; --pearl: #f1ece1;
  --mist: #9aa7b4; --oxblood: #8a2433;

  /* màn hình làm việc */
  --surface-page: #f4f5f7; --surface-card: #ffffff; --surface-subtle: #eef0f3;
  --border: #e2e5ea; --border-strong: #c4cad3;
  --text: #0f1722; --text-muted: #5b6675;
  --success: #2f6b57; --warning: #a8650f; --danger: #8a2433; --info: #1d4f6e;

  /* nút */
  --btn-primary-bg: var(--brass);   --btn-primary-bg-hover: #d4b26c; --btn-primary-bg-active: #b38d47;
  --btn-primary-text: var(--ink);
  --btn-danger-bg: var(--danger);   --btn-danger-bg-hover: #a12c3f;  --btn-danger-text: #ffffff;

  /* chữ, hình khối */
  --font-display: "Newsreader", Georgia, serif;
  --font-body: "Be Vietnam Pro", system-ui, sans-serif;
  --radius-control: 2px; --radius-card: 4px; --radius-pill: 999px;
  --focus-ring-light: 0 0 0 2px #fff, 0 0 0 4px var(--info);
  --focus-ring-dark: 0 0 0 2px var(--ink), 0 0 0 4px var(--champagne);

  /* kích thước bố cục */
  --sidebar-w: 264px; --topbar-h: 64px; --content-max: 1280px;
}
```

**Nếu dự án dùng Bootstrap 5.3** (đang có trong `static/vendor/`): ghi đè biến để Bootstrap ăn theo token, không sửa file Bootstrap gốc:

```css
:root {
  --bs-body-font-family: var(--font-body); --bs-body-color: var(--text);
  --bs-body-bg: var(--surface-page); --bs-border-color: var(--border);
  --bs-primary: var(--brass); --bs-danger: var(--danger);
  --bs-success: var(--success); --bs-warning: var(--warning); --bs-info: var(--info);
  --bs-link-color: var(--info); --bs-border-radius: var(--radius-control);
}
```

---

## 3. Bộ nút và hành động

Quy tắc chung: **mỗi màn hình tối đa một `btn-primary`.** Nhãn nút là động từ cụ thể, sentence case, không có dấu mũi tên: "Lưu khách hàng", "Tạo đơn", "Chốt kỳ đối soát", không dùng "Submit" hay "OK". Cùng một hành động giữ nguyên tên từ nút đến thông báo kết quả: nút "Hủy đơn" cho thông báo "Đã hủy đơn".

| Class | Khi dùng | Nền sáng | Nền tối |
| --- | --- | --- | --- |
| `btn-primary` | Hành động chính duy nhất | nền `brass`, chữ `ink`; hover `#d4b26c`; active `#b38d47` | giống nền sáng; hover `champagne` |
| `btn-secondary` | Hành động phụ, cạnh nút chính | nền trắng, viền `--border-strong`, chữ `--text`; hover nền `--surface-subtle`, viền `--text` | trong suốt, viền `pearl` 35%, chữ `pearl`; hover viền `brass`, chữ `champagne` |
| `btn-ghost` | Hành động bậc ba trong bảng: "Xem", "Sửa" | không viền, chữ `--info`; hover nền `--surface-subtle` | không viền, chữ `champagne` |
| `btn-danger` | Hành động không hoàn tác: xóa, hủy đơn | nền `--danger`, chữ trắng | giống nền sáng |
| `btn-link` | Điều hướng trong đoạn văn | chữ `--info`, gạch chân | chữ `champagne`, gạch chân |
| `btn-icon` | Nút chỉ có icon (đóng, menu) | bắt buộc có `aria-label` | giống |

**Kích thước:** `sm` cao 32px, `md` cao 40px (mặc định), `lg` cao 48px. Màn hình tài xế dùng điện thoại (quét mã, cập nhật giao hàng) **bắt buộc `lg`** và vùng chạm tối thiểu 44x44px.

**Trạng thái bắt buộc:** hover, active, `:focus-visible` (dùng `--focus-ring-light` hoặc `--focus-ring-dark`), `disabled` (opacity .45, không con trỏ), `loading` (thay nhãn bằng spinner nhỏ, giữ nguyên chiều rộng, khóa nút để chống bấm đúp khi POST).

**Bố cục nhóm nút:**

- Cuối form: nút chính bên **trái**, nút phụ ngay sau nó, khoảng cách 12px. Thứ tự: `btn-primary`, `btn-secondary` ("Hủy bỏ" quay lại danh sách).
- Đầu trang (`page-header`): nhóm hành động căn phải, nút chính ở **ngoài cùng bên phải**.
- Hành động nguy hiểm tách riêng khỏi nhóm nút chính, luôn qua modal xác nhận.

Mẫu CSS:

```css
.btn { display:inline-flex; align-items:center; justify-content:center; gap:8px; height:40px; padding:0 20px;
  font:500 .9375rem var(--font-body); border:1px solid transparent; border-radius:var(--radius-control);
  cursor:pointer; transition:background .2s, border-color .2s, color .2s; }
.btn:focus-visible { outline:none; box-shadow:var(--focus-ring-light); }
.btn-primary { background:var(--btn-primary-bg); color:var(--btn-primary-text); }
.btn-primary:hover { background:var(--btn-primary-bg-hover); }
.btn-primary:active { background:var(--btn-primary-bg-active); }
.btn-secondary { background:#fff; border-color:var(--border-strong); color:var(--text); }
.btn-secondary:hover { background:var(--surface-subtle); border-color:var(--text); }
.btn-danger { background:var(--btn-danger-bg); color:var(--btn-danger-text); }
.btn[disabled], .btn.is-loading { opacity:.45; pointer-events:none; }
.btn-sm { height:32px; padding:0 12px; font-size:.8125rem; } .btn-lg { height:48px; padding:0 28px; }
.on-dark .btn:focus-visible { box-shadow:var(--focus-ring-dark); }
.on-dark .btn-secondary { background:transparent; border-color:rgba(241,236,225,.35); color:var(--pearl); }
.on-dark .btn-secondary:hover { border-color:var(--brass); color:var(--champagne); }
```

---

## 4. Bố cục khung ứng dụng

### 4.1 Cấu trúc thư mục (theo tài liệu nghiệp vụ)

```
src/main/resources/
├── static/
│   ├── css/    tokens.css  base.css  layout.css  components.css  public.css
│   ├── js/     app.js  scan.js
│   ├── img/
│   └── vendor/ bootstrap  chart.js  html5-qrcode  leaflet  fonts
└── templates/
    ├── layout/     base.html  header.html  sidebar.html  footer.html
    ├── fragments/  pagination.html  form-fields.html  alerts.html  status-badge.html  empty-state.html  confirm-modal.html
    ├── auth/       login.html
    ├── error/      403.html  404.html  500.html
    ├── order/  fleet/  delivery/  tracking/  finance/
```

Phần dùng chung (`layout/`, `fragments/`, `static/css/*`) **chỉ thay đổi qua pull request có người review**. Module nào chỉ sửa thư mục template cùng tên.

`public.css` chỉ nạp ở trang công khai (`/`, `auth/login`, `tracking/*`). Trang làm việc không nạp.

### 4.2 Khung trang làm việc

```
┌───────────┬──────────────────────────────────────────────┐
│           │ topbar 64px: tên bưu cục/vai trò · thông báo · user │
│  sidebar  ├──────────────────────────────────────────────┤
│  264px    │ page-header: breadcrumb, h1, [Hành động]     │
│  nền ink  │ ─────────────────────────────────────────────│
│           │ nội dung (tối đa 1280px, padding 32px)       │
└───────────┴──────────────────────────────────────────────┘
```

- **Sidebar** nền `ink`, chữ `pearl` 80%. Mục đang chọn: nền `harbor`, vạch trái 3px `brass`, chữ `pearl` đầy đủ. Logo Meridian (SVG kinh tuyến) và chữ "MERIDIAN" ở đầu. Cuối sidebar là tên người dùng và nút "Đăng xuất".
- **Topbar** nền trắng, đường kẻ dưới `--border`. Bên trái hiển thị vai trò và bưu cục đang làm việc (với điều phối viên). Bên phải: chuông thông báo (cảnh báo giấy tờ, FR-2.2), menu người dùng.
- **Dưới 992px:** sidebar thu thành ngăn kéo mở bằng nút menu. Dưới 768px: bảng chuyển sang dạng thẻ dọc (mỗi dòng một thẻ, nhãn cột đặt cạnh giá trị).
- **Màn hình tài xế** (`DRIVER`) và **quét mã** (`scan/`): thiết kế mobile-first, không sidebar, thanh điều hướng dưới đáy 3 mục, nút `lg`.

### 4.3 Menu sidebar theo vai trò

| Vai trò | Các mục (theo thứ tự) |
| --- | --- |
| ADMIN | Tổng quan, Người dùng, Tài xế, Phương tiện, Bưu cục và tuyến, Báo cáo |
| DISPATCHER | Yêu cầu lấy hàng, Điều phối chuyến, Quét mã bưu cục, Đơn chờ giao lại, Cảnh báo giấy tờ |
| DRIVER | Chuyến của tôi, Quét nhận kiện, COD cần nộp, Thù lao |
| ACCOUNTANT | Bảng giá và phụ phí, COD, Đối soát, Thù lao tài xế, Dashboard |
| SENDER | Đơn của tôi, Tạo đơn, Nhập Excel, Yêu cầu lấy hàng, Khách hàng và địa chỉ |

Menu dựng bằng `sec:authorize="hasRole('...')"` (Thymeleaf Spring Security extras). Không ẩn mục bằng CSS. Quyền thật vẫn do Spring Security kiểm tra ở server.

---

## 5. Thành phần dùng chung

### 5.1 Bảng danh sách

- Header bảng nền `--surface-subtle`, chữ `--text-muted` cỡ `small`, đậm 500, **không** viết hoa.
- Dòng cao 48px, đường kẻ ngang `--border`, hover nền `#f7f8fa`. Không kẻ dọc, không zebra.
- Cột số tiền, số lượng, trọng lượng: **căn phải**, `tabular-nums`. Cột trạng thái: badge. Cột hành động cuối cùng: tối đa 2 `btn-ghost sm`, còn lại gom vào menu "Thêm".
- Phía trên bảng: ô tìm kiếm (theo tên, số điện thoại hoặc mã vận đơn) và bộ lọc trạng thái. Phía dưới: phân trang (`fragments/pagination`), hiển thị "Hiển thị 21 đến 40 trong 138 đơn".
- Trạng thái rỗng dùng `fragments/empty-state`: một câu giải thích và một nút hành động. Ví dụ: "Chưa có đơn nào trong khoảng thời gian này." kèm nút "Tạo đơn".

### 5.2 Form

- Nhãn đặt **trên** ô nhập, cỡ `label`. Trường bắt buộc thêm dấu `*` màu `--danger` kèm `aria-required`.
- Helper text dưới ô, cỡ `small`, màu `--text-muted`.
- Ô nhập cao 40px, viền `--border-strong`, nền trắng. Focus: viền `--info` và `--focus-ring-light`. Lỗi: viền `--danger`, thông báo lỗi dưới ô.
- Form dài chia thành các khối `form-section` có `h2` và đường kẻ trên (ví dụ: "Người nhận", "Kiện hàng", "Dịch vụ").
- Luồng bắt buộc **Post/Redirect/Get**: `POST` thành công thì `redirect:`, hiện alert thành công bằng `RedirectAttributes.addFlashAttribute`. Lỗi `@Valid` thì trả lại chính form kèm thông báo từng trường (`th:errors`) và một alert tổng ở đầu form.
- Mọi form dùng `th:action` để Thymeleaf tự chèn token CSRF.
- Số tiền nhập bằng `type="text" inputmode="numeric"`, tự thêm dấu chấm ngăn cách nghìn bằng JS, server nhận `BigDecimal`.

### 5.3 Thông báo

| Loại | Dùng khi | Màu viền trái 4px và icon |
| --- | --- | --- |
| `alert-success` | Lưu, tạo, xác nhận thành công | `--success` |
| `alert-info` | Gợi ý, ước tính (ví dụ phí "Ước tính") | `--info` |
| `alert-warning` | Sắp hết hạn giấy tờ, chênh lệch COD | `--warning` |
| `alert-danger` | Lỗi nghiệp vụ, thao tác bị từ chối | `--danger` |

Nội dung lỗi nêu **chuyện gì xảy ra và cách sửa**, không xin lỗi, không mơ hồ. Ví dụ đúng: "Tổng trọng lượng 1.240 kg vượt tải trọng xe 1.000 kg. Bỏ bớt đơn hoặc chọn xe lớn hơn." Ví dụ sai: "Có lỗi xảy ra, vui lòng thử lại."

### 5.4 Modal xác nhận

Bắt buộc cho: hủy đơn (có ô nhập **lý do**, FR-1.5), xóa, chốt kỳ đối soát (FR-4.3), chốt kỳ thù lao (FR-4.4), tái phân công (có ô lý do, FR-2.4). Nội dung modal nói rõ hậu quả ("Sau khi chốt, kỳ này không thể sửa."). Nút xác nhận mang đúng tên hành động (`btn-danger` hoặc `btn-primary`), nút phụ là "Giữ nguyên".

### 5.5 Badge trạng thái đơn hàng (`fragments/status-badge.html`)

Một nguồn duy nhất cho 11 trạng thái. Badge có chấm tròn và chữ. Trạng thái **kết thúc** (Đã giao, Đã hoàn, Đã hủy) thêm đường viền 1px cùng màu chữ để phân biệt.

| Trạng thái | Nhóm | Nền | Chữ |
| --- | --- | --- | --- |
| Đã tạo | trung tính | `#e8ebef` | `#3b4654` |
| Đã hẹn lấy | thông tin | `#dfeaf2` | `#1d4f6e` |
| Đã gom chuyến | thông tin | `#dfeaf2` | `#1d4f6e` |
| Đã lấy hàng | đang chạy | `#f5ecd6` | `#6b4d12` |
| Tại bưu cục | đang chạy | `#f5ecd6` | `#6b4d12` |
| Đang giao | đang chạy | `#f5ecd6` | `#6b4d12` |
| Đã giao (kết thúc) | thành công | `#dcefe7` | `#1f5a47` |
| Chờ giao lại | cảnh báo | `#fbe8cf` | `#8a4f0a` |
| Đang hoàn | nguy hiểm | `#f6dde1` | `#7a1d2b` |
| Đã hoàn (kết thúc) | nguy hiểm | `#ece7e8` | `#5a2b34` |
| Đã hủy (kết thúc) | mờ | `#e8ebef` | `#5b6675` |

Mã trạng thái trong enum Java (ví dụ `DELIVERED`) ánh xạ sang class CSS `badge--delivered`. Văn bản hiển thị lấy từ `messages_vi.properties`, không viết cứng trong template.

```html
<!-- fragments/status-badge.html -->
<span th:fragment="status(code)"
      th:class="|badge badge--${#strings.toLowerCase(code)}|"
      th:text="#{${'order.status.' + code}}">Đã tạo</span>
```

---

## 6. Quy ước Thymeleaf

**Layout** bằng fragment có tham số, không cần thêm thư viện layout dialect:

```html
<!-- layout/base.html -->
<!DOCTYPE html>
<html lang="vi" xmlns:th="http://www.thymeleaf.org" xmlns:sec="http://www.thymeleaf.org/extras/spring-security">
<head th:fragment="head(title)">
  <meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
  <title th:text="${title} + ' | Meridian'">Meridian</title>
  <link rel="stylesheet" th:href="@{/vendor/bootstrap/bootstrap.min.css}">
  <link rel="stylesheet" th:href="@{/css/tokens.css}">
  <link rel="stylesheet" th:href="@{/css/base.css}">
  <link rel="stylesheet" th:href="@{/css/layout.css}">
  <link rel="stylesheet" th:href="@{/css/components.css}">
</head>
<body>
  <div th:fragment="shell(title, content)">
    <div th:replace="~{layout/sidebar :: sidebar}"></div>
    <div class="app-main">
      <div th:replace="~{layout/header :: topbar}"></div>
      <main class="app-content" th:insert="${content}"></main>
    </div>
  </div>
</body>
</html>
```

```html
<!-- order/orders/list.html: cách một trang dùng layout -->
<html th:replace="~{layout/base :: page('Đơn hàng', ~{::section})}" xmlns:th="http://www.thymeleaf.org">
<body>
<section>
  <header class="page-header">
    <h1>Đơn hàng</h1>
    <div class="page-actions">
      <a class="btn btn-secondary" th:href="@{/orders/import}">Nhập Excel</a>
      <a class="btn btn-primary" th:href="@{/orders/new}">Tạo đơn</a>
    </div>
  </header>
  <div th:replace="~{fragments/alerts :: flash}"></div>
  <!-- bảng danh sách -->
</section>
</body>
</html>
```

**Quy ước:**

- Không đưa entity ra view, luôn dùng DTO (`OrderView`, `TrackingView`...).
- Mọi chuỗi giao diện qua `#{...}` trong `messages_vi.properties`. Không viết cứng tiếng Việt trong template, trừ nội dung ví dụ trong comment.
- Tiền: `${#numbers.formatDecimal(amount, 0, 'POINT', 0, 'COMMA')} ₫` cho ra `12.450.000 ₫`. Thời gian: `${#temporals.format(time, 'dd/MM/yyyy HH:mm')}`.
- URL luôn `@{...}`. Không nối chuỗi URL.
- JavaScript nằm trong `static/js`. **Không** viết JS inline có mảng lồng `[[` trong template Thymeleaf, vì `[[...]]` bị hiểu là biểu thức inline. Cần truyền dữ liệu từ server thì dùng `data-*` attribute.
- Chart.js dùng màu theo bảng ở mục 7.5, không dùng biểu đồ tròn.

---

## 7. Đặc tả từng nhóm màn hình

### 7.1 Landing `/` (công khai)

Dùng nguyên file `index.html` đã duyệt. **Đặt tại `src/main/resources/static/index.html`** (Spring Boot tự phục vụ làm trang chào). **Không** đưa vào `templates/` vì Thymeleaf sẽ làm hỏng các mảng JavaScript `[[...]]` trong file. Không tạo `@GetMapping("/")` khác để tránh xung đột.

Chuỗi nội dung đã được viết sẵn. Nếu cần sửa, giữ nguyên giọng văn: câu ngắn, động từ rõ, không quảng cáo. Nút "Đặt lịch demo" cuối trang hiện chỉ là mô phỏng, nối vào `POST /demo-request` khi có backend. Nút "Tra cứu vận đơn" đổi thành liên kết tới `/tracking`.

### 7.2 Đăng nhập `auth/login.html` (công khai)

Nền tối `ink` toàn màn hình, logo Meridian phía trên, một khối form rộng 400px ở giữa, nền `deep`, viền `rgba(201,164,92,.22)`. Hai trường: tên đăng nhập, mật khẩu. Một nút `btn-primary btn-lg` "Đăng nhập" rộng hết khối. Lỗi đăng nhập là `alert-danger` trong khối: "Sai tên đăng nhập hoặc mật khẩu." Không có "Quên mật khẩu" nếu backend chưa có. Truy cập trái quyền hiển thị `error/403.html` cùng phong cách tối.

### 7.3 Tra cứu công khai `tracking/` (FR-3.5)

- `tracking/index.html`: nền tối, một ô nhập mã vận đơn lớn và nút "Tra cứu". Không đăng nhập.
- `tracking/result.html`: nền tối, mã vận đơn bằng chữ Newsreader cỡ `h1`, badge trạng thái hiện tại, rồi **timeline dọc** (các mốc trạng thái, bưu cục đã qua, thời gian). Chấm tròn `brass`, đường nối dọc `rgba(201,164,92,.4)`.
- Bảo mật hiển thị: **che số điện thoại** (`09•• ••• 421`), **không** hiện địa chỉ đầy đủ, chỉ hiện quận hoặc huyện.
- Mã không tồn tại: "Không tìm thấy mã này. Kiểm tra lại mã in trên nhãn QR." Có giới hạn số lần tra cứu theo IP; khi vượt giới hạn hiện: "Bạn tra cứu quá nhiều lần. Thử lại sau vài phút."

### 7.4 Nhóm đơn hàng, đội xe, giao nhận (trang làm việc)

- **Danh sách, form, chi tiết, nhập Excel** theo khuôn ở mục 5. Trang chi tiết đơn có hai cột: trái là thông tin đơn và bảng phí chi tiết; phải là timeline hành trình và nhật ký (`audit_log`). Timeline giống trang tra cứu nhưng nền sáng.
- **Điều phối chuyến (FR-2.3, 2.4):** hai cột. Trái là danh sách đơn sẵn sàng nhóm theo khu vực, có checkbox. Phải là khối "Chuyến đang gom" hiển thị tổng trọng lượng so với tải trọng xe bằng **thanh tiến độ**. Vượt tải: thanh đổi sang `--danger` kèm chữ cảnh báo.
- **Danh sách chọn tài xế, xe (FR-2.2):** mục không hợp lệ hiện mờ (opacity .5), không chọn được, kèm lý do ngay dưới ("Giấy phép hết hạn 12/11/2026").
- **Quét mã bưu cục (FR-3.2):** mobile-first. Khung camera (`html5-qrcode`) chiếm nửa trên. Kết quả quét phủ **toàn dải màu**: nền `--success` khi hợp lệ, `--danger` khi lỗi, cao 96px, chữ trắng cỡ lớn kèm mã vận đơn. Có ô nhập tay dự phòng. Chế độ Nhập và Xuất là hai nút chọn đối xứng ở đầu trang.
- **Cập nhật giao hàng (FR-3.3, 3.4):** mỗi điểm giao là một thẻ dọc, nút `btn-primary btn-lg` "Giao thành công" và `btn-secondary btn-lg` "Giao thất bại". Yêu cầu bằng chứng (ảnh hoặc OTP) hiện ngay trong thẻ. Đơn COD thêm ô xác nhận số tiền đã thu.

### 7.5 Nhóm tài chính và dashboard

- Bảng giá, COD, đối soát, thù lao theo khuôn bảng ở mục 5.1. Cột tiền căn phải, tổng cộng ở dòng cuối **in đậm** với đường kẻ trên 2px `--text`.
- **Sao kê đối soát (FR-4.3):** trình bày như một sao kê: Tổng COD, trừ Phí vận chuyển, trừ Phụ phí, kết quả "Chuyển cho shop" bằng chữ Newsreader cỡ `h2`. Nút "Chốt kỳ" là `btn-primary` đi kèm modal xác nhận. Sau khi chốt: ẩn nút sửa, hiện nhãn "Đã chốt" và nút "Tải sao kê PDF".
- **Dashboard (FR-4.5):** hàng đầu 4 chỉ số: Doanh thu phí vận chuyển, Số đơn, Tỷ lệ giao thành công, Thời gian giao trung bình. Mỗi chỉ số một dòng nhãn nhỏ, một con số Newsreader cỡ lớn, không icon, không gradient. Bên dưới: biểu đồ doanh thu theo ngày (đường), đơn theo trạng thái (cột ngang, có nhãn trực tiếp), bảng xếp hạng tài xế. Nút "Xuất Excel" là `btn-secondary` ở góc phải.
- **Màu biểu đồ** (theo thứ tự dùng): `#1d4f6e`, `#c9a45c`, `#2f6b57`, `#8a2433`, `#6b7a8c`. Không dùng quá 5 màu. Không dùng biểu đồ tròn. Trục và lưới màu `--border`. Luôn có nhãn đơn vị cho trục.

---

## 8. Chuyển động và khả năng truy cập

**Chuyển động (màn hình làm việc):** chỉ có hiệu ứng đáp lại thao tác của người dùng: hover nút (`.2s`), mở modal (fade `.2s`), thanh tiến độ tải trọng đổi màu, toast xuất hiện. **Không** có hiệu ứng tự chạy khi vào trang. Mọi chuyển động tôn trọng `prefers-reduced-motion: reduce` (tắt hoặc giảm còn đổi mờ).

**Chuyển động (công khai):** chỉ landing có hiệu ứng điện ảnh, và đã được làm sẵn trong `index.html`.

**Truy cập (bắt buộc cho mọi màn hình):**

- Dùng đủ phần tử ngữ nghĩa: `header`, `nav`, `main`, `table` thật cho dữ liệu bảng, `button` cho hành động, `a` cho điều hướng.
- Mọi phần tử tương tác có `:focus-visible` rõ (mục 2.5). Thứ tự Tab theo thứ tự đọc.
- Mọi input có `label` gắn qua `for`/`id`. Thông báo lỗi liên kết bằng `aria-describedby`. Vùng thông báo động dùng `role="status"` hoặc `aria-live="polite"`.
- Modal bẫy focus, đóng bằng phím `Esc`, trả focus về nút đã mở nó.
- Không truyền nghĩa chỉ bằng màu: badge, thanh tải trọng, kết quả quét đều có chữ.
- Hỗ trợ trình duyệt từ 360px chiều rộng. Cỡ chữ cơ sở không nhỏ hơn 15px trên điện thoại.

---

## 9. Danh sách việc cho Agent (theo thứ tự)

1. Tạo `static/css/tokens.css` (mục 2.5), `base.css` (reset, font-face tự host, thang chữ), `components.css` (nút, form, bảng, badge, alert, modal theo mục 3 và 5).
2. Tạo `layout/` (`base`, `header`, `sidebar`, `footer`) và `fragments/` (`pagination`, `form-fields`, `alerts`, `status-badge`, `empty-state`, `confirm-modal`) theo mục 4 và 6. Thêm trang mẫu `order/orders/list.html` để kiểm tra khung.
3. Thêm `auth/login.html`, `error/403|404|500.html`, rồi cấu hình `SecurityConfig` cho phép công khai: `/`, `/index.html`, `/css/**`, `/js/**`, `/img/**`, `/vendor/**`, `/login`, `/tracking/**`.
4. Chép `index.html` vào `static/index.html` (mục 7.1).
5. Làm từng module theo thứ tự `order`, `fleet`, `delivery` (kèm `tracking`), `finance`, mỗi module theo mục 7.4 hoặc 7.5. Mỗi thành viên chỉ sửa thư mục template của mình.
6. Kiểm tra trước khi nộp (Definition of Done):
   - Mỗi màn hình có tối đa một `btn-primary`.
   - Không có hex màu nào ngoài `tokens.css`.
   - Không còn chuỗi tiếng Việt cứng trong template (trừ comment).
   - Bảng có trạng thái rỗng, phân trang, tìm kiếm.
   - Form có thông báo lỗi từng trường và PRG.
   - Duyệt được bằng bàn phím, độ tương phản đạt mục 2.2.
   - Đã xem ở 360px, 768px, 1280px. Màn hình tài xế và quét mã dùng được bằng một tay.

---

## 10. Không làm

- Không dùng nhiều hơn một nút `btn-primary` trên cùng màn hình.
- Không dùng chữ in hoa cho nhãn, tiêu đề, nút.
- Không đưa hiệu ứng 3D, blur nặng, grain vào màn hình làm việc.
- Không dùng màu vàng đồng làm nền cho vùng lớn hoặc cho chữ nhỏ trên nền trắng (độ tương phản thấp). Trên nền sáng chỉ dùng `brass` làm nền nút hoặc vạch trang trí.
- Không dùng bo góc lớn, đổ bóng dày, gradient trên màn hình làm việc.
- Không gọi font hoặc thư viện từ CDN bên ngoài trong màn hình làm việc. Mọi thứ nằm trong `static/vendor/`.
- Không viết JS có `[[` trong template Thymeleaf.
- Không sửa `layout/`, `fragments/`, `static/css/*` nếu chưa qua pull request.
