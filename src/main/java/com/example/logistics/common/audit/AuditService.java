package com.example.logistics.common.audit;

import com.example.logistics.entities.AuditLog;
import com.example.logistics.entities.UserAccount;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditLogRepository logs;
    private final JsonMapper json;

    public void record(UserAccount actor, String entityType, Long entityId, String action, Object oldValue, Object newValue) {
        AuditLog log = new AuditLog();
        log.setActor(actor);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setAction(action);
        log.setOldValue(oldValue == null ? null : json.writeValueAsString(oldValue));
        log.setNewValue(newValue == null ? null : json.writeValueAsString(newValue));
        logs.save(log);
    }
}
