# Quy trình nghiệp vụ Actor: DISPATCHER (Điều phối bưu cục)

**Vai trò hệ thống:** `DISPATCHER`
**Quy tắc cốt lõi:** Mỗi tài khoản Dispatcher gắn với một **`hub_id`**. Mọi danh sách nhân sự, phương tiện, đơn hàng, chuyến và sự cố tự động lọc theo bưu cục của Dispatcher (không mượn người/xe giữa các bưu cục).

---

## 1. DSP-1: Quản lý hồ sơ Driver, Shipper và Phương tiện
- **Nhân sự (`staff_profile`):** Tạo/sửa hồ sơ `DRIVER` (mã NV, họ tên, SĐT, số/hạng/hạn bằng lái) và `SHIPPER` (mã NV, họ tên, SĐT, khu vực xã/phường, `daily_capacity`, loại xe). Tự gán `hub_id` của Dispatcher.
- **Phương tiện (`vehicle`):** Biển số (unique), loại xe, tải trọng (`payload_kg > 0`), thể tích, hạng bằng lái yêu cầu, hạn đăng kiểm, hạn bảo hiểm.
- **Cảnh báo & Điều kiện khai thác:**
  - Bộ lọc sắp hết hạn (mặc định 30 ngày) và đã hết hạn (tô vàng/đỏ).
  - Hàm kiểm tra dùng chung: Nhân sự `ACTIVE` (+ bằng lái còn hạn nếu là Driver); Xe `AVAILABLE` + đăng kiểm & bảo hiểm còn hạn.
  - Không xóa nhân sự/xe đã có chuyến; chỉ chuyển trạng thái `INACTIVE` / `MAINTENANCE` / `RETIRED` kèm lý do và ghi lịch sử `resource_status_history`.

## 2. DSP-3: Điều phối vận chuyển — Gom chuyến & Phân công 
- **Danh sách đơn cần điều phối tại bưu cục:**
  - **Tab Cần lấy:** Đơn `CONFIRMED`, chưa vào chuyến, địa chỉ lấy thuộc `hub_id`.
  - **Tab Cần giao:** Đơn đã quét nhập tại bưu cục: `IN_TRANSIT` / `DELIVERY_FAILED` có địa chỉ giao thuộc `hub_id`, hoặc `RETURNING` có địa chỉ lấy thuộc `hub_id`; chưa vào chuyến.
- **Yêu cầu của Sender (`/dispatch/order-requests`):** Duyệt hoặc từ chối (bắt buộc lý do) việc đổi người nhận, COD và hoàn sớm với đơn KARGO đang giữ. Đơn có yêu cầu chờ duyệt không hiện ở tab Cần giao. Lời nhắn giao lại hiện ngay dưới mã vận đơn khi xếp chuyến.
- **Tạo chuyến (`trip`):** Chọn các đơn, loại chuyến (`PICKUP` / `DELIVERY`; `LINEHAUL` chưa làm, tạm dùng quét xuất và nhập), ngày & ca. Tự sắp xếp điểm dừng theo khung giờ lấy & xã/phường (không gọi Google Maps API).
- **Phân công:** Chọn 1 nhân sự chính (`DRIVER` hoặc `SHIPPER`), 1 nhân sự phụ (tùy chọn), 1 phương tiện.
  - Kiểm tra điều kiện khai thác (DSP-1).
  - Tổng trọng lượng đơn `<= payload_kg` của xe.
  - Không trùng chuyến cùng người hoặc cùng xe trong cùng ngày/ca.
  - Tổng đơn trong ngày của Shipper `<= daily_capacity`.
- **Theo dõi & Kết thúc chuyến:** Cập nhật kết quả từng điểm dừng; chuyển đơn `DELIVERY_FAILED` sang giao lại hoặc hoàn hàng; cho phép điều chỉnh chuyến khi chưa chạy (có lý do).

## 3. DSP-2: Quản lý lịch làm việc theo tuần (Tuần 3-4)
- Xếp lịch tuần theo `(bưu cục, ngày, ca)` trên bảng lưới; hỗ trợ sao chép lịch tuần trước.
- Ghi nhận nghỉ phép trực tiếp (cảnh báo nếu trùng ca đã công bố).
- Công bố lịch (`DRAFT` → `PUBLISHED`) làm căn cứ lọc nhân sự cho DSP-3. Sửa sau công bố bắt buộc có lý do.

## 4. DSP-4: Giám sát và xử lý sự cố (Tuần 3-4)
- Cảnh báo suy ra từ query: đơn quá hạn giao dự kiến, đơn thất bại lần 3, chuyến quá ca chưa hoàn thành.
- Tạo sự cố (`incident`) gắn với đơn hoặc chuyến (`OPEN` → `IN_PROGRESS` → `CLOSED`), ghi nguyên nhân gốc và đánh dấu lỗi khách quan/chủ quan (hiển thị tham khảo cho ACC-2 và ADM-4).

## 5. DSP-D: Dashboard Điều phối (Tuần 3-4)
- Chỉ đọc dữ liệu của bưu cục: số chuyến ngày/tuần/tháng, số đơn chưa phân công, hiệu suất xe & nhân sự, tỷ lệ sự cố, xuất Excel.

