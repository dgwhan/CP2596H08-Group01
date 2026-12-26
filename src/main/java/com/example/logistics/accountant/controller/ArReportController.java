package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.accountant.service.ArSenderLookupService;
import com.example.logistics.accountant.service.ArReceivablesCalculations.Sender;
import com.example.logistics.accountant.service.ArReceivablesCalculations.Aging;
import com.example.logistics.accountant.service.ArReceivablesCalculations.AgeBucket;
import com.example.logistics.accountant.service.ArReceivablesCalculations.Reconciliation;
import com.example.logistics.accountant.service.ArReceivablesReportService;
import com.example.logistics.common.ui.BreadcrumbItem;
import com.example.logistics.common.ui.PaginationView;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** Displays printable receivables reports. */
@Controller
@RequestMapping("/receivables")
@RequiredArgsConstructor
public class ArReportController {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private final ArReceivablesReportService reports;
    private final ArSenderLookupService senders;

    /** Returns a bounded list of sender suggestions for report filters. */
    @GetMapping("/senders/search")
    @ResponseBody
    public List<Sender> searchSenders(@RequestParam String q) {
        return senders.search(q);
    }

    /** Displays the sender reconciliation for an inclusive period. */
    @GetMapping("/reconciliation")
    public String reconciliation(@RequestParam(required = false) Long customerId,
                                 @RequestParam(required = false) String from,
                                 @RequestParam(required = false) String to,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size, Model model) {
        LocalDate today = today();
        LocalDate start = today.withDayOfMonth(1);
        LocalDate end = today;
        List<Reconciliation> rows = List.of();
        try {
            start = date(from, start);
            end = date(to, end);
            rows = reports.reconcile(customerId, start, end);
        } catch (DateTimeParseException | ArBillingException e) {
            model.addAttribute("error", "Enter a valid date range in dd/MM/yyyy format.");
        }
        model.addAttribute("from", start);
        model.addAttribute("to", end);
        var result = paginate(rows, page, size);
        model.addAttribute("rows", result.getContent());
        model.addAttribute("paging", PaginationView.of(result, "senders", "/receivables/reconciliation",
                filters(customerId, "from", DATE.format(start), "to", DATE.format(end))));
        model.addAttribute("total", new Reconciliation(null, sum(rows, Reconciliation::opening),
                sum(rows, Reconciliation::issued), sum(rows, Reconciliation::paid),
                sum(rows, Reconciliation::increases), sum(rows, Reconciliation::decreases),
                sum(rows, Reconciliation::closing)));
        common(model, customerId, "Reconciliation", "acc-receivables-reconciliation");
        return "accountant/pages/receivables-reconciliation";
    }

    /** Displays outstanding balances by invoice age. */
    @GetMapping("/aging")
    public String aging(@RequestParam(required = false) Long customerId,
                        @RequestParam(required = false) String asOf,
                        @RequestParam(defaultValue = "0") int page,
                        @RequestParam(defaultValue = "20") int size, Model model) {
        LocalDate date = today();
        List<Aging> rows = List.of();
        try {
            date = date(asOf, date);
            rows = reports.aging(customerId, date);
        } catch (DateTimeParseException | ArBillingException e) {
            model.addAttribute("error", "Enter a valid reporting date in dd/MM/yyyy format.");
        }
        model.addAttribute("asOf", date);
        var result = paginate(rows, page, size);
        model.addAttribute("rows", result.getContent());
        model.addAttribute("paging", PaginationView.of(result, "senders", "/receivables/aging",
                filters(customerId, "asOf", DATE.format(date))));
        var total = new Aging(null, sum(rows, Aging::days0To30), sum(rows, Aging::days31To60),
                sum(rows, Aging::days61To90), sum(rows, Aging::over90), sum(rows, Aging::total));
        model.addAttribute("total", total);
        model.addAttribute("riskWidths", List.of(percent(total.days0To30(), total.total()),
                percent(total.days31To60(), total.total()), percent(total.days61To90(), total.total()),
                percent(total.over90(), total.total())));
        common(model, customerId, "Aging report", "acc-receivables-aging");
        return "accountant/pages/receivables-aging";
    }

    /** Displays the invoices behind a sender's aging balance. */
    @GetMapping("/aging/{customerId}")
    public String agingDetail(@PathVariable Long customerId, @RequestParam String asOf,
                              @RequestParam(defaultValue = "ALL") AgeBucket bucket,
                              @RequestParam(defaultValue = "") String q,
                              @RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "20") int size, Model model) {
        try {
            var detail = reports.agingDetail(customerId, LocalDate.parse(asOf, DATE), bucket, q, page, size);
            model.addAttribute("detail", detail);
            model.addAttribute("paging", PaginationView.of(detail.page(), "invoices", "/receivables/aging/" + customerId,
                    PaginationView.filters("asOf", asOf, "bucket", bucket, "q", q.strip())));
            model.addAttribute("query", q.strip());
            model.addAttribute("breadcrumbs", List.of(
                    BreadcrumbItem.link("Receivables", "/receivables"),
                    BreadcrumbItem.link("Aging report", "/receivables/aging?customerId=" + customerId + "&asOf=" + asOf),
                    BreadcrumbItem.current(detail.sender().code())));
        } catch (DateTimeParseException | ArBillingException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        }
        model.addAttribute("activeMenu", "acc-receivables-aging");
        model.addAttribute("ageBuckets", AgeBucket.values());
        return "accountant/pages/receivables-aging-detail";
    }

    /**
     * Displays the printable statement for one sender.
     *
     * @param customerId sender ID
     * @param from first day in dd/MM/yyyy format
     * @param to last day in dd/MM/yyyy format
     * @param model view model
     * @return statement view
     */
    @GetMapping("/reconciliation/{customerId}")
    public String statement(@PathVariable Long customerId, @RequestParam String from,
                            @RequestParam String to, Model model) {
        try {
            var statement = reports.statement(customerId, LocalDate.parse(from, DATE), LocalDate.parse(to, DATE));
            model.addAttribute("statement", statement);
            model.addAttribute("breadcrumbs", List.of(
                    BreadcrumbItem.link("Receivables", "/receivables"),
                    BreadcrumbItem.link("Reconciliation", "/receivables/reconciliation?customerId=" + customerId
                            + "&from=" + from + "&to=" + to),
                    BreadcrumbItem.current(statement.sender().code())));
        } catch (DateTimeParseException | ArBillingException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        }
        model.addAttribute("activeMenu", "acc-receivables-reconciliation");
        return "accountant/pages/reconciliation-detail";
    }

    private void common(Model model, Long customerId, String title, String menu) {
        model.addAttribute("selectedSender", senders.selected(customerId));
        model.addAttribute("customerId", customerId);
        model.addAttribute("activeMenu", menu);
        model.addAttribute("breadcrumbs", List.of(BreadcrumbItem.link("Receivables", "/receivables"),
                BreadcrumbItem.current(title)));
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    private static <T> Page<T> paginate(List<T> rows, int page, int size) {
        int limit = size == 50 ? 50 : 20;
        int last = rows.isEmpty() ? 0 : (rows.size() - 1) / limit;
        var request = PageRequest.of(Math.min(Math.max(0, page), last), limit);
        int start = (int) request.getOffset();
        return new PageImpl<>(rows.subList(start, Math.min(start + limit, rows.size())), request, rows.size());
    }

    private static Map<String, Object> filters(Long customerId, String... values) {
        Map<String, Object> filters = new LinkedHashMap<>();
        if (customerId != null) {
            filters.put("customerId", customerId);
        }
        for (int i = 0; i < values.length; i += 2) {
            filters.put(values[i], values[i + 1]);
        }
        return filters;
    }

    private static BigDecimal percent(BigDecimal amount, BigDecimal total) {
        return total.signum() == 0 ? BigDecimal.ZERO
                : amount.multiply(BigDecimal.valueOf(100)).divide(total, 6, RoundingMode.HALF_UP);
    }

    private static LocalDate date(String value, LocalDate fallback) {
        return value == null || value.isBlank() ? fallback : LocalDate.parse(value, DATE);
    }

    private static <T> BigDecimal sum(List<T> rows, Function<T, BigDecimal> field) {
        return rows.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
