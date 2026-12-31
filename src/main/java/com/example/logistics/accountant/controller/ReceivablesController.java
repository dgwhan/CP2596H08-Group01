package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.dto.ArReceivablesListView;
import com.example.logistics.accountant.service.ArInvoiceService;
import com.example.logistics.accountant.service.ArPaymentService;
import com.example.logistics.entities.enums.AdjustmentDirection;
import com.example.logistics.entities.enums.InvoiceStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.List;
import com.example.logistics.accountant.dto.BillingPreviewRequest;
import com.example.logistics.accountant.dto.IssueInvoiceRequest;
import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.accountant.service.ArBillingService;
import com.example.logistics.accountant.service.ArInvoiceDetailService;
import com.example.logistics.common.ui.BreadcrumbItem;
import com.example.logistics.common.ui.PaginationView;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;
import java.security.Principal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;

/**
 * Handles the receivables pages and invoice issuance requests.
 */
@Controller
@RequestMapping("/receivables")
@RequiredArgsConstructor
public class ReceivablesController {
    private final ArInvoiceService invoiceService;
    private final ArBillingService billingService;
    private final ArInvoiceDetailService invoiceDetails;

    /** Request parameters for the preview toolbar and pagination. */
    public record PreviewParams(Long customerId, Long contractId,
                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ref,
                                String periodDate, Integer page, Integer size, String q, Boolean priorOnly) {
    }

    /** Request parameters used to return from an order to its preview. */
    public record OrderContext(Long customerId, Long contractId,
                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ref) {
    }

    /** Request parameters for the invoice detail tabs. */
    public record InvoiceDetailParams(String tab, String q, Integer page, Integer size) {
    }

    /** @return redirect to the invoice list */
    @GetMapping
    public String root() {
        return "redirect:/receivables/invoices";
    }

    /**
     * Displays the invoice list.
     *
     * @param q search text
     * @param status optional invoice status
     * @param due due-date filter
     * @param model view model
     * @return invoice list view
     */
    @GetMapping("/invoices")
    public String invoices(@RequestParam(required = false) String q,
                           @RequestParam(required = false) InvoiceStatus status,
                           @RequestParam(defaultValue = "ALL") String due,
                           Model model) {
        ArReceivablesListView view = invoiceService.listView(q, status, due);
        model.addAttribute("summary", view.summary());
        model.addAttribute("invoices", view.invoices());
        model.addAttribute("hasAnyInvoices", view.hasAnyInvoices());
        model.addAttribute("invoiceStatuses", List.of(InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.PAID));
        model.addAttribute("query", q == null ? "" : q);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedDue", due == null ? "ALL" : due.trim().toUpperCase());
        model.addAttribute("selectedTab", "OVERDUE".equalsIgnoreCase(due)
                ? "OVERDUE" : status == null ? "ALL" : status.name());
        model.addAttribute("activeMenu", "acc-receivables-invoices");
        return "accountant/pages/receivables-invoices";
    }

    /**
     * Displays unbilled customer and contract summaries.
     *
     * @param q search text
     * @param model view model
     * @return unbilled orders view
     */
    @GetMapping("/unbilled")
    public String unbilled(@RequestParam(required = false) String q, Model model) {
        ArReceivablesListView view = invoiceService.listView(null, null, "ALL");
        String query = q == null ? "" : q.trim();
        String normalized = query.toLowerCase(Locale.ROOT);
        model.addAttribute("summary", view.summary());
        model.addAttribute("unbilledSenders", view.unbilledSenders().stream()
                .filter(row -> normalized.isEmpty() || contains(row.getCustomerName(), normalized)
                        || contains(row.getCustomerCode(), normalized) || contains(row.getContractNo(), normalized))
                .toList());
        model.addAttribute("query", query);
        model.addAttribute("activeMenu", "acc-receivables-unbilled");
        return "accountant/pages/receivables-unbilled";
    }

    private static boolean contains(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }

    /**
     * Displays a paged invoice preview.
     *
     * @param params preview scope and filters
     * @param model view model
     * @param flash redirect messages
     * @return preview view or redirect
     */
    @GetMapping("/invoices/preview")
    public String preview(@ModelAttribute PreviewParams params, Model model, RedirectAttributes flash) {
        LocalDate ref = previewDate(params, model);
        try {
            addPreview(params, ref, model);
        } catch (ArBillingException e) {
            flash.addFlashAttribute("message", e.getMessage());
            return "redirect:/receivables/unbilled";
        }
        model.addAttribute("breadcrumbs", List.of(
                BreadcrumbItem.link("Receivables", "/receivables"),
                BreadcrumbItem.link("Unbilled orders", "/receivables/unbilled"),
                BreadcrumbItem.current("Invoice preview")));
        model.addAttribute("activeMenu", "acc-receivables-unbilled");
        return "accountant/pages/receivables-preview";
    }

    private static LocalDate previewDate(PreviewParams params, Model model) {
        String periodDate = params.periodDate();
        if (periodDate == null) {
            return params.ref();
        }
        try {
            return LocalDate.parse(periodDate, DateTimeFormatter.ofPattern("dd/MM/uuuu")
                    .withResolverStyle(ResolverStyle.STRICT));
        } catch (DateTimeParseException e) {
            model.addAttribute("dateError", "Enter a valid date in dd/MM/yyyy format.");
            model.addAttribute("dateInput", periodDate);
            return params.ref();
        }
    }

    private void addPreview(PreviewParams params, LocalDate ref, Model model) {
        int pageSize = Integer.valueOf(50).equals(params.size()) ? 50 : 20;
        int page = pageNumber(params.page());
        String query = params.q() == null ? "" : params.q().trim();
        boolean isPriorOnly = Boolean.TRUE.equals(params.priorOnly());
        var request = new BillingPreviewRequest(params.customerId(), params.contractId(), ref, query, isPriorOnly);
        var preview = billingService.previewPage(request, PageRequest.of(page, pageSize));
        int lastPage = Math.max(0, preview.page().getTotalPages() - 1);
        if (page > lastPage) {
            page = lastPage;
            preview = billingService.previewPage(request, PageRequest.of(page, pageSize));
        }
        model.addAttribute("preview", preview);
        model.addAttribute("paging", PaginationView.of(preview.page(), "orders", "/receivables/invoices/preview",
                PaginationView.filters("customerId", preview.customerId(), "contractId", preview.contractId(),
                        "ref", preview.ref(), "q", query, "priorOnly", isPriorOnly)));
        model.addAttribute("query", query);
        model.addAttribute("priorOnly", isPriorOnly);
        model.addAttribute("pageSize", pageSize);
    }

    private static int pageNumber(Integer page) {
        return page == null ? 0 : Math.min(Integer.MAX_VALUE / 50, Math.max(0, page));
    }

    /**
     * Displays an invoice summary or its order lines.
     *
     * @param id invoice ID
     * @param params selected section and order-line filters
     * @param model view model
     * @return invoice detail view
     */
    @GetMapping("/invoices/{id}")
    public String invoiceDetail(@PathVariable Long id, @ModelAttribute InvoiceDetailParams params, Model model) {
        var detail = invoiceDetails.find(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invoice not found."));
        model.addAttribute("detail", detail);
        boolean showLines = "lines".equals(params.tab());
        model.addAttribute("showLines", showLines);
        model.addAttribute("invoiceId", id);
        model.addAttribute("paymentMethods", ArPaymentService.METHODS);
        model.addAttribute("adjustmentDirections", AdjustmentDirection.values());
        model.addAttribute("todayDate", LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        if (showLines) {
            int pageSize = Integer.valueOf(50).equals(params.size()) ? 50 : 20;
            int pageNumber = pageNumber(params.page());
            String query = params.q() == null ? "" : params.q().trim();
            var linePage = invoiceDetails.orderLines(id, query, PageRequest.of(pageNumber, pageSize));
            int lastPage = Math.max(0, linePage.getTotalPages() - 1);
            if (pageNumber > lastPage) {
                pageNumber = lastPage;
                linePage = invoiceDetails.orderLines(id, query, PageRequest.of(pageNumber, pageSize));
            }
            model.addAttribute("linePage", linePage);
            model.addAttribute("paging", PaginationView.of(linePage, "orders", "/receivables/invoices/" + id,
                    PaginationView.filters("tab", "lines", "q", query)));
            model.addAttribute("lineQuery", query);
            model.addAttribute("linePageSize", pageSize);
        }
        DateTimeFormatter statementFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        model.addAttribute("statementUrl", "/receivables/reconciliation/" + detail.customerId()
                + "?from=" + detail.periodFrom().withDayOfMonth(1).format(statementFmt)
                + "&to=" + LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).format(statementFmt));
        model.addAttribute("breadcrumbs", List.of(
                BreadcrumbItem.link("Receivables", "/receivables"),
                BreadcrumbItem.link("Invoices", "/receivables/invoices"),
                BreadcrumbItem.current(detail.invoiceNo())));
        model.addAttribute("activeMenu", "acc-receivables-invoices");
        return "accountant/pages/receivables-invoice-detail";
    }

    /**
     * Displays an order belonging to an issued invoice.
     *
     * @param id invoice ID
     * @param orderId order ID
     * @param drawer whether to return drawer content
     * @param model view model
     * @return order detail view
     */
    @GetMapping("/invoices/{id}/orders/{orderId}")
    public String invoiceOrder(@PathVariable Long id, @PathVariable Long orderId,
                               @RequestParam(defaultValue = "false") boolean drawer, Model model) {
        var context = invoiceDetails.orderContext(id, orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invoice order not found."));
        try {
            model.addAttribute("order", billingService.orderDetail(orderId, context.customerId(), context.contractId()));
        } catch (ArBillingException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        }
        model.addAttribute("invoiceId", id);
        model.addAttribute("activeMenu", "acc-receivables-invoices");
        return orderDetailView(drawer);
    }

    /**
     * Displays an order from the billing preview.
     *
     * @param orderId order ID
     * @param context billing scope and return date
     * @param drawer whether to return drawer content
     * @param model view model
     * @return order detail view
     */
    @GetMapping("/orders/{orderId}")
    public String orderDetail(@PathVariable Long orderId, @ModelAttribute OrderContext context,
                              @RequestParam(defaultValue = "false") boolean drawer, Model model) {
        try {
            model.addAttribute("order", billingService.orderDetail(orderId, context.customerId(), context.contractId()));
        } catch (ArBillingException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        }
        model.addAttribute("customerId", context.customerId());
        model.addAttribute("contractId", context.contractId());
        model.addAttribute("ref", context.ref());
        model.addAttribute("activeMenu", "acc-receivables-unbilled");
        return orderDetailView(drawer);
    }

    private static String orderDetailView(boolean drawer) {
        return drawer ? "accountant/pages/receivables-order-detail :: content"
                : "accountant/pages/receivables-order-detail";
    }

    /**
     * Issues the confirmed invoice.
     *
     * @param request confirmed invoice scope and total
     * @param principal signed-in accountant
     * @param flash redirect messages
     * @return redirect to invoices or unbilled orders
     */
    @PostMapping("/invoices")
    public String issue(@ModelAttribute IssueInvoiceRequest request, Principal principal, RedirectAttributes flash) {
        try {
            String no = billingService.issue(request, principal.getName());
            flash.addFlashAttribute("message", "Invoice " + no + " issued.");
            return "redirect:/receivables/invoices";
        } catch (ArBillingException e) {
            flash.addFlashAttribute("message", e.getMessage());
            return "redirect:/receivables/unbilled";
        }
    }
}
