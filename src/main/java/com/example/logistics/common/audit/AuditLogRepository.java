package com.example.logistics.common.audit;

import com.example.logistics.entities.AuditLog;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findTop20ByEntityTypeAndEntityIdOrderByIdDesc(String entityType, Long entityId);

    boolean existsByActionAndEntityIdAndCreatedAtAfter(String action, Long entityId, Instant after);

    @EntityGraph(attributePaths = "actor.customer")
    List<AuditLog> findByActionAndCreatedAtAfterOrderByIdDesc(String action, Instant after);
}
