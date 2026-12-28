# Quy ước giao diện KARGO

Tài liệu này là nguồn duy nhất về giao diện của dự án (Spring Boot MVC + Thymeleaf). Đọc hết mục 1 đến 4 trước khi viết template đầu tiên; mục 5 trở đi dùng để tra cứu khi làm từng màn hình.

Mọi ví dụ ở đây lấy từ code đã có trong repo (đường dẫn tính từ `src/main/resources/`):

| File | Nội dung |
| --- | --- |
| `static/css/tokens.css` | Toàn bộ biến màu, chữ, khoảng cách, bo góc, bóng, chuyển động |
| `static/css/base.css` | Reset, thang chữ, focus, tiện ích (`.num`, `.code`, `.visually-hidden`, `.icon`, `.text-muted`) |
| `static/css/components.css` | Logo, nút, form, thẻ, chỉ số, bảng, badge trạng thái, alert, menu thả |
| `static/css/layout.css` | Khung trang làm việc: sidebar, header, nội dung |
| `static/css/public.css` | Riêng trang công khai: landing, tra cứu, đăng nhập, trang lỗi, thẻ hành lý |
| `static/js/app.js` | Mở/đóng sidebar trên màn hình nhỏ, đóng menu thả |
| `templates/layout/base.html`, `header.html`, `sidebar.html` | Khung dùng chung cho mọi trang sau đăng nhập |
| `templates/layout/public.html` | Khung trang công khai (head, header, footer) |
| `templates/fragments/icons.html` | Bộ icon SVG và logo |
| `templates/fragments/status-badge.html` | Badge trạng thái đơn |
| `templates/index.html` | Landing `/` |
| `templates/tracking/result.html` | Kết quả tra cứu `/tracking?code=` |
| `templates/auth/login.html` | Đăng nhập `/login` |
| `templates/home.html` | Trang chung sau đăng nhập `/home`, mẫu tối thiểu cho trang làm việc |
| `templates/error/404.html`, `templates/error.html` | Trang 404 riêng; trang lỗi chung cho mọi mã còn lại |

---

## 1. Định hướng

**Ý tưởng: thẻ hành lý cao cấp.** Kiện hàng gửi qua KARGO được đối xử như hành lý hạng nhất. Giao diện sáng, sạch, nhiều khoảng thở, chữ tiêu đề serif mảnh, và một chút ánh đồng (brass) như khoen kim loại trên thẻ hành lý.

Họa tiết lặp lại là **thẻ hành lý** (`.tag`): hai góc trên vát 45° (lấy từ nét chéo của chữ K trong logo), khoen đồng, dây treo. Thẻ xuất hiện ở form tra cứu trên landing, trang đăng nhập và trang lỗi. Không dùng thẻ cho nội dung thường.

| Chế độ | Dùng cho | Nền | Cảm giác |
| --- | --- | --- | --- |
| Công khai | `/`, `/tracking`, `/login`, trang lỗi | `--mist` xen dải trắng | Thoáng, chữ serif lớn, một điểm nhấn |
| Làm việc | Mọi màn hình sau đăng nhập | `--surface-page` (mist), sidebar trắng | Dày thông tin, đọc số nhanh, ít trang trí |

**Nguyên tắc:**

1. **Sapphire `--accent`** cho hành động: **một nút chính mỗi màn hình**, link, mục đang chọn. Không tô sapphire làm nền khối lớn.
2. **Brass `--brass` chỉ điểm xuyết**, đếm được trên đầu ngón tay mỗi màn hình: khoen thẻ, gạch chân menu khi rê chuột, số thứ tự chặng, tên nhóm menu, dấu đóng ở trang lỗi. Brass không phải màu cảnh báo và không dùng cho nút.
3. Đường kẻ, viền, nhãn phải mang thông tin. Không thêm số thứ tự, nhãn nhỏ phía trên tiêu đề hay đường kẻ chỉ để trang trí.
4. Chỉ một hiệu ứng "đinh": thẻ hành lý ở landing đung đưa một lần khi tải trang, thẳng lại khi rê chuột hoặc gõ. Trang làm việc không có hiệu ứng trang trí.
5. Màu không bao giờ là cách duy nhất để truyền đạt: trạng thái luôn có chữ, lỗi luôn có câu giải thích.
6. Không emoji. Icon chỉ lấy từ `fragments/icons.html`.

---

## 2. Token (`static/css/tokens.css`)

**Không viết mã màu hex ngoài `tokens.css`.** Ngoại lệ: `#fff` cho bề mặt trắng và chữ trên nền màu đậm, `rgba()` cho bóng và lớp phủ, `color-mix()` dựa trên biến có sẵn. Cần màu mới thì thêm biến vào `tokens.css` qua pull request.

### 2.1 Màu

| Biến | Giá trị | Dùng cho |
| --- | --- | --- |
| `--ink-900` | `#14213a` | Chữ chính (`--text`), tiêu đề |
| `--ink-700` | `#34446a` | Chữ nhấn nhẹ, nhãn trong thẻ |
| `--ink-500` | `#5b6880` | Chữ phụ (`--text-muted`), đạt 5.6:1 trên trắng |
| `--ink-300` | `#a3adbd` | Chấm timeline, dây treo thẻ. **Không dùng làm chữ** |
| `--mist` | `#f3f5f8` | Nền trang (`--surface-page`), nền ô nhập trên thẻ |
| `--mist-deep` | `#e9edf3` | Nền dải xen kẽ khi cần đậm hơn mist |
| `--hairline` | `#e1e6ee` | Đường kẻ mảnh, viền thẻ (`--border`) |
| `--border-strong` | `#c9d1dd` | Viền input, nút phụ, kẻ danh sách |
| `--accent` | `#1e40c8` | Sapphire: nút chính, link, mục đang chọn. Chữ trắng trên nền này đạt 8:1 |
| `--accent-hover` / `--accent-active` | `#1834a6` / `#132a86` | Hover / nhấn |
| `--accent-soft` | `#e9eefc` | Nền mục menu đang chọn, nền alert thông tin, vòng focus ô nhập |
| `--brass` | `#b48a3c` | Điểm xuyết (khoen, chấm, icon nhỏ, gạch chân). Chỉ 3:1 nên **không làm chữ nhỏ** |
| `--brass-text` | `#7f5f24` | Khi brass phải là chữ (tên nhóm menu, số thứ tự, dấu đóng), 5.9:1 |
| `--brass-soft` | `#f6efe1` | Nền badge "đang di chuyển", nền nhãn "Sample", màu bôi đen chữ |
| `--surface-card` / `--surface-subtle` / `--surface-hover` | `#fff` / `#f1f4f8` / `#f7f9fc` | Thẻ / header bảng, ô tìm kiếm / hover dòng bảng |
| `--success`, `--warning`, `--danger` | `#17724c`, `#92560a`, `#b4281e` | Chữ ngữ nghĩa, mỗi màu có bản `-soft` làm nền |
| `--neutral` / `--neutral-soft` | `#44516a` / `#eceff4` | Badge trạng thái chờ |

Tương phản tối thiểu: chữ thường 4.5:1, chữ lớn và viền thành phần 3:1.

Các biến `--paper`, `--paper-deep`, `--paper-line`, `--on-dark*`, `--accent-on-dark` chỉ còn để CSS cũ không gãy. **Không dùng trong code mới.**

### 2.2 Chữ

| Vai trò | Font | Dùng cho |
| --- | --- | --- |
| Display | **Newsreader** (serif, 400 đến 600, optical size tự động) qua `--font-display` | `h1`, `h2`, tiêu đề khối, con số lớn (`.stat__value`), tiêu đề header làm việc |
| Body | **Be Vietnam Pro** (400, 500, 600, 700) qua `--font-body` | Mọi thứ còn lại, kể cả mã vận đơn |

Be Vietnam Pro có đủ dấu tiếng Việt, nên tên phường, tỉnh lấy từ DB hiển thị đúng. Tiêu đề serif dùng **độ đậm 400 hoặc 500**, không in đậm 700. Font tải từ Google Fonts (link trong `layout/base.html` và `layout/public.html`); trước buổi demo không có mạng, tự host `woff2` trong `static/vendor/fonts/`, nếu không chữ sẽ rơi về Georgia và font hệ thống.

| Bậc | Biến | Cỡ | Dùng cho |
| --- | --- | --- | --- |
| display | `--fs-display` | `clamp(2.75rem, 6.2vw, 5.25rem)` | Tiêu đề hero landing, tiêu đề khối liên hệ (class `.display`) |
| title | `--fs-title` | `clamp(2rem, 3.6vw, 3rem)` | Tiêu đề khối trang công khai (`.section__title`), tiêu đề trang tracking |
| h1 | `--fs-h1` | 30px | Tiêu đề trang làm việc |
| h2 | `--fs-h2` | 22px | Tiêu đề khối, modal |
| h3 | `--fs-h3` | 17px | Tiêu đề thẻ nhỏ |
| lead | `--fs-lead` | 18px | Đoạn mở đầu dưới tiêu đề trang công khai (`.section__lead`) |
| body | `--fs-body` | 15px | Nội dung, dòng bảng |
| small | `--fs-small` | 13px | Chú thích, helper text |
| caption | `--fs-caption` | 12px | Tên nhóm menu, badge |

- Chiều cao dòng 1.6 cho nội dung, khoảng 1.05 đến 1.2 cho tiêu đề serif. Một dòng văn bản tối đa khoảng 60 đến 70 ký tự (đã giới hạn bằng `max-width` theo `ch`).
- Tiêu đề lớn đã có `text-wrap: balance` để không rơi một chữ lẻ xuống dòng cuối.
- Viết hoa đầu câu (sentence case). **Không viết IN HOA** tiêu đề, nút, nhãn. Ngoại lệ: chữ `KARGO` (tên thương hiệu) và dấu đóng trên trang lỗi.
- Không tô màu hay in nghiêng riêng một chữ trong tiêu đề.
- Mã vận đơn, mã chuyến, biển số dùng `.code`: cùng font nội dung, số đều nhau, giãn chữ nhẹ. Không dùng font monospace.
- Số tiền, số lượng trong bảng dùng `.num` (căn phải, `tabular-nums`).

### 2.3 Khoảng cách, bo góc, bóng, chuyển động

- Khoảng cách bậc 4px: `--space-1` (4) `--space-2` (8) `--space-3` (12) `--space-4` (16) `--space-5` (24) `--space-6` (32) `--space-7` (48) `--space-8` (64) `--space-9` (112, chỉ dùng giữa các khối trang công khai). Không dùng số lẻ như 10px, 18px.
- Bo góc: nút và input `--radius-control` (6px), thẻ, vé, modal `--radius-card` (10px), badge `--radius-pill`. Không bo lớn hơn. Góc vát `--chamfer` (22px) **chỉ** dùng cho thẻ hành lý.
- Bóng: `.card` và `.ticket` dùng `--shadow-card` (rất nhẹ, kèm viền `--border`). Menu thả, ngăn kéo sidebar dùng `--shadow-pop`. Không thêm bóng cho thứ khác.
- Chuyển động: `--dur-fast` (150ms) cho hover, `--dur-base` (240ms) cho mở/đóng, đường cong `--ease-out`. Mọi chuyển động tự tắt khi người dùng bật `prefers-reduced-motion` (đã xử lý trong `base.css`).

---

## 3. Quy ước đặt tên

### 3.1 CSS

| Thành phần | Quy ước | Ví dụ |
| --- | --- | --- |
| Class | `kebab-case`, theo BEM: `khoi__phan-tu--bien-the` | `.sidebar__link`, `.btn--primary`, `.badge--out-for-delivery` |
| Trạng thái do JS hoặc server bật | tiền tố `is-` | `.is-active`, `.is-nav-open`, `.is-invalid`, `.is-loading` |
| Biến CSS | `--nhom-ten` | `--ink-900`, `--space-4`, `--radius-card` |
| Hook cho JS | thuộc tính `data-*`, không dùng class để JS bám vào | `data-nav-toggle` |
| Id | `kebab-case`, chỉ dùng cho `label for`, `aria-*`, anchor | `tracking-code`, `nav-sender` |

- Không viết `style=""` inline trong template. Cần kiểu mới thì thêm class vào file CSS của module hoặc vào `components.css` qua pull request.
- `.container` chỉ đặt **padding ngang** (`padding-inline`). Muốn khoảng cách dọc thì đặt trên khối cha (`.section`, `<main>`), đừng đặt `padding` rút gọn trên phần tử có class `.container`, nếu không media query sẽ ghi đè mất.

### 3.2 Template và Java

- Template, thư mục template: chữ thường, `kebab-case` (`sender/pages/order-list.html`).
- Giao diện của một module chia hai thư mục, như `accountant/` và `sender/`:
  - `<module>/pages/`: mỗi file là một màn hình, controller trả về tên file này. Trang chỉ có khung, tiêu đề và lời gọi component.
  - `<module>/components/`: form, hộp thoại, bảng hoặc ô nhập được tách ra. Mỗi file nhận dữ liệu qua tham số fragment và gọi bằng đường dẫn đầy đủ (`~{sender/components/order-change-history :: card(${changes})}`), không trả về từ controller.
  - Từ hai module trở lên cùng dùng thì đặt trong `shared/components/` (ví dụ `pager`, `order-shipment`).
  - JS và CSS riêng của module đặt trong `static/<module>/scripts` và `static/<module>/styles`.
- Khóa menu sidebar: `<mã vai trò>-<tài nguyên>` (`snd-orders`, `dsp-trips`, `acc-cod`).
- Model attribute và field DTO: `camelCase` (`currentUser`, `statusLabel`). Enum trạng thái: `UPPER_SNAKE_CASE` (`OUT_FOR_DELIVERY`), class badge tương ứng `badge--out-for-delivery`.

---

## 4. Khung trang làm việc

```
┌────────────┬──────────────────────────────────────────────────────────┐
│ K KARGO    │ [≡] Tiêu đề (serif)   [Search waybill number]  (bell)(K) │  header 64px, trắng mờ
│            ├──────────────────────────────────────────────────────────┤
│ Nhóm menu  │ page-header: h1 serif, mô tả       [Phụ] [Hành động chính] │
│ (chữ brass)│                                                          │
│ mục menu   │ nội dung (tối đa 1280px, padding 48px 32px)              │
│ 260px trắng│                                                          │
└────────────┴──────────────────────────────────────────────────────────┘
```

### 4.1 Dùng layout

Mỗi trang làm việc chỉ viết phần nội dung, đặt trong `<section>`. Xem `templates/home.html` làm mẫu:

```html
<html lang="en" xmlns:th="http://www.thymeleaf.org"
      th:replace="~{layout/base :: page('Orders', 'snd-orders', ~{::section})}">
<body>
<section>
  <header class="page-header">
    <div>
      <h1>Orders</h1>
      <p class="page-header__meta">Your orders from the last 30 days</p>
    </div>
    <div class="btn-group">
      <a class="btn btn--secondary" th:href="@{/orders/import}">Import from Excel</a>
      <a class="btn btn--primary" th:href="@{/orders/new}">New order</a>
    </div>
  </header>
  <div class="card">
    <!-- bảng hoặc nội dung -->
  </div>
</section>
</body>
</html>
```

Tham số của `page(title, active, content)`:

- `title`: tiêu đề tab trình duyệt và tiêu đề serif trên header.
- `active`: khóa menu đang chọn, phải trùng với khóa trong `layout/sidebar.html`.
- `content`: phần nội dung, thường là `~{::section}`.

### 4.2 Sidebar (`layout/sidebar.html`)

- Nền trắng, viền phải `--hairline`. Tên nhóm menu chữ nhỏ màu `--brass-text`. Mục menu chữ `--ink-500`, hover nền `--surface-subtle`.
- Mục đang chọn: nền `--accent-soft`, chữ `--accent` đậm 600, vạch trái 3px `--accent`, có `aria-current="page"`.
- Mỗi vai trò một nhóm, bọc bằng `sec:authorize="hasRole('...')"`. Đây chỉ là **ẩn menu**; quyền thật do `SecurityConfig` kiểm tra ở server (xem mục 4.5).
- Thêm mục menu bằng một dòng: `<li th:replace="~{layout/sidebar :: item('khoa', '/duong-dan', 'i-icon', 'Label')}"></li>`.
- Dưới 992px sidebar thành ngăn kéo, mở bằng nút menu trên header, đóng bằng `Esc` hoặc bấm ra ngoài (`app.js`).

| Vai trò | Nhóm menu (khóa) |
| --- | --- |
| `SENDER` | Customer: Overview `snd-dashboard`, Orders `snd-orders`, New order `snd-order-new`, Change and cancel requests `snd-change`, Complaints `snd-complaints`, Profile and addresses `snd-profile` |
| `DISPATCHER` | Dispatch: Overview `dsp-dashboard`, Orders to confirm `dsp-orders`, Trips `dsp-trips`, Review changes and cancellations `dsp-change`, Incidents `dsp-incidents`, Hub scan in and out `exe-scan`. Resources: Drivers and couriers `dsp-staff`, Vehicles `dsp-vehicles`, Work schedules `dsp-schedules` |
| `DRIVER`, `DELIVERYPERSON` | Field work: My trips `exe-trips`, COD to hand in `exe-cod`, Schedule and leave `exe-schedule`, Payslips `exe-payslips` |
| `ACCOUNTANT` | Finance: Overview `acc-dashboard`, Price tables and surcharges `acc-pricing`, COD and settlement `acc-cod`, Receivables `acc-receivables`, Payroll `acc-payroll`, Bank verification `acc-bank` |
| `ADMIN` | Administration: Overview `adm-dashboard`, Hubs and zones `adm-hubs`, Contracts `adm-contracts`, Complaints `adm-complaints`, Accounts and permissions `adm-users` |

Đường dẫn trong sidebar là dự kiến. Ai làm controller nào thì sửa `href` của mục đó cho khớp, và kiểm tra URL đó đã nằm đúng nhóm quyền trong `SecurityConfig`.

### 4.3 Header (`layout/header.html`)

Header trắng mờ, dính trên cùng khi cuộn. Header đọc các model attribute sau; nên đặt chung cho mọi trang bằng một `@ControllerAdvice` (chưa có). Thiếu attribute nào thì header hiện giá trị mặc định ("User", chữ "K"):

| Attribute | Kiểu | Hiển thị |
| --- | --- | --- |
| `currentUser` | có `fullName`, `initials`, `roleLabel` | Ô người dùng góc phải (avatar tròn nền `--accent-soft`, viền brass) |
| `currentHubName` | `String` | Dòng phụ dưới tiêu đề (Dispatcher, nhân viên bưu cục) |
| `unreadNotificationCount` | `Integer` | Chấm đỏ trên chuông thông báo |

Ô tìm mã vận đơn gửi `GET /orders/search?code=`. Menu người dùng gồm Account details, Change password, Sign out (`POST /logout`, `th:action` tự chèn CSRF).

### 4.4 Màn hình điện thoại

Màn hình tài xế, shipper và quét mã thiết kế mobile-first: nút `btn--lg` (52px), vùng chạm tối thiểu 44x44px, thao tác được bằng một tay. Dưới 640px header ẩn ô tìm kiếm và tên người dùng.

### 4.5 Phân quyền và trang sau đăng nhập

- URL được phép theo vai trò khai báo trong `auth/SecurityConfig.java`. Trang mới phải nằm dưới một đường dẫn đã có trong nhóm quyền đúng, nếu không chỉ cần đăng nhập là vào được.
- Đăng nhập xong, mỗi vai trò về trang riêng: ADMIN `/admin`, SENDER `/sender`, DISPATCHER `/dispatch`, ACCOUNTANT `/finance`, DRIVER và DELIVERYPERSON `/my/trips`, còn lại `/home`. Các trang này chưa có controller nên hiện đang ra 404; nhóm làm dashboard của vai trò nào thì tạo controller cho URL đó.

---

## 5. Thành phần

### 5.1 Nút

Mỗi màn hình **tối đa một `btn--primary`**. Nhãn nút là động từ cụ thể, không mũi tên, không "OK", "Submit": "New order", "Confirm order", "Close settlement period". Thông báo kết quả dùng lại đúng động từ đó: nút "Cancel order" thì thông báo là "Order cancelled".

| Class | Khi dùng |
| --- | --- |
| `btn btn--primary` | Hành động chính duy nhất (nền sapphire, bóng xanh nhẹ) |
| `btn btn--secondary` | Hành động phụ, nút "Back" cuối form (nền trắng, viền `--border-strong`) |
| `btn btn--ghost` | Hành động trong dòng bảng: "View", "Edit" |
| `btn btn--danger` | Hành động không hoàn tác: xóa, hủy, luôn qua modal xác nhận |
| `btn btn--icon` | Nút chỉ có icon, **bắt buộc** có `aria-label` |
| `btn--sm` / `btn--lg` / `btn--block` | Cao 32px / 52px / rộng hết khối (mặc định 42px) |

Trạng thái: hover, active, `:focus-visible` (vòng focus sapphire), `disabled` và `.is-loading` (mờ 45%, khóa bấm). Khi submit form POST, thêm `.is-loading` để chống bấm đúp.

Vị trí: trong `page-header`, nhóm nút (`.btn-group`) căn phải, nút chính ở ngoài cùng bên phải. Cuối form: nút chính bên trái, nút phụ ngay sau nó (`.form-actions`).

### 5.2 Form

```html
<div class="field">
  <label class="field__label" for="receiver-phone">Recipient phone<span class="field__required" aria-hidden="true">*</span></label>
  <input class="input" th:classappend="${#fields.hasErrors('receiverPhone')} ? 'is-invalid'"
         id="receiver-phone" th:field="*{receiverPhone}" required aria-describedby="receiver-phone-error">
  <p class="field__error" id="receiver-phone-error" th:errors="*{receiverPhone}"></p>
</div>
```

- Ô nhập cao 44px, focus có viền sapphire và vòng `--accent-soft`.
- Nhãn nằm **trên** ô nhập. Trường bắt buộc có `*` màu `--danger` và thuộc tính `required`.
- Form dài chia `.form-section`, mỗi phần có `h2` ("Recipient", "Goods", "Service"); trường đặt trong `.form-grid`.
- Luồng **Post/Redirect/Get**: thành công thì `redirect:` kèm flash message; lỗi `@Valid` thì trả lại form, lỗi hiện dưới từng ô, thêm một `alert--danger` tổng ở đầu form.
- Luôn dùng `th:action` để Thymeleaf tự chèn token CSRF.
- Số tiền nhập bằng `inputmode="numeric"`, server nhận `BigDecimal`.

### 5.3 Thẻ, bảng, chỉ số

- Khối nội dung đặt trong `.card` (nền trắng, viền mảnh, `--shadow-card`). Thẻ có tiêu đề dùng `.card__header` + `.card__body`.
- Bảng: `.card > .table-wrap > table.table`. Header bảng nền `--surface-subtle`, chữ nhỏ, không in hoa. Không kẻ dọc, không tô xen kẽ dòng.
- Cột tiền, số lượng, trọng lượng dùng `.num`. Mã vận đơn dùng `.code`. Dòng tổng nằm trong `tfoot` (tự in đậm, có kẻ trên 2px).
- Cột hành động cuối cùng tối đa hai `btn--ghost btn--sm`; nhiều hơn thì gom vào menu thả `.dropdown`.
- Không có dữ liệu thì dùng `.empty-state`: một icon, một câu giải thích và một nút hành động ("No orders in this period." kèm nút "New order").
- Hàng chỉ số dùng `.stat` (`.stat__label` chữ nhỏ, `.stat__value` số serif lớn), không icon, không gradient.

### 5.4 Badge trạng thái đơn

Luôn dùng fragment, không tự viết class badge. Nhãn lấy từ enum (`OrderStatus.getLabel()`), không viết lại trong template:

```html
<span th:replace="~{fragments/status-badge :: status(${order.statusCode}, ${order.statusLabel})}"></span>
```

| Enum `OrderStatus` | Nhãn (`getLabel()`) | Nhóm màu |
| --- | --- | --- |
| `PENDING` | Pending | Trung tính (`--neutral-soft`) |
| `CONFIRMED` | Confirmed | Sapphire nhạt (`--accent-soft`) |
| `PICKED_UP`, `IN_TRANSIT`, `OUT_FOR_DELIVERY` | Picked up, In transit, Out for delivery | Brass nhạt: hàng đang di chuyển |
| `DELIVERY_FAILED` | Delivery failed | Cảnh báo |
| `RETURNING` | Returning | Nguy hiểm |
| `DELIVERED` | Delivered | Thành công, có viền (kết thúc) |
| `RETURNED`, `REJECTED` | Returned, Rejected | Nguy hiểm, có viền (kết thúc) |
| `CANCELLED` | Cancelled | Mờ, có viền (kết thúc) |

Các trạng thái kết thúc có viền để phân biệt với trạng thái còn chạy. Dùng tên enum đúng như bảng thì CSS tự khớp. Thêm trạng thái mới vào enum thì thêm class `badge--ten-trang-thai` tương ứng trong `components.css`.

### 5.5 Thông báo

`alert` + một trong `alert--success`, `alert--warning`, `alert--danger` (mặc định là thông tin, nền `--accent-soft`). Alert có nền nhạt và viền mảnh cùng tông, **không** dùng viền dày một bên. Nội dung nói **chuyện gì xảy ra và cách sửa**, không xin lỗi chung chung:

- Đúng: "Total weight 1,240 kg exceeds the vehicle capacity of 1,000 kg. Remove some orders or choose a larger vehicle."
- Sai: "Something went wrong, please try again."

Vùng thông báo xuất hiện sau thao tác dùng `role="status"` (thành công) hoặc `role="alert"` (lỗi).

### 5.6 Modal xác nhận

Bắt buộc cho thao tác không hoàn tác hoặc khóa dữ liệu: hủy đơn (có ô lý do), từ chối đơn (có ô lý do), chốt kỳ đối soát, chốt kỳ lương, phát hành bảng giá, tái phân công (có ô lý do), khóa tài khoản (có ô lý do). Nội dung nói rõ hậu quả ("After closing, this period can no longer be edited."). Nút xác nhận mang đúng tên hành động, nút còn lại là "Keep as is". Modal giữ focus bên trong, đóng bằng `Esc`, trả focus về nút đã mở nó. Modal dùng `--radius-card` và `--shadow-pop`.

### 5.7 Biểu đồ (dashboard)

- Màu biểu đồ Chart.js theo thứ tự: `--accent`, `--ink-900`, `--brass`, `--success`, `--danger`. Tối đa 5 màu, không dùng biểu đồ tròn, trục và lưới màu `--hairline`, trục luôn có đơn vị.
- Nút "Export to Excel" là `btn--secondary` ở `page-header`.

---

## 6. Trang công khai

Mọi trang công khai dùng `layout/public :: page(title, description, content)` và tự đặt `<header th:replace="~{layout/public :: siteHeader}">` ở đầu nội dung. Không thêm class `on-dark` (giao diện mới không có khối nền tối).

### 6.1 Thẻ hành lý (`.tag-hang` > `.tag`)

```html
<div class="tag-hang">
  <form class="tag" th:action="@{/tracking}" method="get" role="search" aria-labelledby="waybill-title">
    <div class="tag__top"><strong>KARGO</strong><span id="waybill-title">Track a shipment</span></div>
    <label class="tag__label" for="tracking-code">Waybill number</label>
    <input class="tag__input" id="tracking-code" name="code" type="text" required>
    <button class="btn btn--primary btn--lg btn--block" type="submit">Track parcel</button>
    <div class="tag__fields">
      <div><b>No account needed</b>Recipients track directly</div>
      <div><b>Private details hidden</b>Phone number, full address</div>
    </div>
  </form>
</div>
```

- `.tag-hang` vẽ dây treo và bóng; `.tag` vẽ thân thẻ (góc vát, khoen đồng). Bên trong `.tag` có thể là `form`, `aside` hoặc `div`.
- Hiệu ứng đung đưa chỉ chạy ở landing. Trang đăng nhập (`.auth`) và trang lỗi (`.error-page`) đã tắt sẵn.
- Không đặt bóng (`box-shadow`) lên `.tag`: thẻ bị cắt góc bằng `clip-path` nên bóng nằm trên `.tag-hang` (dạng `filter: drop-shadow`).

### 6.2 Landing `/` (`templates/index.html`)

Spring Boot tự phục vụ `templates/index.html` làm trang chào, **không** tạo thêm `@GetMapping("/")`. Các khối xen kẽ nền mist và trắng, không hai khối liền nhau cùng bố cục:

1. Header trắng mờ: logo, neo tới `#journey`, `#business`, `#receivers`, `#contact`, nút "Sign in".
2. Hero (mist): tiêu đề serif lớn bên trái (`.display`), đoạn dẫn, ba ý ngắn có icon brass; bên phải là **thẻ hành lý** chứa form tra cứu (`GET /tracking?code=`).
3. Hành trình năm chặng (trắng): một đường kẻ mảnh, số thứ tự chặng màu brass, chấm chặng cuối màu brass.
4. Dành cho doanh nghiệp (mist): tiêu đề dính khi cuộn bên trái, danh sách hai cột bên phải.
5. Dành cho người nhận (trắng): vé tra cứu minh họa (nhãn "Sample") và danh sách lợi ích.
6. Liên hệ (mist): tiêu đề cỡ display, danh sách liên hệ. Các ô `[...]` màu cảnh báo là **chỗ trống cần điền thông tin thật**, không bịa số liệu.

Giọng văn: câu ngắn, động từ rõ, nói sự thật về quy trình (quét mã mỗi chặng, giao tối đa ba lần, đối soát theo kỳ). Không dùng số liệu, logo khách hàng hay lời chứng thực không có thật. Tránh các từ sáo như "seamless", "elevate", "unlock", "all-in-one".

### 6.3 Tra cứu `/tracking` (`templates/tracking/result.html`)

`tracking/controller/TrackingController` đặt các model attribute ghi ở đầu file template (`code`, `tracking`). Không cần đăng nhập. Trang có ba trạng thái:

| Trạng thái | Điều kiện | Hiển thị |
| --- | --- | --- |
| Có kết quả | `tracking != null` | Vé `.ticket`: mã vận đơn, badge, From/To, số điện thoại đã che, timeline mới nhất trước |
| Không thấy | `tracking == null`, `code` không rỗng | `alert--danger` "No shipment found for ... Check the number printed right below the QR code on the parcel label." |
| Quá giới hạn | `rateLimited == true` | `alert--warning` "Too many lookups. Please try again in a few minutes." (chưa làm phần giới hạn theo IP) |

Bảo mật hiển thị: số điện thoại dạng `09•• ••• 421`, địa chỉ chỉ tới tỉnh và xã/phường (xử lý trong `TrackingService`, không làm ở template).

### 6.4 Đăng nhập và trang lỗi

- **Đăng nhập** (`templates/auth/login.html`): `<main class="auth">`, một thẻ hành lý rộng tối đa 440px ở giữa, `h1` serif, một câu gợi ý, hai trường (`name="username"` là email, `name="password"`), một nút `btn--primary btn--lg btn--block` "Sign in". Sai thông tin hiện `alert--danger` "Incorrect email or password.", đăng xuất xong hiện `alert` "You have been signed out.".
- **Trang lỗi**: `templates/error/404.html` cho 404; `templates/error.html` cho mọi mã còn lại (Spring Boot chỉ tìm đúng tên này, không đặt trong thư mục `error/`). Bố cục `.error-page__grid`: bên trái tiêu đề serif (`.error-page__title`), một câu giải thích (`.error-page__lead`), một nút quay lại; bên phải là thẻ hành lý `.tag.error-slip` có mã lỗi lớn (`.error-slip__code`), Status, Path và dấu đóng (`.error-slip__stamp`: "Address unknown", "Restricted", "On hold", "Returned").
- Trang lỗi chỉ dùng `status`, `error`, `path` từ Spring Boot. **Không** in `${message}` hay `${trace}` vì có thể lộ chi tiết bên trong server.

---

## 7. Quy ước Thymeleaf

- Không đưa entity ra view, luôn dùng DTO (`OrderView`, `TrackingView`).
- **Chữ trên giao diện viết bằng tiếng Anh** trực tiếp trong template, mỗi trang khai báo `lang="en"`. Dữ liệu tiếng Việt từ DB (tên tỉnh, phường, người nhận) giữ nguyên. Comment trong code có thể viết tiếng Việt.
- Nhãn trạng thái lấy từ DTO hoặc enum, không lặp lại trong nhiều template.
- Tiền: `${#numbers.formatDecimal(amount, 0, 'COMMA', 0, 'POINT')} + ' ₫'` cho ra `12,450,000 ₫`. Thời gian: `${#temporals.format(time, 'HH:mm dd/MM/yyyy')}`.
- URL luôn qua `@{...}`, không nối chuỗi.
- Icon: `<svg class="icon" aria-hidden="true"><use href="#i-box"/></svg>`. Danh sách icon xem `fragments/icons.html`; thêm icon mới vào đó, nét 1.75px, khung 24px.
- JavaScript nằm trong `static/js`, nạp bằng `defer`. Không viết JS inline có `[[` trong template (Thymeleaf hiểu là biểu thức). Dữ liệu từ server truyền qua `data-*`.
- Thêm template vào `templates/` khi app đang chạy bằng `spring-boot:run` thì phải khởi động lại app (hoặc build lại) để file được copy sang `target/classes`.

---

## 8. Truy cập (bắt buộc mọi màn hình)

- Dùng đúng phần tử: `header`, `nav`, `main`, `table` cho dữ liệu bảng, `button` cho hành động, `a` cho điều hướng.
- Mỗi trang có link "Skip to main content" (đã có trong layout) và một `h1`.
- Mọi input có `label` (`for` khớp `id`); lỗi gắn bằng `aria-describedby`.
- Mọi phần tử tương tác có focus nhìn thấy được (`--focus-ring` đã đặt sẵn trong `base.css`); thứ tự Tab theo thứ tự đọc.
- Hỗ trợ từ 360px chiều rộng; chữ không nhỏ hơn 12px.
- Không dùng `--ink-300` hay `--brass` làm màu chữ (không đủ tương phản).

---

## 9. Kiểm tra trước khi mở pull request

- [ ] Tối đa một `btn--primary` trên màn hình.
- [ ] Không có mã hex ngoài `tokens.css`, không có `style=""` inline.
- [ ] Brass chỉ dùng điểm xuyết; không dùng biến cũ `--paper*`, `--on-dark*`.
- [ ] Trang dùng `layout/base :: page` với khóa `active` đúng; URL nằm đúng nhóm quyền trong `SecurityConfig`.
- [ ] Badge trạng thái dùng `fragments/status-badge`, nhãn lấy từ enum.
- [ ] Bảng có trạng thái rỗng, phân trang, tìm kiếm; cột tiền dùng `.num`.
- [ ] Form có lỗi từng trường và đi theo PRG.
- [ ] Chữ giao diện bằng tiếng Anh, không in hoa nhãn.
- [ ] Thao tác được hoàn toàn bằng bàn phím.
- [ ] Đã xem ở 360px, 768px và 1280px.

Phần dùng chung (`static/css/*`, `static/js/app.js`, `templates/layout/*`, `templates/fragments/*`) chỉ thay đổi qua pull request có người review.
