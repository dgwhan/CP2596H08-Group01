package com.example.logistics.accountant.service;

import com.example.logistics.accountant.repository.ArCustomerRepository;
import com.example.logistics.accountant.service.ArReceivablesCalculations.Sender;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.enums.CustomerType;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Looks up business senders without loading the entire customer list. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArSenderLookupService {
    private final ArCustomerRepository customers;

    /** Returns at most twenty senders matching a code or name. */
    public List<Sender> search(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String term = query.strip();
        if (term.length() > 100) {
            term = term.substring(0, 100);
        }
        return customers.searchSenders(CustomerType.BUSINESS, term, PageRequest.of(0, 20)).stream()
                .map(ArSenderLookupService::sender).toList();
    }

    /** Resolves the selected sender for a previously submitted filter. */
    public Sender selected(Long id) {
        if (id == null) {
            return null;
        }
        return customers.findById(id).filter(customer -> customer.getCustomerType() == CustomerType.BUSINESS)
                .map(ArSenderLookupService::sender).orElse(null);
    }

    private static Sender sender(Customer customer) {
        return new Sender(customer.getId(), customer.getCode(), customer.getName());
    }
}
