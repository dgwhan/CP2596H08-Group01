package com.example.logistics.order.service;

import com.example.logistics.entities.enums.OrderStatus;

public record ReturnStatusChanged(String waybillNo, String senderEmail, OrderStatus status) {}
