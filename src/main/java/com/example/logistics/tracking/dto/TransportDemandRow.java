package com.example.logistics.tracking.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public interface TransportDemandRow {

    Long getHubId();

    String getHubCode();

    String getHubName();

    Long getPickupWardId();

    String getPickupWardCode();

    String getPickupWardName();

    String getPickupProvinceName();

    LocalDate getPickupDate();

    Long getTotalShipments();

    Long getTotalPackages();

    BigDecimal getTotalWeightKg();

    BigDecimal getTotalCod();
}