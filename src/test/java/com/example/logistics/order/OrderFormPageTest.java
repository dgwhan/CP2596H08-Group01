package com.example.logistics.order;

import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.complaint.service.ComplaintService;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.location.ProvinceRepository;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.order.controller.SenderOrderController;
import com.example.logistics.order.repository.OrderFeeLineRepository;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.order.service.OrderImportService;
import com.example.logistics.order.service.OrderLabelWriter;
import com.example.logistics.order.service.OrderService;
import com.example.logistics.sender.repository.OrderChangeRequestRepository;
import com.example.logistics.sender.repository.PickupAddressRepository;
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** Form dùng chung cho tạo đơn (SND-2) và thay đổi đơn (SND-3). */
@WebMvcTest(SenderOrderController.class)
@Import(SecurityConfig.class)
@WithMockUser(username = "me@test", roles = "SENDER")
class OrderFormPageTest {
    @Autowired MockMvc mvc;
    @MockitoBean OrderService service;
    @MockitoBean OrderImportService imports;
    @MockitoBean OrderLabelWriter labels;
    @MockitoBean ShipmentOrderRepository orders;
    @MockitoBean OrderItemRepository items;
    @MockitoBean OrderFeeLineRepository fees;
    @MockitoBean OrderStatusHistoryRepository history;
    @MockitoBean OrderChangeRequestRepository changes;
    @MockitoBean SenderService senders;
    @MockitoBean ComplaintService complaints;
    @MockitoBean PickupAddressRepository addresses;
    @MockitoBean ProvinceRepository provinces;
    @MockitoBean WardCatalogRepository wards;
    private final ShipmentOrder order = new ShipmentOrder();

    @BeforeEach
    void setUp() {
        Customer me = new Customer();
        me.setId(1L);
        when(senders.current("me@test")).thenReturn(me);
        Province province = new Province();
        province.setName("P");
        WardCatalog ward = new WardCatalog();
        ward.setCode("W1");
        ward.setName("Ward 1");
        ward.setProvince(province);
        order.setId(5L);
        order.setWaybillNo("KG1");
        order.setPickupWard(ward);
        order.setDeliveryWard(ward);
        order.setPickupAddressLine("1 Pickup St");
        order.setPickupDate(LocalDate.now());
        order.setServiceType(ServiceType.STANDARD);
        when(orders.findByWaybillNoAndCustomerId("KG1", 1L)).thenReturn(Optional.of(order));
        OrderItem item = new OrderItem();
        item.setItemType("GENERAL");
        item.setWeightKg(BigDecimal.ONE);
        when(items.findFirstByOrderIdOrderById(5L)).thenReturn(Optional.of(item));
    }

    @Test
    void newOrderLetsTheSenderChooseThePickupAddress() throws Exception {
        mvc.perform(get("/orders/new")).andExpect(content().string(containsString("id=\"pickupProvince\"")))
                .andExpect(content().string(containsString("Send to KARGO")));
    }

    @Test
    void pendingOrderStillUsesTheEditForm() throws Exception {
        order.setStatus(OrderStatus.PENDING);
        mvc.perform(get("/orders/KG1/edit")).andExpect(content().string(containsString("Save changes")))
                .andExpect(content().string(containsString("id=\"pickupProvince\"")));
    }

    @Test
    void changeFormLocksThePickupAddress() throws Exception {
        when(service.isChangeable(order)).thenReturn(true);
        mvc.perform(get("/orders/KG1/change")).andExpect(content().string(containsString("1 Pickup St")))
                .andExpect(content().string(containsString("Review changes")))
                .andExpect(content().string(not(containsString("id=\"pickupProvince\""))));

        when(service.isChangeable(order)).thenReturn(false);
        mvc.perform(get("/orders/KG1/change")).andExpect(redirectedUrl("/orders/KG1"));
    }
}
