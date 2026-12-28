package com.example.logistics.accountant.dto;

import com.example.logistics.entities.StaffProfile;
import org.springframework.data.domain.Page;

/** Read-only page data and the unfiltered pending COD count for one staff member. */
public record CodStaffDetailPage(StaffProfile staff, Page<CodPendingItem> orders, long pendingCount) {
}
