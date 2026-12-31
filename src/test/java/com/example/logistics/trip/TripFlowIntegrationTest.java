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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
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
        // đơn Đã xác nhận riêng cho từng test, sao từ đơn mẫu; nơi lấy và nơi giao cùng bưu cục
        Long template = jdbc.queryForObject("select min(id) from shipment_order where price_table_id is not null", Long.class);
        Long id = jdbc.queryForObject("select nextval('app_id_seq')", Long.class);
        waybill = "KGT" + id;
        jdbc.update("""
                insert into shipment_order select (jsonb_populate_record(o, jsonb_build_object('id', ?::bigint, 'waybill_no', ?::text,
                    'status', 'CONFIRMED', 'failed_attempts', 0, 'delivered_by', null, 'pickup_slot', 'MORNING',
                    'pickup_ward_id', ?::bigint, 'delivery_ward_id', ?::bigint, 'cod_amount', 150000))).*
                from shipment_order o where id = ?""", id, waybill, WARD, WARD, template);
        for (String table : List.of("order_item", "order_fee_line")) {
            jdbc.update("insert into " + table + " select (jsonb_populate_record(t, jsonb_build_object('id', nextval('app_id_seq'), 'order_id', ?::bigint))).* from "
                    + table + " t where order_id = ?", id, template);
        }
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
        assertThat(incidents("PICKUP_FAILED")).isEqualTo(3);
    }

    @Test
    void deliveredOrderReachesTheSenderDashboard() throws Exception {
        String sender = sender();
        BigDecimal before = codToBePaid(sender);
        page(get("/trips/new?type=PICKUP"), DSP, "DISPATCHER", waybill);
        jdbc.update("update shipment_order set pickup_date = current_date - 1 where id = ?", orderId());
        page(get("/trips/new?type=PICKUP"), DSP, "DISPATCHER", "Late pickup");
        Long pickup = startTrip(TripType.PICKUP);
        assertThatThrownBy(() -> trips.create(DSP, TripType.PICKUP, LocalDate.now(), "MORNING", 2L, null, vehicle, List.of(waybill)))
                .hasMessageContaining("not available"); // xe đang chạy
        page(get("/my/trips/" + pickup), DRV, "DRIVER", "Could not pick up");
        String pickedUp = "/my/trips/" + pickup + "/stops/" + stop(pickup) + "/picked-up";
        send(post(pickedUp).param("code", "KG0").param("packages", packages()), DRV, "DRIVER", "error");
        send(post(pickedUp).param("code", waybill).param("packages", "99"), DRV, "DRIVER", "error");
        assertThat(orderStatus()).isEqualTo("CONFIRMED");
        send(post(pickedUp).param("code", waybill.toLowerCase()).param("packages", packages()), DRV, "DRIVER", "ok");
        assertThat(jdbc.queryForObject("select status::text from vehicle where id = ?", String.class, vehicle)).isEqualTo("AVAILABLE");
        assertThat(jdbc.queryForObject("select status::text from trip where id = ?", String.class, pickup)).isEqualTo("COMPLETED");

        assertThatThrownBy(() -> newTrip(TripType.DELIVERY)).hasMessageContaining("already has a trip");
        jdbc.update("update trip set trip_date = trip_date - 30");
        assertThatThrownBy(() -> newTrip(TripType.DELIVERY)).hasMessageContaining("no longer available"); // chưa nhập bưu cục
        hubScan.scan(DSP, waybill, ScanType.HUB_IN);
        assertThat(orderStatus()).isEqualTo("IN_TRANSIT");
        assertThatThrownBy(() -> hubScan.scan(DSP, waybill, ScanType.HUB_IN)).hasMessageContaining("already checked in");
        assertThatThrownBy(() -> hubScan.scan(DSP, "X" + waybill, ScanType.HUB_IN)).hasMessageContaining("No order");
        // lần quét bị báo lỗi vẫn để lại cảnh báo cho DSP-4 ở đúng bưu cục
        assertThat(jdbc.queryForObject("""
                select count(*) from incident i join staff_profile s on s.id = i.assignee_id
                where i.incident_type = 'WRONG_SCAN' and i.status = 'OPEN' and s.hub_id = ? and i.created_at is not null
                  and (i.order_id = ? or i.description like ?)""", Integer.class, HUB, orderId(), "%X" + waybill + "%")).isEqualTo(2);
        page(get("/scan"), DSP, "DISPATCHER", waybill);
        page(get("/trips/new?type=DELIVERY"), DSP, "DISPATCHER", waybill);

        Long delivery = newTrip(TripType.DELIVERY);
        assertThatThrownBy(() -> hubScan.scan(DSP, waybill, ScanType.HUB_OUT)).hasMessageContaining("planned trip");
        page(get("/trips/" + delivery), DSP, "DISPATCHER", "Cancel this trip?");
        field.start(DRV, delivery);
        assertThat(orderStatus()).isEqualTo("OUT_FOR_DELIVERY");
        page(get("/my/trips/" + delivery), DRV, "DRIVER", "COD collected");
        mvc.perform(multipart("/my/trips/" + delivery + "/stops/" + stop(delivery) + "/delivered").file(photo())
                        .param("collected", "150000").param("lat", "10.045162").param("lng", "105.746857")
                        .with(csrf()).with(user(DRV).roles("DRIVER"))).andExpect(flash().attributeExists("ok"));

        assertThat(orderStatus()).isEqualTo("DELIVERED");
        assertThat(jdbc.queryForObject("""
                select p.lat || ' ' || p.lng from delivery_proof p join delivery_attempt a on a.id = p.attempt_id
                where a.order_id = ?""", String.class, orderId())).isEqualTo("10.045162 105.746857");
        assertThat(jdbc.queryForObject("select count(*) from cod_collection where order_id = ? and status = 'PENDING'",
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
        field.pickedUp(DRV, pickup, stop(pickup), waybill, Integer.parseInt(packages()));
        for (int i = 1; i <= 3; i++) {
            hubScan.scan(DSP, waybill, ScanType.HUB_IN);
            Long trip = startTrip(TripType.DELIVERY);
            var form = multipart("/my/trips/" + trip + "/stops/" + stop(trip) + "/delivery-failed");
            if (i == 1) form.file(photo());
            mvc.perform(form.param("reason", "CUSTOMER_UNREACHABLE").with(csrf()).with(user(DRV).roles("DRIVER")))
                    .andExpect(flash().attributeExists("ok"));
            assertThat(orderStatus()).isEqualTo(i < 3 ? "DELIVERY_FAILED" : "RETURNING");
        }
        assertThat(jdbc.queryForList("""
                select a.attempt_no from delivery_proof p join delivery_attempt a on a.id = p.attempt_id
                where a.order_id = ? and a.fail_reason = 'CUSTOMER_UNREACHABLE'""", Integer.class, orderId())).containsExactly(1);
        assertThat(incidents("DELIVERY_FAILED")).isEqualTo(1); // chỉ lần thứ 3
        hubScan.scan(DSP, waybill, ScanType.HUB_IN);
        assertThat(orderStatus()).isEqualTo("RETURNING");
        Long back = startTrip(TripType.DELIVERY);
        page(get("/my/trips/" + back), DRV, "DRIVER", "Returned to sender");
        field.returned(DRV, back, stop(back));
        assertThat(orderStatus()).isEqualTo("RETURNED");
        assertThat(jdbc.queryForObject("select count(*) from cod_collection where order_id = ?", Integer.class, orderId())).isZero();
    }

    @Test
    void senderAnswersFailedDeliveries() throws Exception {
        String sender = sender();
        String page = "/orders/" + waybill;
        Long pickup = startTrip(TripType.PICKUP);
        field.pickedUp(DRV, pickup, stop(pickup), waybill, Integer.parseInt(packages()));
        hubScan.scan(DSP, waybill, ScanType.HUB_IN);
        page(get(page), sender, "SENDER", "KARGO has the parcel");
        failDelivery("Nobody home");
        page(get("/sender"), sender, "SENDER", "needs your answer");
        page(get(page), sender, "SENDER", "Attempt 1 of 3: Recipient not available");

        // giao lại: hiện cho Dispatcher và người giao, hết giá trị sau lần giao kế tiếp
        send(post(page + "/redeliver").param("from", LocalDate.now().toString()).param("note", "Ring twice"), sender, "SENDER", "ok");
        mvc.perform(get("/sender").with(user(sender).roles("SENDER"))).andExpect(content().string(not(containsString("needs your answer"))));
        page(get(page), sender, "SENDER", "You asked KARGO to deliver again");
        hubScan.scan(DSP, waybill, ScanType.HUB_IN);
        page(get("/trips/new?type=DELIVERY"), DSP, "DISPATCHER", "Ring twice");
        Long trip = newTrip2();
        page(get("/my/trips/" + trip), DRV, "DRIVER", "Ring twice");
        send(post(page + "/return").param("reason", "x"), sender, "SENDER", "error"); // đã vào chuyến
        field.start(DRV, trip);
        field.deliveryFailed(DRV, trip, stop(trip), FailReason.WRONG_ADDRESS, null, null, null, null);
        hubScan.scan(DSP, waybill, ScanType.HUB_IN);
        mvc.perform(get("/trips/new?type=DELIVERY").with(user(DSP).roles("DISPATCHER"))).andExpect(content().string(not(containsString("Ring twice"))));

        // đổi người nhận: xem phí, gửi, đơn bị giữ khỏi chuyến tới khi được duyệt
        page(get(page + "/recipient"), sender, "SENDER", "Check the new fee");
        page(recipient(page, null), sender, "SENDER", "Fee comparison");
        String fee = jdbc.queryForObject("select total_fee from shipment_order where id = ?", BigDecimal.class, orderId()).toPlainString();
        String html = mvc.perform(recipient(page, "1").with(user(sender).roles("SENDER"))).andReturn().getResponse().getContentAsString();
        String seen = html.replaceAll("(?s).*name=\"seenFee\" value=\"([^\"]+)\".*", "$1");
        assertThat(count("PENDING")).isZero(); // phí đã thấy không khớp thì chỉ cho xem lại
        send(recipient(page, seen), sender, "SENDER", "ok");
        assertThat(count("PENDING")).isEqualTo(1);
        page(get(page), sender, "SENDER", "Withdraw request");
        send(post(page + "/return").param("reason", "x"), sender, "SENDER", "error");
        assertThatThrownBy(this::newTrip2).hasMessageContaining("no longer available");
        page(get("/dispatch/order-requests"), DSP, "DISPATCHER", "0987654321");
        mvc.perform(get("/dispatch/order-requests").with(user(sender).roles("SENDER"))).andExpect(status().isForbidden());
        send(post("/dispatch/order-requests/" + request() + "/approve"), DSP, "DISPATCHER", "ok");
        assertThat(jdbc.queryForObject("select recipient_phone || ' ' || cod_amount::bigint || ' ' || total_fee from shipment_order where id = ?",
                String.class, orderId())).isEqualTo("0987654321 90000 " + new BigDecimal(seen).setScale(2) );
        assertThat(jdbc.queryForObject("select sum(amount) from order_fee_line where order_id = ?", BigDecimal.class, orderId()))
                .isEqualByComparingTo(seen).isNotEqualByComparingTo(fee);
        page(get("/trips/new?type=DELIVERY"), DSP, "DISPATCHER", waybill);

        // hoàn sớm: rút lại, gửi lại, bị từ chối, rồi được duyệt
        send(post(page + "/return").param("reason", "Buyer cancelled"), sender, "SENDER", "ok");
        send(post(page + "/withdraw-request"), sender, "SENDER", "ok");
        send(post(page + "/return").param("reason", "Buyer cancelled"), sender, "SENDER", "ok");
        send(post("/dispatch/order-requests/" + request() + "/reject").param("reason", "Buyer is waiting"), DSP, "DISPATCHER", "ok");
        page(get(page), sender, "SENDER", "KARGO: Buyer is waiting");
        send(post(page + "/return").param("reason", "Buyer cancelled"), sender, "SENDER", "ok");
        send(post("/dispatch/order-requests/" + request() + "/approve"), DSP, "DISPATCHER", "ok");
        assertThat(orderStatus()).isEqualTo("RETURNING");
        Long back = newTrip2();
        field.start(DRV, back);
        field.returned(DRV, back, stop(back));
        assertThat(orderStatus()).isEqualTo("RETURNED");
        page(get("/dispatch/order-requests"), DSP, "DISPATCHER", "Buyer is waiting");
        page(get(page), sender, "SENDER", "Withdrawn");
        mvc.perform(post(page + "/return").param("reason", "x").with(csrf()).with(user("sender2@kargo.vn").roles("SENDER")))
                .andExpect(sender.equals("sender2@kargo.vn") ? status().is3xxRedirection() : status().isNotFound());
    }

    private void failDelivery(String note) {
        Long trip = startTrip(TripType.DELIVERY);
        field.deliveryFailed(DRV, trip, stop(trip), FailReason.CUSTOMER_UNAVAILABLE, note, null, null, null);
    }

    private Long newTrip2() {
        jdbc.update("update trip set trip_date = trip_date - 30");
        return newTrip(TripType.DELIVERY);
    }

    private MockHttpServletRequestBuilder recipient(String page, String seenFee) {
        String ward = jdbc.queryForObject("select code from ward_catalog where id = ?", String.class, WARD);
        var request = post(page + "/recipient").with(csrf()).param("recipientName", "New Buyer").param("recipientPhone", "0987654321")
                .param("deliveryWardCode", ward).param("deliveryAddressLine", "99 New street").param("codAmount", "90000").param("reason", "Moved");
        return seenFee == null ? request : request.param("seenFee", seenFee);
    }

    private void send(MockHttpServletRequestBuilder request, String email, String role, String flash) throws Exception {
        mvc.perform(request.with(csrf()).with(user(email).roles(role))).andExpect(flash().attributeExists(flash));
    }

    private int count(String status) {
        return jdbc.queryForObject("select count(*) from order_change_request where order_id = ? and status = ?::request_status",
                Integer.class, orderId(), status);
    }

    private Long request() {
        return jdbc.queryForObject("select id from order_change_request where order_id = ? and status = 'PENDING'", Long.class, orderId());
    }

    private String sender() {
        return jdbc.queryForObject("""
                select u.email from user_account u join shipment_order o on o.customer_id = u.customer_id
                where o.waybill_no = ?""", String.class, waybill);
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

    private int incidents(String type) {
        return jdbc.queryForObject("select count(*) from incident where order_id = ? and incident_type = ? and trip_id is not null",
                Integer.class, orderId(), type);
    }

    private String packages() {
        return jdbc.queryForObject("select package_count from shipment_order where waybill_no = ?", String.class, waybill);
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

    private void page(MockHttpServletRequestBuilder request, String email,
                      String role, String text) throws Exception {
        mvc.perform(request.with(user(email).roles(role))).andExpect(status().isOk())
                .andExpect(content().string(containsString(text)));
    }

    private static MockMultipartFile photo() {
        return new MockMultipartFile("photo", "a.jpg", "image/jpeg", new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0});
    }
}
