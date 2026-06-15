package com.atm.audit;

import com.atm.entity.AuditLog;
import com.atm.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists a single {@link AuditLog} entry in its own transaction.
 *
 * <p>This lives in a separate bean (rather than as a method on
 * {@link AuditService}) so that the {@link Propagation#REQUIRES_NEW} boundary
 * is honoured. Calling a {@code @Transactional} method on {@code this} from
 * within the same bean is a plain Java call that bypasses Spring's
 * transactional proxy, so the new transaction would never actually start.
 * By crossing a bean boundary the proxy is engaged and the audit write:
 * <ul>
 *   <li>runs in a fresh read-write transaction, so it succeeds even when the
 *       caller is inside a {@code readOnly = true} transaction; and</li>
 *   <li>is fully isolated, so a failure here cannot mark the caller's
 *       transaction rollback-only.</li>
 * </ul></p>
 */
@Component
@RequiredArgsConstructor
public class AuditLogWriter {

    private final AuditLogRepository auditLogRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void persist(AuditLog entry) {
        auditLogRepository.save(entry);
    }
}
