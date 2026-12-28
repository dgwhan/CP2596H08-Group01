package com.example.logistics.complaint.repository;

import com.example.logistics.entities.ComplaintHistory;
import com.example.logistics.entities.enums.ComplaintAction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ComplaintHistoryRepository extends JpaRepository<ComplaintHistory, Long> {
    Optional<ComplaintHistory> findFirstByComplaintIdAndComplaintAction(Long complaintId, ComplaintAction action);
}
