package com.example.logistics.sender.dto;

import com.example.logistics.entities.PriceRate;
import com.example.logistics.entities.PricingZone;
import com.example.logistics.entities.enums.ServiceType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RateGridTest {
    @Test
    void alignsPricesToTiersAndUsesOnlyTheLastTierForExtraWeight() {
        RateGrid g = RateGrid.of(List.of(
                rate(1, 2, "2.0", "5.0", "42000", null), // tuyến này không có bậc dưới 2 kg
                rate(1, 1, "0.000", "2.000", "18000", null), rate(1, 1, "2.000", "5.000", "29000", "3500"),
                rate(2, 1, "0", "9", "1", null)), 1L, ServiceType.STANDARD);

        assertThat(g.tiers()).extracting(RateGrid.Tier::label).containsExactly("Under 2 kg", "2 - 5 kg");
        assertThat(g.rows()).hasSize(2); // cùng vùng đứng đầu
        assertThat(g.commonMaxKg()).isEqualByComparingTo("5");
        assertThat(g.rows().get(0).sameZone()).isTrue();
        assertThat(g.rows().get(0).extraPerKg()).isEqualByComparingTo("3500");
        assertThat(g.rows().get(0).maxKg()).isEqualByComparingTo("5");
        assertThat(g.rows().get(1).prices()).containsExactly(null, new BigDecimal("42000"));
        assertThat(g.rows().get(1).extraPerKg()).isNull();
    }

    private static PriceRate rate(long from, long to, String min, String max, String price, String extra) {
        PriceRate r = new PriceRate();
        r.setFromZone(zone(from));
        r.setToZone(zone(to));
        r.setServiceType(ServiceType.STANDARD);
        r.setWeightFromKg(new BigDecimal(min));
        r.setWeightToKg(new BigDecimal(max));
        r.setBasePrice(new BigDecimal(price));
        r.setExtraPricePerKg(extra == null ? null : new BigDecimal(extra));
        return r;
    }

    private static PricingZone zone(long id) {
        PricingZone z = new PricingZone();
        z.setId(id);
        z.setName("Z" + id);
        return z;
    }
}
