package com.example.logistics.sender.service;

import com.example.logistics.entities.Customer;
import com.example.logistics.sender.dto.SenderDashboard;
import com.example.logistics.sender.repository.SenderDashboardRepository;
import com.example.logistics.sender.service.SenderDashboardService.Period;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SenderDashboardServiceTest {
    private static final LocalDate D = LocalDate.of(2026, 12, 1);

    private record Row(LocalDate getDay, String getStatus, long getTotal) implements SenderDashboardRepository.DayCount {}

    @Test
    void groupsStatusesAndComputesTheSuccessRate() {
        SenderDashboardRepository repo = mock(SenderDashboardRepository.class);
        SenderService senders = mock(SenderService.class);
        Customer me = new Customer();
        me.setId(1L);
        when(senders.current("me@test")).thenReturn(me);
        when(repo.countByDayAndStatus(eq(1L), any(), any())).thenReturn(List.of(
                new Row(D, "DRAFT", 1), new Row(D, "PENDING", 2), new Row(D, "PICKED_UP", 1),
                new Row(D.plusDays(2), "OUT_FOR_DELIVERY", 1), new Row(D, "DELIVERED", 2),
                new Row(D, "RETURNED", 1), new Row(D, "CANCELLED", 1)));

        SenderDashboard d = new SenderDashboardService(repo, senders).dashboard("me@test", new Period(D, D.plusDays(2)));

        assertThat(d.total()).isEqualTo(9);
        assertThat(d.pending()).isEqualTo(2);
        assertThat(d.inTransit()).isEqualTo(2);
        assertThat(d.delivered()).isEqualTo(2);
        assertThat(d.failed()).isEqualTo(1);
        assertThat(d.successPct()).isEqualTo(67);
        assertThat(d.stages().stream().mapToLong(SenderDashboard.Stage::count).sum()).isEqualTo(d.total());
        assertThat(d.axisMax()).isEqualTo(8);
        assertThat(d.points()).extracting(SenderDashboard.Point::count).containsExactly(8L, 0L, 1L);
    }

    @Test
    void axisTopIsRoundAndNeverBelowTheHighestColumn() {
        long[][] cases = {{0, 2}, {1, 2}, {3, 4}, {10, 10}, {11, 20}, {45, 60}, {100, 100}, {101, 200}};
        for (long[] c : cases) {
            var d = new SenderDashboard(D, D, 0, 0, 0, 0, 0, 0, 0, 0, 0, null, null,
                    List.of(new SenderDashboard.Point("x", c[0])));
            assertThat(d.axisMax()).as("max %d", c[0]).isEqualTo(c[1]);
        }
    }

    @Test
    void longPeriodsAreGroupedByMonth() {
        var points = SenderDashboardService.points(List.of(new Row(D, "PENDING", 2), new Row(D.plusDays(30), "DRAFT", 1)),
                new Period(LocalDate.of(2026, 10, 15), LocalDate.of(2026, 12, 31)));
        assertThat(points).containsExactly(new SenderDashboard.Point("10/2026", 0),
                new SenderDashboard.Point("11/2026", 0), new SenderDashboard.Point("12/2026", 3));
    }

    @Test
    void periodIsInclusiveInVietnamTimeAndAtMostOneYear() {
        Period p = Period.of(D, D);
        assertThat(p.start()).isEqualTo(Instant.parse("2026-11-30T17:00:00Z"));
        assertThat(p.end()).isEqualTo(Instant.parse("2026-12-01T17:00:00Z"));
        assertThat(Period.of(null, D).from()).isEqualTo(D.minusDays(29));
        assertThatThrownBy(() -> Period.of(D, D.minusDays(1))).hasMessageContaining("before the end date");
        assertThatThrownBy(() -> Period.of(D.minusDays(366), D)).hasMessageContaining("one year");
    }
}
