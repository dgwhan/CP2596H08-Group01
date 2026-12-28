# KARGO – Logistics Management System

KARGO là hệ thống quản lý vận chuyển cho **khách hàng doanh nghiệp (Sender)**. Sender tạo đơn trên cổng riêng; KARGO xác nhận đơn, gom chuyến, giao hàng, thu hộ COD, đối soát và lập công nợ.

Tài liệu nghiệp vụ gốc: *Quy trình nghiệp vụ Logistics V3*, gồm **21 quy trình** và **4 dashboard**. Mỗi quy trình có mã theo vai trò (`ACC`, `SND`, `DSP`, `ADM`, `EXE`), dùng trong tên nhánh, commit và issue.

## Công nghệ

| Thành phần | Công nghệ |
|---|---|
| Backend | Java, Spring Boot MVC, Spring Data JPA |
| Giao diện | Thymeleaf (render phía server), Bootstrap, Chart.js, Leaflet, html5-qrcode |
| Cơ sở dữ liệu | PostgreSQL, quản lý migration bằng Flyway |
| Bảo mật | Spring Security (form login, session, BCrypt, CSRF) |
| Cache | Redis |
| Triển khai | Docker, docker-compose (app + PostgreSQL + Redis), CI bằng GitHub Actions |
| Kiểm thử | Unit test cho các service nghiệp vụ quan trọng |

## Build và chạy

Yêu cầu: **JDK 25 trở lên**. Không cần cài Maven, dự án dùng Maven Wrapper (`mvnw` / `mvnw.cmd`). Lần chạy đầu sẽ tải thư viện nên mất vài phút.

Chạy app ở chế độ dev (Windows dùng `.\mvnw.cmd`, macOS/Linux dùng `./mvnw`):

```bash
./mvnw spring-boot:run
```

Flyway tự tạo schema theo thứ tự migration. V7.1 nạp 34 tỉnh và 3.321 xã/phường trước V8; không cần chạy seed bằng `psql` hay `run-dev.ps1` riêng.

Flyway tạo bảng và seed dữ liệu trong database đã kết nối, nhưng không tạo database PostgreSQL. Nếu database `logistics` chưa tồn tại, hãy tạo nó trước hoặc dùng Docker Compose để tạo. Khi chạy PostgreSQL cục bộ, tạo database một lần:

```sql
CREATE DATABASE logistics;
```

Với volume PostgreSQL mới, Docker Compose tạo database `logistics` từ cấu hình `POSTGRES_DB`. Chạy app, PostgreSQL và Redis bằng:

```bash
docker compose up -d --build
```

Khi log hiện `Tomcat started on port 8080`, mở http://localhost:8080. Dừng bằng `Ctrl+C`.

Trên Windows, `scripts/run-dev.ps1` chỉ là wrapper tùy chọn; có thể chạy Maven Wrapper trực tiếp.

Build file jar rồi chạy:

```bash
./mvnw clean package
java -jar target/logistics-0.0.1-SNAPSHOT.jar
```

Chạy test:

```bash
./mvnw test
```

Có thể chạy trực tiếp trong IDE bằng hàm `main` của `LogisticsApplication`.

App cần PostgreSQL đang chạy (mặc định `localhost:5432`, database `logistics`, user/mật khẩu `postgres`). Đổi user/mật khẩu bằng biến môi trường `DB_USERNAME`, `DB_PASSWORD`.

### Chạy bằng Docker

Cần bật Docker Desktop trước.

Khi dev, chỉ chạy PostgreSQL và Redis bằng Docker, còn app chạy bằng `mvnw` như trên:

```bash
docker compose up -d db redis
```

Chạy toàn bộ (app + PostgreSQL + Redis):

```bash
docker compose up -d --build
```

Xem log app: `docker compose logs -f app`. Dừng: `docker compose down` (thêm `-v` để xóa luôn dữ liệu database).

## Vai trò và người phụ trách

| Vai trò | Mã vai trò | | Việc chính | Quy trình |
|---|---|---|---|---|
| Accountant | `ACCOUNTANT` |  | Bảng giá và phụ phí, thù lao, công nợ phải thu, COD và đối soát | ACC-1 đến ACC-4, ACC-D |
| Sender | `SENDER` | | Hồ sơ và tài khoản, tạo đơn, đổi/hủy đơn, khiếu nại | SND-1 đến SND-4, SND-D |
| Dispatcher | `DISPATCHER` | | Tài xế, shipper, phương tiện, lịch làm việc, điều phối chuyến, sự cố | DSP-1 đến DSP-4, DSP-D |
| Admin | `ADMIN` |  | Mạng lưới bưu cục, hợp đồng, tài khoản và phân quyền, giải quyết khiếu nại | ADM-1 đến ADM-4, ADM-D |
| Driver / Shipper | `DRIVER`, `SHIPPER` | | Nhận chuyến, lấy hàng, giao, thu và nộp COD, xin nghỉ phép | EXE-1 đến EXE-4 |
| Người nhận | không có tài khoản | | Tra cứu hành trình bằng mã vận đơn | EXE-5 |

Dashboard (`*-D`) chỉ đọc dữ liệu có sẵn, không có trạng thái riêng.

## Thuật ngữ

| Thuật ngữ | Nghĩa |
|---|---|
| Order (đơn hàng) | Bản ghi Sender tạo, có mã vận đơn; gọi là Order cho đến khi được xác nhận |
| Shipment | Order đã được KARGO xác nhận, sẵn sàng điều phối (DSP-3) |
| Trip (chuyến) | Một lượt vận tải gom nhiều Shipment; loại: Lấy hàng, Trung chuyển, Giao hàng |
| Driver / Shipper | Driver lái xe tải, xe trung chuyển (cần bằng lái); Shipper giao chặng cuối theo khu vực bưu cục. Thù lao tính riêng (ACC-2) |
| Vùng phục vụ | Các xã/phường một bưu cục phụ trách (ADM-1) |
| Vùng giá | Nhóm tỉnh hoặc xã/phường dùng tra bảng giá: nội tỉnh, liên tỉnh, liên vùng, vùng xa (ADM-1 khai báo, ACC-1 dùng) |
| Khiếu nại / Sự cố | Khiếu nại do Sender tạo (SND-4); sự cố do KARGO phát hiện hoặc nhân sự báo (DSP-4). Cả hai là bản ghi riêng gắn với đơn, không phải trạng thái đơn |

Địa chỉ chỉ có **hai cấp: tỉnh và xã/phường** (bỏ cấp huyện từ 01/07/2025). Danh mục do Admin import ở ADM-1.

## Vòng đời đơn hàng

Đơn hàng có **13 trạng thái**, trong đó **4 trạng thái kết thúc** (Đã giao, Đã hoàn, Đã hủy, Bị từ chối). Mọi bước chuyển phải theo sơ đồ này; nhảy bước hoặc đổi trạng thái từ trạng thái kết thúc đều bị từ chối.

```mermaid
stateDiagram-v2
    Nhap: Nháp
    ChoXacNhan: Chờ xác nhận
    DaXacNhan: Đã xác nhận
    BiTuChoi: Bị từ chối
    DaPhanChuyen: Đã phân chuyến
    DaLayHang: Đã lấy hàng
    TaiBuuCuc: Tại bưu cục
    DangGiao: Đang giao
    ChoGiaoLai: Chờ giao lại
    DaGiao: Đã giao
    DangHoan: Đang hoàn
    DaHoan: Đã hoàn
    DaHuy: Đã hủy

    [*] --> Nhap: SND-2
    Nhap --> ChoXacNhan: gửi đơn, sinh mã vận đơn (SND-2)
    ChoXacNhan --> DaXacNhan: DSP-3
    ChoXacNhan --> BiTuChoi: DSP-3, bắt buộc lý do
    DaXacNhan --> DaPhanChuyen: gom chuyến (DSP-3)
    DaPhanChuyen --> DaLayHang: quét QR nhận kiện (EXE-1)
    DaLayHang --> TaiBuuCuc: quét nhập (EXE-2)
    TaiBuuCuc --> TaiBuuCuc: trung chuyển nhiều chặng
    DaLayHang --> DangGiao: EXE-3
    TaiBuuCuc --> DangGiao: EXE-3
    DangGiao --> DaGiao: có bằng chứng, sinh COD (EXE-3)
    DangGiao --> ChoGiaoLai: thất bại lần 1-2 (EXE-4)
    ChoGiaoLai --> DangGiao: giao lại
    DangGiao --> DangHoan: thất bại lần 3 (EXE-4)
    ChoGiaoLai --> DangHoan: Sender xin hoàn sớm, Dispatcher duyệt (SND-3)
    DaLayHang --> DangHoan: SND-3, Dispatcher duyệt
    TaiBuuCuc --> DangHoan: SND-3, Dispatcher duyệt
    DangHoan --> DaHoan: Sender nhận lại kiện

    Nhap --> DaHuy: Sender tự hủy
    ChoXacNhan --> DaHuy: Sender tự hủy
    DaXacNhan --> DaHuy: SND-3, Dispatcher duyệt
    DaPhanChuyen --> DaHuy: SND-3, Dispatcher duyệt

    DaGiao --> [*]
    DaHoan --> [*]
    DaHuy --> [*]
    BiTuChoi --> [*]
```

Từ Đã lấy hàng đến Đang giao, Sender chỉ được đổi thông tin người nhận hoặc COD, hoặc hủy kèm hoàn hàng (tính phí chặng hoàn); Dispatcher quyết định (SND-3). Hiện chưa tính phí chặng hoàn, và đơn đang nằm trong chuyến thì phải chờ chuyến kết thúc. Đơn hoàn không phát sinh COD.

## Quy trình theo vai trò

### Accountant: tài chính

| Mã | Quy trình | Điểm chính |
|---|---|---|
| ACC-1 | Quản lý bảng giá và phụ phí | Nháp, chạy thử, phát hành rồi khóa; bậc cân liên tục, không chồng; thiếu cặp vùng thì chặn phát hành. Luôn có đúng một **bảng giá công khai** đang hiệu lực, áp dụng cho Sender không có hợp đồng. Phí = giá theo (vùng đi, vùng đến, dịch vụ, bậc cân) + phụ phí − chiết khấu hợp đồng; trọng lượng tính phí = max(thực, D × R × C / hệ số). **Không tính theo km** |
| ACC-2 | Thù lao tài xế và shipper | Chính sách riêng cho Driver và Shipper; tiền đơn + tiền chuyến + thưởng + phụ cấp − phạt − nợ COD; miễn phạt khi DSP-4 đánh dấu khách quan; chốt kỳ thì chỉ điều chỉnh ở kỳ sau |
| ACC-3 | Công nợ phải thu doanh nghiệp | Chốt kỳ cước, lập hóa đơn, ghi nhận thanh toán một phần, nhắc và đánh dấu quá hạn, bảng đối chiếu, báo cáo tuổi nợ 0-30/31-60/61-90/>90 |
| ACC-4 | Thu hộ COD và đối soát với Sender | A: nhân sự nộp COD, lập phiếu nộp, chênh lệch thành nợ nhân sự. B: đối soát theo kỳ, chốt thì không sửa, chuyển khoản kèm mã giao dịch |
| ACC-D | Dashboard tài chính | Doanh thu, công nợ, COD theo trạng thái, chi phí (thù lao + bồi thường), xuất Excel |

Quy tắc **mỗi đơn thanh toán phí đúng một lần**: đơn có COD đã nộp thì trừ phí vào COD; COD không đủ thì phần thiếu thành phải thu (ACC-3); đơn không COD của hợp đồng trả sau thì lập hóa đơn. Sender không có hợp đồng thì không có trả sau: phí đơn không COD cũng trừ vào kỳ đối soát COD (ACC-4), thiếu thì thành phải thu.

### Sender: khách hàng cá nhân và doanh nghiệp

| Mã | Quy trình | Điểm chính |
|---|---|---|
| SND-1 | Hồ sơ và tài khoản | Tự đăng ký, xác thực email; mặc định khách cá nhân (`INDIVIDUAL`) dùng bảng giá công khai; tùy chọn nâng cấp `BUSINESS` kèm giấy tờ, Admin duyệt; hợp đồng giá riêng không bắt buộc (ADM-2); sổ địa chỉ lấy hàng; thay đổi pháp lý và tài khoản ngân hàng phải qua xác minh, trong lúc chờ thì khóa giải ngân COD; tài khoản ngân hàng mới áp dụng từ kỳ đối soát kế tiếp |
| SND-2 | Tạo đơn và theo dõi | Nhập tay hoặc import Excel (trả dòng lỗi kèm số dòng); chọn ngày, khung giờ lấy hàng; tính phí dự kiến theo ACC-1; mã vận đơn sinh từ sequence trong cùng transaction; in nhãn PDF có QR sau khi được xác nhận |
| SND-3 | Đổi, hủy đơn và xử lý giao thất bại | Đơn Đã xác nhận tự đổi, hủy ngay; hàng đã ở KARGO thì gửi yêu cầu đổi người nhận, COD hoặc hoàn sớm để Dispatcher duyệt; giao thất bại thì nhắn giao lại; tính lại phí và hiển thị chênh lệch; mỗi đơn chỉ một yêu cầu chờ duyệt |
| SND-4 | Khiếu nại và bồi thường | Loại: giao chậm, thất lạc, hư hỏng, sai hàng, sai COD; kèm chứng từ; Admin xử lý ở ADM-4; khiếu nại sai COD tạm giữ đơn khỏi kỳ đối soát |
| Phía Sender của ACC-3, ACC-4 | Hóa đơn và COD | Xem hóa đơn, phiếu điều chỉnh, hạn mức còn lại; gửi chứng từ chuyển khoản chờ Accountant xác nhận; quản lý tài khoản ngân hàng nhận COD; xem số dư, lịch sử giao dịch, bảng kê đối soát; báo cáo dòng tiền từng đơn, xuất Excel |
| SND-D | Dashboard Sender | Chỉ dữ liệu của chính Sender: đơn theo trạng thái, COD chờ và đã thanh toán, xuất Excel |

### Dispatcher: điều phối

| Mã | Quy trình | Điểm chính |
|---|---|---|
| DSP-1 | Tài xế, shipper, phương tiện | Hồ sơ nghiệp vụ (bằng lái, năng lực, khu vực); biển số và số bằng lái duy nhất; job hằng ngày cảnh báo giấy tờ sắp hết hạn (mặc định 30 ngày), hết hạn thì gắn cờ Không đủ điều kiện; không xóa nguồn lực đã có chuyến |
| DSP-2 | Lịch làm việc | Lập lịch tuần/tháng theo bưu cục, kiểm tra trùng ca và số người tối thiểu; nghỉ phép, đổi ca; sửa sau công bố tạo phiên bản mới |
| DSP-3 | Tiếp nhận, gom chuyến, phân công | Xác nhận hoặc từ chối đơn; gom Shipment thành Trip; kiểm tra lịch, giấy tờ, tải trọng, trùng lịch; Trip: Nháp, Đã phân công, Sẵn sàng, Đang chạy, Hoàn thành, Hủy |
| DSP-4 | Giám sát và xử lý sự cố | Cảnh báo quá hạn, đứng yên, quét sai; phân loại và mức độ; đóng sự cố kèm nguyên nhân gốc và cờ khách quan/chủ quan (căn cứ miễn phạt ở ACC-2) |
| DSP-D | Dashboard vận hành | Số chuyến, hiệu suất xe và nhân sự, chuyến trễ, sự cố, xuất Excel |

### Admin: quản trị

| Mã | Quy trình | Điểm chính |
|---|---|---|
| ADM-1 | Mạng lưới bưu cục và vùng phục vụ | Bưu cục, danh mục tỉnh và xã/phường, gán vùng phục vụ, vùng giá, tuyến trung chuyển; công bố theo phiên bản có ngày hiệu lực; không xóa bưu cục còn hàng hoặc còn tuyến |
| ADM-2 | Hợp đồng và khách hàng doanh nghiệp | Duyệt yêu cầu nâng cấp `BUSINESS` và thay đổi pháp lý từ SND-1; lập hợp đồng cho Sender `BUSINESS` đã xác minh: chọn bảng giá, chiết khấu, điều khoản thanh toán; duyệt hai cấp (Accountant thẩm định, Admin phê duyệt); kích hoạt thì gắn hợp đồng vào tài khoản Sender có sẵn |
| ADM-3 | Nhân viên và phân quyền | Tài khoản cho mọi vai trò, phạm vi dữ liệu theo chi nhánh; khóa/mở bắt buộc lý do; luôn còn ít nhất một Admin hoạt động |
| ADM-4 | Giải quyết khiếu nại và bồi thường | Thu thập chứng cứ (trạng thái, lần quét, bằng chứng giao, sự cố, COD); duyệt theo ngưỡng; chuyển Accountant hạch toán |
| ADM-D | Dashboard quản trị | Bưu cục, tài khoản, hợp đồng, khiếu nại theo trạng thái, xuất Excel |

### Hiện trường (EXE)

| Mã | Quy trình | Điểm chính |
|---|---|---|
| EXE-1 | Lấy hàng tại Sender | Quét QR từng kiện, đơn sang Đã lấy hàng; không lấy được thì tạo sự cố DSP-4; quá giờ hẹn thì đánh dấu Trễ lấy |
| EXE-2 | Quét nhập và xuất bưu cục | Nhân viên bưu cục là tài khoản Dispatcher gắn với một bưu cục; chặn quét nhập trùng, quét xuất khi chưa nhập, mã đã hủy; lỗi quét thành cảnh báo DSP-4 |
| EXE-3 | Giao thành công và thu COD | Bắt buộc bằng chứng (ảnh hoặc OTP); xác nhận số COD đã thu, sinh bản ghi COD cho ACC-4 |
| EXE-4 | Giao thất bại, giao lại, hoàn hàng | Tối đa 3 lần thử; lần 3 thì Đang hoàn và tạo sự cố DSP-4 |
| EXE-5 | Tra cứu công khai và thông báo | Không cần đăng nhập; che số điện thoại và địa chỉ đầy đủ; giới hạn tra cứu theo IP; email có thử lại, không làm dừng xử lý đơn |

## Quan hệ giữa các quy trình

Dùng để xếp thứ tự làm và thống nhất giao diện giữa các thành viên.

| Quy trình nguồn | Quy trình dùng | Dữ liệu chuyển giao |
|---|---|---|
| ADM-1 | ACC-1, SND-1, SND-2, DSP-3 | Vùng giá, danh mục xã/phường, vùng phục vụ, tuyến trung chuyển |
| ACC-1 | ADM-2, SND-2, SND-3 | Bảng giá đã phát hành, công thức tính phí dự kiến |
| SND-1 | ADM-2, ACC-4 | Yêu cầu nâng cấp `BUSINESS` và thay đổi pháp lý chờ duyệt, tài khoản ngân hàng chờ xác minh, cờ khóa giải ngân COD |
| ADM-2 | SND-1, SND-2, ACC-3, ACC-4 | Kết quả duyệt pháp lý, hợp đồng hiệu lực, điều khoản thanh toán, chu kỳ chốt cước và đối soát, chiết khấu |
| SND-2, SND-3 | DSP-3 | Đơn Chờ xác nhận, yêu cầu đổi hoặc hủy chờ duyệt |
| DSP-1, DSP-2 | DSP-3, ACC-2 | Nhân sự và xe đủ điều kiện, lịch làm việc, số ca |
| DSP-3 | EXE, SND-D | Chuyến đã phân công, danh sách điểm dừng |
| EXE | ACC-4, ACC-2, SND-D, DSP-4 | Kết quả giao, bằng chứng, bản ghi COD, số lần thất bại, cảnh báo bất thường |
| DSP-4 | ACC-2, ADM-4 | Đánh dấu lỗi khách quan, lịch sử sự cố |
| SND-4 | ADM-4, ACC-3, ACC-4 | Khiếu nại, kết quả bồi thường được hạch toán |
| ACC-4 | ACC-2, ACC-3 | Nợ COD của nhân sự; phần phí vượt COD chuyển thành phải thu |

## Nền tảng chung

Không tính vào các quy trình nhưng mọi chức năng đều phụ thuộc; Duy làm cùng ADM-3.

- **Đăng nhập:** form login của Spring Security, mật khẩu băm BCrypt, session và cookie, bảo vệ CSRF cho mọi form Thymeleaf. Sau đăng nhập chuyển tới trang chủ theo vai trò; truy cập sai quyền hiện trang 403. Trang tra cứu công khai (EXE-5) và trang đăng ký Sender (SND-1) là hai ngoại lệ duy nhất.
- **Nhật ký hoạt động:** mọi thay đổi trạng thái đơn, tiền, phân công, hợp đồng, quyền hạn ghi vào `audit_log` (người làm, thời điểm, đối tượng, giá trị cũ, giá trị mới). Chỉ thêm, không sửa, không xóa.

### Phân quyền

| Vai trò | Được dùng |
|---|---|
| `ADMIN` | ADM-1 đến ADM-4, ADM-D; xem ACC-1 và DSP-1 ở chế độ đọc |
| `DISPATCHER` | DSP-1 đến DSP-4, DSP-D; EXE-2 tại bưu cục được gán; duyệt SND-2 và SND-3 |
| `DRIVER`, `SHIPPER` | Chuyến của mình (DSP-3), EXE-1 đến EXE-4, nộp COD (ACC-4 giai đoạn A), phiếu lương của mình (ACC-2), nghỉ phép và đổi ca (DSP-2) |
| `ACCOUNTANT` | ACC-1 đến ACC-4, ACC-D; thẩm định ADM-2; xác minh ngân hàng ở SND-1; hạch toán bồi thường ở ADM-4 |
| `SENDER` | SND-1 đến SND-4, SND-D, chỉ trên dữ liệu của chính Sender |
| Công khai | EXE-5, đăng ký Sender (SND-1) |

## Cấu trúc thư mục

Chia theo module nghiệp vụ (package by feature). Mỗi module có đủ `controller`, `service`, `repository`, `entity`, `dto`; thư mục template Thymeleaf cũng chia theo cùng tên module.

```text
logistics-management/
├── pom.xml
├── Dockerfile
├── docker-compose.yml              # app + PostgreSQL + Redis
├── README.md
├── .github/workflows/ci.yml        # build + test mỗi lần push
└── src/
    ├── main/
    │   ├── java/com/example/logistics/
    │   │   ├── LogisticsApplication.java
    │   │   ├── config/             # SecurityConfig, WebMvcConfig, SchedulingConfig, MailConfig, CacheConfig
    │   │   ├── common/
    │   │   │   ├── audit/          # AuditLog, AuditService
    │   │   │   ├── exception/      # BusinessException, GlobalExceptionHandler
    │   │   │   └── util/           # MoneyUtil, WaybillGenerator, QrCodeUtil, ExcelUtil, PdfUtil
    │   │   ├── security/           # Role, CustomUserDetailsService, LoginSuccessHandler
    │   │   ├── user/               # User, UserController, UserService (nền tảng chung)
    │   │   │
    │   │   ├── order/              # MEMBER 1
    │   │   │   ├── controller/     # CustomerController, OrderController, PickupRequestController
    │   │   │   ├── service/        # CustomerService, OrderCreationService, FeeCalculatorService,
    │   │   │   │                   # OrderImportService, LabelService, PickupService
    │   │   │   ├── repository/     # CustomerRepository, AddressRepository, OrderRepository, PickupRequestRepository
    │   │   │   ├── entity/         # Customer, Address, ShipmentOrder, OrderItem, PickupRequest
    │   │   │   └── dto/            # OrderForm, OrderView, FeeBreakdown, ImportResult
    │   │   │
    │   │   ├── fleet/              # MEMBER 2
    │   │   │   ├── controller/     # DriverController, VehicleController, TripController, DispatchController
    │   │   │   ├── service/        # DriverService, VehicleService, DocumentExpiryJob, TripService,
    │   │   │   │                   # AssignmentService, RouteSuggestionService
    │   │   │   ├── repository/     # DriverRepository, VehicleRepository, TripRepository, DocumentRepository
    │   │   │   ├── entity/         # Driver, Vehicle, DriverDocument, VehicleDocument, Trip, TripStop
    │   │   │   └── dto/            # TripForm, AssignmentForm, RouteSuggestion
    │   │   │
    │   │   ├── delivery/           # MEMBER 3
    │   │   │   ├── controller/     # HubController, ScanController, DriverTripController, TrackingController (công khai)
    │   │   │   ├── service/        # HubService, ScanService, OrderStatusMachine, DeliveryService,
    │   │   │   │                   # RedeliveryService, TrackingService, NotificationService
    │   │   │   ├── repository/     # HubRepository, TransitRouteRepository, ScanEventRepository, DeliveryAttemptRepository
    │   │   │   ├── entity/         # Hub, TransitRoute, ScanEvent, DeliveryStatusHistory, DeliveryAttempt, DeliveryProof
    │   │   │   └── dto/            # ScanRequest, StatusUpdateForm, TrackingView
    │   │   │
    │   │   └── finance/            # MEMBER 4
    │   │       ├── controller/     # PriceTableController, CodController, ReconciliationController,
    │   │       │                   # PayrollController, DashboardController
    │   │       ├── service/        # PriceTableService, CodService, ReconciliationService,
    │   │       │                   # PayrollService, ReportService
    │   │       ├── repository/     # PriceTableRepository, CodRepository, StatementRepository, PayrollRepository
    │   │       ├── entity/         # PriceTable, WeightTier, Surcharge, CodCollection, CodRemittance,
    │   │       │                   # ReconciliationStatement, StatementLine, DriverPayroll, PayRate
    │   │       └── dto/            # PriceTableForm, StatementView, PayrollView, DashboardStats
    │   │
    │   └── resources/
    │       ├── application.yml
    │       ├── application-dev.yml
    │       ├── application-prod.yml
    │       ├── messages.properties # văn bản giao diện (messages_vi.properties cho tiếng Việt)
    │       ├── db/migration/       # Flyway migrations; V7.1 seeds provinces/wards before V8
    │       ├── static/
    │       │   ├── css/ js/ img/
    │       │   └── vendor/         # bootstrap, chart.js, html5-qrcode, leaflet
    │       └── templates/
    │           ├── layout/         # base.html, header.html, sidebar.html, footer.html
    │           ├── fragments/      # pagination.html, form-fields.html, alerts.html, status-badge.html
    │           ├── auth/           # login.html
    │           ├── error/          # 403.html, 404.html, 500.html
    │           ├── order/          # customers/, orders/ (list, form, detail, import), pickup/
    │           ├── fleet/          # drivers/, vehicles/, trips/, dispatch/
    │           ├── delivery/       # hubs/, scan/, driver-trips/
    │           ├── tracking/       # index.html, result.html (trang công khai)
    │           └── finance/        # pricing/, cod/, reconciliation/, payroll/, dashboard/
    └── test/
        ├── java/com/example/logistics/
        │   ├── order/              # FeeCalculatorServiceTest, OrderServiceTest
        │   ├── fleet/              # AssignmentServiceTest, RouteSuggestionServiceTest
        │   ├── delivery/           # OrderStatusMachineTest, RedeliveryServiceTest
        │   └── finance/            # ReconciliationServiceTest, PayrollServiceTest
        └── resources/application-test.yml
```

> Package gốc `com.example.logistics` chỉ là ví dụ, đổi theo tên nhóm hoặc trường.

### Ba quy ước giữ cấu trúc gọn

- Module chỉ gọi module khác qua class `service`, không đọc `repository` của module khác.
- Thư mục `templates/<module>` khớp với package `<module>`, nên ai làm module nào thì chỉ sửa thư mục cùng tên.
- Phần dùng chung (`common`, `security`, `user`, `layout`, `fragments`) chỉ thay đổi qua pull request có người review.

## Luồng xử lý một request MVC

Ví dụ: người gửi mở form tạo đơn rồi lưu.

1. Trình duyệt gửi `GET /orders/new` tới `DispatcherServlet` của Spring MVC.
2. Bộ lọc Spring Security kiểm tra đã đăng nhập, đúng vai trò và token CSRF.
3. `DispatcherServlet` chuyển request tới `OrderController` (phương thức có `@GetMapping`).
4. Controller gọi `OrderCreationService`; service chạy logic nghiệp vụ trong `@Transactional` và dùng repository (Spring Data JPA) để đọc hoặc ghi cơ sở dữ liệu.
5. Controller đặt dữ liệu vào `Model` và trả về tên view, ví dụ `order/orders/form`.
6. Thymeleaf ghép template với layout và fragments, render thành HTML trả về trình duyệt.
7. Khi người dùng bấm Lưu, form `POST /orders` được gán vào `OrderForm` và kiểm tra bằng `@Valid`. Nếu lỗi, trả lại form kèm thông báo lỗi; nếu thành công, redirect sang trang chi tiết đơn (Post/Redirect/Get) và hiện thông báo thành công.

## Quy ước đặt tên

| Thành phần | Quy ước | Ví dụ |
|---|---|---|
| Biến, tham số, field | `camelCase` | `waybillCode`, `codAmount`, `pickupDate` |
| Hàm (method) | `camelCase`, bắt đầu bằng động từ | `calculateFee()`, `confirmOrder()`, `findByStatus()` |
| Class | `PascalCase`, danh từ | `ShipmentOrder`, `PriceTableService`, `OrderController` |
| Interface | `PascalCase`, không thêm tiền tố `I` | `OrderRepository`, `FeeCalculator` |
| Enum | Tên enum `PascalCase`, giá trị `UPPER_SNAKE_CASE` | `OrderStatus.WAITING_CONFIRMATION` |
| Hằng số (`static final`) | `UPPER_SNAKE_CASE` | `MAX_DELIVERY_ATTEMPTS`, `DEFAULT_EXPIRY_WARNING_DAYS` |
| Package | chữ thường hết, không gạch dưới, không viết hoa | `com.example.logistics.order.service` |

Ví dụ:

```java
package com.example.logistics.delivery.service;

public class DeliveryService {

    private static final int MAX_DELIVERY_ATTEMPTS = 3;

    private final DeliveryAttemptRepository deliveryAttemptRepository;

    public void recordFailedAttempt(Long orderId, String failureReason) {
        int attemptCount = deliveryAttemptRepository.countByOrderId(orderId);
        if (attemptCount >= MAX_DELIVERY_ATTEMPTS) {
            // chuyển đơn sang Đang hoàn (EXE-4)
        }
    }
}
```

Hậu tố class theo tầng: `*Controller`, `*Service`, `*Repository`, `*Form` (dữ liệu form gửi lên), `*View` (dữ liệu hiển thị), `*Job` (tác vụ định kỳ), `*Test` (unit test).

## Quy ước code chung

- Controller chỉ nhận request, kiểm tra dữ liệu và gọi service; không chứa logic nghiệp vụ.
- Logic quan trọng (tính phí, máy trạng thái đơn, đối soát COD, thù lao, công nợ) nằm trong service riêng và có unit test.
- Không đưa entity ra view, luôn dùng DTO.
- URL theo tài nguyên: `/orders`, `/orders/new`, `/orders/{id}`; hành động đặt sau tài nguyên, ví dụ `POST /orders/{id}/cancel`.
- Tiền dùng `BigDecimal`, thời gian dùng `java.time`.
- Dữ liệu đã chốt (bảng giá đã phát hành, kỳ đối soát, kỳ lương, hóa đơn) không sửa trực tiếp, chỉ tạo phiên bản mới hoặc bút toán điều chỉnh.
- Mỗi thành viên dùng dải version Flyway riêng để file migration không xung đột.

## Phân công thư mục

Cấu trúc package giữ nguyên; các quy trình v3 được đặt vào package như sau.

| Package | Quy trình |  | Thư mục template | Migration |
|---|---|---|---|---|
| `order` | SND-1 đến SND-4, SND-D |  | `order/` | V10 |
| `fleet` | DSP-1 đến DSP-4, DSP-D | | `fleet/` | V20 |
| `delivery` | EXE-1 đến EXE-5 |  | `delivery/`, `tracking/` | V30 |
| `finance` | ACC-1 đến ACC-4, ACC-D | | `finance/` | V40 |
| `user`, `security`, `common`, layout | ADM-1 đến ADM-4, ADM-D, nền tảng chung || `auth/`, `layout/`, `fragments/`, `error/` | V50 |

ADM-1 dùng entity `Hub`, `TransitRoute` trong `delivery`; ADM-2 dùng `Customer` trong `order`. Khi sửa file thuộc package của người khác, mở pull request và nhờ người đó review.

## Quy ước Git

- Tên nhánh: `feature/<mã-quy-trình>-<mô-tả-ngắn>`, ví dụ `feature/snd-2-create-order`, `fix/acc-4-cod-rounding`.
- Commit theo dạng `type: mô tả`, `type` là `feat`, `fix`, `refactor`, `test`, `docs`, `chore`; ghi mã quy trình khi có, ví dụ `feat(SND-2): import đơn từ Excel`.
- Không push thẳng lên `main`; mọi thay đổi qua pull request có ít nhất một người review.
