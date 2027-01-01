package com.example.logistics.tracking.service;

import com.example.logistics.tracking.dto.TransportDemandRow;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TransportDemandService {

    private final ShipmentOrderRepository orders;

    // Tổng hợp nhu cầu vận chuyển từ các Shipment đã xác nhận.
    @Transactional(readOnly = true)
    public List<TransportDemandRow> getConfirmedTransportDemand(Long hubId) {
        return orders.aggregateConfirmedTransportDemand(hubId);
    }
}
