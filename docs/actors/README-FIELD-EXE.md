# Quy trình nghiệp vụ Actor: FIELD / EXECUTION (Driver, Shipper & Tra cứu công khai)

**Vai trò hệ thống:** `DRIVER`, `SHIPPER` (và nhân viên bưu cục qua `DISPATCHER`, cùng trang công khai không cần đăng nhập cho `Người nhận`).
**Quy tắc cốt lõi:** Mọi bước chuyển trạng thái đơn hàng phải tuân thủ đúng vòng đời 12 trạng thái (`OrderStatus.canMoveTo`); cấm nhảy bước hoặc đổi trạng thái khi đơn đã ở `DELIVERED`, `RETURNED`, `CANCELLED`, `REJECTED`. Mỗi thao tác đều ghi lịch sử `order_status_history` / `scan_event`.

---

## 1. EXE-1: Lấy hàng tại Sender
- Driver/Shipper xem danh sách chuyến Lấy hàng (`PICKUP`) được phân công ở DSP-3 theo thứ tự điểm dừng.
- Tại điểm lấy: quét mã vận đơn (hoặc nhập tay) và đếm số kiện, cả hai phải khớp với đơn → đơn chuyển từ `CONFIRMED` sang **`PICKED_UP`** (từ đây Sender không tự hủy được).
- Nếu Sender vắng/không có hàng: ghi nhận thất bại lấy hàng + lý do (`scan_event` `PICKUP`/`FAILED`). Lần 1 & 2 đơn quay lại danh sách cần lấy; **lần 3 đơn chuyển `CANCELLED`**. Mỗi lần thất bại tạo một sự cố `PICKUP_FAILED` cho DSP-4.
- **Trễ lấy:** qua khung giờ hẹn mà đơn vẫn `CONFIRMED` thì hiện nhãn "Late pickup" (suy ra lúc xem, không lưu cờ); lấy trễ thì ghi chú vào hành trình.

## 2. EXE-2: Quét nhập và xuất bưu cục
- Nhân viên bưu cục chọn chế độ **Nhập (`HUB_IN`)** hoặc **Xuất (`HUB_OUT`)** và quét QR / nhập tay mã vận đơn.
- **Nhập:** Ghi `scan_event`, đơn `PICKED_UP` chuyển sang **`IN_TRANSIT`**. Kiện đang ở bưu cục khi lần quét cuối là `HUB_IN`.
- **Xuất:** Ghi `scan_event` rời bưu cục. Dùng khi chuyển sang bưu cục khác; chuyến giao tự ghi xuất lúc bắt đầu.
- Chặn quét sai: mã không tồn tại, đơn đã hủy, quét nhập trùng hoặc quét xuất khi chưa nhập. Mỗi lần quét sai tạo một sự cố `WRONG_SCAN` cho DSP-4.

## 3. EXE-3: Giao hàng thành công và thu COD
- Driver/Shipper bắt đầu giao → đơn chuyển **`OUT_FOR_DELIVERY`**.
- Tại điểm giao chọn **Giao thành công**: bắt buộc có bằng chứng (`delivery_proof`: ảnh, kèm tọa độ nếu máy định vị được; OTP chưa làm vì chưa có dịch vụ SMS).
- Nếu đơn có COD: xác nhận số tiền thu thực tế → hệ thống tự sinh bản ghi **`cod_collection`** (trạng thái `PENDING` — chờ nộp về Accountant ở ACC-4 Giai đoạn A).
- Cập nhật `delivered_by` trên đơn (đầu vào tính lương ACC-2) và chuyển đơn sang **`DELIVERED`**.

## 4. EXE-4: Giao thất bại, Giao lại và Hoàn hàng
- Tại điểm giao chọn **Giao thất bại** kèm lý do (`CUSTOMER_UNAVAILABLE`, `CUSTOMER_UNREACHABLE`, `WRONG_ADDRESS`, `CUSTOMER_REFUSED`, `DAMAGED`, `OTHER`), có thể kèm ảnh (`delivery_proof`), và tăng `delivery_attempt`.
- **Lần 1 & 2:** Đơn chuyển sang **`DELIVERY_FAILED`**; quét nhập lại bưu cục để Dispatcher xếp vào chuyến giao mới (DSP-3). Trong lúc chờ, Sender có thể nhắn giao lại, xin đổi người nhận hoặc hoàn sớm (SND-3).
- **Lần 3:** Đơn chuyển **`RETURNING`** (hoàn về địa chỉ lấy hàng) và tạo sự cố `DELIVERY_FAILED` cho DSP-4; khi hoàn tất trả hàng cho Sender → chuyển **`RETURNED`** (không phát sinh COD).

## 5. EXE-5: Tra cứu công khai & Thông báo
- **Trang công khai `/tracking?code=...`:** Không cần đăng nhập; hiển thị trạng thái & timeline hành trình, **che bớt thông tin nhạy cảm** (SĐT, địa chỉ chi tiết).
- **Đóng scope:** Giữ tra cứu công khai + lịch sử trạng thái đầy đủ; phần gửi email tự động cho người nhận nếu chưa cấu hình SMTP sẽ ghi log/thông báo nội bộ khi demo.

