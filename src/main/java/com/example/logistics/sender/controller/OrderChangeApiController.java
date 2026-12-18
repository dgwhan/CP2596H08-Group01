package com.example.logistics.sender.controller;

import com.example.logistics.sender.dto.CreateOrderChangeRequest;
import com.example.logistics.sender.dto.DecisionRequest;
import com.example.logistics.sender.dto.OrderChangeRequestDto;
import com.example.logistics.sender.service.OrderChangeApiService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class OrderChangeApiController {
    private final OrderChangeApiService service;

    @PostMapping("/api/v1/sender/orders/{shipmentCode}/change-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderChangeRequestDto submit(Principal principal, @PathVariable String shipmentCode,
                                       @Valid @RequestBody CreateOrderChangeRequest request) {
        return service.submit(principal.getName(), shipmentCode, request);
    }

    @GetMapping("/api/v1/sender/orders/{shipmentCode}/change-requests")
    public List<OrderChangeRequestDto> history(Principal principal, @PathVariable String shipmentCode) {
        return service.senderHistory(principal.getName(), shipmentCode);
    }

    @GetMapping("/api/v1/dispatcher/change-requests")
    public List<OrderChangeRequestDto> pending() { return service.pending(); }

    @GetMapping("/api/v1/dispatcher/change-requests/{requestId}")
    public OrderChangeRequestDto detail(@PathVariable Long requestId) { return service.detail(requestId); }

    @PostMapping("/api/v1/dispatcher/change-requests/{requestId}/approve")
    public OrderChangeRequestDto approve(Principal principal, @PathVariable Long requestId,
                                         @Valid @RequestBody DecisionRequest request) {
        return service.decide(principal.getName(), requestId, true, request.decisionNote());
    }

    @PostMapping("/api/v1/dispatcher/change-requests/{requestId}/reject")
    public OrderChangeRequestDto reject(Principal principal, @PathVariable Long requestId,
                                        @Valid @RequestBody DecisionRequest request) {
        return service.decide(principal.getName(), requestId, false, request.decisionNote());
    }
}
