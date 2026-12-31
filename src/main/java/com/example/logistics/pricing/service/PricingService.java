package com.example.logistics.pricing.service;

import com.example.logistics.common.exception.ApiException;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.*;
import com.example.logistics.fleet.repository.FleetHubRepository;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.pricing.dto.QuoteRequest;
import com.example.logistics.pricing.dto.QuoteResponse;
import com.example.logistics.pricing.repository.*;
import com.example.logistics.pricing.repository.PriceRateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class PricingService {
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final PriceTableRepository priceTables;
    private final WardCatalogRepository wards;
    private final PriceRateRepository rates;
    private final SurchargeRepository surcharges;
    private final ContractScopeRepository scopes;
    private final NetworkVersionRepository networks;
    private final ServiceAreaRepository serviceAreas;
    private final FleetHubRepository hubs;

    /**
     * A customer with a contract only uses a signed contract price. Public pricing is for customers without a contract.
     * Rỗng: bảng chưa có hoặc hết hiệu lực, {@link #quote} cũng từ chối nên chưa gửi đơn được.
     */
    public Optional<PriceTable> priceTable(Customer customer, LocalDate today) {
        if (customer.getContract() != null) {
            if (!customer.getContract().priceScheduleCovers(today)) return Optional.empty();
            return Optional.ofNullable(customer.getContract().priceTableOn(today))
                    .filter(t -> t.getStatus() == PriceStatus.ACTIVE && !today.isBefore(t.getEffectiveFrom())
                            && (t.getEffectiveTo() == null || !today.isAfter(t.getEffectiveTo())));
        }
        return priceTables.findPublic(PriceStatus.ACTIVE, today);
    }

    // noRollbackFor: lưu đơn Nháp vẫn chạy tiếp khi chưa tính được phí
    @Transactional(readOnly = true, noRollbackFor = ApiException.class)
    public QuoteResponse quote(Customer sender, QuoteRequest request) {
        if (sender.getStatus() != CustomerStatus.ACTIVE) {
            throw error("SENDER_NOT_ACTIVE", "Your account is not active, so you cannot create orders.", HttpStatus.FORBIDDEN);
        }

        LocalDate pricingDate = request.pickupDate();
        Contract contract = sender.getContract();
        boolean activeContract = sender.hasRunningContract(pricingDate);
        if (contract != null && !activeContract) {
            throw error("NO_EFFECTIVE_PRICE_TABLE", "Your contract is not in effect on the pickup date. Please sign or renew your contract to continue.",
                    HttpStatus.UNPROCESSABLE_CONTENT);
        }
        PriceTable table = priceTable(sender, pricingDate).orElseThrow(() -> error(
                "NO_EFFECTIVE_PRICE_TABLE", contract == null
                        ? "No public price table is in effect on the pickup date."
                        : "Your signed contract price is not in effect on the pickup date. Please sign the next price term to continue.",
                HttpStatus.UNPROCESSABLE_CONTENT));
        if (table.getStatus() != PriceStatus.ACTIVE || pricingDate.isBefore(table.getEffectiveFrom())
                || (table.getEffectiveTo() != null && pricingDate.isAfter(table.getEffectiveTo()))) {
            throw error("NO_EFFECTIVE_PRICE_TABLE", "Your price table is not in effect on the pickup date.", HttpStatus.UNPROCESSABLE_CONTENT);
        }
        return price(table, contract, activeContract, request,
                activeContract ? contract.discountPctOn(pricingDate) : BigDecimal.ZERO);
    }

    /** SND-3: tính lại theo bảng giá và hợp đồng đã chốt trên đơn, kể cả khi bảng giá đó đã hết hiệu lực. */
    @Transactional(readOnly = true)
    public QuoteResponse requote(ShipmentOrder order, QuoteRequest request) {
        return price(order.getPriceTable(), order.getContract(), order.getContract() != null, request,
                order.getContractDiscountPct());
    }

    private QuoteResponse price(PriceTable table, Contract contract, boolean activeContract, QuoteRequest request,
                                BigDecimal discountPct) {
        LocalDate pricingDate = request.pickupDate();
        WardCatalog pickup = wards.findByCodeIgnoreCaseAndIsActiveTrue(request.pickupWardCode())
                .orElseThrow(() -> error("WARD_NOT_FOUND", "The pickup ward was not found.", HttpStatus.NOT_FOUND));
        WardCatalog delivery = wards.findByCodeIgnoreCaseAndIsActiveTrue(request.deliveryWardCode())
                .orElseThrow(() -> error("WARD_NOT_FOUND", "The delivery ward was not found.", HttpStatus.NOT_FOUND));
        if (pickup.getZone() == null || delivery.getZone() == null) {
            throw error("WARD_ZONE_NOT_CONFIGURED", "This ward has no pricing zone yet.", HttpStatus.UNPROCESSABLE_CONTENT);
        }
        if (request.requirements() != null && request.requirements().stream()
                .anyMatch(code -> !SurchargeCondition.FRAGILE.name().equalsIgnoreCase(code))) {
            throw error("UNSUPPORTED_REQUIREMENT", "This transport requirement is not supported yet.",
                    HttpStatus.UNPROCESSABLE_CONTENT);
        }
        validateScope(contract, activeContract, request.serviceType(), delivery);
        validateServiceArea(pickup, delivery, pricingDate);
        validateCod(contract, activeContract, request.codAmountVnd());

        BigDecimal actualKg = BigDecimal.ZERO;
        BigDecimal volumetricKg = BigDecimal.ZERO;
        for (QuoteRequest.Item item : request.items()) {
            BigDecimal multiplier = BigDecimal.valueOf(item.quantity());
            actualKg = actualKg.add(item.weightKg().multiply(multiplier));
            BigDecimal volume = item.lengthCm().multiply(item.widthCm()).multiply(item.heightCm())
                    .divide(BigDecimal.valueOf(table.getVolumetricDivisor()), 6, RoundingMode.HALF_UP);
            volumetricKg = volumetricKg.add(volume.multiply(multiplier));
        }
        BigDecimal chargeableKg = actualKg.max(volumetricKg).setScale(3, RoundingMode.HALF_UP);

        List<PriceRate> candidates = rates.findByPriceTableIdOrderByFromZoneIdAscToZoneIdAscServiceTypeAscWeightFromKgAsc(table.getId())
                .stream().filter(rate -> rate.getFromZone().getId().equals(pickup.getZone().getId())
                        && rate.getToZone().getId().equals(delivery.getZone().getId())
                        && rate.getServiceType() == request.serviceType())
                .sorted(Comparator.comparing(PriceRate::getWeightFromKg)).toList();
        if (candidates.isEmpty()) {
            throw error("NO_MATCHING_RATE", "There is no rate for this route and service.", HttpStatus.UNPROCESSABLE_CONTENT);
        }
        PriceRate matched = candidates.stream()
                .filter(rate -> chargeableKg.compareTo(rate.getWeightFromKg()) >= 0
                        && chargeableKg.compareTo(rate.getWeightToKg()) < 0)
                .findFirst().orElse(null);
        BigDecimal excessKg = BigDecimal.ZERO;
        if (matched == null) {
            PriceRate last = candidates.get(candidates.size() - 1);
            if (chargeableKg.compareTo(last.getWeightToKg()) >= 0 && last.getExtraPricePerKg() != null) {
                matched = last;
                excessKg = chargeableKg.subtract(last.getWeightToKg()).max(BigDecimal.ZERO);
            } else {
                throw error("NO_MATCHING_RATE", "There is no rate for this billable weight.", HttpStatus.UNPROCESSABLE_CONTENT);
            }
        }

        List<QuoteResponse.FeeLine> lines = new ArrayList<>();
        long baseVnd = wholeVnd(matched.getBasePrice());
        lines.add(new QuoteResponse.FeeLine("BASE_RATE", "Base rate", "BASE", "FIXED", null,
                matched.getBasePrice(), baseVnd));
        long excessVnd = 0;
        if (excessKg.signum() > 0) {
            excessVnd = wholeVnd(excessKg.multiply(matched.getExtraPricePerKg()));
            lines.add(new QuoteResponse.FeeLine("OVERWEIGHT", "Overweight charge", "BASE", "FIXED", null,
                    matched.getExtraPricePerKg(), excessVnd));
        }
        long transportVnd = baseVnd + excessVnd;

        Set<String> conditions = new HashSet<>();
        if (request.requirements() != null) request.requirements().forEach(value -> conditions.add(value.toUpperCase(Locale.ROOT)));
        request.items().forEach(item -> conditions.add(item.itemType().toUpperCase(Locale.ROOT)));
        if (delivery.getZone().getCode().toUpperCase(Locale.ROOT).contains("REMOTE")) {
            conditions.add(SurchargeCondition.REMOTE_AREA.name());
        }
        for (Surcharge surcharge : surcharges.findByPriceTableIdAndIsActiveTrueOrderByCode(table.getId())) {
            String condition = normalizeCondition(surcharge.getConditionType());
            boolean applies = SurchargeCondition.ALWAYS.name().equals(condition)
                    || (SurchargeCondition.COD.name().equals(condition) && request.codAmountVnd().signum() > 0)
                    || conditions.contains(condition);
            if (!applies) continue;
            BigDecimal basis = SurchargeCondition.COD.name().equals(condition)
                    ? request.codAmountVnd() : BigDecimal.valueOf(transportVnd);
            long amount = surcharge.getCalcType() == CalcType.PERCENT
                    ? wholeVnd(basis.multiply(surcharge.getValue()).divide(HUNDRED, 8, RoundingMode.HALF_UP))
                    : wholeVnd(surcharge.getValue());
            lines.add(new QuoteResponse.FeeLine(surcharge.getCode(), surcharge.getName(), "SURCHARGE",
                    surcharge.getCalcType().name(), surcharge.getCalcType() == CalcType.PERCENT ? wholeVnd(basis) : null,
                    surcharge.getValue(), amount));
        }

        if (!activeContract) discountPct = BigDecimal.ZERO;
        long surchargeTotal = lines.stream().filter(line -> "SURCHARGE".equals(line.lineType()))
                .mapToLong(QuoteResponse.FeeLine::amountVnd).sum();
        long discountVnd = discountPct == null || discountPct.signum() <= 0 ? 0
                : wholeVnd(BigDecimal.valueOf(transportVnd).multiply(discountPct)
                .divide(HUNDRED, 8, RoundingMode.HALF_UP));
        if (discountVnd > 0) {
            lines.add(new QuoteResponse.FeeLine("CONTRACT_DISCOUNT", "Contract discount", "DISCOUNT",
                    "PERCENT", transportVnd, discountPct, -discountVnd));
        }
        long total = transportVnd + surchargeTotal - discountVnd;

        return new QuoteResponse(UUID.randomUUID().toString(), "VND",
                new QuoteResponse.PriceTableInfo(table.getId(), table.getCode(), table.getEffectiveFrom(),
                        table.getEffectiveTo(), table.getVolumetricDivisor()),
                new QuoteResponse.Route(pickup.getZone().getCode(), delivery.getZone().getCode()),
                new QuoteResponse.Weights(actualKg.setScale(3, RoundingMode.HALF_UP),
                        volumetricKg.setScale(3, RoundingMode.HALF_UP), chargeableKg),
                transportVnd, List.copyOf(lines), discountVnd,
                new QuoteResponse.Tax(null, null, null), total,
                List.of("VAT is not configured in the price table."));
    }

    private void validateScope(Contract contract, boolean activeContract, ServiceType service, WardCatalog delivery) {
        if (!activeContract) return;
        List<ContractScope> contractScopes = scopes.findByContractId(contract.getId());
        if (contractScopes.isEmpty()) return;
        boolean matches = contractScopes.stream().anyMatch(scope -> scope.getServiceType() == service
                && (scope.getProvince() == null || scope.getProvince().getId().equals(delivery.getProvince().getId())));
        if (!matches) throw error("CONTRACT_OUT_OF_SCOPE", "Your contract does not cover this service or delivery province.", HttpStatus.UNPROCESSABLE_CONTENT);
    }

    private void validateServiceArea(WardCatalog pickup, WardCatalog delivery, LocalDate date) {
        NetworkVersion network = networks.findFirstByStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromDescVersionNoDesc(
                NetworkStatus.PUBLISHED, date).orElseThrow(() -> error("SERVICE_NETWORK_NOT_CONFIGURED",
                "No service network is in effect on the pickup date.", HttpStatus.UNPROCESSABLE_CONTENT));
        if (serviceAreas.findFirstByNetworkVersionIdAndWardId(network.getId(), pickup.getId()).isEmpty()) {
            throw error("PICKUP_WARD_NOT_SERVICEABLE", "KARGO does not pick up in " + pickup.getName() + ". "
                    + hubs.findNearestSortingCenter(network.getId(), pickup.getProvince().getId(), pickup.getZone().getId())
                    .map(PricingService::dropOff).orElse("Please contact KARGO to arrange a drop-off."),
                    HttpStatus.UNPROCESSABLE_CONTENT);
        }
        if (serviceAreas.findFirstByNetworkVersionIdAndWardId(network.getId(), delivery.getId()).isEmpty()) {
            throw error("WARD_NOT_SERVICEABLE", "The delivery ward is outside the service area.", HttpStatus.UNPROCESSABLE_CONTENT);
        }
    }

    private static String dropOff(Hub hub) {
        String contact = Stream.of(hub.getWorkingHours(), hub.getPhone()).filter(Objects::nonNull)
                .collect(Collectors.joining(", "));
        return "Please bring your parcel to the nearest sorting center: " + hub.getName() + ", " + hub.getAddressLine()
                + (contact.isEmpty() ? "." : " (" + contact + ").");
    }

    private void validateCod(Contract contract, boolean activeContract, BigDecimal cod) {
        if (cod.signum() == 0 || !activeContract) return;
        BigDecimal limit = contract.getCodLimitPerOrder();
        if (limit != null && cod.compareTo(limit) > 0) {
            throw error("COD_LIMIT_EXCEEDED", "The COD amount is over the per-order limit in your contract.", HttpStatus.UNPROCESSABLE_CONTENT);
        }
    }

    public static String normalizeCondition(String raw) {
        if (raw == null || raw.isBlank() || "ALL".equalsIgnoreCase(raw)) return SurchargeCondition.ALWAYS.name();
        if ("REMOTE".equalsIgnoreCase(raw)) return SurchargeCondition.REMOTE_AREA.name();
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    private long wholeVnd(BigDecimal amount) {
        return amount.setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private ApiException error(String code, String message, HttpStatus status) {
        return new ApiException(code, message, status);
    }
}
