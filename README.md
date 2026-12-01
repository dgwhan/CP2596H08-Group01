# Logistics Management System

Hệ thống quản lý vận chuyển và giao nhận hàng hóa, bao phủ toàn bộ vòng đời một đơn hàng: tạo đơn, lấy hàng, gom chuyến, điều phối tài xế, trung chuyển qua bưu cục, giao hàng, thu hộ COD, đối soát với shop và tính thù lao tài xế.

Dự án gồm **20 chức năng nghiệp vụ (FR)** chia cho **4 thành viên**, cùng một phần nền tảng chung (đăng nhập, phân quyền, nhật ký hoạt động).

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

Chạy ở chế độ dev (Windows dùng `.\mvnw.cmd`, macOS/Linux dùng `./mvnw`):

```bash
./mvnw spring-boot:run
```

Khi log hiện `Tomcat started on port 8080`, mở http://localhost:8080. Dừng bằng `Ctrl+C`.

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

## Tác nhân (vai trò)

| Tác nhân | Mã vai trò | Việc chính |
|---|---|---|
| Người gửi (shop hoặc cá nhân) | `SENDER` | Tạo đơn, yêu cầu lấy hàng, theo dõi đơn của mình |
| Điều phối viên | `DISPATCHER` | Xác nhận lấy hàng, gom chuyến, phân công, quét mã tại bưu cục |
| Tài xế | `DRIVER` | Nhận chuyến, cập nhật trạng thái giao, thu và nộp COD |
| Kế toán | `ACCOUNTANT` | Bảng giá, COD, đối soát, thù lao tài xế |
| Quản trị viên | `ADMIN` | Người dùng, tài xế, phương tiện, bưu cục, báo cáo |
| Người nhận | không cần tài khoản | Tra cứu hành trình bằng mã vận đơn |

## Vòng đời đơn hàng

Đơn hàng có **11 trạng thái**, trong đó **3 trạng thái kết thúc** (Đã giao, Đã hoàn, Đã hủy). Mỗi chức năng ở các phần sau là một bước chuyển trên vòng đời này.

```mermaid
stateDiagram-v2
    [*] --> DaTao: FR-1.2
    DaTao: Đã tạo
    DaHenLay: Đã hẹn lấy
    DaGomChuyen: Đã gom chuyến
    DaLayHang: Đã lấy hàng
    TaiBuuCuc: Tại bưu cục
    DangGiao: Đang giao
    ChoGiaoLai: Chờ giao lại
    DangHoan: Đang hoàn
    DaGiao: Đã giao
    DaHoan: Đã hoàn
    DaHuy: Đã hủy

    DaTao --> DaHenLay: FR-1.4
    DaHenLay --> DaGomChuyen: FR-2.3
    DaGomChuyen --> DaLayHang: FR-3.3
    DaLayHang --> DangGiao: đi thẳng
    DaLayHang --> TaiBuuCuc: qua bưu cục (FR-3.2)
    TaiBuuCuc --> DangGiao
    DangGiao --> DaGiao: FR-3.3
    DangGiao --> ChoGiaoLai: thất bại lần 1-2 (FR-3.4)
    ChoGiaoLai --> DangGiao: giao lại
    DangGiao --> DangHoan: thất bại lần 3 (FR-3.4)
    DangHoan --> DaHoan: FR-3.4

    DaTao --> DaHuy: hủy trước Đã lấy hàng (FR-1.5)
    DaHenLay --> DaHuy
    DaGomChuyen --> DaHuy

    DaGiao --> [*]
    DaHoan --> [*]
    DaHuy --> [*]
```

## Chức năng theo thành viên

### Member 1: Đơn hàng và khách hàng

Tạo ra đầu vào của cả hệ thống (khách hàng, đơn, phí, yêu cầu lấy hàng); mọi module khác đều đọc dữ liệu do nhóm này sinh ra.

| Mã | Chức năng | Điểm chính |
|---|---|---|
| FR-1.1 | Quản lý khách hàng và sổ địa chỉ (CRUD) | Kiểm tra trùng số điện thoại, nhiều địa chỉ và một địa chỉ mặc định; khách đã có đơn chỉ chuyển sang Ngừng hoạt động. Đề xuất dùng API tỉnh/huyện/xã: `https://provinces.open-api.vn/api` |
| FR-1.2 | Tạo đơn, import Excel, in nhãn QR | Sinh mã vận đơn duy nhất từ sequence trong cùng transaction; nhãn PDF chứa mã QR; import Excel trả về danh sách dòng lỗi kèm số dòng |
| FR-1.3 | Tính phí vận chuyển tự động | Trọng lượng tính phí = max(thực, quy đổi dài × rộng × cao / hệ số); khoảng cách đường bộ có cache; dự phòng bằng đường chim bay (đánh dấu Ước tính); tra bảng giá hiệu lực tại ngày tạo đơn |
| FR-1.4 | Yêu cầu lấy hàng và hẹn giờ | Người gửi tạo yêu cầu, điều phối viên xác nhận hoặc đề xuất khung giờ khác; quá giờ hẹn thì đánh dấu Trễ lấy |
| FR-1.5 | Hủy hoặc sửa đơn theo trạng thái | Chỉ cho phép khi đơn chưa Đã lấy hàng; hủy bắt buộc có lý do; ghi nhật ký giá trị cũ và mới |

### Member 2: Đội xe và điều phối

Biến các đơn đã hẹn lấy thành những chuyến xe thực hiện được, với tài xế và phương tiện hợp lệ.

| Mã | Chức năng | Điểm chính |
|---|---|---|
| FR-2.1 | Quản lý tài xế và phương tiện (CRUD) | Quản lý giấy phép lái xe, đăng kiểm, bảo hiểm; biển số và số giấy phép là duy nhất; không xóa nguồn lực đã có chuyến |
| FR-2.2 | Cảnh báo hết hạn giấy tờ và chặn phân công | Job chạy hằng ngày; sắp hết hạn trong N ngày (mặc định 30) thì cảnh báo qua dashboard và email; hết hạn thì đặt cờ Không hợp lệ |
| FR-2.3 | Gom đơn thành chuyến theo khu vực và tải trọng | Nhóm đơn theo khu vực giao; chặn khi vượt tải trọng xe; chuyến mới ở trạng thái Nháp |
| FR-2.4 | Phân công tài xế, phương tiện và tái phân công | Kiểm tra trùng lịch, tải trọng, hạng giấy phép; tài xế xác nhận nhận chuyến; tái phân công có lý do và lưu lịch sử |
| FR-2.5 | Gợi ý thứ tự giao tối ưu | Ma trận khoảng cách, heuristic nearest neighbour (có thể cải thiện bằng 2-opt hoặc dùng jsprit); điều phối viên kéo thả chỉnh sửa |

### Member 3: Hành trình và giao nhận

Theo dõi kiện hàng suốt hành trình và kiểm soát mọi thay đổi trạng thái.

| Mã | Chức năng | Điểm chính |
|---|---|---|
| FR-3.1 | Quản lý bưu cục và tuyến trung chuyển (CRUD) | Bưu cục có loại (nhận hàng, trung chuyển, giao hàng), tọa độ, giờ làm việc; không xóa bưu cục đang có hàng tồn |
| FR-3.2 | Quét mã nhập, xuất bưu cục và chuyển tiếp | Quét QR bằng camera (html5-qrcode) hoặc nhập tay; chặn quét nhập trùng, cảnh báo xuất khi chưa nhập |
| FR-3.3 | Cập nhật trạng thái giao hàng kèm bằng chứng | Bằng chứng là ảnh hoặc OTP; xác nhận số tiền COD đã thu; kiểm tra bước chuyển hợp lệ theo máy trạng thái |
| FR-3.4 | Giao thất bại và giao lại | Tối đa 3 lần thử; lần 3 thất bại thì chuyển sang Đang hoàn và trả kiện về người gửi |
| FR-3.5 | Tra cứu công khai và thông báo email | Không cần đăng nhập; che số điện thoại, không hiện địa chỉ đầy đủ; giới hạn số lần tra cứu theo IP; email có hàng đợi và thử lại |

### Member 4: Tài chính và vận hành

Biến các đơn đã giao thành tiền: bảng giá, COD, đối soát, thù lao tài xế và báo cáo.

| Mã | Chức năng | Điểm chính |
|---|---|---|
| FR-4.1 | Quản lý bảng giá và phụ phí (CRUD, hiệu lực theo thời gian) | Bậc trọng lượng liên tục và không chồng nhau; bảng giá mới tự kết thúc bảng cũ; không sửa bảng giá đã có đơn dùng |
| FR-4.2 | Quản lý COD: ghi nhận tiền thu hộ và nộp về kho | Đánh dấu chênh lệch thu; thu ngân lập phiếu nộp tiền; chênh lệch ghi vào công nợ tài xế |
| FR-4.3 | Đối soát COD với khách hàng | Tiền trả shop = tổng COD trừ tổng phí; chốt kỳ thì không sửa, chỉ điều chỉnh bằng bút toán ở kỳ sau; xuất sao kê PDF |
| FR-4.4 | Tính thù lao tài xế | Đơn giá mỗi đơn thành công, thưởng theo khoảng cách, phạt giao thất bại (có thể miễn phạt); trừ công nợ COD |
| FR-4.5 | Dashboard và báo cáo vận hành | Doanh thu phí, đơn theo trạng thái, tỷ lệ giao thành công, thời gian giao trung bình, xếp hạng tài xế; xuất Excel |

## Nền tảng chung

Không tính trong 20 chức năng nhưng mọi chức năng đều phụ thuộc vào nó (Member 1 xây dựng trong tuần 3 và 4).

- **Đăng nhập:** form login của Spring Security, mật khẩu băm BCrypt, session và cookie, bảo vệ CSRF cho mọi form Thymeleaf. Sau đăng nhập chuyển tới trang chủ theo vai trò; truy cập sai quyền hiện trang 403.
- **Nhật ký hoạt động:** mọi thay đổi trạng thái đơn, tiền và phân công ghi vào `audit_log` (người thực hiện, thời điểm, đối tượng, giá trị cũ, giá trị mới). Nhật ký chỉ thêm, không sửa, không xóa.

### Phân quyền

| Vai trò | Được dùng |
|---|---|
| `ADMIN` | Quản lý người dùng, FR-2.1, FR-3.1, FR-4.5 |
| `DISPATCHER` | Xác nhận FR-1.4, toàn bộ nhóm FR-2.x, FR-3.2, điều phối giao lại ở FR-3.4 |
| `DRIVER` | Xem chuyến của mình, FR-3.3, FR-3.4, nộp COD ở FR-4.2, xem thù lao ở FR-4.4 |
| `ACCOUNTANT` | Toàn bộ nhóm FR-4.x |
| `SENDER` | FR-1.1 đến FR-1.5 cho đơn của mình |
| Công khai (không đăng nhập) | FR-3.5 |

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
    │   │   │   ├── service/        # CustomerService, OrderService, FeeCalculatorService,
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
    │       ├── db/migration/       # Flyway: V10__order.sql, V20__fleet.sql, V30__delivery.sql, V40__finance.sql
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
4. Controller gọi `OrderService`; service chạy logic nghiệp vụ trong `@Transactional` và dùng repository (Spring Data JPA) để đọc hoặc ghi cơ sở dữ liệu.
5. Controller đặt dữ liệu vào `Model` và trả về tên view, ví dụ `order/orders/form`.
6. Thymeleaf ghép template với layout và fragments, render thành HTML trả về trình duyệt.
7. Khi người dùng bấm Lưu, form `POST /orders` được gán vào `OrderForm` và kiểm tra bằng `@Valid`. Nếu lỗi, trả lại form kèm thông báo lỗi; nếu thành công, redirect sang trang chi tiết đơn (Post/Redirect/Get) và hiện thông báo thành công.

## Quy ước code chung

- Controller chỉ nhận request, kiểm tra dữ liệu và gọi service; không chứa logic nghiệp vụ.
- Logic quan trọng (tính phí, máy trạng thái, đối soát, thù lao) nằm trong service riêng và có unit test.
- Không đưa entity ra view, luôn dùng DTO.
- URL theo tài nguyên: `/orders`, `/orders/new`, `/orders/{id}`; hành động đặt sau tài nguyên, ví dụ `POST /orders/{id}/cancel`.
- Tiền dùng `BigDecimal`, thời gian dùng `java.time`.
- Mỗi thành viên dùng dải version Flyway riêng (V10, V20, V30, V40) để file migration không xung đột.

## Phân công thư mục

| Thành viên | Package Java | Thư mục template | Migration |
|---|---|---|---|
| Member 1 | `order`, cộng nền tảng `user`, `security`, `common`, layout | `order/`, `auth/`, `layout/`, `fragments/` | V10 |
| Member 2 | `fleet` | `fleet/` | V20 |
| Member 3 | `delivery` | `delivery/`, `tracking/` | V30 |
| Member 4 | `finance` | `finance/` | V40 |
