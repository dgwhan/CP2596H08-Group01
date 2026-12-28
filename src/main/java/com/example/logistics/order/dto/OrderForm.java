package com.example.logistics.order.dto;

import com.example.logistics.entities.Customer;
import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.PickupAddress;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.enums.GoodsType;
import com.example.logistics.entities.enums.PickupSlot;
import com.example.logistics.entities.enums.ServiceType;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/** Dữ liệu tạo hoặc sửa đơn, dùng chung cho form trên web và từng dòng của file Excel. */
@Getter
@Setter
public class OrderForm {
    private static final String PHONE = "0\\d{9,10}";
    private static final String PHONE_MESSAGE = "Phone must be 10-11 digits starting with 0.";

    @NotBlank(message = "Enter the sender name.") @Size(max = 150, message = "Use at most 150 characters.")
    private String pickupContact;
    @NotBlank(message = "Enter the sender phone.") @Pattern(regexp = PHONE, message = PHONE_MESSAGE)
    private String pickupPhone;
    @NotBlank(message = "Choose the pickup ward.")
    private String pickupWardCode;
    @NotBlank(message = "Enter the pickup address.") @Size(max = 255, message = "Use at most 255 characters.")
    private String pickupAddressLine;
    @NotNull(message = "Choose the pickup date.") @FutureOrPresent(message = "The pickup date cannot be in the past.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate pickupDate;
    @NotNull(message = "Choose the pickup time.")
    private PickupSlot pickupSlot;

    @NotBlank(message = "Enter the recipient name.") @Size(max = 150, message = "Use at most 150 characters.")
    private String recipientName;
    @NotBlank(message = "Enter the recipient phone.") @Pattern(regexp = PHONE, message = PHONE_MESSAGE)
    private String recipientPhone;
    @NotBlank(message = "Choose the delivery ward.")
    private String deliveryWardCode;
    @NotBlank(message = "Enter the delivery address.") @Size(max = 255, message = "Use at most 255 characters.")
    private String deliveryAddressLine;

    @NotNull(message = "Choose the goods type.")
    private GoodsType goodsType;
    @Size(max = 255, message = "Use at most 255 characters.")
    private String description;
    // các mức trần giữ tổng cân thực và cân thể tích trong numeric(10,3)
    @NotNull(message = "Enter the number of packages.") @Positive(message = "Must be greater than 0.")
    @Max(value = 999, message = "At most 999 packages per order.")
    private Integer quantity;
    @NotNull(message = "Enter the weight.") @Positive(message = "Weight must be greater than 0.")
    @DecimalMax(value = "1000", message = "At most 1000 kg per package.")
    @Digits(integer = 4, fraction = 3, message = "Use at most 3 decimals.")
    private BigDecimal weightKg;
    @NotNull(message = "Enter the length.") @Positive(message = "Must be greater than 0.")
    @DecimalMax(value = "300", message = "At most 300 cm.")
    @Digits(integer = 3, fraction = 2, message = "Use at most 2 decimals.")
    private BigDecimal lengthCm;
    @NotNull(message = "Enter the width.") @Positive(message = "Must be greater than 0.")
    @DecimalMax(value = "300", message = "At most 300 cm.")
    @Digits(integer = 3, fraction = 2, message = "Use at most 2 decimals.")
    private BigDecimal widthCm;
    @NotNull(message = "Enter the height.") @Positive(message = "Must be greater than 0.")
    @DecimalMax(value = "300", message = "At most 300 cm.")
    @Digits(integer = 3, fraction = 2, message = "Use at most 2 decimals.")
    private BigDecimal heightCm;
    @PositiveOrZero(message = "Cannot be negative.")
    @Digits(integer = 12, fraction = 0, message = "Enter a whole amount in VND.")
    private BigDecimal declaredValue;
    private boolean fragile;

    @NotNull(message = "Choose a service.")
    private ServiceType serviceType;
    @PositiveOrZero(message = "COD cannot be negative.")
    @Digits(integer = 12, fraction = 0, message = "Enter a whole amount in VND.")
    private BigDecimal codAmount; // trống là không thu hộ

    /** Form mới: người gửi mặc định theo hồ sơ và địa chỉ lấy hàng mặc định (có thể null). */
    public static OrderForm blank(Customer sender, PickupAddress address) {
        OrderForm f = new OrderForm();
        f.pickupContact = sender.getName();
        f.pickupPhone = sender.getPhone();
        if (address != null) {
            f.pickupContact = address.getContactName();
            f.pickupPhone = address.getContactPhone();
            f.pickupWardCode = address.getWard().getCode();
            f.pickupAddressLine = address.getAddressLine();
        }
        f.quantity = 1;
        f.goodsType = GoodsType.GENERAL;
        f.serviceType = ServiceType.STANDARD;
        return f;
    }

    public static OrderForm of(ShipmentOrder o, OrderItem item) {
        OrderForm f = new OrderForm();
        f.pickupContact = o.getPickupContact();
        f.pickupPhone = o.getPickupPhone();
        f.pickupWardCode = o.getPickupWard().getCode();
        f.pickupAddressLine = o.getPickupAddressLine();
        f.pickupDate = o.getPickupDate();
        f.pickupSlot = o.getPickupSlot();
        f.recipientName = o.getRecipientName();
        f.recipientPhone = o.getRecipientPhone();
        f.deliveryWardCode = o.getDeliveryWard().getCode();
        f.deliveryAddressLine = o.getDeliveryAddressLine();
        f.goodsType = GoodsType.valueOf(item.getItemType());
        f.description = item.getDescription();
        f.quantity = item.getQuantity();
        f.weightKg = item.getWeightKg();
        f.lengthCm = item.getLengthCm();
        f.widthCm = item.getWidthCm();
        f.heightCm = item.getHeightCm();
        f.declaredValue = whole(item.getDeclaredValue());
        f.fragile = o.isFragile();
        f.serviceType = o.getServiceType();
        f.codAmount = whole(o.getCodAmount());
        return f;
    }

    /** SND-3 không cho đổi nơi lấy hàng: luôn lấy theo đơn, bỏ qua giá trị client gửi lên. */
    public void keepPickup(ShipmentOrder o) {
        pickupContact = o.getPickupContact();
        pickupPhone = o.getPickupPhone();
        pickupWardCode = o.getPickupWard().getCode();
        pickupAddressLine = o.getPickupAddressLine();
    }

    // tiền lưu 2 số lẻ nhưng form chỉ nhận số nguyên VND
    private static BigDecimal whole(BigDecimal v) {
        return v == null ? null : v.setScale(0, RoundingMode.HALF_UP);
    }
}
