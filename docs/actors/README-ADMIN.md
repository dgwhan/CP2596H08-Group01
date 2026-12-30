# Quy trình nghiệp vụ Actor: ADMIN (Quản trị hệ thống)

**Vai trò hệ thống:** `ADMIN`
**Mục tiêu:** Quản trị dữ liệu nền (mạng lưới bưu cục, địa giới, vùng giá), khách hàng & hợp đồng, tài khoản & phân quyền toàn hệ thống, giải quyết khiếu nại.

---

## 1. ADM-1: Quản lý mạng lưới bưu cục và vùng phục vụ 
- **Bưu cục (`hub`):** Tạo/cập nhật mã, tên, địa chỉ, SĐT, loại (`PICKUP`, `TRANSIT`, `DELIVERY`), trạng thái hoạt động. Không tắt bưu cục khi còn xã/phường đang gán hoặc còn chuyến chưa hoàn thành.
- **Danh mục hành chính 2 cấp:** 34 tỉnh (`province`) & 3.321 xã/phường (`ward_catalog`) — đã seed sẵn, hỗ trợ xem/import cập nhật.
- **Gán thuộc tính cho xã/phường:**
  - Bưu cục phụ trách (`service_area` gắn với `network_version` đang phát hành).
  - Vùng giá (`pricing_zone` dùng cho ACC-1) và cờ vùng xa (`is_remote` dùng cho phụ phí `REMOTE_AREA` & phụ cấp ACC-2).
  - Hỗ trợ gán hàng loạt nhiều xã/phường sang bưu cục/vùng giá mới và ghi `audit_log`.
- **Tuyến trung chuyển (`transit_route`):** Khai báo các tuyến giữa các bưu cục.

## 2. ADM-2: Quản lý khách hàng doanh nghiệp & Hợp đồng 
- **Hồ sơ khách hàng (`customer`):** Không tạo khách mới ở đây: khách tự đăng ký là `INDIVIDUAL`, gửi yêu cầu nâng cấp ở SND-1, Admin duyệt thì thành `BUSINESS`. Thông tin gồm (`name`, `tax_code` duy nhất, `representative_name`, `contact_name`, `phone`, `email`, `address_line`).
- **Hợp đồng (`contract`):** Số hợp đồng, ngày bắt đầu/kết thúc, bảng giá áp dụng cho `STANDARD` / `EXPRESS`, chiết khấu `%`, hạn thanh toán (`payment_term_days`), chu kỳ chốt cước (`billing_cycle`), chu kỳ đối soát COD (`recon_cycle`), hạn mức COD mỗi đơn (`cod_limit_per_order`), thời hạn khiếu nại (`complaint_deadline_days`).
- **Kích hoạt hợp đồng (`DRAFT` → `ACTIVE`):** Gắn hợp đồng vào khách hàng đã có tài khoản (`customer.contract_id`). Không sinh tài khoản, không cấp mật khẩu tạm.
- **Vòng đời & Duyệt thay đổi:** Tạm ngưng / tiếp tục / chấm dứt hợp đồng (chỉ chấm dứt khi hết đơn đang chạy, hết dư nợ ACC-3 và hết COD chưa đối soát ACC-4); thêm phụ lục giá; duyệt yêu cầu đổi thông tin pháp lý từ SND-1.

## 3. ADM-3: Quản lý nhân viên & Phân quyền toàn hệ thống 
- Tạo/cập nhật tài khoản `user_account` cho `ADMIN`, `ACCOUNTANT`, `DISPATCHER`, `DRIVER`, `SHIPPER` (gắn `staff_profile` & `hub_id`).
- Khóa / mở khóa tài khoản (bắt buộc có lý do), gửi link đặt lại mật khẩu, vô hiệu hóa tài khoản nghỉ việc.
- Ràng buộc an toàn: Luôn còn ít nhất 1 `ADMIN` đang hoạt động; không tự khóa chính mình.
- Nền tảng chung: Spring Security (`BCrypt`), phân quyền theo URL/role, trang lỗi `403`, ghi nhận `audit_log` cho mọi thay đổi nhạy cảm.

## 4. ADM-4: Giải quyết khiếu nại & Bồi thường 
- Tiếp nhận khiếu nại từ SND-4, đối chiếu chứng cứ (lịch sử quét, ảnh giao hàng, sự cố DSP-4, bản ghi COD).
- Phê duyệt mức bồi thường hoặc từ chối kèm lý do; chuyển sang Accountant hạch toán điều chỉnh ở ACC-3 hoặc ACC-4.

## 5. ADM-D: Dashboard Quản trị 
- Chỉ đọc: Số bưu cục hoạt động/ngừng, số tài khoản theo role/chi nhánh, hợp đồng hiệu lực/sắp hết hạn, khiếu nại theo trạng thái, xuất Excel.

