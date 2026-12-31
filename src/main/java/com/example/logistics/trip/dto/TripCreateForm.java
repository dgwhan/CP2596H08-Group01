package com.example.logistics.trip.dto;

import com.example.logistics.entities.enums.TripType;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class TripCreateForm {

    private TripType tripType = TripType.DELIVERY;

    private LocalDate tripDate = LocalDate.now();

    private String shiftCode;

    private Long vehicleId;

    private Long driverId;

    private Long deliveryId;

    private List<Long> orderIds = new ArrayList<>();

    private String note;
}