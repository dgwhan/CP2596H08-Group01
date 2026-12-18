package com.example.logistics.sender.dto;

import com.example.logistics.entities.enums.ChangeType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record CreateOrderChangeRequest(@NotNull ChangeType requestType,
                                       @NotBlank @Size(max = 255) String reason,
                                       Map<String, Object> changes) {}
