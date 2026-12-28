# SND-1 Quản lý hồ sơ và tài khoản khách hàng

**Tác nhân:** Sender (tự đăng ký); Admin xác minh thông tin pháp lý và duyệt nâng cấp `BUSINESS`; Accountant xác minh tài khoản ngân hàng.

## Cách làm

1. Khách tự đăng ký tại trang công khai `/register`: họ tên, email, số điện thoại, mật khẩu. Hệ thống tạo khách hàng loại `INDIVIDUAL`, trạng thái Chờ xác thực, và gửi link xác thực email.
2. Khách bấm link xác thực: tài khoản chuyển sang Hoạt động, đăng nhập được và tạo đơn ngay theo bảng giá công khai (ACC-1).
3. Sender tự cập nhật thông tin được phép: người liên hệ (khách doanh nghiệp), số điện thoại, email liên hệ. Email đăng nhập không đổi.
4. Quản lý danh sách địa chỉ lấy hàng thường xuyên: thêm, sửa, ngừng dùng, đặt địa chỉ mặc định; chọn tỉnh và xã/phường từ danh mục của ADM-1.
5. Xem thông tin chỉ đọc: bảng giá đang áp dụng (bảng giá công khai, hoặc bảng giá của hợp đồng nếu có), hợp đồng, phụ lục và điều khoản (nếu có).
6. Khai báo tài khoản ngân hàng nhận tiền COD; Accountant xác minh trước khi có hiệu lực (ACC-4).
7. Tùy chọn **nâng cấp lên `BUSINESS`**: gửi yêu cầu kèm tên doanh nghiệp, mã số thuế, người đại diện và giấy đăng ký kinh doanh; trạng thái Chờ xác minh; Admin duyệt hoặc từ chối kèm lý do. Duyệt thì khách thành `BUSINESS`, vẫn dùng bảng giá công khai cho đến khi có hợp đồng.
8. Khách `BUSINESS` muốn giá riêng hoặc trả sau thì liên hệ để Admin lập hợp đồng ở ADM-2. Hợp đồng kích hoạt thì gắn vào tài khoản Sender có sẵn, không tạo tài khoản mới.
9. Với thông tin cần xác minh (tên khách hàng, mã số thuế, người đại diện, tài khoản ngân hàng): gửi yêu cầu thay đổi kèm giấy tờ, trạng thái Chờ xác minh; Admin hoặc Accountant duyệt hoặc từ chối; Sender xem kết quả; thay đổi được duyệt có hiệu lực và ghi lịch sử.

## Đầu vào

Thông tin đăng ký, thông tin liên hệ, địa chỉ lấy hàng (tỉnh, xã/phường), tài khoản ngân hàng, yêu cầu nâng cấp hoặc thay đổi kèm giấy tờ.

## Đầu ra

Tài khoản Sender đã xác thực, hồ sơ đã cập nhật, danh sách địa chỉ có địa chỉ mặc định, kết quả duyệt nâng cấp và thay đổi, lịch sử thay đổi.

## Quy tắc và ngoại lệ

- Email đăng nhập là duy nhất trong toàn hệ thống. Chưa xác thực email thì không đăng nhập được; link xác thực hết hạn sau 24 giờ và gửi lại được.
- Giới hạn số lần đăng ký và gửi lại link theo IP để chống tạo tài khoản rác.
- Mỗi loại yêu cầu (nâng cấp/pháp lý, ngân hàng) chỉ có một yêu cầu Chờ xác minh tại một thời điểm.
- Khi còn yêu cầu Chờ xác minh, giải ngân COD cho khách bị khóa đến khi có kết quả duyệt.
- Đã là `BUSINESS` thì không tự chuyển ngược về `INDIVIDUAL`.
- Địa chỉ lấy hàng ngoài vùng phục vụ thì cảnh báo và không cho đặt làm mặc định.
- Chưa có tài khoản ngân hàng thì vẫn tạo được đơn COD, nhưng tiền COD được giữ lại đến khi có tài khoản.
- Đổi tài khoản ngân hàng thì kỳ đối soát đang chạy và kỳ đã chốt vẫn trả vào tài khoản cũ.
- Hợp đồng hết hạn hoặc tạm ngưng: Sender quay về bảng giá công khai, mất quyền trả sau, vẫn xem được dữ liệu cũ.
- Khách hàng bị Admin khóa (tạm ngưng hoặc chấm dứt): vẫn đăng nhập xem dữ liệu cũ nhưng không tạo được đơn mới.

## Thay đổi so với bản trước

- **[Sửa]** Bỏ quy tắc "không có đăng ký tự do" và việc ADM-2 tự tạo tài khoản. Sender tự đăng ký, mặc định `INDIVIDUAL`; ADM-2 chỉ gắn hợp đồng vào tài khoản có sẵn.
- **[Bổ sung]** Khóa giải ngân COD khi thông tin pháp lý hoặc tài khoản ngân hàng đang chờ duyệt.
- **[Bổ sung]** Bảng giá công khai (ACC-1) cho Sender không có hợp đồng.
- **[Bổ sung]** Luồng nâng cấp `BUSINESS` không bắt buộc, dùng chung luồng duyệt thay đổi pháp lý.
- **[Giữ]** Địa chỉ chỉ có hai cấp: tỉnh và xã/phường (từ 01/07/2025 bỏ cấp huyện); danh mục lấy từ API dữ liệu mới (34 tỉnh).
