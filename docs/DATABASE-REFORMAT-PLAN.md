# Kế hoạch Chuẩn hóa Database, Format lại Flyway & Chốt Scope (1 Tháng / Demo 80% Tuần Tới)

Tài liệu này tổng hợp kết quả rà soát toàn bộ `src/main/resources/db/migration/` đối chiếu với **Quy trình nghiệp vụ Logistics V3**, nhằm:
1. Giải quyết triệt để các xung đột Flyway hiện tại để có thể **DROP DB và chạy lại từ đầu (bao gồm cả seed)**.
2. Chuẩn hóa lại mô hình **Account / Customer / Staff**, xóa bỏ bảng thừa (`tests`, các cột/bảng chồng chéo).
3. **Chốt phạm vi (Scope Lock)** cho dự án 01 tháng (mục tiêu tuần sau hoàn thành **80% code chạy demo**), đóng lại các nghiệp vụ hở.

---

## 1. Hiện trạng xung đột Flyway đang gặp phải

### 1.1 Trùng số phiên bản (7 cặp file trùng version)
Flyway không thể chạy sạch từ đầu do có nhiều file trùng prefix `Vx__`:
- **V21:** `V21__bank_effective_and_test_senders.sql` vs `V21__staff.sql`
- **V22:** `V22__fleet.sql` vs `V22__notifications.sql`
- **V23:** `V23__drop_waybill_sequence.sql` vs `V23__shipper.sql`
- **V24:** `V24__field_operations.sql` vs `V24__resource_status_history.sql`
- **V32:** `V32__one_pending_change_request.sql` vs `V32__update_payroll.sql`
- **V33:** `V33__order_draft_status.sql` vs `V33__rename_courier_staff_type_to_shipper.sql`
- **V34:** `V34__create_order.sql` vs `V34__payroll_period_audit_metadata.sql`

### 1.2 Xung đột kiểu dữ liệu & bảng chồng chéo
1. **Xóa `V1__init.sql`:** Đang chứa bảng `tests (id, username, password, role, created_at)` không dùng trong hệ thống.
2. **Trùng `CREATE TYPE staff_type`:**
   - `V21__staff.sql` tạo `staff_type AS ENUM ('DRIVER', 'SHIPPER')`.
   - `V29__work_schedules_payroll.sql` tạo lại `staff_type AS ENUM ('DRIVER', 'COURIER', 'HUB_OPERATOR', 'OTHER')` → lỗi trùng type, dẫn đến `V33__rename_courier_staff_type_to_shipper.sql` phải vá lại.
3. **Chồng chéo bảng nghiệp vụ giữa các module:**
   - **Tài khoản & Khách hàng:** `user_account` + `customer` + `sender_account` + `staff_profile` bị phân mảnh và trùng lặp thông tin (`code`, `phone`, `display_name`, `email`).
   - **Yêu cầu thay đổi:** Tồn tại đồng thời 3 bảng `change_request` (V4), `order_change_request` (V25), `profile_change_request` (V30).
   - **Thông báo:** Tồn tại 2 bảng `user_notification` (V22) và `notification` (V25).
   - **Phân công bưu cục cho xã/phường:** `service_area` (V2) vs `ward_hub_assignment` (V30).
4. **Thứ tự Seed dữ liệu hành chính:** `V8__seed_pricing_zones.sql` yêu cầu 3.321 xã/phường đã tồn tại; cần đặt seed tỉnh/xã/phường (`V7_1` hoặc gộp vào đúng thứ tự seed) ngay trước bước map `pricing_zone`.

---

## 2. Chuẩn hóa mô hình Account – Customer – Staff

Theo **Logistics V3**, hệ thống chỉ phục vụ **khách hàng doanh nghiệp (Sender)** do Admin tạo qua hợp đồng (không có tự đăng ký cá nhân tự do). Mô hình được chuẩn hóa theo nguyên tắc **1 bảng gốc `user_account` cho đăng nhập + 2 bảng hồ sơ tách biệt hoàn toàn**:

```
role (ADMIN, ACCOUNTANT, DISPATCHER, DRIVER, SHIPPER, SENDER)
  │
  ▼
user_account (id, role_id, email, password_hash, full_name, phone, status, must_change_password, ...)
  ├── (Nếu role = SENDER) ──────────────► customer (1-1 hoặc N-1 gắn với user_account)
  │                                          ├── contract (hợp đồng, hạn mức COD, chu kỳ, bảng giá, chiết khấu)
  │                                          ├── bank_account (tài khoản nhận COD)
  │                                          ├── pickup_address (địa chỉ lấy hàng)
  │                                          └── change_request (yêu cầu đổi tên DN / MST / người đại diện)
  │
  └── (Nếu role ∈ DISPATCHER, DRIVER, SHIPPER, ACCOUNTANT, ADMIN)
                                         └──► staff_profile (user_id, hub_id, employee_code, staff_type, status, ...)
```

### Quy tắc chốt cho 3 bảng cốt lõi:
1. **`user_account` (Tài khoản đăng nhập duy nhất — đặt ở `V1__init_account.sql`):**
   - Lưu thông tin xác thực và trạng thái đăng nhập (`id`, `role_id`, `email`, `password_hash`, `full_name`, `phone`, `status`, `must_change_password`, `lock_reason`, `locked_at`, `last_login_at`, `failed_login_count`).
   - **Bỏ** các cột tự đăng ký (`email_verified_at`, `verify_token_hash`, `verify_expires_at`) vì V3 đã chốt Admin tạo tài khoản Sender khi kích hoạt hợp đồng.
   - **Bỏ** `customer_id` rời rạc nếu chuyển sang liên kết rõ ràng, hoặc giữ `customer_id` (nullable, chỉ có giá trị khi `role = SENDER`) và **bỏ hẳn bảng `sender_account`** — gộp `code`, `display_name` về thẳng `customer` (vì V3 ghi rõ: *"Tạo hồ sơ khách hàng... Đây chính là hồ sơ Sender ở SND-1"*).
   - *Lưu ý chuyển tiếp code Java hiện tại:* Nếu muốn giữ tối thiểu sửa code ở `sender/` trong tuần demo, có thể giữ `customer` làm hồ sơ chính và bỏ `sender_account` (map `SenderService` sang `Customer` + `Contract`), hoặc giữ 1-1 gọn. Đề xuất **bỏ `sender_account`** để DB sạch hẳn trước khi code các module khác.
2. **`customer` (Chỉ dành cho khách hàng doanh nghiệp — Sender):**
   - Gồm: `id`, `code`, `name` (tên doanh nghiệp), `tax_code` (unique), `representative_name`, `contact_name`, `email`, `phone`, `address_line`, `status` (`PENDING`, `ACTIVE`, `SUSPENDED`, `TERMINATED`).
   - **Đóng scope:** Bỏ loại `INDIVIDUAL` (chỉ giữ `BUSINESS` theo đúng câu đầu tiên của V3).
3. **`staff_profile` (Hồ sơ nhân sự nội bộ & hiện trường):**
   - Dùng chung 1 enum `staff_type AS ENUM ('DISPATCHER', 'DRIVER', 'SHIPPER', 'ACCOUNTANT', 'ADMIN')` (hoặc giữ `DRIVER`, `SHIPPER` cho hiện trường và `hub_id` cho Dispatcher).
   - Cột: `id`, `user_id` (unique, nullable với tài xế/shipper nếu chưa cấp account, nhưng khuyến khích 1-1 khi seed), `hub_id` (gắn bưu cục), `employee_code` (unique), `full_name`, `phone`, `staff_type`, `status` (`ACTIVE`, `ON_LEAVE`, `INACTIVE`), thông tin bằng lái (`license_no`, `license_class`, `license_expiry` — cho Driver), thông tin giao hàng (`daily_capacity`, `vehicle_type` — cho Shipper).
4. **Dọn bảng trùng lặp:**
   - Giữ **1 bảng `change_request`** cho pháp lý Sender (SND-1/ADM-2) và **1 bảng `order_change_request`** cho đổi/hủy đơn (SND-3). Bỏ `profile_change_request`.
   - Giữ **1 bảng `notification`** thống nhất (bỏ `user_notification` trùng).
   - Dùng **`service_area`** (gắn `ward_id` với `hub_id` + `network_version_id`) và **`ward_catalog.zone_id` + `is_remote`**, bỏ `ward_hub_assignment`.

---

## 3. Kế hoạch Format lại bộ Flyway (Clean Slate)

Sau khi chốt, toàn bộ thư mục `src/main/resources/db/migration/` sẽ được đánh số lại **liên tục từ V1 đến V13** (không trùng số, không vá chắp):

| Version | Tên file đề xuất | Nội dung chính |
|---|---|---|
| **V1** | `V1__init_account.sql` | Sequence `app_id_seq`, enum `user_status`, bảng `role`, `user_account`, `audit_log`, `system_setting` (xóa `tests`). |
| **V2** | `V2__network.sql` | `province`, `pricing_zone`, `hub`, `ward_catalog` (có `zone_id`, `is_remote`), `network_version`, `service_area`, `transit_route`. |
| **V3** | `V3__staff_fleet.sql` | `staff_type`, `staff_status`, `staff_profile`, `staff_ward_assignment`, `vehicle`, `resource_status_history`. |
| **V4** | `V4__customer_contract.sql` | `customer` (business), `contract` (hạn mức COD, chu kỳ, chiết khấu, thời hạn khiếu nại), `contract_appendix`, `bank_account`, `pickup_address`, `change_request`, `business_document`. |
| **V5** | `V5__pricing_order.sql` | `price_table`, `price_rate`, `surcharge`, ràng buộc `V18` (giá > 0, `btree_gist` chống chồng bậc cân, trigger khóa bảng đã phát hành), `shipment_order`, `order_item`, `order_fee_line`, `order_status_history`, `order_change_request`. |
| **V6** | `V6__field_operations.sql` | `trip`, `trip_shipment`, `scan_event`, `delivery_attempt`, `delivery_proof`, `incident`, `incident_action`. |
| **V7** | `V7__schedule_payroll.sql` | `shift`, `branch_shift_requirement`, `work_schedule`, `schedule_entry`, `leave_request`, `pay_policy`, `payroll_period`, `payroll_line`, `payroll_line_item`, `payroll_adjustment`. |
| **V8** | `V8__finance_cod_receivables.sql` | `cod_collection`, `cod_remittance`, `staff_cod_debt`, `reconciliation_statement`, `statement_line`, `invoice`, `invoice_line`, `payment`, `payment_allocation`, `adjustment_note`. |
| **V9** | `V9__complaints_notifications.sql` | `complaint`, `complaint_history`, `complaint_evidence`, `compensation`, `notification`. |
| **V10** | `V10__seed_roles_admin_users.sql` | Seed `role` (6 role chuẩn), `hub` mẫu (Ninh Kiều, Ô Môn, Trung tâm), `user_account` & `staff_profile` cho Admin, Accountant, Dispatcher, Driver, Shipper. |
| **V11** | `V11__seed_administrative_units.sql` | Seed 34 `province` & 3.321 `ward_catalog` + gán `pricing_zone`, `service_area`, `network_version`, `transit_route`. |
| **V12** | `V12__seed_pricing_customers.sql` | Seed `price_table`, `price_rate`, `surcharge`, `customer`, `contract`, `pickup_address`, `bank_account`, `user_account` (Sender). |
| **V13** | `V13__seed_demo_operations.sql` | Seed dữ liệu chạy demo 80%: `vehicle`, `work_schedule`, `shipment_order` (đủ các trạng thái), `trip`, `cod_collection`, `invoice`, `complaint`. |

---

## 4. Chốt Scope Dự án 01 Tháng (Mục tiêu Tuần sau đạt 80% Demo)

Để đảm bảo **tuần sau hoàn thành 80% code chạy demo** và kết thúc dự án trong **01 tháng**, các nghiệp vụ mở/phát sinh trong tài liệu V3 được **đóng phạm vi** như sau:

### 4.1 Luồng cốt lõi BẮT BUỘC có cho Demo 80% (Tuần tới)
1. **Nền tảng & Admin (ADM-1, ADM-2, ADM-3):**
   - Đăng nhập / phân quyền 6 role (`ADMIN`, `ACCOUNTANT`, `DISPATCHER`, `DRIVER`, `SHIPPER`, `SENDER`), bắt buộc đổi mật khẩu lần đầu.
   - ADM-1: Xem danh mục 34 tỉnh / 3.321 xã phường, gán bưu cục & vùng giá.
   - ADM-2: Tạo khách hàng DN, hợp đồng (chọn bảng giá, chiết khấu, hạn mức COD, chu kỳ), kích hoạt sinh tài khoản Sender.
   - ADM-3: Tạo/khóa/mở tài khoản nhân sự gắn `staff_profile` & `hub_id`.
2. **Accountant (ACC-1, ACC-3, ACC-4):**
   - ACC-1: Tạo bảng giá nháp, nhập/import bậc cân & phụ phí, kiểm tra chồng lấn, phát hành bảng giá, API tính phí dự kiến.
   - ACC-3: Chốt kỳ cước phát sinh hóa đơn (đơn không COD), ghi nhận thanh toán, điều chỉnh công nợ.
   - ACC-4: Nhận nộp COD từ Driver/Shipper (tạo nợ COD nếu thiếu), lập kỳ đối soát & trả tiền Sender (trừ phí + phụ phí).
3. **Sender (SND-1, SND-2, SND-3):**
   - SND-1: Xem hồ sơ/hợp đồng, cập nhật liên hệ, ngân hàng, địa chỉ lấy hàng, gửi yêu cầu đổi thông tin pháp lý (Admin duyệt).
   - SND-2: Tạo đơn hàng (Nháp → Đã xác nhận tự động, sinh mã vận đơn, tính & lưu phí), xem danh sách & hành trình.
   - SND-3: Đổi/hủy đơn khi còn ở trạng thái `CONFIRMED` (chưa vào chuyến).
4. **Dispatcher & Hiện trường (DSP-1, DSP-3, EXE-1..EXE-5):**
   - DSP-1: Quản lý hồ sơ Driver, Shipper, Vehicle theo `hub_id` của Dispatcher.
   - DSP-3: Gom đơn `CONFIRMED` thành Trip (Lấy hàng / Giao hàng), phân công tài xế/shipper & xe, kiểm tra tải trọng.
   - EXE-1..EXE-4: Cập nhật trạng thái chuyến/đơn (Đã lấy → Tại bưu cục → Đang giao → Đã giao + thu COD / Thất bại → Hoàn).
   - EXE-5: Trang tra cứu công khai `/tracking?code=...` (che SĐT/địa chỉ nhạy cảm).

### 4.2 Các nghiệp vụ HỞ được ĐÓNG LẠI (Out of Scope / Đơn giản hóa cho 01 tháng)
- **Không tự đăng ký Sender tự do:** Cắt luồng email verification / individual self-registration.
- **Không job chạy ngầm / Scheduler phức tạp:** Các trạng thái "Quá hạn hóa đơn", "Bảng giá đang áp dụng / hết hạn", "Hợp đồng hết hạn", "Đơn quá hạn giao" **suy ra bằng query theo ngày (`current_date`)**, không viết Quartz/cron job.
- **Không bản đồ định tuyến GPS / Google Maps API:** Thứ tự điểm dừng sắp xếp theo khung giờ & xã/phường trong DB.
- **Không gửi email thật khi demo (tùy chọn mock log):** Mật khẩu tạm hiển thị trực tiếp cho Admin sau khi tạo tài khoản.
- **Các phần làm ở tuần 3–4 (sau mốc Demo 80%):**
  - ACC-2 (Tính lương & thưởng/phạt theo kỳ),
  - DSP-2 (Lịch làm việc theo tuần & nghỉ phép),
  - DSP-4 (Quản lý sự cố chi tiết),
  - SND-4 & ADM-4 (Khiếu nại, đính kèm file & hạch toán bồi thường),
  - Các Dashboard (`ACC-D`, `SND-D`, `DSP-D`, `ADM-D`) và xuất Excel.

