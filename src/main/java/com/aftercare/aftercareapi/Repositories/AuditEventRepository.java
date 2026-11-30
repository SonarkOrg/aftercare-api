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

    /** EFVP A-45: did {@code actorSub} change this patient's e-mail or phone at or after {@code since}? (details are a comma-separated list of field names; whole tokens are matched) */
    @org.springframework.data.jpa.repository.Query("select count(e) > 0 from AuditEvent e where e.patientId = :patientId "
            + "and e.action = :action and e.actorSub = :actorSub and e.occurredAt >= :since "
            + "and (concat(',', e.detail, ',') like '%,email,%' or concat(',', e.detail, ',') like '%,phone,%')")
    boolean existsContactChangeBy(@org.springframework.data.repository.query.Param("patientId") Long patientId,
                                  @org.springframework.data.repository.query.Param("action") AuditAction action,
                                  @org.springframework.data.repository.query.Param("since") java.time.Instant since,
                                  @org.springframework.data.repository.query.Param("actorSub") String actorSub);

    /** EFVP A-45: did ANYONE change this patient's e-mail or phone at or after {@code since}? */
    @org.springframework.data.jpa.repository.Query("select count(e) > 0 from AuditEvent e where e.patientId = :patientId "
            + "and e.action = :action and e.occurredAt >= :since "
            + "and (concat(',', e.detail, ',') like '%,email,%' or concat(',', e.detail, ',') like '%,phone,%')")
    boolean existsContactChange(@org.springframework.data.repository.query.Param("patientId") Long patientId,
                                @org.springframework.data.repository.query.Param("action") AuditAction action,
                                @org.springframework.data.repository.query.Param("since") java.time.Instant since);

    /** PRIV-A-05: per staff actor, the number of distinct patients with one of {@code actions} in [from, to). Links and system actors excluded. */
    @org.springframework.data.jpa.repository.Query("select e.actorSub, max(e.actorName), count(distinct e.patientId) from AuditEvent e "
            + "where e.occurredAt >= :from and e.occurredAt < :to and e.action in :actions and e.patientId is not null "
            + "and e.actorSub not like 'patient:link:%' and e.actorSub not like 'system:%' group by e.actorSub")
    List<Object[]> distinctPatientsByActor(@org.springframework.data.repository.query.Param("from") java.time.Instant from,
                                           @org.springframework.data.repository.query.Param("to") java.time.Instant to,
                                           @org.springframework.data.repository.query.Param("actions") Collection<AuditAction> actions);

    /** PRIV-A-05: per staff actor, the number of rows of {@code action} in [from, to). Links and system actors excluded. */
    @org.springframework.data.jpa.repository.Query("select e.actorSub, max(e.actorName), count(e) from AuditEvent e "
            + "where e.occurredAt >= :from and e.occurredAt < :to and e.action = :action "
            + "and e.actorSub not like 'patient:link:%' and e.actorSub not like 'system:%' group by e.actorSub")
    List<Object[]> countByActor(@org.springframework.data.repository.query.Param("from") java.time.Instant from,
                                @org.springframework.data.repository.query.Param("to") java.time.Instant to,
                                @org.springframework.data.repository.query.Param("action") AuditAction action);

}
