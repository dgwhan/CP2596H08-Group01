package com.example.logistics.entities.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Mới, rồi Đã giải quyết với một trong hai kết quả. Đã giải quyết thì không đổi nữa. */
@Getter
@RequiredArgsConstructor
public enum ComplaintStatus {
    OPEN("New"),
    RESOLVED("Accepted"),
    REJECTED("Rejected");

    private final String label;
}
