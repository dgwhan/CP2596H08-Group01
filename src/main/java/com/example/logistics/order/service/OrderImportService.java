package com.example.logistics.order.service;

import com.example.logistics.common.exception.ApiException;
import com.example.logistics.entities.PickupAddress;
import com.example.logistics.entities.SenderAccount;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.order.dto.OrderForm;
import com.example.logistics.pricing.dto.RowError;
import com.example.logistics.sender.repository.PickupAddressRepository;
import com.example.logistics.sender.service.SenderService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.MutablePropertyValues;
import org.springframework.context.MessageSource;
import org.springframework.core.convert.ConversionService;
import org.springframework.format.support.DefaultFormattingConversionService;
import org.springframework.stereotype.Service;
import org.springframework.validation.DataBinder;
import org.springframework.validation.Validator;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Import đơn từ Excel: dòng hợp lệ thành đơn Chờ xác nhận, dòng lỗi trả về kèm số dòng. */
@Service
@RequiredArgsConstructor
public class OrderImportService {
    private static final ConversionService CONVERSION = new DefaultFormattingConversionService();
    private static final Set<String> ENUMS = Set.of("goodsType", "serviceType", "pickupSlot");
    private static final Map<String, String> HEADER_BY_FIELD = OrderExcel.COLUMNS.stream()
            .collect(Collectors.toMap(OrderExcel.Column::field, OrderExcel.Column::header));

    private final OrderExcel excel;
    private final OrderService orders;
    private final SenderService senders;
    private final PickupAddressRepository addresses;
    private final WardCatalogRepository wards;
    private final Validator validator;
    private final MessageSource messages;

    public record Result(List<String> created, List<RowError> errors) {}

    public byte[] template() {
        return excel.template(wards.findAllActive());
    }

    // không @Transactional: mỗi dòng là một giao dịch riêng, dòng lỗi không làm mất dòng đã tạo
    public Result run(String email, MultipartFile file) {
        SenderAccount sender = senders.current(email);
        PickupAddress from = addresses.findBySenderAccountIdOrderByIsDefaultDescIdAsc(sender.getId()).stream()
                .filter(PickupAddress::isDefault).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Set a default pickup address before importing orders."));
        List<OrderExcel.ExcelRow> rows;
        try (InputStream in = file.getInputStream()) {
            rows = excel.read(in);
        } catch (IOException e) {
            throw new IllegalArgumentException("The file could not be read.", e);
        }

        List<String> created = new ArrayList<>();
        List<RowError> errors = new ArrayList<>();
        for (OrderExcel.ExcelRow row : rows) {
            OrderForm form = OrderForm.blank(sender, from);
            List<RowError> rowErrors = bind(form, row);
            if (!rowErrors.isEmpty()) {
                errors.addAll(rowErrors);
                continue;
            }
            try {
                created.add(orders.save(email, null, form, true).waybillNo());
            } catch (ApiException e) {
                errors.add(new RowError(row.number(), "-", e.getCode(), e.getMessage()));
            } catch (IllegalArgumentException | IllegalStateException e) {
                errors.add(new RowError(row.number(), "-", "INVALID", e.getMessage()));
            }
        }
        return new Result(created, errors);
    }

    private List<RowError> bind(OrderForm form, OrderExcel.ExcelRow row) {
        // ô bắt buộc trong file thì không lấy giá trị mặc định của form web
        form.setQuantity(null);
        form.setGoodsType(null);
        form.setServiceType(null);
        row.values().replaceAll((field, v) -> ENUMS.contains(field) ? v.toUpperCase(Locale.ROOT) : v);

        DataBinder binder = new DataBinder(form);
        binder.setConversionService(CONVERSION);
        binder.setValidator(validator);
        binder.bind(new MutablePropertyValues(row.values()));
        binder.validate();
        return binder.getBindingResult().getFieldErrors().stream()
                .map(e -> new RowError(row.number(), HEADER_BY_FIELD.getOrDefault(e.getField(), "-"),
                        e.getCode(), messages.getMessage(e, Locale.ENGLISH)))
                .toList();
    }
}
