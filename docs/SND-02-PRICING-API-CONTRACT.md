# Hợp đồng API tính giá cho SND-02

Tài liệu này chốt cấu trúc DTO và các quy tắc tính phí dùng cho Sender. Nội dung dựa trên các entity hiện có `PriceTable`, `PriceRate`, `Surcharge`, `Contract`, `WardCatalog`, `OrderItem` và yêu cầu nghiệp vụ SND-02. Các mục ghi **Cần xác nhận** phải được chốt trước khi áp dụng giá thật.

## Phạm vi API

Các endpoint yêu cầu Sender đã đăng nhập. Backend tự xác định Sender, Customer, hợp đồng hiện tại và bảng giá từ tài khoản đăng nhập. Client không được chọn hợp đồng hoặc bảng giá của Sender khác bằng cách gửi ID.

### `POST /api/v1/sender/pricing/quotes`

Request:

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
      "weightKg": 2.000,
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

Quy tắc trường dữ liệu:

| Trường | Bắt buộc | Kiểm tra / ý nghĩa |
|---|---|---|
| `pickupWardCode`, `deliveryWardCode` | Có | Mã xã/phường đang hoạt động trong WardCatalog. Backend tra vùng giá từ danh mục; không nhận zone ID do client tự gửi. |
| `pickupDate` | Có | Ngày ISO. **Cần xác nhận:** chọn hiệu lực bảng giá theo ngày lấy hàng hay ngày tạo đơn/yêu cầu báo giá. |
| `pickupSlot` | Có theo bổ sung SND-02 | Mã khung giờ; cần chốt danh mục giá trị được hỗ trợ. |
| `serviceType` | Có | Enum hiện có: `STANDARD`, `EXPRESS`. |
| `items` | Có, ít nhất một dòng | `quantity` > 0; `weightKg` từng dòng > 0; kích thước > 0 nếu được gửi. Nếu tính cân thể tích thì cần bắt buộc đủ kích thước. |
| `requirements` | Có, có thể rỗng | Bản MVP hỗ trợ `FRAGILE`; mã yêu cầu chưa được cấu hình sẽ bị từ chối để tránh báo thiếu phí. `REMOTE_AREA` do backend xác định, không nhận từ Sender. |
| `codAmountVnd` | Có, không COD gửi 0 | Số nguyên VND, >= 0; so sánh với `Contract.codLimitPerOrder` nếu có cấu hình. |

### Mã điều kiện phụ phí (`conditionType`)

Các mã chuẩn trong hợp đồng API:

| Mã | Ý nghĩa | Quy tắc áp dụng |
|---|---|---|
| `ALWAYS` | Luôn áp dụng | Cộng phụ phí cho mọi quote dùng bảng giá có phụ phí đang hoạt động này. |
| `COD` | Đơn có COD | Chỉ áp dụng khi `codAmountVnd` > 0. Nếu loại tính là `PERCENT`, cơ sở tính là COD. |
| `FRAGILE` | Hàng dễ vỡ | Áp dụng khi `requirements` có `FRAGILE`. |
| `REMOTE_AREA` | Địa chỉ thuộc vùng xa | Backend xác định từ dữ liệu địa chỉ/vùng; không để Sender tự quyết định mã này. Hiện dữ liệu `PricingZone` trong project chưa phân biệt vùng xa nên cần cấu hình phân loại trước khi dùng. |

Các giá trị khác như `BUSINESS_HOURS`, `SIGNATURE`, `EXPRESS`, `OFF_HOURS_PICKUP` chỉ được dùng sau khi ACC và nghiệp vụ đăng ký mã, điều kiện và cơ sở tính tương ứng. Với bản MVP, `requirements` nhận mã chuỗi để tương thích dữ liệu; mã không có phụ phí khớp sẽ không tự phát sinh khoản phí.

**Tương thích dữ liệu cũ:** trong bảng giá seed hiện có `ALL` và `REMOTE`. API chuẩn hóa `ALL` thành `ALWAYS`, `REMOTE` thành `REMOTE_AREA`. Khi nhập bảng giá mới, ACC nên dùng mã chuẩn phía trên.

Response:

```json
{
  "quoteId": "opaque-id",
  "currency": "VND",
  "priceTable": {
    "id": 12,
    "code": "PT-2026",
    "effectiveFrom": "2026-01-01",
    "effectiveTo": "2026-12-31",
    "volumetricDivisor": 5000
  },
  "route": {
    "fromZoneCode": "CT-CENTRAL",
    "toZoneCode": "HCM-CENTRAL"
  },
  "weights": {
    "actualKg": 2.000,
    "volumetricKg": 1.600,
    "chargeableKg": 2.000
  },
  "transportFeeVnd": 32000,
  "feeLines": [
    {
      "code": "BASE_RATE",
      "name": "Cước vận chuyển cơ bản",
      "lineType": "BASE",
      "calculationType": "FIXED",
      "basisVnd": null,
      "rateValue": 32000,
      "amountVnd": 32000
    },
    {
      "code": "FRAGILE",
      "name": "Phụ phí hàng dễ vỡ",
      "lineType": "SURCHARGE",
      "calculationType": "FIXED",
      "basisVnd": null,
      "rateValue": 10000,
      "amountVnd": 10000
    }
  ],
  "discountVnd": 0,
  "tax": {
    "included": null,
    "ratePercent": null,
    "amountVnd": null
  },
  "totalVnd": 42000,
  "warnings": []
}
```

Lỗi báo giá dùng HTTP 4xx cùng mã lỗi ổn định và nội dung dễ hiển thị, ví dụ: `WARD_NOT_FOUND`, `WARD_NOT_SERVICEABLE`, `CONTRACT_OUT_OF_SCOPE`, `NO_EFFECTIVE_PRICE_TABLE`, `NO_MATCHING_RATE`, `COD_LIMIT_EXCEEDED`, `INVALID_WEIGHT`, `INVALID_DIMENSIONS`, `UNSUPPORTED_REQUIREMENT`.

Báo giá chỉ là ước tính. Khi lưu/gửi đơn, backend phải tính lại bằng cùng dịch vụ pricing và lưu snapshot bảng giá/rate cùng từng dòng phí. Không tin cậy `totalVnd` do client gửi lên.

## Quy tắc giá thống nhất theo model và yêu cầu SND-02 hiện có

1. Xác định Sender và Customer đang đăng nhập. Ưu tiên bảng giá của hợp đồng đang hiệu lực; nếu không có, có thể dùng bảng giá công khai đang hiệu lực theo hành vi hiện có của project.
2. Kiểm tra trạng thái/thời hạn hợp đồng và `ContractScope` theo dịch vụ, tỉnh. Kiểm tra địa chỉ giao có thuộc vùng phục vụ theo dữ liệu ADM-1 trước khi báo giá.
3. Lấy `fromZone` và `toZone` từ xã/phường lấy/giao. Tìm duy nhất một rate theo bảng giá, vùng đi/đến, dịch vụ và bậc cân tính cước. Không có hoặc có nhiều rate phù hợp thì trả lỗi báo giá.
4. Cân quy đổi thể tích = `lengthCm * widthCm * heightCm / PriceTable.volumetricDivisor`; cân tính cước = `max(cân thực, cân thể tích)`.
5. Cước vận chuyển = `basePrice` của rate phù hợp + `extraPricePerKg * kg vượt` theo ngưỡng cân cấu hình trong rate. **Cần xác nhận:** cận trên bậc cân có được tính gồm hay không và cách làm tròn phần kg lẻ vượt ngưỡng.
6. Chỉ cộng phụ phí đang hoạt động và có điều kiện khớp. Với `PERCENT`, điều kiện `COD` lấy COD làm cơ sở; các điều kiện hiện hỗ trợ khác lấy cước vận chuyển trước phụ phí (cước cơ bản + vượt cân) làm cơ sở. Đây là hành vi đang được ghi trong `SurchargeService`.
7. Tổng phí = cước vận chuyển + các phụ phí áp dụng − chiết khấu hợp đồng. Làm tròn từng dòng tiền về số nguyên VND theo HALF_UP theo yêu cầu tính phí SND-02.
8. Khi gửi đơn, lưu định danh bảng giá và số tiền từng dòng để chỉnh sửa bảng giá sau này không làm thay đổi lịch sử báo giá của đơn đã tạo.

## Quyết định cần chốt trước khi áp dụng giá thật

| Chủ đề | Hiện trạng trong project | Nội dung cần chốt |
|---|---|---|
| Làm tròn kg vượt | Có `PriceRate.extraPricePerKg`; chưa tìm thấy luồng tính quote | Tính chính xác kg lẻ, làm tròn lên kg kế tiếp, hay quy tắc khác? |
| Đầu vào tính thể tích | PriceTable có hệ số; OrderItem có kích thước | Có bắt buộc đủ kích thước không? Tính thể tích từng kiện rồi nhân số lượng hay tính trên tổng lô? |
| Phạm vi phụ phí | Condition hiện là `ALWAYS`, `COD`, `FRAGILE`, `REMOTE_AREA` | Bổ sung điều kiện/mã cho giao giờ hành chính, ký nhận, hỏa tốc, lấy ngoài giờ; xác định khoản nào loại trừ/cộng dồn. |
| Cơ sở và giới hạn phụ phí | Entity chỉ có loại tính, giá trị, điều kiện | Xác nhận cách suy ra cơ sở COD/cước hiện tại; có cần thêm cơ sở tường minh, min/max theo ACC-1 không. |
| Chiết khấu | Contract có `discountPct` | Áp dụng trên cước vận chuyển, toàn bộ phí hay nhóm khoản khác; quy tắc làm tròn và mức trần. |
| Hạn mức COD | Contract có `codLimitPerOrder` nullable | Giá trị null nghĩa là không cho COD, không giới hạn hay hợp đồng thiếu cấu hình? |
| Thuế | PriceTable/Contract chưa có trường VAT | Xác nhận giá đã gồm VAT chưa, thuế suất và có tách riêng trên phí dự kiến không. |
| Ngày hiệu lực | PriceTable có ngày hiệu lực; hàm chọn bảng giá hiện nhận `today` | Dùng ngày báo giá/ngày tạo đơn hay ngày lấy hàng để chọn bảng giá? |
| Phí khung giờ lấy | Đơn lưu `pickupSlot`; chưa có trường/điều kiện giá | Xác định khung giờ chuẩn và ánh xạ phụ phí, hoặc xác nhận không thu phí. |
| Hoàn/hủy | Không thuộc báo giá SND-02 | Chốt riêng trong SND-3; không cộng vào quote này. |

## Ghi nhận hiện trạng triển khai

- `PriceTableController` đang cung cấp các route form Thymeleaf dưới `/price-table-list`, chưa phải REST API JSON cho Sender.
- `SurchargeService.calculateTotal` trả số tiền scale 2 và tổng gộp. SND-02 cần trả từng dòng phụ phí và làm tròn về VND nguyên HALF_UP nếu quy tắc này được giữ.
- `SenderService.priceTable` chọn bảng hợp đồng hoặc bảng công khai theo ngày hiện tại. Luồng quote cần chốt giữ mốc ngày này hay dùng ngày lấy dự kiến.
- `Contract` đã có `discountPct` và `codLimitPerOrder`; nên tái sử dụng thay vì tạo bản sao trong DTO bảng giá.
- `PriceTable.isPublic` đang tồn tại, nên hành vi dùng bảng giá công khai dự phòng cần thống nhất với hành vi hiện tại của Sender.
