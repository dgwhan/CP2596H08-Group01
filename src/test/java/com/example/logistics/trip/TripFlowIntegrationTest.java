package com.example.logistics.trip;

import com.example.logistics.entities.enums.FailReason;
import com.example.logistics.entities.enums.ScanType;
import com.example.logistics.entities.enums.TripType;
import com.example.logistics.fleet.repository.FleetHubRepository;
import com.example.logistics.sender.service.SenderDashboardService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import com.example.logistics.trip.service.FieldService;
import com.example.logistics.trip.service.HubScanService;
import com.example.logistics.trip.service.TripService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cần một PostgreSQL dùng xong bỏ, đã có seed; dùng chung biến môi trường với ArBillingIntegrationTest. */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ACC3_TEST_DB_URL", matches = ".+")
class TripFlowIntegrationTest {
    private static final String DSP = "dispatcher@kargo.vn";
    private static final String DRV = "driver@kargo.vn";
    private static final long HUB = 2;   // bưu cục của hai tài khoản trên
    private static final long WARD = 31135; // xã/phường do bưu cục này phục vụ
    @TempDir static Path uploads;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry p) {
        p.add("spring.datasource.url", () -> System.getenv("ACC3_TEST_DB_URL"));
        p.add("spring.datasource.username", () -> System.getenv().getOrDefault("ACC3_TEST_DB_USER", "postgres"));
        p.add("spring.datasource.password", () -> System.getenv().getOrDefault("ACC3_TEST_DB_PASSWORD", "postgres"));
        p.add("app.upload-dir", () -> uploads.toString());
    }

    @Autowired TripService trips;
    @Autowired FieldService field;
    @Autowired HubScanService hubScan;
    @Autowired ShipmentOrderRepository orders;
    @Autowired SenderDashboardService dashboards;
    @Autowired FleetHubRepository hubs;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    private Long vehicle;
    private String waybill;

    @BeforeEach
    void setUp() {
        jdbc.update("update trip set trip_date = trip_date - 30");
        String plate = "65C-" + (10000 + jdbc.queryForObject("select nextval('app_id_seq')", Long.class) % 90000);
        vehicle = jdbc.queryForObject("""
                insert into vehicle (id, hub_id, plate_no, vehicle_type, payload_kg, volume_m3, required_license_class)
                values (nextval('app_id_seq'), ?, ?, 'Van', 500, 5, 'B2') returning id""", Long.class, HUB, plate);
        // một đơn Đã xác nhận chưa dùng, nơi lấy và nơi giao cùng bưu cục
        waybill = jdbc.queryForObject("""
                select o.waybill_no from shipment_order o where o.status = 'CONFIRMED'
                and not exists (select 1 from trip_shipment s where s.order_id = o.id) order by o.id limit 1""", String.class);
        jdbc.update("update shipment_order set pickup_ward_id = ?, delivery_ward_id = ?, cod_amount = 150000 where waybill_no = ?",
                WARD, WARD, waybill);
    }

    @Test
    void threeFailedPickupsCancelTheOrder() {
        for (int i = 1; i <= 3; i++) {
            assertThat(orderStatus()).isEqualTo("CONFIRMED");
            Long trip = startTrip(TripType.PICKUP);
            assertThat(orders.isInTrip(orderId())).isTrue();
            field.pickupFailed(DRV, trip, stop(trip), "Sender absent");
            assertThat(orders.isInTrip(orderId())).isFalse(); // Sender lại đổi, hủy được; Dispatcher xếp lại được
        }
        assertThat(orderStatus()).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("select note from order_status_history where order_id = ? order by id desc limit 1",
                String.class, orderId())).contains("3 of 3", "Sender absent");
    }

    @Test
    void deliveredOrderReachesTheSenderDashboard() throws Exception {
        String sender = jdbc.queryForObject("""
                select u.email from user_account u join shipment_order o on o.customer_id = u.customer_id
                where o.waybill_no = ?""", String.class, waybill);
        BigDecimal before = codToBePaid(sender);
        page(get("/trips/new?type=PICKUP"), DSP, "DISPATCHER", waybill);
        Long pickup = startTrip(TripType.PICKUP);
        assertThatThrownBy(() -> trips.create(DSP, TripType.PICKUP, LocalDate.now(), "MORNING", 2L, null, vehicle, List.of(waybill)))
                .hasMessageContaining("not available"); // xe đang chạy
        page(get("/my/trips/" + pickup), DRV, "DRIVER", "Could not pick up");
        field.pickedUp(DRV, pickup, stop(pickup));
        assertThat(jdbc.queryForObject("select status::text from vehicle where id = ?", String.class, vehicle)).isEqualTo("AVAILABLE");
        assertThat(jdbc.queryForObject("select status::text from trip where id = ?", String.class, pickup)).isEqualTo("COMPLETED");

        assertThatThrownBy(() -> newTrip(TripType.DELIVERY)).hasMessageContaining("already has a trip");
        jdbc.update("update trip set trip_date = trip_date - 30");
        assertThatThrownBy(() -> newTrip(TripType.DELIVERY)).hasMessageContaining("no longer available"); // chưa nhập bưu cục
        hubScan.scan(DSP, waybill, ScanType.HUB_IN);
        assertThat(orderStatus()).isEqualTo("IN_TRANSIT");
        assertThatThrownBy(() -> hubScan.scan(DSP, waybill, ScanType.HUB_IN)).hasMessageContaining("already checked in");
        page(get("/scan"), DSP, "DISPATCHER", waybill);
        page(get("/trips/new?type=DELIVERY"), DSP, "DISPATCHER", waybill);

        Long delivery = newTrip(TripType.DELIVERY);
        assertThatThrownBy(() -> hubScan.scan(DSP, waybill, ScanType.HUB_OUT)).hasMessageContaining("planned trip");
        page(get("/trips/" + delivery), DSP, "DISPATCHER", "Cancel this trip?");
        field.start(DRV, delivery);
        assertThat(orderStatus()).isEqualTo("OUT_FOR_DELIVERY");
        page(get("/my/trips/" + delivery), DRV, "DRIVER", "COD collected");
        field.delivered(DRV, delivery, stop(delivery), new BigDecimal("150000"), photo());

        assertThat(orderStatus()).isEqualTo("DELIVERED");
        assertThat(jdbc.queryForObject("select count(*) from cod_collection where order_id = ? and status = 'COLLECTED'",
                Integer.class, orderId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select delivered_by from shipment_order where id = ?", Long.class, orderId())).isEqualTo(2);
        assertThat(codToBePaid(sender).subtract(before)).isEqualByComparingTo("150000");
        page(get("/trips"), DSP, "DISPATCHER", "TRP-" + delivery);
        page(get("/my/trips"), DRV, "DRIVER", "TRP-" + delivery);
        page(get("/orders/" + waybill), sender, "SENDER", "Arrived at");
    }

    @Test
    void threeFailedDeliveriesReturnTheParcelToTheSender() throws Exception {
        Long pickup = startTrip(TripType.PICKUP);
        field.pickedUp(DRV, pickup, stop(pickup));
        for (int i = 1; i <= 3; i++) {
            hubScan.scan(DSP, waybill, ScanType.HUB_IN);
            Long trip = startTrip(TripType.DELIVERY);
            field.deliveryFailed(DRV, trip, stop(trip), FailReason.CUSTOMER_UNAVAILABLE, null);
            assertThat(orderStatus()).isEqualTo(i < 3 ? "DELIVERY_FAILED" : "RETURNING");
        }
        hubScan.scan(DSP, waybill, ScanType.HUB_IN);
        assertThat(orderStatus()).isEqualTo("RETURNING");
        Long back = startTrip(TripType.DELIVERY);
        page(get("/my/trips/" + back), DRV, "DRIVER", "Returned to sender");
        field.returned(DRV, back, stop(back));
        assertThat(orderStatus()).isEqualTo("RETURNED");
        assertThat(jdbc.queryForObject("select count(*) from cod_collection where order_id = ?", Integer.class, orderId())).isZero();
    }

    @Test
    void cancelledTripReleasesItsOrders() {
        Long trip = newTrip(TripType.PICKUP);
        assertThatThrownBy(() -> newTrip(TripType.PICKUP)).hasMessageContaining("already has a trip");
        trips.cancel(DSP, trip, "Rain");
        assertThat(orders.isInTrip(orderId())).isFalse();
        assertThatThrownBy(() -> field.start(DRV, trip)).hasMessageContaining("not found");
    }

    @Test
    void nearestSortingCenterFollowsTheTransitRoutes() {
        // Cần Thơ do chính trung tâm phân loại phục vụ; An Giang chỉ có bưu cục giao nên lấy trung tâm nối gần nhất
        assertThat(hubs.findNearestSortingCenter(1L, 92L, -1L).orElseThrow().getId()).isEqualTo(2);
        Long expected = jdbc.queryForObject("""
                select r.to_hub_id from transit_route r join hub h on h.id = r.to_hub_id and h.hub_type = 'TRANSIT'
                where r.from_hub_id = 6 order by r.distance_km limit 1""", Long.class);
        assertThat(hubs.findNearestSortingCenter(1L, 91L, -1L).orElseThrow().getId()).isEqualTo(expected);
        assertThat(hubs.findNearestSortingCenter(1L, -1L, -1L)).isEmpty();
    }

    private Long newTrip(TripType type) {
        return trips.create(DSP, type, LocalDate.now(), "MORNING", 2L, null, vehicle, List.of(waybill));
    }

    private Long startTrip(TripType type) {
        jdbc.update("update trip set trip_date = trip_date - 30"); // mỗi người chỉ một chuyến mỗi ca
        Long id = newTrip(type);
        field.start(DRV, id);
        return id;
    }

    private Long stop(Long trip) {
        return jdbc.queryForObject("select id from trip_shipment where trip_id = ?", Long.class, trip);
    }

    private Long orderId() {
        return jdbc.queryForObject("select id from shipment_order where waybill_no = ?", Long.class, waybill);
    }

    private String orderStatus() {
        return jdbc.queryForObject("select status::text from shipment_order where waybill_no = ?", String.class, waybill);
    }

    private BigDecimal codToBePaid(String sender) {
        return dashboards.dashboard(sender, SenderDashboardService.Period.of(null, null)).codToBePaid();
    }

    private void page(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String email,
                      String role, String text) throws Exception {
        mvc.perform(request.with(user(email).roles(role))).andExpect(status().isOk())
                .andExpect(content().string(containsString(text)));
    }

    private static MockMultipartFile photo() {
        return new MockMultipartFile("photo", "a.jpg", "image/jpeg", new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0});
    }
}
