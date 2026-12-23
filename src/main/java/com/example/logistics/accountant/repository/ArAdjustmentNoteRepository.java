package com.example.logistics.accountant.repository;

import com.example.logistics.entities.AdjustmentNote;
import com.example.logistics.entities.enums.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ArAdjustmentNoteRepository extends JpaRepository<AdjustmentNote, Long> {
    List<AdjustmentNote> findByInvoiceIdInAndStatus(List<Long> invoiceIds, RequestStatus status);

    List<AdjustmentNote> findByInvoiceIdOrderByCreatedAtAscIdAsc(Long invoiceId);
}

