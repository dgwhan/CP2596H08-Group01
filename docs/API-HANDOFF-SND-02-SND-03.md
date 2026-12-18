# Tài liệu bàn giao API Sender — SND-02 và SND-03

**Phiên bản:** 1.0  
**Ngày cập nhật:** 2026-12-15  
**Đối tượng:** nhóm Sender Portal, Dispatcher Portal và backend tích hợp  
**Base path:** `/api/v1`

## 1. Tổng quan trạng thái

| Nghiệp vụ | API | Trạng thái trong project |
|---|---|---|
| SND-02 | Tính phí dự kiến | Đã có `POST /api/v1/sender/pricing/quotes`. Form tạo đơn (`/orders/new`) gọi API này để hiện phí dự kiến. |
| SND-03 | Sender gửi yêu cầu đổi/hủy và xem lịch sử | Đã có `POST` và `GET /api/v1/sender/orders/{shipmentCode}/change-requests`. |
| SND-03 | Dispatcher xem hàng chờ/chi tiết, duyệt/từ chối | Đã có các endpoint bên dưới. |

Đây là mô tả endpoint đang được triển khai. Những giới hạn chưa hỗ trợ được nêu riêng; không được xem chúng là hành vi đã bàn giao.

## 2. Xác thực và định dạng chung

- API yêu cầu đăng nhập bằng session của ứng dụng.
- `/api/v1/sender/**` yêu cầu role `SENDER`; `/api/v1/dispatcher/**` yêu cầu role `DISPATCHER`.
- Với session đăng nhập web, request POST cần cookie session và CSRF token theo cấu hình Spring Security.
- Backend resolve Sender/Dispatcher từ principal. Không gửi `senderId`, `requestedBy` hoặc `decidedBy` từ client.
- Request/response dùng JSON UTF-8; ngày là `yyyy-MM-dd`, thời gian là ISO-8601, tiền là VND.
- Lỗi API có cấu trúc `{ "code", "message", "fieldErrors" }`.

## 3. SND-02 — Tính phí dự kiến

### `POST /api/v1/sender/pricing/quotes`

Request mẫu:

```json
{
  "pickupWardCode": "CT001",
  "pickupAddressLine": "12 Đường Ví Dụ",
  "deliveryWardCode": "HCM001",
  "deliveryAddressLine": "34 Đường Ví Dụ",
  "pickupDate": "2026-12-20",
  "pickupSlot": "MORNING",
  "serviceType": "STANDARD",
  "items": [
    {
      "itemType": "GENERAL",
      "quantity": 1,
      "weightKg": 1.000,
      "lengthCm": 20.00,
      "widthCm": 20.00,
      "heightCm": 20.00,
      "declaredValueVnd": 0
    }
  ],
  "requirements": ["FRAGILE"],
  "codAmountVnd": 1000000
}
```

Quy tắc đầu vào:

| Trường | Bắt buộc | Quy tắc hiện tại |
|---|---|---|
| `pickupWardCode`, `deliveryWardCode` | Có | Ward đang hoạt động, có zone. Ward giao phải thuộc service area có hiệu lực. |
| `pickupAddressLine`, `deliveryAddressLine` | Có | Địa chỉ chi tiết; hiện chưa ảnh hưởng phép tính giá. |
| `pickupDate` | Có | Dùng chọn hiệu lực hợp đồng, bảng giá và network version. |
| `pickupSlot` | Không | Được nhận nhưng chưa tính phụ phí theo khung giờ. |
| `serviceType` | Có | `STANDARD` hoặc `EXPRESS`. |
| `items` | Có | Ít nhất một item; quantity, cân và cả ba kích thước phải dương. |
| `requirements` | Không | Hiện chỉ hỗ trợ `FRAGILE`. |
| `codAmountVnd` | Có | Số không âm; đối chiếu COD limit nếu hợp đồng có cấu hình. |
| `declaredValueVnd` | Không | Không âm nếu có; hiện chưa ảnh hưởng giá. |

Response mẫu:

```json
{
  "quoteId": "a66e481c-5a5e-4fdd-8ef6-08d935c9739a",
  "currency": "VND",
  "priceTable": {
    "id": 1,
    "code": "PT-2026-STD",
    "effectiveFrom": "2026-01-01",
    "effectiveTo": null,
    "volumetricDivisor": 5000
  },
  "route": {"fromZoneCode": "MEKONG", "toZoneCode": "SOUTHEAST"},
  "weights": {"actualKg": 1.000, "volumetricKg": 1.600, "chargeableKg": 1.600},
  "transportFeeVnd": 18000,
  "feeLines": [
    {
      "code": "BASE_RATE",
      "name": "Base rate",
      "lineType": "BASE",
      "calculationType": "FIXED",
      "basisVnd": null,
      "rateValue": 18000.00,
      "amountVnd": 18000
    },
    {
      "code": "COD_FEE",
      "name": "Phí COD",
      "lineType": "SURCHARGE",
      "calculationType": "PERCENT",
      "basisVnd": 1000000,
      "rateValue": 1.5000,
      "amountVnd": 15000
    }
  ],
  "discountVnd": 0,
  "tax": {"included": null, "ratePercent": null, "amountVnd": null},
  "totalVnd": 33000,
  "warnings": ["VAT is not configured in the price table."]
}
```

Số liệu response trên chỉ minh họa định dạng. `quoteId` hiện sinh mới theo từng request, chưa lưu và không khóa giá.

Quy tắc tính hiện tại:

1. Hợp đồng đang hiệu lực vào pickup date dùng bảng giá gắn hợp đồng; thiếu bảng giá thì báo lỗi. Nếu không có hợp đồng hiệu lực, dùng bảng giá công khai đang hiệu lực.
2. Rate khớp theo bảng giá, zone đi/đến, service và khoảng cân `[weightFromKg, weightToKg)`. Trên bậc cuối, phần vượt dùng `extraPricePerKg` của rate cuối.
3. Cân thể tích mỗi item = `dài * rộng * cao / volumetricDivisor`; tổng cân thực và thể tích nhân quantity; cân tính cước là max của hai tổng.
4. Phần trăm condition COD lấy COD làm cơ sở; phần trăm condition khác lấy cước vận chuyển trước phụ phí. Dòng tiền làm tròn VND nguyên HALF_UP.
5. Condition rỗng/`ALL` quy về `ALWAYS`; `REMOTE` quy về `REMOTE_AREA`.

Mã lỗi chính: `SENDER_NOT_ACTIVE`, `WARD_NOT_FOUND`, `WARD_ZONE_NOT_CONFIGURED`, `WARD_NOT_SERVICEABLE`, `SERVICE_NETWORK_NOT_CONFIGURED`, `CONTRACT_OUT_OF_SCOPE`, `COD_LIMIT_EXCEEDED`, `UNSUPPORTED_REQUIREMENT`, `NO_EFFECTIVE_PRICE_TABLE`, `NO_MATCHING_RATE`, `DISCOUNT_RULE_UNCONFIRMED`.

## 4. SND-03 — Sender gửi yêu cầu đổi/hủy

### `POST /api/v1/sender/orders/{shipmentCode}/change-requests`

Request đổi thông tin:

```json
{
  "requestType": "RECIPIENT",
  "reason": "Cập nhật số điện thoại người nhận",
  "changes": {
    "recipientName": "Nguyễn Văn B",
    "recipientPhone": "0900000000"
  }
}
```

Request hủy:

```json
{
  "requestType": "CANCEL",
  "reason": "Người nhận không còn nhu cầu",
  "changes": {}
}
```

`requestType` theo enum hiện có: `ADDRESS`, `RECIPIENT`, `PICKUP_DATE`, `CANCEL`, `OTHER`. `reason` bắt buộc, tối đa 255 ký tự. Nội dung `changes` là object; API chỉ chấp nhận các field hợp lệ theo trạng thái đơn.

Response thành công: HTTP `201 Created`, body cùng schema với response lịch sử ở mục kế tiếp.

### `GET /api/v1/sender/orders/{shipmentCode}/change-requests`

Trả danh sách yêu cầu của vận đơn, mới nhất trước:

```json
[
  {
    "requestId": 123,
    "shipmentCode": "KARGO-20261215-000123",
    "requestType": "RECIPIENT",
    "status": "PENDING",
    "reason": "Cập nhật số điện thoại người nhận",
    "changes": {"recipientPhone": "0900000000"},
    "feeDiffVnd": null,
    "decisionNote": null,
    "requestedAt": "2026-12-15T09:30:00Z",
    "decidedAt": null
  }
]
```

Sender chỉ đọc được đơn thuộc Customer của mình.

## 5. SND-03 — Dispatcher xử lý yêu cầu

### `GET /api/v1/dispatcher/change-requests`

Trả danh sách yêu cầu `PENDING` theo thứ tự ID tăng dần. Endpoint hiện chưa hỗ trợ lọc trạng thái/phân trang.

### `GET /api/v1/dispatcher/change-requests/{requestId}`

Trả chi tiết một yêu cầu theo schema `OrderChangeRequestDto` như trên.

### `POST /api/v1/dispatcher/change-requests/{requestId}/approve`

### `POST /api/v1/dispatcher/change-requests/{requestId}/reject`

Request cho cả hai endpoint:

```json
{"decisionNote": "Đã xác nhận với bộ phận vận hành"}
```

`decisionNote` bắt buộc, tối đa 255 ký tự. Duyệt áp dụng thay đổi hỗ trợ; từ chối chỉ ghi trạng thái và lý do. Không thể xử lý lại yêu cầu đã quyết định.

Trạng thái API theo enum DB `RequestStatus`: `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`. Hiện chưa có trạng thái riêng “Đã áp dụng”.

## 6. Giới hạn hiện tại cần biết trước khi tích hợp

- Quote không được lưu. Khi lưu hoặc gửi đơn, `order/service/OrderService` tính lại bằng cùng `PricingService` và lưu từng khoản phí vào `order_fee_line`.
- Nếu hợp đồng có `discountPct > 0`, quote hiện trả `DISCOUNT_RULE_UNCONFIRMED`; VAT được trả `null` và có warning.
- Các yêu cầu vận chuyển khác `FRAGILE` chưa hỗ trợ; khung giờ lấy chưa sinh phụ phí.
- Surcharge percentage được hiểu là số phần trăm (chia cho 100), ví dụ `1.5` là 1,5%. Migration `V35` đã sửa các giá trị seed ghi nhầm dạng phân số.
- SND-03 chỉ cho phép gửi yêu cầu khi đơn ở `CONFIRMED`, `PICKED_UP`, `IN_TRANSIT`, `OUT_FOR_DELIVERY`; các trạng thái khác bị từ chối.
- Theo service hiện tại, hủy sau pickup bị chặn với `RETURN_FEE_UNAVAILABLE` do chưa có giá chặng hoàn.
- Đổi COD bị chặn với `REQUOTE_REQUIRED`; cần nối quote và lưu/kiểm tra fee difference trước khi cho gửi yêu cầu.
- Với các trạng thái trước pickup, hỗ trợ đổi recipient, địa chỉ giao, ward giao, ngày/khung giờ lấy. `deliveryWardCode` phải tồn tại và có zone.
- Chưa nối cập nhật/gỡ đơn khỏi chuyến, thông báo tài xế/shipper, nhắc Dispatcher quá hạn, hoặc loại trừ đơn hủy khỏi hóa đơn/đối soát. Những phần này cần phối hợp module tương ứng.
- `requestedAt` trong entity được bổ sung qua migration `V31__order_change_request_created_at.sql`.

## 7. Mã lỗi SND-03

| HTTP | Code | Ý nghĩa |
|---:|---|---|
| 400 | `VALIDATION_ERROR` | Request thiếu/sai trường. |
| 400 | `INVALID_CHANGE_FIELDS` | Có field không hợp lệ hoặc không được phép đổi theo trạng thái. |
| 404 | `ORDER_NOT_FOUND` | Không tìm thấy đơn thuộc Sender hiện tại. |
| 404 | `CHANGE_REQUEST_NOT_FOUND` | Không tìm thấy yêu cầu. |
| 404 | `WARD_NOT_FOUND` | Không tìm thấy ward giao được yêu cầu. |
| 409 | `PENDING_REQUEST_EXISTS` | Đơn đã có yêu cầu đang chờ duyệt. |
| 409 | `ORDER_STATE_NOT_CHANGEABLE` | Trạng thái đơn không cho phép gửi yêu cầu. |
| 409 | `REQUEST_ALREADY_DECIDED` | Yêu cầu đã được duyệt/từ chối. |
| 409 | `RECONCILIATION_CLOSED` | Đơn bị đánh dấu khóa đối soát, không đổi COD. |
| 422 | `RETURN_FEE_UNAVAILABLE` | Chưa cấu hình phí chặng hoàn cho hủy sau pickup. |
| 422 | `REQUOTE_REQUIRED` | Cần quote lại COD trước khi nhận yêu cầu đổi. |
| 422 | `WARD_ZONE_NOT_CONFIGURED` | Ward chưa có vùng tính giá. |

## 8. File triển khai liên quan

- Pricing: `sender/controller/SenderPricingApiController`, `pricing/service/PricingService`.
- SND-03 API: `sender/controller/OrderChangeApiController`, `sender/service/OrderChangeApiService`.
- DTO: `pricing/dto/QuoteRequest`, `pricing/dto/QuoteResponse`, `sender/dto/*OrderChange*`, `sender/dto/DecisionRequest`.
- Persistence: `entities/OrderChangeRequest`, `sender/repository/OrderChangeRequestRepository`, migration `V31__order_change_request_created_at.sql`.
- Mã lỗi JSON: `common/exception/ApiException`, `common/web/ApiExceptionHandler`.
