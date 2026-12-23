package com.example.logistics.accountant.dto;

import com.example.logistics.accountant.repository.ArEligibleOrderRepository;

import java.util.List;

public record ArReceivablesListView(
        ArReceivablesSummary summary,
        List<ArInvoiceListItem> invoices,
        boolean hasAnyInvoices,
        List<ArEligibleOrderRepository.UnbilledSenderRow> unbilledSenders,
        List<CustomerOption> customerOptions
) {
    public record CustomerOption(Long id, String code, String name) {
    }
}

