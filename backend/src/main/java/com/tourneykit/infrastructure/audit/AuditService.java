package com.tourneykit.infrastructure.audit;

import com.tourneykit.modules.auth.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public void record(
            Long tournamentId,
            User actor,
            String action,
            String targetType,
            String targetId,
            String severity) {
        AuditLog log = AuditLog.builder()
                .tournamentId(tournamentId)
                .actorUserId(actor != null ? actor.getId() : null)
                .actorName(actor != null ? actor.getFullName() : "System")
                .action(action)
                .targetType(targetType)
                .targetId(targetId)
                .severity(severity != null ? severity : "INFO")
                .build();
        auditLogRepository.save(log);
    }
}
