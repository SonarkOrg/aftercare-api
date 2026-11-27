package com.aftercare.aftercareapi.Repositories;

import com.aftercare.aftercareapi.Enums.AuditAction;

import com.aftercare.aftercareapi.Enums.*;
import com.aftercare.aftercareapi.Models.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.repository.Repository;

import java.util.*;

/** Deliberately not a CrudRepository: audit rows can be appended and read, never updated or deleted. */
public interface AuditEventRepository extends Repository<AuditEvent, Long> {

    AuditEvent save(AuditEvent event);

    <S extends AuditEvent> List<S> saveAll(Iterable<S> events);

    Slice<AuditEvent> findByPatientIdOrderByOccurredAtDescIdDesc(Long patientId, Pageable pageable);

    /** Used by the desk card undo: was the number replaced (infant rule) at or after {@code since}? */
    boolean existsByPatientIdAndActionAndDetailAndOccurredAtGreaterThanEqual(Long patientId, AuditAction action, String detail,
                                                                            java.time.Instant since);

    /** EFVP A-45: did {@code actorSub} change this patient's e-mail or phone at or after {@code since}? (details hold field names only) */
    @org.springframework.data.jpa.repository.Query("select count(e) > 0 from AuditEvent e where e.patientId = :patientId "
            + "and e.action = :action and e.actorSub = :actorSub and e.occurredAt >= :since "
            + "and (e.detail like '%email%' or e.detail like '%phone%')")
    boolean existsContactChangeBy(@org.springframework.data.repository.query.Param("patientId") Long patientId,
                                  @org.springframework.data.repository.query.Param("action") AuditAction action,
                                  @org.springframework.data.repository.query.Param("since") java.time.Instant since,
                                  @org.springframework.data.repository.query.Param("actorSub") String actorSub);

}
