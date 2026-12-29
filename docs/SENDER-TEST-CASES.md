# Test case thủ công: SENDER

Viết theo code nhánh `master`, commit `284ee7d`. Kết quả mong đợi lấy từ code và nghiệp vụ.

**Lần chạy 30/12/2026** (tự động bằng Chrome, app cổng 8090, DB `logistics`): 153 case, 149 đạt, 4 lỗi. Đã sửa 4 lỗi và chạy lại các case đó trên bản sao DB: đều đạt. Muốn test lại thì xóa cột KQ.

Cách dùng: làm lần lượt từng mục, điền cột **KQ** bằng `P` (đạt), `F` (lỗi) hoặc `B` (không test được). Khi `F`, ghi lại mã TC, mã vận đơn, ảnh chụp và thông báo lỗi.

Chữ trong `khung này` là chữ hiện trên màn hình. ⚠️ là case từng lỗi, đã sửa, xem [mục 14](#14-lỗi-đã-sửa).

---

## 0. Chuẩn bị

### Tài khoản (mật khẩu `Kargo@123`, riêng admin là `Admin@123`)

| Email | Dùng để test |
|---|---|
| `shop@acme.test` | **Tài khoản chính cho đơn hàng.** Doanh nghiệp, hợp đồng HD-10, bảng giá `PT-2026-VIP` |
| `sender@kargo.vn` | **Tài khoản chính cho hóa đơn, COD.** Hợp đồng HD-2026-001 **hết hạn 31/12/2026**, bảng giá `PT-2026-STD` |
| `sender2@kargo.vn` | Hóa đơn trả một phần; người ngoài để thử xem trộm dữ liệu. Bảng giá `PT-2026-VIP`, hợp đồng hết 31/01/2027 |
| `individual@kargo.vn` | Khách cá nhân, để thử nâng cấp doanh nghiệp |
| `expired@kargo.vn` | Hợp đồng đã hết hạn, chưa có địa chỉ lấy hàng |
| `unverified@kargo.vn` | Chưa xác thực email |
| `dispatcher@kargo.vn`, `driver@kargo.vn` | Xác nhận đơn, xếp chuyến, giao hàng (cùng bưu cục Cần Thơ) |
| `accountant@kargo.vn` | Duyệt ngân hàng, chứng từ, bảng kê COD |
| `admin@kargo.vn` | Duyệt pháp lý, khiếu nại |

Dùng 2 trình duyệt (hoặc 1 cửa sổ thường và 1 ẩn danh): một bên Sender, một bên người duyệt.

### Việc cần làm trước

- [ ] Thêm `LOG_TEMP_PASSWORD=true` vào `.env` rồi khởi động lại app. Chưa cấu hình mail nên link xác thực chỉ xem được trong console, dòng `DEV ONLY - verification link for ...`.
- [ ] Đăng nhập dispatcher, vào `/vehicles` tạo 1 xe: hub `Kargo Can Tho Transit Hub`, tải trọng 500 kg, trạng thái available, hạn đăng kiểm và bảo hiểm để năm sau. Dữ liệu mẫu không có xe nào.
- [ ] Chuẩn bị tệp: 1 PDF thật, 1 PNG/JPG thật, 1 tệp `.txt` đổi đuôi thành `.pdf`, 1 tệp PDF lớn hơn 5 MB.
- [ ] Admin đăng nhập xong sẽ gặp trang 404 vì `/admin` chưa có trang. Gõ thẳng `/admin/account-requests` hoặc `/admin/complaints`.

### Lưu ý thời gian

- TC-CON-02 và TC-DB-03 dùng hợp đồng của `sender@kargo.vn` nên phải làm **trước hết ngày 31/12/2026**.
- Ngày của đơn mẫu tính theo hôm DB được tạo. DB tạo đã lâu thì đơn mẫu có ngày lấy ở quá khứ; khi đó tự tạo đơn mới.
- Số tiền mong đợi đúng khi chưa ai sửa bảng giá, phụ phí hay dữ liệu mẫu.

### Đơn chuẩn (nhiều TC dùng lại)

Tài khoản `shop@acme.test`, địa chỉ lấy mặc định ở Phường Ninh Kiều. Ngày lấy: ngày mai. Giờ lấy: `Morning, 08:00 - 12:00`.
Người nhận: Nguyễn Test, `0912345678`, Thành phố Hồ Chí Minh, Phường Sài Gòn, 1 Lê Lợi.
Hàng: `General goods`, 1 kiện, 1 kg, 20 × 20 × 10 cm, `Standard`, COD để trống.
**Phí: 24,570 ₫** (cước 23,400 + xăng dầu 1,170).

---

## 1. Đăng ký, đăng nhập, mật khẩu

Mỗi IP chỉ có 5 lượt mỗi giờ, tính chung đăng ký (kể cả lượt lỗi) và gửi lại link. Làm đúng thứ tự; muốn đếm lại từ đầu thì khởi động lại app.

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-REG-01 | `/register`, để trống hoặc nhập SĐT `12345`, bấm `Create account` | Trình duyệt chặn ngay tại ô sai, không gửi form | P |
| TC-REG-02 | Nhập đúng hết, `Confirm password` khác `Password` | `Passwords do not match.` Họ tên, email, SĐT vẫn còn; mật khẩu bị xóa | P |
| TC-REG-03 | Đăng ký với email `sender@kargo.vn` | `This email is already registered. Please sign in.` | P |
| TC-REG-04 | Đăng ký email mới, ví dụ `test1@kargo.test` | Trang `Check your email` hiện đúng email; console có link xác thực | P |
| TC-REG-05 | Chưa bấm link, đăng nhập bằng tài khoản vừa tạo | Không vào được, báo sai thông tin hoặc email chưa xác thực, có `Resend verification link` | P |
| TC-REG-06 | Mở link trong console | Về trang đăng nhập, báo `Your email is verified. You can sign in now.` | P |
| TC-REG-07 | Mở lại đúng link đó lần 2 | `This link is invalid or has expired. Enter your email to get a new one.` | P |
| TC-REG-08 | Gửi lại link cho một email không tồn tại | `If this email has an unverified account, a new link is on its way.` Không để lộ email có tồn tại hay không | P |
| TC-REG-09 | Gửi form đăng ký tiếp cho tới khi quá 5 lượt | `Too many attempts. Try again in an hour.` | P |
| TC-AUTH-01 | Đăng nhập `sender@kargo.vn` | Vào `/sender`, menu chỉ có nhóm Customer | P |
| TC-AUTH-02 | Đăng nhập sai mật khẩu | Báo lỗi chung, không nói sai email hay sai mật khẩu | P |
| TC-AUTH-03 | Avatar góc phải → `Sign out`, rồi bấm Back | `You have been signed out.` Tải lại trang cũ thì bị đưa về đăng nhập | P |
| TC-AUTH-04 | Mở `/password/change`, nhập sai `Current password` | `Current password is incorrect.` | P |
| TC-AUTH-05 | Mật khẩu mới trùng mật khẩu cũ | `Choose a different password.` | P |
| TC-AUTH-06 | Đổi hợp lệ (dùng tài khoản ở TC-REG-04) | Bị đăng xuất; mật khẩu cũ không vào được, mật khẩu mới vào được | P |
| TC-AUTH-07 ⚠️ | Avatar → `Change password`, rồi `Account details` | Mở trang đổi mật khẩu, rồi trang Profile. Chưa có chuông vì chưa có trang thông báo | P |

## 2. Hồ sơ (`/sender/profile`)

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-PRO-01 | Mở bằng `shop@acme.test` | Có mã số thuế, người đại diện, tài khoản nhận COD; phần `Verified information` chỉ đọc | P |
| TC-PRO-02 | Mở bằng `individual@kargo.vn` | Không có mã số thuế, người đại diện, ô `Contact person` | P |
| TC-PRO-03 | Đổi SĐT và `Contact email`, bấm `Save` | `Saved.` Áp dụng ngay; `Change history` thêm dòng `UPDATE_CONTACT` có giá trị trước và sau | P |
| TC-PRO-04 | Đăng xuất, đăng nhập lại bằng email cũ | Vẫn vào được: email liên hệ không phải email đăng nhập | P |
| TC-PRO-05 | Gõ chữ vào ô Phone; nhập 8 chữ số rồi lưu | Chữ không gõ được; 8 chữ số bị chặn | P |

## 3. Địa chỉ lấy hàng (`/sender/addresses`)

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-ADR-01 | Chọn tỉnh, rồi đổi sang tỉnh khác | Danh sách xã/phường tải lại theo tỉnh mới, ô phường về trống | P |
| TC-ADR-02 | Thêm địa chỉ hợp lệ | `Saved.` Địa chỉ mới ở trạng thái `In use`, chưa phải mặc định | P |
| TC-ADR-03 | Bấm `Set default` ở địa chỉ mới | Địa chỉ mới thành `Default`, cái cũ về `In use`. Luôn chỉ có một mặc định | P |
| TC-ADR-04 | `Edit`, sửa tên và số nhà, lưu | Form điền sẵn đúng tỉnh, phường; danh sách cập nhật, không sinh dòng mới | P |
| TC-ADR-05 | `Stop using` địa chỉ không mặc định, mở `New order` | Trạng thái `Stopped`, không có nút `Set default`; không còn trong `Fill in from a saved address` | P |
| TC-ADR-06 | `Use again` | Về `In use`, chọn được lại khi tạo đơn | P |
| TC-ADR-07 | `Stop using` địa chỉ mặc định, mở `New order` | Không còn mặc định; form để trống phần địa chỉ lấy. **Xong thì đặt lại mặc định** | P |

## 4. Tạo đơn (`/orders/new`)

Dùng `shop@acme.test`. "Đơn chuẩn" xem mục 0.

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-ORD-01 | Mở form | Người gửi và địa chỉ lấy điền sẵn theo địa chỉ mặc định; phần phí nhắc điền thêm | P |
| TC-ORD-02 | Chọn địa chỉ khác ở `Fill in from a saved address` | Tên, SĐT, tỉnh, phường, số nhà đổi theo; phí tính lại | P |
| TC-ORD-03 | Điền đơn chuẩn | `Estimated total` 24,570 ₫, `Billable weight 1 kg, price table PT-2026-VIP.` | P |
| TC-ORD-04 | `Save draft` | `Order saved.` Trạng thái `Draft`, có mã vận đơn KG…, có phí, chưa in được nhãn | P |
| TC-ORD-05 | Tạo đơn chuẩn, bấm `Send to KARGO` | `Order sent to KARGO.` Trạng thái `Pending`, phí trên đơn bằng phí dự kiến | P |
| TC-ORD-06 | Bỏ trống ô bắt buộc; ngày lấy hôm qua; SĐT 9 số; số kiện 0; cân 1001 kg; dài 301 cm; COD âm hoặc có số lẻ (thử từng cái) | Bị chặn tại đúng ô, đơn không được tạo | P |
| TC-ORD-07 | Người nhận có dấu, ký tự `<b>x</b>`, địa chỉ dài gần 255 ký tự | Lưu và hiện đúng nguyên văn, không vỡ bố cục, không bị hiểu thành HTML | P |
| TC-ORD-08 | Bấm đúp thật nhanh `Send to KARGO` | Chỉ có 1 đơn được tạo | P |
| TC-ORD-09 | Bấm `Add another order for this recipient`, đơn 2 khác hàng, có COD, rồi gửi | Tổng dự kiến bằng tổng 2 đơn; tạo 2 mã vận đơn, chung người nhận, hàng và COD riêng | P |
| TC-ORD-10 | Thêm tới 10 đơn; xóa một đơn ở giữa bằng `Remove` | Đủ 10 thì nút thêm bị khóa; xóa xong các đơn được đánh số lại, dữ liệu các đơn còn lại không lẫn | P |
| TC-ORD-11 | `sender2@kargo.vn` (lấy ở Phường Thủ Dầu Một), hàng như đơn chuẩn. Ngày lấy 31/01/2027, rồi đổi sang 01/02/2027 | 17,010 ₫ theo `PT-2026-VIP`, sau đó 19,440 ₫ theo `PT-2026-STD` vì hợp đồng đã hết | P |
| TC-ORD-12 | Tài khoản mới ở TC-REG-04 tạo đơn (tự nhập địa chỉ Phường Ninh Kiều) với COD 500,000 | Phí 35,580 ₫ theo bảng giá công khai; tạo được dù không có hợp đồng | P |

### 4.1 Kiểm tra số tiền

Từ đơn chuẩn, mỗi dòng chỉ đổi đúng phần ghi ở cột 2.

| Mã | Thay đổi | Cước | Phụ phí | Tổng | KQ |
|---|---|---|---|---|---|
| TC-FEE-01 | COD 500,000 | 23,400 | 1,170 + 5,000 | **29,570 ₫** | P |
| TC-FEE-02 | `Express` | 33,900 | 1,695 | **35,595 ₫** | P |
| TC-FEE-03 | Đúng 2 kg (mép bậc cân) | 37,400 | 1,870 | **39,270 ₫** | P |
| TC-FEE-04 | 60 × 40 × 30 cm, vẫn 1 kg | 65,500 | 3,275 | **68,775 ₫**, tính 12 kg theo thể tích | P |
| TC-FEE-05 | `Bulky goods` | 23,400 | 1,170 + 20,000 | **44,570 ₫** | P |
| TC-FEE-06 | 110 kg, 50 × 50 × 50 cm | 128,700 + 23,000 vượt cân | 7,585 | **159,285 ₫** | P |
| TC-FEE-07 | Tích `Fragile, handle with care` | 23,400 | 1,170 | **24,570 ₫**, bảng giá mẫu không có phụ phí dễ vỡ | P |
| TC-FEE-08 | Giao tới Cần Thơ, Phường Ninh Kiều | 16,200 | 810 | **17,010 ₫** | P |

## 5. Danh sách, tìm, chi tiết, nhãn

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-LST-01 | `/orders`, lọc `Status` = `Draft`, rồi `All` | Chỉ ra đơn nháp, rồi ra tất cả; đơn mới nhất ở trên | P |
| TC-LST-02 | Lọc trạng thái không có đơn | `No orders with this status.` | P |
| TC-LST-03 | Có trên 20 đơn thì sang trang 2 khi đang lọc (`sender@kargo.vn`, `Delivered`) | Vẫn giữ bộ lọc, không trùng đơn giữa 2 trang | P |
| TC-LST-04 | Tìm mã vận đơn ở ô trên header, gõ chữ thường | Mở đúng đơn | P |
| TC-LST-05 | Tìm mã không có, hoặc mã của `sender2@kargo.vn` | `You have no order with this waybill number.` | P |
| TC-LST-06 | Xem chi tiết đơn `Rejected` | Hiện `KARGO rejected this order.` và lý do; không sửa, hủy, in được | P |
| TC-LST-07 | Dispatcher vào `/dispatch/orders` bấm `Confirm` cho đơn ở TC-ORD-05; Sender tải lại trang | `Confirmed`; hành trình thêm một bước; có nút `Print label` | P |
| TC-LST-08 | In nhãn đơn 3 kiện, có COD, `Express`, dễ vỡ | PDF 3 trang `Package 1 / 3`…; SĐT bị che dạng `09xxxxx678`; có COD, EXPRESS, FRAGILE; tiếng Việt đủ dấu; quét QR ra đúng mã | P |
| TC-LST-09 | Đăng xuất, mở `/tracking`, tra mã đơn đã gửi, rồi mã đơn nháp | Đơn đã gửi: có trạng thái, SĐT bị che. Đơn nháp: `No shipment found for` | P |

## 6. Import Excel (`/orders/import`)

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-IMP-01 | `Download template` | Có 3 sheet Orders, Guide, Wards; ô loại hàng, dịch vụ, giờ lấy có danh sách chọn | P |
| TC-IMP-02 | Điền 2 dòng đúng (phường `26740`, ngày dạng `2027-01-05`), import | `2 orders created`; cả hai ở trạng thái `Pending` luôn, không qua nháp | P |
| TC-IMP-03 | 1 dòng đúng và 4 dòng sai: SĐT `123`; phường `99999`; `fragile` = MAYBE; ngày lấy đã qua | Dòng đúng được tạo. Bảng `Rows with errors` ghi đúng số dòng và lý do từng dòng sai | P |
| TC-IMP-04 | Đổi tên một cột tiêu đề | Báo cột nào phải tên gì, không tạo đơn nào | P |
| TC-IMP-05 | File mẫu chưa điền dòng nào | `The file has no orders.` | P |
| TC-IMP-06 | File `.txt` đổi đuôi `.xlsx` | `The file could not be read. Use the .xlsx template.` | P |
| TC-IMP-07 | `expired@kargo.vn` import file đúng | `Set a default pickup address before importing orders.` | P |

## 7. Sửa, đổi, hủy đơn trước khi lấy hàng

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-CHG-01 | Đơn `Draft`: `Edit order`, đổi cân nặng, lưu | Phí tính lại, mã vận đơn giữ nguyên | P |
| TC-CHG-02 | Đơn `Draft`: bấm `Send to KARGO` ở trang chi tiết | Chuyển `Pending` | P |
| TC-CHG-03 | Đơn `Pending`: `Edit order` → `Save changes` | Lưu được, vẫn `Pending` | P |
| TC-CHG-04 | Mở sẵn trang sửa đơn `Pending`; Dispatcher xác nhận; Sender mới bấm lưu | Bị chặn, báo đơn đã confirmed; dữ liệu đơn không đổi | P |
| TC-CHG-05 | Đơn `Confirmed`: `Change order` | Không đổi được nơi lấy hàng, có dòng giải thích | P |
| TC-CHG-06 | Không sửa gì, bấm `Review changes` | `You have not changed anything on this order.` | P |
| TC-CHG-07 | Đổi 1 kg thành 2 kg, thêm COD 500,000, bấm `Review changes` | Bảng trước/sau đúng 2 dòng thay đổi; phí 24,570 → 44,270 ₫, chênh +19,700 ₫; đơn thật chưa đổi | P |
| TC-CHG-08 | `Continue editing`, rồi `Review changes`, nhập lý do, `Confirm changes` | Dữ liệu vừa sửa không mất; sau xác nhận báo `Order changed. The new fee now applies.` và có mục `Changes and requests` | P |
| TC-CHG-09 | Hủy đơn `Draft`, `Pending`, `Confirmed` bằng `Cancel order` (3 đơn khác nhau) | Bắt buộc lý do; đơn thành `Cancelled`, lý do nằm trong hành trình, hết nút thao tác | P |
| TC-CHG-10 | Mở hộp thoại hủy rồi bấm `Keep as is`, hoặc phím Esc | Hộp thoại đóng, đơn không đổi | P |
| TC-CHG-11 | Đơn `Confirmed` đã được xếp vào chuyến lấy hàng (mục 8, bước 2) | Mất nút đổi và hủy; hiện dòng nhắc liên hệ KARGO | P |

## 8. Yêu cầu khi KARGO đang giữ hàng

Chạy một kịch bản chung cho 5 đơn. Mỗi tài xế và mỗi xe chỉ chạy **1 chuyến mỗi ca**, tức tối đa 3 chuyến một ngày, nên gom các đơn vào cùng chuyến.

**Dựng dữ liệu:** `shop@acme.test` tạo và gửi 5 đơn D1–D5: đơn chuẩn nhưng **giao tới Cần Thơ, Phường Ninh Kiều** và **COD 300,000** (phí 20,010 ₫).

1. Dispatcher: `/dispatch/orders`, `Confirm` cả 5 đơn.
2. Dispatcher: `/trips` → `New pickup trip`, hôm nay, ca Morning, tài xế Trần Văn Tài, chọn cả 5. **Làm TC-CHG-11 lúc này.**
3. `driver@kargo.vn`: `/my/trips` → `Start trip` → `Picked up` từng đơn.
4. Dispatcher: `/scan`, `Check in` từng mã. Đơn chuyển `In transit`.
5. **Làm TC-REQ-01 đến 04** rồi mới sang bước 6.
6. Dispatcher: `New delivery trip`, ca Afternoon, cả 5 đơn. Tài xế: `Start trip`; D1 `Delivered` (nhập COD 300000 và ảnh); D2–D5 `Could not deliver`.
7. Dispatcher: `/scan` `Check in` lại D2–D5. **Làm TC-REQ-05 trở đi.**

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-REQ-01 | Sau bước 4, mở D1 | Có thẻ `Delivery` với `Change recipient or COD` và `Return to me`; chưa có `Deliver again` | P |
| TC-REQ-02 | D1: `Return to me`, nhập lý do, gửi | Hiện đang chờ KARGO trả lời; hai nút yêu cầu biến mất; Dispatcher không thấy D1 trong danh sách xếp chuyến giao | P |
| TC-REQ-03 | D1: `Withdraw request` | Yêu cầu ghi `Withdrawn`; gửi yêu cầu khác được ngay | P |
| TC-REQ-04 | D1: gửi lại `Return to me`; Dispatcher vào `/dispatch/order-requests` bấm `Reject` kèm lý do | Sender thấy `Rejected` và `KARGO: <lý do>`; đơn vẫn `In transit` | P |
| TC-REQ-05 | Sau bước 7, mở Overview | Báo 4 đơn giao thất bại cần trả lời; link mở đúng danh sách `Delivery failed` | P |
| TC-REQ-06 | D2: `Deliver again`, chọn ngày mai, ghi chú "Gọi trước 30 phút" | Áp dụng ngay, không cần duyệt; hiện lại ngày và ghi chú; ô ngày chỉ cho chọn từ hôm nay tới 7 ngày sau | P |
| TC-REQ-07 | D3: `Change recipient or COD`, đổi COD thành 500,000, nhập lý do, `Check the new fee` | Phí 20,010 → 22,010 ₫, chênh +2,000 ₫; nút đổi thành `Send request`; chưa gửi gì | P |
| TC-REQ-08 | D3: ở màn xem phí, sửa COD thành 600,000 rồi bấm `Send request` | Chưa gửi: hiện lại phí mới 23,010 ₫ để xem trước. Bấm lần nữa mới gửi | P |
| TC-REQ-09 | Dispatcher `Approve` yêu cầu của D3 | COD và phí trên đơn đổi theo; Sender thấy `Approved` | P |
| TC-REQ-10 | D4: `Return to me`, Dispatcher `Approve` | Đơn chuyển `Returning`; cước chiều đi vẫn giữ nguyên | P |
| TC-REQ-11 | D5: không làm gì. Tải lại Overview | Còn 1 đơn cần trả lời | P |
| TC-REQ-12 | Dispatcher xếp D2–D5 vào chuyến giao ca Night | Dòng D2 hiện lời nhắn giao lại của Sender; tài xế cũng thấy trong chuyến | P |
| TC-REQ-13 | Tài xế `Start trip`; Sender mở D2 | `Out for delivery`; không còn nút yêu cầu nào | P |
| TC-REQ-14 | Tài xế: D4 `Returned to sender`; D5 `Could not deliver` lần 2. Hôm sau chạy tiếp và thất bại lần 3 | D4 thành `Returned`. D5: lần 2 về `Delivery failed`, lần 3 tự chuyển `Returning` | P |
| TC-REQ-15 | Đơn khác: tài xế `Could not pick up` 3 lần ở 3 chuyến lấy | Lần 1 và 2 vẫn `Confirmed`, Sender đổi hoặc hủy lại được; lần 3 thành `Cancelled` | P |

## 9. Khiếu nại (`/complaints`)

Dùng đơn D1 đã giao ở mục 8, hoặc đơn `Delivered` trong vòng 7 ngày.

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-CMP-01 | Đơn `Draft`, `Pending`, `Rejected`, `Cancelled` | Không có nút `File a complaint` | P |
| TC-CMP-02 | `sender@kargo.vn`: mở đơn mã `A4NOV…` (giao 30/11/2026), rồi gõ `/complaints/new?order=<mã>` | Không có nút; gõ URL thì bị trả về đơn, báo `The 7-day complaint period of this order has ended.` | P |
| TC-CMP-03 | D1: `File a complaint`, loại `Damaged`, đòi 200,000, đính 2 ảnh | Báo đã gửi kèm mã khiếu nại; trạng thái mở; mở xem được cả 2 tệp | P |
| TC-CMP-04 | Gửi tiếp khiếu nại `Damaged` cho đơn đó | `This order already has an open complaint of this type.` Loại khác thì gửi được | P |
| TC-CMP-05 | Bỏ trống mô tả; số tiền âm; đính 4 tệp; tệp `.txt` đổi đuôi `.pdf` | Từng lỗi báo rõ; 4 tệp: `Attach at most 3 files.`; tệp giả: `The file content is not a valid PDF, PNG or JPG document.` | P |
| TC-CMP-06 | Khiếu nại `Wrong COD amount` trên D1, rồi xem `/sender/cash-flow` | Đơn D1 ở cột `Where the COD is` thành `On hold` | P |
| TC-CMP-07 | Admin `/admin/complaints`: chấp nhận khiếu nại `Damaged`, duyệt 150,000 | Sender thấy đã chấp nhận, số tiền duyệt, bồi thường `Being processed` | P |
| TC-CMP-08 | Admin từ chối khiếu nại `Wrong COD amount` kèm lý do | Sender thấy lý do; D1 hết `On hold`; Admin không xử lý lại được | P |
| TC-CMP-09 | `sender@kargo.vn` khiếu nại một đơn `Delivered` còn hạn, đòi 10,000; Admin duyệt đủ; Accountant `/receivables/compensations` bấm `Book on invoice` cho ACC3-DEMO-ISSUED | Sender thấy `Credited` và link hóa đơn; hóa đơn có thêm điều chỉnh -10,000 ₫ và số còn nợ giảm | P |

## 10. Tài khoản ngân hàng và thay đổi pháp lý

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-BNK-01 | `shop@acme.test`, `/sender/bank-accounts` | Số tài khoản bị che, chỉ còn 4 số cuối; đúng 1 cái `Default` | P |
| TC-BNK-02 | `Add bank account`: số tài khoản 5 chữ số; rồi tệp giả PDF | Bị chặn; tệp giả báo nội dung không hợp lệ | P |
| TC-BNK-03 | Gửi yêu cầu đúng, `Send for review` | Dòng mới `Being checked`; các nút thêm, sửa bị khóa; hiện báo COD bị tạm giữ ở Overview, Profile, Balance | P |
| TC-BNK-04 | Accountant `/bank-verifications`: mở tệp, `Reject` kèm lý do | Sender thấy `Your last bank account request was rejected.` và lý do; hết tạm giữ; tài khoản cũ vẫn `Default` | P |
| TC-BNK-05 | Gửi lại, Accountant `Approve` | Tài khoản mới thành `Default`, cái cũ `Not in use`; Profile đổi theo và có dòng lịch sử | P |
| TC-BNK-06 | Bấm `Use this account` ở tài khoản cũ | Vẫn phải gửi giấy tờ và chờ duyệt, không đổi ngay | P |
| TC-LEG-01 | `shop@acme.test`, `/sender/account-changes`: đổi người đại diện, đính tệp, gửi | Lịch sử có dòng `PENDING`; Profile chưa đổi; COD bị tạm giữ | P |
| TC-LEG-02 | Gửi thêm yêu cầu pháp lý nữa | `You already have a pending request of this type.` | P |
| TC-LEG-03 | Admin `/admin/account-requests` duyệt | Profile đổi; hết tạm giữ; có dòng lịch sử `APPROVE_LEGAL_CHANGE` | P |
| TC-LEG-04 | `individual@kargo.vn`: nâng cấp doanh nghiệp với mã số thuế `123` | Bị chặn vì sai dạng (10 số, hoặc 10 số-3 số) | P |
| TC-LEG-05 | Nâng cấp với mã số thuế `0101234567` (của Acme); Admin duyệt | Admin bị báo mã số thuế đã có khách khác dùng; yêu cầu vẫn chờ | P |
| TC-LEG-06 | Admin từ chối; Sender gửi lại với `0312345678`; Admin duyệt | Thành doanh nghiệp: Profile có mã số thuế, form nâng cấp biến mất | P |

## 11. Hợp đồng và bảng giá (`/sender/contract`)

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-CON-01 | `shop@acme.test` | Bảng giá `PT-2026-VIP`; lấy từ Đồng bằng sông Cửu Long: dòng cùng vùng 16,200 / 25,900 / 45,400 / 89,100; Đông Nam Bộ 23,400 / 37,400 / 65,500 / 128,700 | P |
| TC-CON-02 | `sender@kargo.vn` (trước hết 31/12/2026) | HD-2026-001 `In effect`, có điều khoản và phụ lục PL-01/HD-2026-001 | P |
| TC-CON-03 | `expired@kargo.vn` | HD-TEST-21 `Not in effect`, báo áp dụng giá công khai; bảng giá `PT-2026-STD` | P |
| TC-CON-04 | Tài khoản mới ở TC-REG-04 | Báo chưa có hợp đồng, vẫn xem được giá công khai | P |
| TC-CON-05 | Đổi vùng lấy, bấm `Show prices`; chuyển Standard và Express | Giá đổi theo, vùng đang chọn được giữ lại | P |

## 12. Tiền: hóa đơn, số dư COD, dòng tiền, Overview

### 12.1 Hóa đơn (`/sender/invoices`, dùng `sender@kargo.vn`)

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-INV-01 | Mở danh sách | ACC3-DEMO-ISSUED `Overdue`, ACC3-DEMO-PAID `Paid`; `Left to pay` bằng tổng cột còn nợ; `Credit left` là dấu gạch | P |
| TC-INV-02 | Mở ACC3-DEMO-ISSUED | Tổng, điều chỉnh, đã trả, còn nợ khớp nhau; bảng đơn cộng lại bằng tổng hóa đơn | P |
| TC-INV-03 | Mở ACC3-DEMO-PAID | Còn nợ 0; có điều chỉnh và khoản đã nhận; không có form gửi chứng từ | P |
| TC-INV-04 | Ở hóa đơn còn nợ: số tiền lớn hơn còn nợ; ngày mai; thiếu tệp | Bị chặn từng trường hợp | P |
| TC-INV-05 | Gửi chứng từ 20,000 ₫ với tệp thật | `Saved.` Chứng từ `Being checked`, form ẩn đi, số còn nợ **chưa** giảm; danh sách ghi `Payment slip being checked` | P |
| TC-INV-06 | Accountant `/receivables/payment-proofs` bấm `Reject` kèm lý do | `Not accepted` và lý do; gửi lại được | P |
| TC-INV-07 | Gửi lại, Accountant `Confirm and record payment` | `Confirmed`; còn nợ giảm đúng 20,000 ₫; `Payments received` có thêm dòng | P |
| TC-INV-08 | `sender2@kargo.vn` mở ACC3-DEMO-PARTIAL | Đã trả một phần, có điều chỉnh tăng 5,000 ₫ | P |

### 12.2 Số dư COD (`/sender/cod`, dùng `sender@kargo.vn`)

Số tiền dưới đây đúng khi DB mới tạo và chưa ai thao tác phần COD.

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-COD-01 | Mở trang | `Ready to be paid to you` 0 ₫; `With courier` 6,800,000 ₫; `Received by KARGO` 350,000 ₫; chưa có bảng kê (bảng nháp không được hiện) | P |
| TC-COD-02 | Accountant `/accountant/settlements`: mở bảng kê tháng 11 của Mekong, `Close statement` | Sender thấy bảng kê `Awaiting transfer`: COD 350,000, phí 53,928, thực nhận **296,072 ₫**; số dư 296,072 ₫ | P |
| TC-COD-03 ⚠️ | Ở Transactions, xem từng thẻ `COD`, `Fees`, `Compensation and adjustments` | Cước -53,928 ₫ nằm trong `Fees` | P |
| TC-COD-04 | Mở chi tiết bảng kê | Có dòng COD và dòng cước; cộng lại bằng `Net payout`; số tài khoản bị che | P |
| TC-COD-05 ⚠️ | Sender gửi yêu cầu đổi ngân hàng (đang tạm giữ); Accountant bấm `Record bank transfer` cho bảng kê trên | Accountant bị chặn vì COD đang tạm giữ | P |
| TC-COD-06 | Xử lý xong yêu cầu ngân hàng rồi ghi nhận chuyển khoản, mã `CK-001`. Nếu TC-COD-05 đã lỡ chuyển được thì kiểm tra luôn trên giao dịch đó | Bảng kê `Paid to you`; số dư về 0; có giao dịch -296,072 ₫ kèm mã CK-001 | P |
| TC-COD-07 | Tìm theo `CK-001`; lọc theo loại; đặt ngày bắt đầu sau ngày kết thúc | Lọc đúng; ngày sai: `The start date must be before the end date.` và về 30 ngày gần nhất | P |
| TC-COD-08 | `Export to Excel` khi đang lọc | File mở được, số dòng khớp màn hình, cột tiền là số | P |
| TC-COD-09 ⚠️ | `sender2@kargo.vn`: Accountant thêm điều chỉnh +10,000 vào bảng kê tháng 11 (nháp), đóng bảng kê; Sender mở chi tiết | Có dòng điều chỉnh; các dòng cộng lại bằng `Net payout` | P |

### 12.3 Dòng tiền và Overview

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-CF-01 | `/sender/cash-flow` | Không có đơn Draft, Pending, Rejected, Cancelled; đơn đang đi chưa có `COD minus your fee` | P |
| TC-CF-02 | Lọc lần lượt theo mã, dịch vụ, trạng thái, nơi giữ COD, ngày; kết hợp 2 điều kiện; `Reset` | Kết quả và 4 ô tổng đổi theo; sang trang vẫn giữ lọc | P |
| TC-CF-03 | Tính tay: tổng COD đã thu trừ tổng cước | Bằng ô `COD minus your fees` | P |
| TC-CF-04 | Ở trang Balance bấm `With courier` | Mở báo cáo đã lọc sẵn, tổng COD thu bằng số vừa bấm | P |
| TC-CF-05 | `Export to Excel` khi có lọc | Đúng số dòng của bộ lọc, gồm cả các trang sau | P |
| TC-DSH-01 | `/sender`: bấm `Last 7 days`, `Last 30 days`, `Last 90 days` | Số liệu, biểu đồ, danh sách đơn đổi theo; kỳ 90 ngày gộp theo tháng | P |
| TC-DSH-02 | Cộng các dòng ở `Where your orders are` | Bằng `Orders created` | P |
| TC-DSH-03 | Đặt kỳ hơn 1 năm; ngày bắt đầu sau ngày kết thúc | `Choose a period of at most one year.`; `The start date must be before the end date.` | P |
| TC-DSH-04 | Tài khoản mới chưa có đơn | Trang không lỗi, có hướng dẫn tạo đơn | P |
| TC-DSH-05 | `Export to Excel` | Sheet Summary khớp các ô số liệu; sheet Orders đủ đơn trong kỳ | P |

## 13. Phân quyền và lỗi chung

| Mã | Các bước | Kết quả mong đợi | KQ |
|---|---|---|---|
| TC-SEC-01 | `sender2@kargo.vn` dán URL của `sender@kargo.vn`: đơn, nhãn `/orders/<mã>/label`, khiếu nại, hóa đơn, bảng kê | Tất cả ra `Page not found`, không lộ dữ liệu | P |
| TC-SEC-02 | Sender mở `/dispatch/orders`, `/finance`, `/admin/complaints`, `/bank-verifications` | Trang báo không có quyền | P |
| TC-SEC-03 | Dispatcher mở `/orders`, `/sender` | Trang báo không có quyền | P |
| TC-SEC-04 | Chưa đăng nhập, mở `/orders` | Về trang đăng nhập; đăng nhập xong thì luôn vào Overview | P |
| TC-SEC-05 | Gửi tệp lớn hơn 5 MB ở form ngân hàng hoặc khiếu nại | Trang `File Too Large`. Nếu trình duyệt báo mất kết nối thì ghi `F` | P |
| TC-SEC-06 | Mở các trang chính trên màn hình rộng 375 px | Menu mở và đóng được, bảng cuộn ngang trong khung, không tràn trang | P |

---

## 14. Lỗi đã sửa

| TC | Hiện tượng | Cách sửa |
|---|---|---|
| TC-COD-05 | Kế toán vẫn chuyển khoản được khi COD đang tạm giữ | Chặn, báo `COD payouts to this sender are on hold until their pending bank or legal change is reviewed.` |
| TC-COD-05 | Tiền vào tài khoản mới dù kỳ đã bắt đầu trước khi đổi | Trả vào tài khoản ghi trên bảng kê, là tài khoản có hiệu lực khi kỳ bắt đầu |
| TC-COD-03 | Cước nằm ở `Compensation and adjustments`, thẻ `Fees` trống | Cước giao và cước hoàn tính vào `Fees` |
| TC-COD-09 | Điều chỉnh và chuyển kỳ không hiện với Sender | Hiện đủ dòng kèm ghi chú, thêm dòng `Adjustments` ở phần Payout |
| TC-AUTH-07 | Ba mục trên header ra 404 | Trỏ về trang có thật; ẩn chuông tới khi có trang thông báo |

## 15. Phải sửa DB mới test được

Chỉ làm trên máy dev, và chạy lệnh trả lại sau khi xong. Chưa có màn hình Hợp đồng và Vùng phục vụ để chỉnh những thứ này.

**[P] TC-DB-01. Vượt hạn mức COD.** Tạo đơn chuẩn với COD 1,500,000 rồi gửi → `The COD amount is over the per-order limit in your contract.` Lưu nháp thì được, kèm cảnh báo chưa gửi được.

```sql
UPDATE contract SET cod_limit_per_order = 1000000 WHERE contract_no = 'HD-10';
-- trả lại
UPDATE contract SET cod_limit_per_order = NULL WHERE contract_no = 'HD-10';
```

**[P] TC-DB-02. Tài khoản bị khóa.** Overview báo `Your account is suspended.`; vẫn xem được dữ liệu cũ; tạo và gửi đơn bị chặn.

```sql
UPDATE customer SET status = 'SUSPENDED' WHERE code = 'C10';
-- trả lại
UPDATE customer SET status = 'ACTIVE' WHERE code = 'C10';
```

**[P] TC-DB-03. Có hạn mức công nợ.** Ở `/sender/invoices` của `sender@kargo.vn`, `Credit left` = 5,000,000 − còn nợ − chưa vào hóa đơn. Làm trước hết 31/12/2026.

```sql
UPDATE contract SET credit_limit = 5000000 WHERE contract_no = 'HD-2026-001';
-- trả lại
UPDATE contract SET credit_limit = 0 WHERE contract_no = 'HD-2026-001';
```

**[P] TC-DB-04. Phường ngoài vùng phục vụ** (Phường Thủ Dầu Một, mã 25747). Giao tới đó: gửi bị chặn, lưu nháp được. Lấy từ đó: báo mang hàng tới trung tâm phân loại gần nhất. Thêm địa chỉ ở đó: lưu được nhưng có cảnh báo và không đặt mặc định được.

```sql
-- ghi lại kết quả câu này trước khi xóa
SELECT id, network_version_id, ward_id, hub_id FROM service_area WHERE ward_id = 25747;
DELETE FROM service_area WHERE ward_id = 25747;
-- trả lại, thay bằng giá trị đã ghi
INSERT INTO service_area (id, network_version_id, ward_id, hub_id) VALUES (<id>, <network_version_id>, 25747, <hub_id>);
```

## 16. Chưa có trong bộ này

- API `/api/v1/sender/orders/{mã}/change-requests`: có code nhưng không màn hình nào của Sender gọi tới.
- Không có bảng giá hiệu lực: phải cho hết hạn bảng giá mẫu, ảnh hưởng cả nhóm nên bỏ qua.
- Link xác thực quá 24 giờ, gửi email thật, và tải nặng nhiều người dùng.
