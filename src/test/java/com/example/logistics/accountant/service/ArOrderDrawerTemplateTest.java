package com.example.logistics.accountant.service;

import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArOrderDrawerTemplateTest {
    private final SpringTemplateEngine engine = templateEngine();

    @Test
    void rendersOrderContentWithoutPageLayout() {
        var context = new Context(Locale.ENGLISH);
        context.setVariable("order", new ArBillingService.OrderDetail(
                "KG0000000028", "Mekong", "HD-2026-001", "Delivered", "STANDARD",
                LocalDate.of(2026, 12, 24), "Pickup", "Recipient", "Delivery",
                new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100"),
                null, List.of()));
        String html = engine.process("accountant/pages/receivables-order-detail", Set.of("content"), context);
        assertTrue(html.contains("KG0000000028"));
        assertTrue(html.contains("Order charges"));
        assertFalse(html.contains("<html"));
    }

    @Test
    void rendersSharedDrawerShell() {
        String html = engine.process("accountant/pages/receivables-order-drawer", Set.of("drawer"),
                new Context(Locale.ENGLISH));
        assertTrue(html.contains("order-detail-drawer"));
        assertTrue(html.contains("order-detail-body"));
        assertTrue(html.contains("data-order-drawer-close"));
    }

    private static SpringTemplateEngine templateEngine() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCacheable(false);
        var templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(resolver);
        return templateEngine;
    }
}
