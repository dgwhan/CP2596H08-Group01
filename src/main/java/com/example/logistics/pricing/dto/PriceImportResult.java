package com.example.logistics.pricing.dto;

import java.util.List;

public record PriceImportResult(int imported, List<RowError> errors) {
    public boolean hasErrors() { return !errors.isEmpty(); }
}
