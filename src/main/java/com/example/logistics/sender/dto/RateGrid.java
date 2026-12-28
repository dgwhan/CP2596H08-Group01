package com.example.logistics.sender.dto;

import com.example.logistics.entities.PriceRate;
import com.example.logistics.entities.enums.ServiceType;

import java.math.BigDecimal;
import java.util.*;

/** Bảng cước của một nơi lấy và một dịch vụ: mỗi dòng là nơi giao, mỗi cột là một bậc cân. */
public record RateGrid(List<Tier> tiers, List<Row> rows) {
    public record Tier(BigDecimal from, BigDecimal to) implements Comparable<Tier> {
        public Tier {
            from = from.stripTrailingZeros(); // 2.000 và 2 là một bậc
            to = to.stripTrailingZeros();
        }

        public String label() {
            return from.signum() == 0 ? "Under " + to.toPlainString() + " kg"
                    : from.toPlainString() + " - " + to.toPlainString() + " kg";
        }

        @Override
        public int compareTo(Tier o) {
            int c = from.compareTo(o.from);
            return c != 0 ? c : to.compareTo(o.to);
        }
    }

    /**
     * {@code prices} theo đúng thứ tự {@code tiers}, null là không có giá. {@code extraPerKg} cộng cho mỗi kg vượt
     * {@code maxKg}, null là không nhận nặng hơn; chỉ bậc cuối của tuyến có hiệu lực, như PricingService.
     */
    public record Row(String zone, boolean sameZone, List<BigDecimal> prices, BigDecimal extraPerKg, BigDecimal maxKg) {}

    public static RateGrid of(List<PriceRate> rates, Long fromZoneId, ServiceType service) {
        SortedSet<Tier> tiers = new TreeSet<>();
        Map<Long, List<PriceRate>> byDestination = new LinkedHashMap<>();
        for (PriceRate r : rates) {
            if (r.getServiceType() != service || !r.getFromZone().getId().equals(fromZoneId)) continue;
            tiers.add(tier(r));
            byDestination.computeIfAbsent(r.getToZone().getId(), k -> new ArrayList<>()).add(r);
        }
        List<Row> rows = byDestination.values().stream().map(route -> {
            Map<Tier, BigDecimal> prices = new HashMap<>();
            route.forEach(r -> prices.put(tier(r), r.getBasePrice()));
            PriceRate last = Collections.max(route, Comparator.comparing(PriceRate::getWeightFromKg));
            return new Row(last.getToZone().getName(), last.getToZone().getId().equals(fromZoneId),
                    tiers.stream().map(prices::get).toList(), last.getExtraPricePerKg(), tier(last).to());
        }).sorted(Comparator.comparing(r -> !r.sameZone())).toList(); // cùng vùng lên đầu, còn lại giữ thứ tự
        return new RateGrid(List.copyOf(tiers), rows);
    }

    /** Mức cân cao nhất nếu mọi tuyến như nhau, để ghi một lần ở tiêu đề cột; khác nhau thì null. */
    public BigDecimal commonMaxKg() {
        List<BigDecimal> max = rows.stream().map(Row::maxKg).distinct().toList();
        return max.size() == 1 ? max.get(0) : null;
    }

    private static Tier tier(PriceRate r) {
        return new Tier(r.getWeightFromKg(), r.getWeightToKg());
    }
}
