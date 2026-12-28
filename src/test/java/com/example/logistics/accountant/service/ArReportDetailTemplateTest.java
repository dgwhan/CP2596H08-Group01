package com.example.logistics.accountant.service;

import com.example.logistics.common.ui.PaginationView;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArReportDetailTemplateTest {
    @Test
    void agingReportRendersRiskBarAndPagination() {
        var context = context();
        var zero = BigDecimal.ZERO;
        var date = LocalDate.of(2026, 12, 25);
        context.setVariable("asOf", date);
        context.setVariable("breadcrumbs", List.of());
        context.setVariable("rows", List.of());
        context.setVariable("total", new ArReceivablesCalculations.Aging(
                null, BigDecimal.TEN, zero, zero, zero, BigDecimal.TEN));
        context.setVariable("riskWidths", List.of(BigDecimal.valueOf(100), zero, zero, zero));
        context.setVariable("paging", PaginationView.of(
                new PageImpl<>(List.of(), PageRequest.of(0, 20), 0), "senders",
                "/receivables/aging", PaginationView.filters("asOf", "25/12/2026")));
        String html = engine().process("accountant/pages/receivables-aging", Set.of("section"), context);
        assertTrue(html.contains("report-risk-bar__segment--1"));
        assertTrue(html.contains("pagination-bar"));
        assertFalse(html.contains("<tfoot"));
    }

    @Test
    void agingContentRendersTabsAndInvoiceAction() {
        var context = context();
        var sender = new ArReceivablesCalculations.Sender(1L, "C1", "Sender");
        var bucket = ArReceivablesCalculations.AgeBucket.DAYS_31_60;
        var date = LocalDate.of(2026, 12, 25);
        var line = new ArReceivablesReportService.AgingLine(2L, "INV-1", date.minusDays(31), 31,
                bucket, BigDecimal.TEN);
        var breakdown = new ArReceivablesReportService.BucketBreakdown(bucket, BigDecimal.TEN, 1,
                BigDecimal.valueOf(100));
        context.setVariable("detail", new ArReceivablesReportService.AgingDetail(
                sender, date, bucket, new PageImpl<>(List.of(line)), BigDecimal.TEN, 1, List.of(breakdown)));
        context.setVariable("ageBuckets", ArReceivablesCalculations.AgeBucket.values());
        context.setVariable("query", "");
        context.setVariable("pageNumbers", new java.util.TreeSet<>(List.of(0)));
        context.setVariable("paging", PaginationView.of(new PageImpl<>(List.of(line), PageRequest.of(0, 20), 1), "invoices",
                "/receivables/aging/1", PaginationView.filters("asOf", "25/12/2026", "bucket", bucket)));
        String html = engine().process("accountant/pages/receivables-aging-detail", Set.of("content"), context);
        assertTrue(html.contains("is-active"));
        assertTrue(html.contains("/receivables/invoices/2"));
        assertTrue(html.contains("Total outstanding balance"));
        assertFalse(html.contains("<tfoot"));
        assertFalse(html.contains("Back to Aging report"));
        assertFalse(html.contains("<html"));
    }

    @Test
    void statementContentRendersInvoiceAction() {
        var context = context();
        var sender = new ArReceivablesCalculations.Sender(1L, "C1", "Sender");
        var date = LocalDate.of(2026, 12, 25);
        var zero = BigDecimal.ZERO;
        var summary = new ArReceivablesCalculations.Reconciliation(sender, zero, BigDecimal.TEN, zero,
                zero, zero, BigDecimal.TEN);
        var line = new ArReceivablesReportService.StatementLine(date, 2L, "INV-1", "Invoice issued",
                BigDecimal.TEN, zero, BigDecimal.TEN);
        context.setVariable("statement", new ArReceivablesReportService.Statement(
                sender, date, date, summary, List.of(line)));
        String html = engine().process("accountant/pages/reconciliation-detail", Set.of("content"), context);
        assertTrue(html.contains("/receivables/invoices/2"));
        assertTrue(html.contains("report-action"));
        assertTrue(html.contains("table-action__link"));
        assertTrue(html.contains("Closing balance"));
        assertFalse(html.contains("<tfoot"));
        assertFalse(html.contains("Back to Reconciliation"));
    }

    private static WebContext context() {
        var servlet = new MockServletContext();
        var request = new MockHttpServletRequest(servlet);
        var response = new MockHttpServletResponse();
        var exchange = JakartaServletWebApplication.buildApplication(servlet).buildExchange(request, response);
        return new WebContext(exchange, Locale.ENGLISH);
    }

    private static SpringTemplateEngine engine() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }
}
