package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.SecuritySignalDTO;
import com.aftercare.aftercareapi.Models.SecuritySignal;
import com.aftercare.aftercareapi.Repositories.SecuritySignalRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Reads and acknowledges the daily security signals (PRIV-A-05). */
@Service
public class SecuritySignalService {

    private final SecuritySignalRepository signals;
    private final AuditService audit;
    private final Clock clock;

    public SecuritySignalService(SecuritySignalRepository signals, AuditService audit, Clock clock) {
        this.signals = signals;
        this.audit = audit;
        this.clock = clock;
    }

    /** Signals whose day is within [from, to], newest first; {@code acknowledged} null keeps both kinds. */
    @Transactional(readOnly = true)
    public List<SecuritySignalDTO> list(LocalDate from, LocalDate to, Boolean acknowledged) {
        return signals.findBySignalDayBetweenOrderBySignalDayDescIdDesc(from, to).stream()
                .filter(s -> acknowledged == null || s.isAcknowledged() == acknowledged)
                .map(SecuritySignalDTO::of)
                .toList();
    }

    /** Idempotent: the first acknowledgement is kept and audited once, in the same transaction. */
    @Transactional
    public SecuritySignalDTO acknowledge(Long id, Actor actor) {
        SecuritySignal s = signals.findById(id).orElseThrow(() -> ApiException.notFound("Security signal not found"));
        if (s.acknowledge(Instant.now(clock), actor.sub(), actor.name())) {
            audit.recordChange(actor, AuditAction.SECURITY_SIGNAL_ACKNOWLEDGED, null, AuditResource.AUDIT_LOG, s.getId(), null);
        }
        return SecuritySignalDTO.of(s);
    }
}
