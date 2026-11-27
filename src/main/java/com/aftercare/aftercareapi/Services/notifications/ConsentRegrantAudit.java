package com.aftercare.aftercareapi.Services.notifications;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ConsentRegrantRefusedException;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.AuditService;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * Runs a consent write from a CONTROLLER (outside any transaction) and, when it is refused by the A-45 rule, writes the
 * refusal row after the rollback in its own transaction (journal [p1b-fix] pattern, like DeskProbes.audited). Only one
 * connection is ever held: the service transaction has already ended when the audit runs.
 */
@Component
public class ConsentRegrantAudit {

    private final AuditService audit;

    public ConsentRegrantAudit(AuditService audit) {
        this.audit = audit;
    }

    public <T> T audited(Actor actor, Supplier<T> call) {
        try {
            return call.get();
        } catch (ConsentRegrantRefusedException e) {
            audit.recordAccess(actor, AuditAction.CONTACT_PREFERENCES_UPDATED, e.patientId(), AuditResource.PATIENT,
                    e.patientId(), e.auditDetail());
            throw e;
        }
    }
}
