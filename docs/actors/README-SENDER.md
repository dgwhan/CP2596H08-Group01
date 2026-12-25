# Quy trình nghiệp vụ Actor: SENDER (Khách hàng doanh nghiệp)

**Vai trò hệ thống:** `SENDER`
**Phạm vi đã chốt:** Chỉ phục vụ khách hàng doanh nghiệp (`BUSINESS`) do Admin tạo qua hợp đồng (ADM-2). Đóng luồng tự đăng ký cá nhân và xác thực email tự do.

---

## 1. SND-1: Hồ sơ tài khoản & Địa chỉ lấy hàng
- **Đăng nhập lần đầu:** Dùng tài khoản & mật khẩu tạm do Admin cấp → bắt buộc đổi mật khẩu.
- **Tự cập nhật (có hiệu lực ngay + ghi `audit_log`):**
  - Người liên hệ, số điện thoại, email liên hệ.
  - Tài khoản ngân hàng nhận COD (`bank_account`): tên ngân hàng, số tài khoản, chủ tài khoản (áp dụng từ kỳ đối soát tiếp theo).
- **Địa chỉ lấy hàng (`pickup_address`):** Thêm, sửa, ngừng sử dụng, đặt mặc định. Chọn tỉnh & xã/phường 2 cấp. Cảnh báo & chặn đặt mặc định nếu xã/phường ngoài vùng phục vụ.
- **Xem chỉ đọc:** Hợp đồng, phụ lục, bảng giá & chiết khấu đang áp dụng.
- **Yêu cầu thay đổi pháp lý (`change_request`):** Đổi tên doanh nghiệp, mã số thuế, hoặc người đại diện → gửi kèm tệp đính kèm → chờ Admin duyệt (mỗi loại chỉ có 1 yêu cầu `PENDING` tại 1 thời điểm).

## 2. SND-2: Tạo đơn hàng & Theo dõi đơn
- **Tạo đơn (`shipment_order`):** Nhập tay hoặc Import Excel.
  - Người gửi & địa chỉ lấy mặc định theo hồ sơ; người nhận & địa chỉ giao chọn 2 cấp (tỉnh, xã/phường).
  - Hàng hóa: loại, số lượng, trọng lượng, kích thước (dài × rộng × cao), dịch vụ (`STANDARD` / `EXPRESS`), dễ vỡ (`FRAGILE`), tiền thu hộ `COD`, ngày & khung giờ lấy hàng.
  - **Tính phí dự kiến:** Gọi logic ACC-1 hiển thị chi tiết (cước cơ bản, vượt cân, phụ phí, chiết khấu, tổng).
- **Trạng thái:** Lưu `DRAFT` (tự sửa/xóa) hoặc Gửi đơn → chuyển thẳng **`CONFIRMED`** (tự động, bỏ bước Chờ xác nhận), sinh mã vận đơn từ sequence và chốt phí trên đơn.
- **Kiểm tra chặn khi gửi:** Hợp đồng hết hạn/tạm ngưng, chưa có bảng giá hiệu lực cho dịch vụ, xã/phường ngoài vùng phục vụ, COD vượt hạn mức hợp đồng (`cod_limit_per_order`).
- **In nhãn vận đơn:** Trang in có mã QR/mã vận đơn.

## 3. SND-3: Đổi hoặc Hủy đơn hàng
- **Điều kiện:** Chỉ thực hiện được khi đơn đang ở trạng thái **`CONFIRMED`** và **chưa nằm trong Trip** nào.
- **Thay đổi thông tin:** Cho phép sửa người nhận, địa chỉ giao, thông tin hàng hóa, COD, dịch vụ, khung giờ lấy (không đổi địa chỉ lấy & mã vận đơn). Hệ thống tính lại phí theo bảng giá lúc tạo đơn, hiển thị bảng so sánh chênh lệch và lưu lịch sử `order_change_request` / `audit_log`.
- **Hủy đơn:** Nhập lý do → chuyển sang `CANCELLED` (không tính công nợ hay đối soát).

## 4. SND-4: Khiếu nại & Bồi thường
- Tạo khiếu nại từ đơn (`LOST`, `DAMAGED`, `DELAYED`, `MISSING_ITEM`, `COD_MISMATCH`), mô tả, số tiền đề nghị, tối đa 3 tệp đính kèm.
- Đơn `DELIVERED` chỉ được khiếu nại trong `complaint_deadline_days` của hợp đồng.
- Trạng thái: `OPEN` (Mới) → `RESOLVED` (chấp nhận) hoặc `REJECTED` (từ chối), không sửa sau khi giải quyết. Đơn không có hợp đồng dùng thời hạn mặc định 7 ngày.
- Khiếu nại sai COD tự bật cờ tạm giữ đơn khỏi kỳ đối soát ACC-4 cho đến khi Admin giải quyết xong.

## 5. SND-D: Dashboard Sender
- Chỉ đọc dữ liệu của chính Sender: số đơn theo trạng thái, tổng COD chờ thanh toán & đã thanh toán, biểu đồ đơn hàng theo thời gian, xuất Excel.

