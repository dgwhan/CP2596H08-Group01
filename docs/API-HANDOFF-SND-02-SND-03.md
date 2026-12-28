# Tài liệu bàn giao API Sender — SND-02 và SND-03

**Phiên bản:** 1.1  
**Ngày cập nhật:** 2026-12-25  
**Đối tượng:** nhóm Sender Portal, Dispatcher Portal và backend tích hợp  
**Base path:** `/api/v1`

## 1. Tổng quan trạng thái

| Nghiệp vụ | API | Trạng thái trong project |
|---|---|---|
| SND-02 | Tính phí dự kiến | Đã có `POST /api/v1/sender/pricing/quotes`. Form tạo đơn (`/orders/new`) gọi API này để hiện phí dự kiến. |
| SND-03 | Sender đổi/hủy đơn và xem lịch sử | Trang web `/orders/{waybillNo}/change`, áp dụng ngay. Bỏ API `change-requests` và bước Dispatcher duyệt. |

Đây là mô tả endpoint đang được triển khai. Những giới hạn chưa hỗ trợ được nêu riêng; không được xem chúng là hành vi đã bàn giao.

## 2. Xác thực và định dạng chung

- API yêu cầu đăng nhập bằng session của ứng dụng.
- `/api/v1/sender/**` yêu cầu role `SENDER`.
- Với session đăng nhập web, request POST cần cookie session và CSRF token theo cấu hình Spring Security.
- Backend xác định Sender từ principal. Không gửi `senderId` từ client.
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

Mã lỗi chính: `SENDER_NOT_ACTIVE`, `WARD_NOT_FOUND`, `WARD_ZONE_NOT_CONFIGURED`, `WARD_NOT_SERVICEABLE`, `PICKUP_WARD_NOT_SERVICEABLE`, `SERVICE_NETWORK_NOT_CONFIGURED`, `CONTRACT_OUT_OF_SCOPE`, `COD_LIMIT_EXCEEDED`, `UNSUPPORTED_REQUIREMENT`, `NO_EFFECTIVE_PRICE_TABLE`, `NO_MATCHING_RATE`, `DISCOUNT_RULE_UNCONFIRMED`.

## 4. SND-03 — Sender đổi hoặc hủy đơn

Chỉ áp dụng cho đơn `CONFIRMED` không chờ trong chuyến (không có `trip_shipment` `PENDING` hoặc `ARRIVED` thuộc chuyến khác `CANCELLED`). Không có bước duyệt.

| Đường dẫn | Tác dụng |
|---|---|
| `GET /orders/{waybillNo}/change` | Form sửa. Nơi lấy hàng bị khóa, server luôn lấy theo đơn. |
| `POST /orders/{waybillNo}/change` | Kiểm tra như SND-2, hiện bảng so sánh thông tin và từng khoản phí. Chưa lưu. |
| `POST /orders/{waybillNo}/change/confirm` | Nhận `reason`, áp dụng thay đổi, thay phí trên đơn và ghi lịch sử. |
| `POST /orders/{waybillNo}/cancel` | Nhận `reason`, chuyển `CANCELLED`, ghi hành trình và `audit_log`. Dùng chung cho Nháp, Chờ xác nhận. |

- Phí tính lại bằng `PricingService.requote` theo bảng giá và hợp đồng đã lưu trên đơn, kể cả khi bảng giá đó đã hết hiệu lực.
- Lịch sử nằm trong `order_change_request` (`status = APPROVED`): `reason`, `fee_diff`, `created_at` và `change_detail = {"fields": [{"field", "before", "after"}], "oldFee", "newFee"}`.
- Module tạo chuyến (DSP-3) phải khóa dòng đơn bằng `ShipmentOrderRepository.lockByWaybillNo` và kiểm tra lại trạng thái trước khi thêm vào chuyến, để không chạy chồng lên lúc Sender đổi hoặc hủy.

## 5. Giới hạn hiện tại cần biết trước khi tích hợp

- Quote không được lưu. Khi lưu hoặc gửi đơn, `order/service/OrderCreationService` tính lại bằng cùng `PricingService` và lưu từng khoản phí vào `order_fee_line`.
- Nếu hợp đồng có `discountPct > 0`, quote hiện trả `DISCOUNT_RULE_UNCONFIRMED`; VAT được trả `null` và có warning.
- Các yêu cầu vận chuyển khác `FRAGILE` chưa hỗ trợ; khung giờ lấy chưa sinh phụ phí.
- Surcharge percentage được hiểu là số phần trăm (chia cho 100), ví dụ `1.5` là 1,5%. Migration `V35` đã sửa các giá trị seed ghi nhầm dạng phân số.

## 6. File triển khai liên quan

- Pricing: `sender/controller/SenderPricingApiController`, `pricing/service/PricingService`.
- SND-03: `order/controller/OrderChangeController`, `order/service/OrderChangeService`, template `sender/pages/order-change-review.html`.
- DTO: `pricing/dto/QuoteRequest`, `pricing/dto/QuoteResponse`, `order/dto/OrderForm`.
- Persistence: `entities/OrderChangeRequest`, `order/repository/OrderChangeRequestRepository`.
- Mã lỗi JSON: `common/exception/ApiException`, `common/web/ApiExceptionHandler`.
