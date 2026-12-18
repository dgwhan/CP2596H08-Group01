package com.example.logistics.sender.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DecisionRequest(@NotBlank @Size(max = 255) String decisionNote) {}
