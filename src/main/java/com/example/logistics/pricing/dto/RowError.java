package com.example.logistics.pricing.dto;

public record RowError(int rowNumber, String column, String code, String message) {

}