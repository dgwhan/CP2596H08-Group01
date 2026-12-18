# Quy trình nghiệp vụ Actor: ACCOUNTANT (Kế toán)

**Vai trò hệ thống:** `ACCOUNTANT`
**Mục tiêu:** Quản lý bảng giá, thù lao, công nợ phải thu (AR), thu hộ COD & đối soát Sender.

---

## 1. ACC-1: Quản lý bảng giá và phụ phí 
- **Tạo bảng giá nháp (`DRAFT`):** Mã bảng giá, tên, ngày hiệu lực (`effective_from`, `effective_to`), hệ số quy đổi thể tích (mặc định `6000`).
- **Nhập đơn giá (`price_rate`):** Theo `(vùng đi, vùng đến, loại dịch vụ STANDARD/EXPRESS, bậc cân từ-đến, giá cơ bản, giá vượt cân/kg)`. Hỗ trợ nhập tay và import file Excel/CSV (báo lỗi theo từng dòng).
- **Khai báo phụ phí (`surcharge`):** Tên, cách tính (`FIXED` / `PERCENT`), điều kiện (`ALWAYS`, `COD`, `FRAGILE`, `REMOTE_AREA`).
  - `PERCENT` gắn `COD` → tính trên giá trị COD.
  - `PERCENT` không gắn `COD` → tính trên tổng cước vận chuyển (cước cơ bản + vượt cân).
- **Kiểm tra & Phát hành (`DRAFT` → `ACTIVE` → `EXPIRED`):**
  - Chặn bậc cân chồng lấn (`[from, to)`), giá phải `> 0`.
  - Bảng giá đã phát hành **không sửa trực tiếp**, muốn sửa phải **Duplicate** thành bản `DRAFT` mới.
- **Công thức tính phí dùng chung cho SND-2 / SND-3:**
  - `trọng_lượng_tính_phí = max(thực_tế, dài × rộng × cao / hệ_số)`.
  - `tổng_phí = cước_bậc_cân + phụ_phí - chiết_khấu_hợp_đồng`.

## 2. ACC-3: Quản lý công nợ phải thu — AR (Demo 80% - Tuần 1-2)
- **Phạm vi:** Chỉ áp dụng cho **đơn không có COD** của Sender trả sau đã `DELIVERED` hoặc `RETURNED` và chưa vào hóa đơn nào. (Đơn có COD trừ phí trực tiếp ở ACC-4).
- **Phát hành hóa đơn (`invoice`):** Gom đơn theo chu kỳ hợp đồng → xem trước → phát hành (`ISSUED`). Hạn thanh toán = `ngày hóa đơn + payment_term_days`.
- **Ghi nhận thanh toán (`payment`):** Nhập số tiền, ngày, chứng từ; phân bổ vào hóa đơn cũ nhất hoặc hóa đơn chỉ định (`PARTIALLY_PAID` / `PAID`).
- **Điều chỉnh công nợ (`adjustment_note`):** Hóa đơn đã phát hành không sửa; sai sót hoặc bồi thường (từ ADM-4) tạo phiếu điều chỉnh tăng/giảm có lý do.
- **Đóng scope:** "Sắp đến hạn" và "Quá hạn" lọc trực tiếp theo `due_date < current_date`, không dùng background job.

## 3. ACC-4: Thu hộ COD và đối soát Sender 
- **Giai đoạn A — Nhận nộp COD từ Driver/Shipper:**
  - Chọn nhân sự → liệt kê các `cod_collection` chưa nộp (`COLLECTED`).
  - Nhập số tiền thực nhận, lập `cod_remittance` → đơn chuyển `REMITTED`.
  - Nếu thiếu tiền so với tổng phải nộp → tự sinh `staff_cod_debt` để trừ lương ở ACC-2.
- **Giai đoạn B — Đối soát với Sender:**
  - Chọn Sender & kỳ đối soát → lấy các đơn `DELIVERED`, COD `REMITTED`, chưa đối soát và không bị cờ tạm giữ (khiếu nại sai COD).
  - Công thức: `Tiền trả Sender = Tổng COD - (Cước + Phụ phí đã lưu trên đơn) ± Điều chỉnh`.
  - Chốt kỳ (`CLOSED`) → ghi nhận chuyển khoản (`PAID`) theo `bank_account` hiệu lực của Sender. Nếu tổng kỳ âm, chuyển sang kỳ sau thành "chênh lệch kỳ trước".

## 4. ACC-2: Thù lao Driver & Shipper 
- Cấu hình chính sách thù lao (`pay_policy`) theo `DRIVER` / `SHIPPER`.
- Mở kỳ lương tháng (`DRAFT` → `CLOSED` → `PAID`): tổng hợp tiền đơn giao thành công, tiền chuyến, phụ cấp vùng xa, xăng xe, thưởng mốc, phạt lỗi nhân sự / trễ giờ, và khấu trừ `staff_cod_debt`.

## 5. ACC-D: Dashboard Tài chính
- Chỉ đọc dữ liệu: Doanh thu theo tháng/dịch vụ, công nợ phải thu & quá hạn, COD chờ nộp/chờ đối soát, tổng chi phí thù lao & bồi thường, xuất Excel.

