package com.example.logistics.complaint.repository;

import com.example.logistics.entities.ComplaintEvidence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ComplaintEvidenceRepository extends JpaRepository<ComplaintEvidence, Long> {
    List<ComplaintEvidence> findByComplaintIdOrderById(Long complaintId);
}
