package com.example.logistics.fleet.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResourceHistoryServiceTest {

    @Mock JdbcTemplate jdbc;

    @Test
    void findHistoryNormalizesShipperToDelivery() {
        ResourceHistoryService service = new ResourceHistoryService(jdbc);
        when(jdbc.queryForList(contains("WHERE resource_type = ?"), eq("DELIVERY"))).thenReturn(List.of());

        service.findHistory("SHIPPER");

        verify(jdbc).queryForList(contains("WHERE resource_type = ?"), eq("DELIVERY"));
    }

    @Test
    void findHistoryAllDoesNotFilterByType() {
        ResourceHistoryService service = new ResourceHistoryService(jdbc);
        when(jdbc.queryForList(contains("ORDER BY id DESC LIMIT 200"))).thenReturn(List.of());

        service.findHistory("ALL");

        verify(jdbc).queryForList(contains("ORDER BY id DESC LIMIT 200"));
    }
}
