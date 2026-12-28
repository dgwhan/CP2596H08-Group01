package com.example.logistics.order.service;

import com.example.logistics.common.exception.ApiException;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.PickupAddress;
import com.example.logistics.entities.Province;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.pricing.dto.RowError;
import com.example.logistics.sender.repository.PickupAddressRepository;
import com.example.logistics.sender.service.SenderService;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderImportServiceTest {
    private static final LocalDate PICKUP = LocalDate.now().plusDays(1);

    private final OrderCreationService orders = mock(OrderCreationService.class);
    private final SenderService senders = mock(SenderService.class);
    private final PickupAddressRepository addresses = mock(PickupAddressRepository.class);
    private final WardCatalogRepository wards = mock(WardCatalogRepository.class);
    private final PickupAddress address = new PickupAddress();
    private OrderImportService service;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("messages");
        service = new OrderImportService(new OrderExcel(), orders, senders, addresses, wards, validator, messages);

        Customer sender = new Customer();
        sender.setId(1L);
        when(senders.current("me@test")).thenReturn(sender);
        Province province = new Province();
        province.setName("Can Tho");
        WardCatalog ward = new WardCatalog();
        ward.setCode("31135");
        ward.setName("Ninh Kieu");
        ward.setProvince(province);
        address.setWard(ward);
        address.setContactName("An");
        address.setContactPhone("0901000001");
        address.setAddressLine("1 A");
        address.setDefault(true);
        when(addresses.findByCustomerIdOrderByIsDefaultDescIdAsc(1L)).thenReturn(List.of(address));
        when(wards.findAllActive()).thenReturn(List.of(ward));
    }

    @Test
    void validRowsBecomeOrdersAndBadRowsAreReportedWithTheirNumber() throws Exception {
        when(orders.save(eq("me@test"), isNull(), any(), eq(true)))
                .thenReturn(new OrderCreationService.Saved("KG1", null))
                .thenThrow(new ApiException("COD_LIMIT_EXCEEDED", "Over the limit", HttpStatus.UNPROCESSABLE_ENTITY));

        OrderImportService.Result result = service.run("me@test", file(wb -> {
            row(wb, 1);
            row(wb, 2).getCell(7).setCellValue(0);          // weight_kg
            row(wb, 3).getCell(6).setCellValue("abc");      // quantity
            // dòng 5 để trống
            row(wb, 5).getCell(16).setCellFormula("100000*2"); // cod_amount, chưa có giá trị lưu sẵn
        }));

        assertThat(result.created()).containsExactly("KG1");
        assertThat(result.errors()).extracting(RowError::rowNumber).containsExactly(3, 4, 6);
        assertThat(result.errors()).extracting(RowError::column).containsExactly("weight_kg", "quantity", "-");
        assertThat(result.errors().get(1).message()).isEqualTo("This value is not in the right format.");

        ArgumentCaptor<OrderForm> sent = ArgumentCaptor.forClass(OrderForm.class);
        verify(orders, times(2)).save(any(), any(), sent.capture(), eq(true));
        OrderForm first = sent.getAllValues().getFirst();
        assertThat(first.getRecipientPhone()).isEqualTo("0912345678");
        assertThat(first.getPickupWardCode()).isEqualTo("31135"); // lấy từ địa chỉ mặc định
        assertThat(first.getPickupDate()).isEqualTo(PICKUP);
        assertThat(first.isFragile()).isTrue();
        assertThat(sent.getAllValues().get(1).getCodAmount()).isEqualByComparingTo("200000");
    }

    @Test
    void wrongFileOrMissingDefaultAddressIsRefused() {
        assertThatThrownBy(() -> service.run("me@test", new MockMultipartFile("file", new byte[]{1, 2, 3})))
                .hasMessageContaining("could not be read");
        address.setDefault(false);
        assertThatThrownBy(() -> service.run("me@test", new MockMultipartFile("file", new byte[0])))
                .hasMessageContaining("default pickup address");
    }

    private interface Fill {
        void into(XSSFWorkbook wb);
    }

    /** Điền vào chính file mẫu để file mẫu và bộ đọc luôn khớp nhau. */
    private MockMultipartFile file(Fill fill) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(service.template()));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            fill.into(wb);
            wb.write(out);
            return new MockMultipartFile("file", "orders.xlsx", null, out.toByteArray());
        }
    }

    private static Row row(XSSFWorkbook wb, int index) {
        Row r = wb.getSheetAt(0).createRow(index);
        Object[] values = {"Binh", "0912345678", "31135", "2 B", "general", "", 1, 1.5, 10, 10, 10, "", "YES",
                "STANDARD", PICKUP.toString(), "MORNING", 50000};
        for (int c = 0; c < values.length; c++) {
            if (values[c] instanceof Number n) r.createCell(c).setCellValue(n.doubleValue());
            else r.createCell(c).setCellValue((String) values[c]);
        }
        return r;
    }
}
