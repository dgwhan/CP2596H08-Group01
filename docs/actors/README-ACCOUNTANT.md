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

## 2. ACC-3: Quản lý công nợ phải thu 
- **Phạm vi:** Chỉ áp dụng cho **đơn không có COD** của Sender trả sau đã `DELIVERED` hoặc `RETURNED` và chưa vào hóa đơn nào. (Đơn có COD trừ phí trực tiếp ở ACC-4).
- **Phát hành hóa đơn (`invoice`):** Gom đơn theo chu kỳ hợp đồng → xem trước → phát hành (`ISSUED`). Hạn thanh toán = `ngày hóa đơn + payment_term_days`.
- **Ghi nhận thanh toán (`payment`):** Nhập số tiền, ngày, chứng từ; phân bổ vào hóa đơn cũ nhất hoặc hóa đơn chỉ định (`PARTIALLY_PAID` / `PAID`).
- **Chứng từ Sender gửi (`payment_proof`):** Đối chiếu sao kê ở `/receivables/payment-proofs`. Xác nhận thì ghi nhận thanh toán đúng hóa đơn đó; từ chối phải có lý do. Đã tự nhập khoản này bằng tay thì từ chối chứng từ để không ghi hai lần.
- **Điều chỉnh công nợ (`adjustment_note`):** Hóa đơn đã phát hành không sửa; sai sót hoặc bồi thường (từ ADM-4) tạo phiếu điều chỉnh tăng/giảm có lý do.
- **Đóng scope:** "Sắp đến hạn" và "Quá hạn" lọc trực tiếp theo `due_date < current_date`, không dùng background job.

## 3. ACC-4: Thu hộ COD và đối soát Sender 
- **Giai đoạn A — Nhận nộp COD từ Driver/Shipper:**
  - Chọn nhân sự → liệt kê các `cod_collection` chưa nộp (`COLLECTED`).
  - Nhập số tiền thực nhận, lập `cod_remittance` → đơn chuyển `REMITTED`.
  - COD là khoản thu hộ; nhân sự giao hàng nộp lại cho công ty trong ngày theo quy trình vận hành. Kế toán ghi nhận số tiền đã nộp trong `cod_remittance` để đối soát; chênh lệch (nếu có) cần xác minh và xử lý riêng, không tự sinh khoản khấu trừ lương. Việc xử lý trách nhiệm (nếu có) cần quy trình và căn cứ riêng, không thuộc tự động tính payroll.
- **Giai đoạn B — Đối soát với Sender:**
  - Chọn Sender & kỳ đối soát → lấy các đơn `DELIVERED`, COD `REMITTED`, chưa đối soát và không bị cờ tạm giữ (khiếu nại sai COD).
  - Công thức: `Tiền trả Sender = Tổng COD - (Cước + Phụ phí đã lưu trên đơn) ± Điều chỉnh`.
  - Chốt kỳ (`CLOSED`) → ghi nhận chuyển khoản (`PAID`) theo `bank_account` hiệu lực của Sender. Nếu tổng kỳ âm, chuyển sang kỳ sau thành "chênh lệch kỳ trước".
- **Sender đang đọc dữ liệu ACC-4 ở `/sender/cod`, khi làm ACC-4 cần giữ:**
  - `statement_line.amount` có dấu theo hướng tiền của Sender: COD, bồi thường dương; cước, phụ phí âm. `total_fee` lưu số dương.
  - Mỗi đơn trong bảng kê có một dòng `line_type = COD`; trang Sender dựa vào dòng này để biết đơn đã vào kỳ.
  - Bảng kê `DRAFT` là nội bộ. Từ `SENT` trở đi Sender mới thấy.
  - `reconciliation_statement.contract_id` đang `NOT NULL`, nên chưa đối soát được cho khách không có hợp đồng.
- **Nối với khiếu nại (SND-4), khi làm ACC-4:**
  - Bỏ qua đơn có `shipment_order.hold_from_recon = true`. Cờ do `ComplaintService` tự bật và gỡ.
  - Bồi thường chưa hạch toán là `compensation.status = APPROVED`. Trừ vào kỳ đối soát thì gán `statement_id` và chuyển `ISSUED`, làm giống `CompensationService.book` đang làm cho hóa đơn (ACC-3).

## 4. ACC-2: Thù lao Driver & Shipper 
- **Phạm vi nghiệp vụ:** ACC-2 quản lý bảng tính thù lao nội bộ cho Driver/Shipper theo chính sách của KARGO, dựa trên đơn/chuyến và các khoản điều chỉnh được cấu hình. Đây không phải hệ thống tính đầy đủ mọi nghĩa vụ tiền lương theo hợp đồng lao động, thuế TNCN, bảo hiểm, lương làm thêm/ban đêm hay kiểm tra mức lương tối thiểu; các nội dung đó nằm ngoài scope hiện tại.
- Cấu hình chính sách thù lao (`pay_policy`) theo nhóm nhân sự (`DRIVER` / `SHIPPER`), với ngày hiệu lực bắt đầu và kết thúc. Ngày hiệu lực được tính bao gồm cả hai đầu mút; hai chính sách cùng nhóm không được chồng lấn.
- Khi tạo policy mới cùng nhóm và khoảng ngày mới chạm vào policy vô thời hạn, hệ thống phải hỏi xác nhận. Nếu đồng ý, policy cũ kết thúc vào ngày liền trước ngày bắt đầu policy mới và policy mới được tạo trong cùng giao dịch; nếu hủy, dữ liệu không đổi. Không cho sửa hoặc xóa policy sau ngày bắt đầu hiệu lực; từ ngày đó trở đi thay đổi điều khoản cần tạo policy kế tiếp. Không tự rút ngắn policy cũ nếu làm ảnh hưởng kỳ lương đã tính.
- **Kỳ ghi nhận cố định theo tháng dương lịch:** từ ngày đầu đến hết ngày cuối tháng; không mở kỳ tuần hoặc tự chọn khoảng ngày. Sau khi tháng kết thúc, kế toán tổng hợp và chốt kỳ; ngày trả lương theo lịch của KARGO là ngày 10 tháng kế tiếp. Đây là ngày trả định kỳ của nghiệp vụ, tách biệt với ngày chốt dữ liệu. Lịch này phù hợp với nguyên tắc trả lương tháng theo một thời điểm có tính chu kỳ đã thỏa thuận (Bộ luật Lao động 2019, Điều 97); hệ thống không xử lý ngoại lệ chậm trả.
- Mở kỳ lương (`DRAFT` → `CLOSED` → `PAID`) theo nhóm nhân sự và khoảng ngày của chu kỳ. Hệ thống tự lập roster gồm nhân sự đủ điều kiện có thời gian làm việc giao với kỳ; kế toán được phép loại trừ hoặc thêm nhân sự ngoại lệ kèm lý do. Khi mở kỳ, roster và chính sách được chụp thành dữ liệu kỳ để việc sửa hồ sơ/chính sách sau đó không làm thay đổi kỳ đã mở; kỳ đã chốt không sửa trực tiếp, sai sót được xử lý bằng điều chỉnh.
- Một kỳ có thể đi qua nhiều phiên bản chính sách. Mỗi đơn, chuyến hoặc khoản phát sinh được tính theo chính sách có hiệu lực vào ngày phát sinh, không yêu cầu một chính sách duy nhất bao phủ toàn kỳ. Ví dụ chính sách cũ kết thúc ngày 11/12 và chính sách mới bắt đầu ngày 12/12: hoạt động đến hết 11/12 theo chính sách cũ, từ 12/12 theo chính sách mới.
- Nhân sự mới được đưa vào roster nếu ngày bắt đầu làm việc nằm trước hoặc trong kỳ; chỉ tính hoạt động đủ điều kiện từ ngày bắt đầu làm việc. Cần lưu ngày bắt đầu làm việc trên hồ sơ nhân sự để áp dụng quy tắc này. Nếu bổ sung lương cố định, phải định nghĩa riêng công thức prorate cho kỳ đầu/kỳ cuối; hiện chính sách chỉ mô tả đơn giá theo đơn/chuyến và các khoản thưởng, phụ cấp, phạt.
- Phiếu chi tiết kỳ cần trình bày rõ từng khoản được hệ thống tính (đơn, chuyến, thưởng, phụ cấp và các khoản điều chỉnh theo chính sách) để nhân sự/kế toán đối chiếu. COD và chênh lệch nộp COD được theo dõi trong quy trình thu hộ/đối soát riêng, không được tự động khấu trừ vào payroll. Mọi khoản khấu trừ lương khác cần quy trình và căn cứ riêng, ngoài phạm vi tự động của ACC-2.
- Dữ liệu roster, chính sách áp dụng và các khoản tính được phải truy vết theo từng nhân sự và kỳ. ACC-2 hiện không tính lương tối thiểu vùng, lương làm thêm/ban đêm, thuế, bảo hiểm hoặc công thức prorate lương cố định; không tự suy ra các khoản này từ đơn giá thù lao.

## 5. ACC-D: Dashboard Tài chính
- Chỉ đọc dữ liệu: Doanh thu theo tháng/dịch vụ, công nợ phải thu & quá hạn, COD chờ nộp/chờ đối soát, tổng chi phí thù lao & bồi thường, xuất Excel.

