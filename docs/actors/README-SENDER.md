# Quy trình nghiệp vụ Actor: SENDER (Khách hàng cá nhân và doanh nghiệp)

**Vai trò hệ thống:** `SENDER`
**Phạm vi đã chốt:** Khách tự đăng ký tại `/register`, mặc định là khách cá nhân (`INDIVIDUAL`) dùng bảng giá công khai; có thể nâng cấp lên doanh nghiệp (`BUSINESS`) khi Admin duyệt.

---

## 1. SND-1: Hồ sơ tài khoản & Địa chỉ lấy hàng
- **Tự đăng ký:** Nhập họ tên, email, số điện thoại, mật khẩu → xác thực email bằng link có hạn 24 giờ → đăng nhập và tạo đơn được ngay.
- **Nâng cấp doanh nghiệp:** Khách cá nhân điền form nâng cấp ở `/sender/account-changes` (mở từ trang hồ sơ), kèm giấy đăng ký kinh doanh → Admin duyệt → tài khoản chuyển sang `BUSINESS`. Vẫn dùng tài khoản và mật khẩu cũ.
- **Tự cập nhật (có hiệu lực ngay + ghi `audit_log`):**
  - Người liên hệ, số điện thoại, email liên hệ.
- **Địa chỉ lấy hàng (`pickup_address`):** Thêm, sửa, ngừng sử dụng, đặt mặc định. Chọn tỉnh & xã/phường 2 cấp. Cảnh báo & chặn đặt mặc định nếu xã/phường ngoài vùng phục vụ.
- **Xem chỉ đọc:** Hợp đồng, phụ lục, bảng giá & chiết khấu đang áp dụng.
- **Tài khoản ngân hàng nhận COD (`bank_account`):** Gửi yêu cầu kèm giấy tờ ở `/sender/bank-accounts` → Accountant xác minh ở `/bank-verifications` → có hiệu lực; kỳ đối soát đang chạy vẫn trả vào tài khoản cũ.
- **Khóa giải ngân COD:** Khi còn yêu cầu pháp lý hoặc ngân hàng `PENDING`, COD của khách bị tạm giữ. ACC-4 phải gọi `ChangeRequestService.isPayoutOnHold` trước khi ghi nhận chuyển khoản.
- **Yêu cầu thay đổi pháp lý (`change_request`):** Đổi tên doanh nghiệp, mã số thuế, hoặc người đại diện → gửi kèm tệp đính kèm → chờ Admin duyệt (mỗi loại chỉ có 1 yêu cầu `PENDING` tại 1 thời điểm).

## 2. SND-2: Tạo đơn hàng & Theo dõi đơn
- **Tạo đơn (`shipment_order`):** Nhập tay hoặc Import Excel.
  - Người gửi & địa chỉ lấy mặc định theo hồ sơ; người nhận & địa chỉ giao chọn 2 cấp (tỉnh, xã/phường).
  - Hàng hóa: loại, số lượng, trọng lượng, kích thước (dài × rộng × cao), dịch vụ (`STANDARD` / `EXPRESS`), dễ vỡ (`FRAGILE`), tiền thu hộ `COD`, ngày & khung giờ lấy hàng.
  - **Tính phí dự kiến:** Gọi logic ACC-1 hiển thị chi tiết (cước cơ bản, vượt cân, phụ phí, chiết khấu, tổng).
- **Trạng thái:** Lưu `DRAFT` (tự sửa/xóa) hoặc Gửi đơn → **`PENDING`** và chốt phí trên đơn. Dispatcher xác nhận → **`CONFIRMED`**, hoặc từ chối kèm lý do → `REJECTED`. Sender còn sửa được khi đơn ở `DRAFT` hoặc `PENDING`.
- **Kiểm tra chặn khi gửi:** Hợp đồng hết hạn/tạm ngưng, chưa có bảng giá hiệu lực cho dịch vụ, xã/phường lấy hoặc giao ngoài vùng phục vụ, COD vượt hạn mức hợp đồng (`cod_limit_per_order`).
- **Nhiều đơn cho một người nhận:** Mỗi lần tạo được tối đa 10 đơn chung nơi lấy, người nhận và lịch lấy; mỗi đơn có hàng hóa, dịch vụ, COD, phí và mã vận đơn riêng. Một đơn lỗi thì không đơn nào được tạo.
- **Nơi lấy ngoài vùng phục vụ:** Báo Sender mang hàng tới trung tâm phân loại (`TRANSIT`) gần nhất, kèm địa chỉ, giờ làm việc, số điện thoại; đơn vẫn lưu nháp được.
- **Lấy hàng không thành công:** Lần 1 và 2 đơn giữ `CONFIRMED` để xếp chuyến khác; lần 3 tự chuyển `CANCELLED`. Mỗi lần đều ghi vào hành trình kèm lý do.
- **In nhãn vận đơn:** Trang in có mã QR/mã vận đơn.

## 3. SND-3: Đổi hoặc Hủy đơn hàng
- **Tự đổi hoặc hủy, có hiệu lực ngay:** Chỉ thực hiện được khi đơn đang ở trạng thái **`CONFIRMED`** và **không chờ trong Trip** nào (lấy hụt thì đổi, hủy lại được).
- **Thay đổi thông tin:** Cho phép sửa người nhận, địa chỉ giao, thông tin hàng hóa, COD, dịch vụ, khung giờ lấy (không đổi địa chỉ lấy & mã vận đơn). Hệ thống tính lại phí theo bảng giá lúc tạo đơn, hiển thị bảng so sánh chênh lệch và lưu lịch sử `order_change_request` / `audit_log`.
- **Hủy đơn:** Nhập lý do → chuyển sang `CANCELLED` (không tính công nợ hay đối soát).
- **Yêu cầu khi KARGO đang giữ hàng** (`PICKED_UP`, `IN_TRANSIT`, `DELIVERY_FAILED`, không nằm trong chuyến nào), mỗi đơn chỉ một yêu cầu chờ duyệt:
  - **Đổi người nhận, nơi giao hoặc COD:** Xem phí mới rồi gửi. Dispatcher duyệt thì thông tin và phí mới mới áp dụng.
  - **Hoàn sớm:** Dispatcher duyệt thì đơn chuyển `RETURNING`. Cước chiều đi vẫn tính, chưa có phí chặng hoàn.
  - **Giao lại** (chỉ khi `DELIVERY_FAILED`): Chọn ngày trong 7 ngày tới và lời nhắn. Không cần duyệt; Dispatcher và người giao nhìn thấy ở lần giao kế tiếp.
  - Yêu cầu đang chờ thì Sender rút lại được. Kết quả và lý do từ chối hiện ở trang chi tiết đơn.
- **Không trả lời sau khi giao thất bại:** KARGO vẫn giao lại như cũ, đủ 3 lần thì hoàn hàng. Dashboard nhắc số đơn cần trả lời.

## 4. SND-4: Khiếu nại & Bồi thường
- Tạo khiếu nại từ đơn (`LOST`, `DAMAGED`, `DELAYED`, `MISSING_ITEM`, `COD_MISMATCH`), mô tả, số tiền đề nghị, tối đa 3 tệp đính kèm.
- Đơn `DELIVERED` chỉ được khiếu nại trong `complaint_deadline_days` của hợp đồng.
- Trạng thái: `OPEN` (Mới) → `RESOLVED` (chấp nhận) hoặc `REJECTED` (từ chối), không sửa sau khi giải quyết. Đơn không có hợp đồng dùng thời hạn mặc định 7 ngày.
- Khiếu nại sai COD tự bật cờ tạm giữ đơn khỏi kỳ đối soát ACC-4 cho đến khi Admin giải quyết xong.

- **Theo dõi chi trả:** Khoản bồi thường đã duyệt hiện "Being processed" cho tới khi Accountant hạch toán, sau đó dẫn tới hóa đơn được trừ hoặc bảng kê COD được cộng.

## 5. Hóa đơn, thanh toán và COD (phía Sender của ACC-3, ACC-4)
- **Hóa đơn (`/sender/invoices`):** Hóa đơn đã phát hành (không hiện nháp và đã hủy), phiếu điều chỉnh đã duyệt, thanh toán đã nhận.
- **Hạn mức còn lại** = `contract.credit_limit` − hóa đơn chưa trả − cước đã xong chưa vào hóa đơn. `credit_limit = 0` là chưa đặt hạn mức. Chỉ hiển thị, chưa chặn tạo đơn khi vượt.
- **Chứng từ thanh toán:** Sender gửi số tiền, ngày, mã giao dịch và tệp cho từng hóa đơn (`payment_proof`, `PENDING`) → Accountant xác nhận ở `/receivables/payment-proofs` thì mới sinh `payment` và giảm nợ, hoặc từ chối kèm lý do. Mỗi hóa đơn chỉ một chứng từ chờ.
- **Số dư (`/sender/cod`):** Chỉ đọc. Số dư = tiền thực trả của các bảng kê chưa chuyển khoản. Giao dịch lấy từ dòng bảng kê (COD, cước, bồi thường, điều chỉnh) và lần chuyển khoản; lọc theo ngày, loại, mã vận đơn hoặc mã giao dịch, xuất Excel. Bảng kê `DRAFT` không hiện với Sender.
- **Tài khoản ngân hàng (`/sender/bank-accounts`):** Danh sách tài khoản, tài khoản mặc định và yêu cầu đang chờ. Thêm, sửa hoặc dùng lại tài khoản cũ đều là yêu cầu kèm giấy tờ, Accountant duyệt ở `/bank-verifications`; tài khoản được duyệt thành mặc định.
- **Báo cáo dòng tiền (`/sender/cash-flow`):** Từng đơn KARGO đã nhận: COD, các loại cước, COD trừ cước, tiền đang ở đâu (shipper giữ → KARGO đã nhận → trong bảng kê → đã trả, hoặc tạm giữ), cước tính vào hóa đơn hay bảng kê nào. Tổng chỉ cộng đơn đã giao hoặc đã hoàn. Xuất Excel theo bộ lọc.

## 6. SND-D: Dashboard Sender
- Chỉ đọc dữ liệu của chính Sender: số đơn theo trạng thái, tổng COD chờ thanh toán & đã thanh toán, biểu đồ đơn hàng theo thời gian, xuất Excel.

