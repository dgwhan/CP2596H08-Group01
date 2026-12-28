package com.example.logistics.order.dto;

import com.example.logistics.entities.ShipmentOrder;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Những gì Sender còn đổi được khi KARGO đã giữ hàng: người nhận, nơi giao và COD. */
@Getter
@Setter
public class RecipientForm {
    @NotBlank(message = "Enter the recipient name.") @Size(max = 150, message = "Use at most 150 characters.")
    private String recipientName;
    @NotBlank(message = "Enter the recipient phone.")
    @Pattern(regexp = "0\\d{9,10}", message = "Phone must be 10-11 digits starting with 0.")
    private String recipientPhone;
    @NotBlank(message = "Choose the delivery ward.")
    private String deliveryWardCode;
    @NotBlank(message = "Enter the delivery address.") @Size(max = 255, message = "Use at most 255 characters.")
    private String deliveryAddressLine;
    @PositiveOrZero(message = "COD cannot be negative.")
    @Digits(integer = 12, fraction = 0, message = "Enter a whole amount in VND.")
    private BigDecimal codAmount;
    @NotBlank(message = "Enter the reason.") @Size(max = 255, message = "Use at most 255 characters.")
    private String reason;
    /** Phí mới Sender đã thấy ở lần xem trước; khác phí tính lại thì cho xem lại trước khi gửi. */
    private BigDecimal seenFee;

    public static RecipientForm of(ShipmentOrder o) {
        RecipientForm f = new RecipientForm();
        f.recipientName = o.getRecipientName();
        f.recipientPhone = o.getRecipientPhone();
        f.deliveryWardCode = o.getDeliveryWard().getCode();
        f.deliveryAddressLine = o.getDeliveryAddressLine();
        f.codAmount = o.getCodAmount().setScale(0, RoundingMode.HALF_UP);
        return f;
    }

    public void copyTo(OrderForm f) {
        f.setRecipientName(recipientName);
        f.setRecipientPhone(recipientPhone);
        f.setDeliveryWardCode(deliveryWardCode);
        f.setDeliveryAddressLine(deliveryAddressLine);
        f.setCodAmount(codAmount);
    }
}
