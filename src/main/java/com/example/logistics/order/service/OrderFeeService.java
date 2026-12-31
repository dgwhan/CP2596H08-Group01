package com.example.logistics.order.service;

import com.example.logistics.entities.Customer;
import com.example.logistics.entities.OrderFeeLine;
import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.Surcharge;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.entities.enums.FeeLineType;
import com.example.logistics.entities.enums.SurchargeCondition;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.pricing.dto.QuoteRequest;
import com.example.logistics.pricing.dto.QuoteResponse;
import com.example.logistics.pricing.repository.PriceTableRepository;
import com.example.logistics.pricing.repository.SurchargeRepository;
import com.example.logistics.pricing.service.PricingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Điền nội dung đơn, báo giá và chốt phí; dùng chung cho tạo đơn và thay đổi đơn. */
@Service
@RequiredArgsConstructor
class OrderFeeService {
    private final OrderFeeLineRepository fees;
    private final WardCatalogRepository wards;
    private final PricingService pricing;
    private final PriceTableRepository priceTables;
    private final SurchargeRepository surcharges;

    QuoteResponse quote(Customer sender, ShipmentOrder o, OrderItem item) {
        return pricing.quote(sender, toQuote(o, item));
    }

    /** Tính lại cho nội dung mới theo bảng giá đã chốt trên đơn. */
    QuoteResponse requote(ShipmentOrder order, ShipmentOrder draft, OrderItem draftItem) {
        return pricing.requote(order, toQuote(draft, draftItem));
    }

    /** Điền dữ liệu form vào đơn, chưa tính phí. */
    void fill(ShipmentOrder o, OrderItem item, OrderForm f) {
        WardCatalog pickup = ward(f.getPickupWardCode(), "pickup");
        WardCatalog delivery = ward(f.getDeliveryWardCode(), "delivery");
        o.setPickupContact(f.getPickupContact().trim());
        o.setPickupPhone(f.getPickupPhone());
        o.setPickupWard(pickup);
        o.setFromZone(pickup.getZone());
        o.setPickupAddressLine(f.getPickupAddressLine().trim());
        o.setPickupDate(f.getPickupDate());
        o.setPickupSlot(f.getPickupSlot());
        o.setRecipientName(f.getRecipientName().trim());
        o.setRecipientPhone(f.getRecipientPhone());
        o.setDeliveryWard(delivery);
        o.setToZone(delivery.getZone());
        o.setDeliveryAddressLine(f.getDeliveryAddressLine().trim());
        o.setServiceType(f.getServiceType());
        o.setFragile(f.isFragile());
        o.setCodAmount(f.getCodAmount() == null ? BigDecimal.ZERO : f.getCodAmount());
        o.setPackageCount(f.getQuantity().shortValue());
        item.setItemType(f.getGoodsType().name());
        item.setDescription(f.getDescription());
        item.setQuantity(f.getQuantity());
        item.setWeightKg(f.getWeightKg());
        item.setLengthCm(f.getLengthCm());
        item.setWidthCm(f.getWidthCm());
        item.setHeightCm(f.getHeightCm());
        item.setDeclaredValue(f.getDeclaredValue());
        o.setActualWeightKg(f.getWeightKg().multiply(BigDecimal.valueOf(f.getQuantity())));
    }

    /** Chụp lại phí lúc lưu để sửa bảng giá sau này không làm đổi đơn cũ. */
    void applyFees(ShipmentOrder o, QuoteResponse q) {
        boolean priced = q != null;
        o.setPriceTable(priced ? priceTables.getReferenceById(q.priceTable().id()) : null);
        o.setChargeableWeightKg(priced ? q.weights().chargeableKg() : o.getActualWeightKg());
        o.setShippingFee(BigDecimal.valueOf(priced ? q.transportFeeVnd() : 0));
        o.setSurchargeTotal(BigDecimal.valueOf(priced ? q.totalVnd() + q.discountVnd() - q.transportFeeVnd() : 0));
        o.setDiscountAmount(BigDecimal.valueOf(priced ? q.discountVnd() : 0));
        o.setContractDiscountPct(priced ? q.feeLines().stream()
                .filter(line -> "DISCOUNT".equals(line.lineType()))
                .map(QuoteResponse.FeeLine::rateValue).findFirst().orElse(BigDecimal.ZERO) : BigDecimal.ZERO);
        o.setTotalFee(BigDecimal.valueOf(priced ? q.totalVnd() : 0));
    }

    /** Thay toàn bộ dòng phí của đơn đã lưu. {@code q} null: đơn Nháp chưa tính được phí. */
    void replaceLines(ShipmentOrder o, QuoteResponse q) {
        fees.deleteByOrderId(o.getId());
        if (q != null) fees.saveAll(feeLines(o, q));
    }

    private static QuoteRequest toQuote(ShipmentOrder o, OrderItem i) {
        return new QuoteRequest(o.getPickupWard().getCode(), o.getPickupAddressLine(),
                o.getDeliveryWard().getCode(), o.getDeliveryAddressLine(), o.getPickupDate(),
                o.getPickupSlot().name(), o.getServiceType(),
                List.of(new QuoteRequest.Item(i.getItemType(), i.getQuantity(), i.getWeightKg(),
                        i.getLengthCm(), i.getWidthCm(), i.getHeightCm(), i.getDeclaredValue())),
                o.isFragile() ? Set.of(SurchargeCondition.FRAGILE.name()) : Set.of(), o.getCodAmount());
    }

    private List<OrderFeeLine> feeLines(ShipmentOrder o, QuoteResponse q) {
        Map<String, Surcharge> byCode = surcharges
                .findByPriceTableIdAndIsActiveTrueOrderByCode(q.priceTable().id()).stream()
                .collect(Collectors.toMap(Surcharge::getCode, Function.identity()));
        return q.feeLines().stream().map(l -> {
            OrderFeeLine line = new OrderFeeLine();
            line.setOrder(o);
            line.setLineType(FeeLineType.valueOf(l.lineType()));
            if (line.getLineType() == FeeLineType.SURCHARGE) line.setSurcharge(byCode.get(l.code()));
            line.setDescription(l.name());
            line.setAmount(BigDecimal.valueOf(l.amountVnd()));
            return line;
        }).toList();
    }

    private WardCatalog ward(String code, String label) {
        return wards.findByCodeIgnoreCaseAndIsActiveTrue(code).filter(w -> w.getZone() != null)
                .orElseThrow(() -> new IllegalArgumentException("Choose a valid " + label + " ward."));
    }
}
