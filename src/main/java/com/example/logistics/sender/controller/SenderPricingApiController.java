package com.example.logistics.sender.controller;

import com.example.logistics.pricing.dto.QuoteRequest;
import com.example.logistics.pricing.dto.QuoteResponse;
import com.example.logistics.pricing.service.PricingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/v1/sender/pricing")
@RequiredArgsConstructor
public class SenderPricingApiController {
    private final PricingService pricing;

    @PostMapping("/quotes")
    public QuoteResponse quote(Principal principal, @Valid @RequestBody QuoteRequest request) {
        return pricing.quote(principal.getName(), request);
    }
}
