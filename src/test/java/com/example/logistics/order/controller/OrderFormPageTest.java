package com.example.logistics.order.controller;

import com.example.logistics.auth.SecurityConfig;
import com.example.logistics.entities.*;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.location.ProvinceRepository;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.order.repository.OrderItemRepository;
import com.example.logistics.order.service.OrderChangeService;
import com.example.logistics.order.service.OrderCreationService;
import com.example.logistics.order.service.OrderImportService;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Form dùng chung cho tạo đơn (SND-2) và thay đổi đơn (SND-3). */
@WebMvcTest({OrderCreationController.class, OrderChangeController.class})
@Import({SecurityConfig.class, SenderOrders.class, OrderFormPage.class})
@WithMockUser(username = "me@test", roles = "SENDER")
class OrderFormPageTest {
    @Autowired MockMvc mvc;
    @MockitoBean OrderCreationService service;
    @MockitoBean OrderChangeService changeService;
    @MockitoBean OrderImportService imports;
    @MockitoBean ShipmentOrderRepository orders;
    @MockitoBean OrderItemRepository items;
    @MockitoBean SenderService senders;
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
    void severalOrdersAreCreatedTogetherAndErrorsKeepEveryOrderOnTheForm() throws Exception {
        MockHttpServletRequestBuilder complete = twoOrders().param("more[0].weightKg", "4");
        when(service.saveAll(eq("me@test"), any(), eq(true))).thenReturn(List.of(
                new OrderCreationService.Saved("KG1", null), new OrderCreationService.Saved("KG2", null)));
        mvc.perform(complete).andExpect(redirectedUrl("/orders"))
                .andExpect(flash().attribute("ok", "2 orders sent to KARGO: KG1, KG2."));

        mvc.perform(twoOrders().param("more[0].weightKg", "0")).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"more[0].weightKg\"")))
                .andExpect(content().string(containsString("Weight must be greater than 0.")))
                .andExpect(content().string(containsString("Order 2")));
        verify(service, times(1)).saveAll(any(), any(), anyBoolean());
    }

    private static MockHttpServletRequestBuilder twoOrders() {
        MockHttpServletRequestBuilder r = post("/orders").with(csrf()).param("send", "true")
                .param("pickupContact", "An").param("pickupPhone", "0901000001").param("pickupWardCode", "W1")
                .param("pickupAddressLine", "1 A").param("pickupDate", LocalDate.now().toString()).param("pickupSlot", "MORNING")
                .param("recipientName", "Binh").param("recipientPhone", "0912345678").param("deliveryWardCode", "W1")
                .param("deliveryAddressLine", "2 B").param("weightKg", "1");
        for (String prefix : List.of("", "more[0].")) {
            r.param(prefix + "goodsType", "CLOTHING").param(prefix + "quantity", "1").param(prefix + "lengthCm", "10")
                    .param(prefix + "widthCm", "10").param(prefix + "heightCm", "10").param(prefix + "serviceType", "STANDARD");
        }
        return r;
    }

    @Test
    void pendingOrderStillUsesTheEditForm() throws Exception {
        order.setStatus(OrderStatus.PENDING);
        mvc.perform(get("/orders/KG1/edit")).andExpect(content().string(containsString("Save changes")))
                .andExpect(content().string(containsString("id=\"pickupProvince\"")));
    }

    @Test
    void changeFormLocksThePickupAddress() throws Exception {
        when(changeService.isChangeable(order)).thenReturn(true);
        mvc.perform(get("/orders/KG1/change")).andExpect(content().string(containsString("1 Pickup St")))
                .andExpect(content().string(containsString("Review changes")))
                .andExpect(content().string(not(containsString("id=\"pickupProvince\""))));

        when(changeService.isChangeable(order)).thenReturn(false);
        mvc.perform(get("/orders/KG1/change")).andExpect(redirectedUrl("/orders/KG1"));
    }
}
