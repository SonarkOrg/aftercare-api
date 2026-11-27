package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Models.AuditEvent;
import com.aftercare.aftercareapi.Models.Dto.AuditEventDTO;
import com.aftercare.aftercareapi.Models.Dto.PageResponse;
import com.aftercare.aftercareapi.Repositories.AuditEventRepository;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Append-only access log. Details never carry PHI values: only field names, categories, counts and reveal reasons.
 * Changes commit with the change itself; views commit in their own transaction so they also work from read-only methods.
 */
@Service
public class AuditService {

    private final AuditEventRepository repository;
    private final PatientRepository patientRepository;
    private final Clock clock;
    /** "sub|patientId|date" keys already logged by recordListView (access-ordered LRU, max 20 000). */
    private static final int LIST_VIEW_CACHE_MAX = 20_000;
    private final Map<String, Boolean> listViewSeen = new LinkedHashMap<>(1024, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > LIST_VIEW_CACHE_MAX;
        }
    };
    private static final int DAILY_CACHE_MAX = 20_000;
    private final Map<String, Boolean> dailySeen = new LinkedHashMap<>(1024, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > DAILY_CACHE_MAX;
        }
    };
    private final Map<String, Instant> linkSeen = new LinkedHashMap<>(1024, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Instant> eldest) {
            return size() > DAILY_CACHE_MAX;
        }
    };
    @PersistenceContext
    private EntityManager em;

    public AuditService(AuditEventRepository repository, PatientRepository patientRepository, Clock clock) {
        this.repository = repository;
        this.patientRepository = patientRepository;
        this.clock = clock;
    }

    /** Same transaction as the change it describes; fails when called without one. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordChange(Actor actor, AuditAction action, Long patientId, AuditResource resource, Long resourceId, String detail) {
        append(actor, action, patientId, resource, resourceId, detail);
    }

    /** Own transaction. Call it after the read succeeded so a 404 is never audited as a view. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAccess(Actor actor, AuditAction action, Long patientId, AuditResource resource, Long resourceId, String detail) {
        append(actor, action, patientId, resource, resourceId, detail);
    }

    /**
     * Own transaction, one {@code saveAll}: one row per distinct patient id (resource id = the patient id), or, when the
     * collection is empty, one row with a null patient and the given {@code probeHash} (a keyed hash, never a value). Never
     * one transaction per row. Call it after the read succeeded.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAccessBatch(Actor actor, AuditAction action, AuditResource resource, Collection<Long> patientIds,
                                  String detail, String probeHash) {
        String d = detail == null ? null : (detail.length() > 500 ? detail.substring(0, 500) : detail);
        Instant now = Instant.now(clock);
        String role = roleOf(actor);
        Set<Long> ids = new LinkedHashSet<>();
        if (patientIds != null) {
            for (Long id : patientIds) {
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        List<AuditEvent> rows = new ArrayList<>();
        if (ids.isEmpty()) {
            rows.add(new AuditEvent(now, actor.sub(), actor.name(), action, null, resource, null, d, role, probeHash));
        } else {
            for (Long id : ids) {
                rows.add(new AuditEvent(now, actor.sub(), actor.name(), action, id, resource, id, d, role, probeHash));
            }
        }
        repository.saveAll(rows);
    }

    private void append(Actor actor, AuditAction action, Long patientId, AuditResource resource, Long resourceId, String detail) {
        String d = detail == null ? null : (detail.length() > 500 ? detail.substring(0, 500) : detail);
        repository.save(new AuditEvent(Instant.now(clock), actor.sub(), actor.name(), action, patientId, resource, resourceId, d,
                roleOf(actor)));
    }

    /**
     * The staff role snapshot: only when the actor is the authenticated staff member and the authentication has exactly
     * one ROLE_ authority. System and patient actors (and a system actor inside a staff request) get null.
     */
    static String roleOf(Actor actor) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || actor == null || actor.sub() == null
                || !actor.sub().equals(auth.getName())) {
            return null;
        }
        String role = null;
        for (GrantedAuthority a : auth.getAuthorities()) {
            String name = a.getAuthority();
            if (name != null && name.startsWith("ROLE_")) {
                if (role != null) {
                    return null;
                }
                role = name.substring("ROLE_".length());
            }
        }
        return role;
    }

    /** Appointment list views (the original 3-argument form). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordListView(Actor actor, Collection<Long> patientIds, String detail) {
        recordListView(actor, AuditAction.APPOINTMENT_LIST_VIEWED, AuditResource.APPOINTMENT, patientIds, detail);
    }

    /**
     * One {@code action} row per patient this actor was not yet logged for on today's business day IN THIS LIST
     * ({@code detail}, e.g. {@code list=arrivals} vs {@code list=patients}), in a single transaction (never one
     * transaction per row), so the log still shows on which screen a patient appeared. Call it from controllers after the
     * read returned, never from inside a {@code @Transactional} service method (PRIV-A-02).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordListView(Actor actor, AuditAction action, AuditResource resource, Collection<Long> patientIds,
                               String detail) {
        if (patientIds == null || patientIds.isEmpty()) {
            return;
        }
        LocalDate day = LocalDate.now(clock);
        String d = detail == null ? null : (detail.length() > 500 ? detail.substring(0, 500) : detail);
        String prefix = actor.sub() + "|" + action + "|" + d + "|";
        String suffix = "|" + day;
        Set<Long> candidates = new LinkedHashSet<>();
        synchronized (listViewSeen) {
            for (Long id : patientIds) {
                if (id != null && listViewSeen.get(prefix + id + suffix) == null) {
                    candidates.add(id);
                }
            }
        }
        if (candidates.isEmpty()) {
            return;
        }
        Instant startOfDay = day.atStartOfDay(clock.getZone()).toInstant();
        Set<Long> already = new LinkedHashSet<>();
        List<Long> ids = new ArrayList<>(candidates);
        for (int i = 0; i < ids.size(); i += 500) {
            List<Long> chunk = ids.subList(i, Math.min(ids.size(), i + 500));
            var q = em.createQuery("select e.patientId from AuditEvent e where e.actorSub = :sub and e.action = :action "
                            + "and e.occurredAt >= :start and e.patientId in :ids and "
                            + (d == null ? "e.detail is null" : "e.detail = :detail"), Long.class)
                    .setParameter("sub", actor.sub())
                    .setParameter("action", action)
                    .setParameter("start", startOfDay)
                    .setParameter("ids", chunk);
            if (d != null) {
                q.setParameter("detail", d);
            }
            already.addAll(q.getResultList());
        }
        Instant now = Instant.now(clock);
        String role = roleOf(actor);
        List<AuditEvent> rows = new ArrayList<>();
        for (Long id : ids) {
            if (!already.contains(id)) {
                rows.add(new AuditEvent(now, actor.sub(), actor.name(), action, id, resource,
                        resource == AuditResource.PATIENT ? id : null, d, role));
            }
        }
        if (!rows.isEmpty()) {
            repository.saveAll(rows);
        }
        Runnable remember = () -> {
            synchronized (listViewSeen) {
                for (Long id : ids) {
                    listViewSeen.put(prefix + id + suffix, Boolean.TRUE);
                }
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    remember.run();
                }
            });
        } else {
            remember.run();
        }
    }

    /**
     * One row per actor + action + resource + patient (null for an aggregate) + detail per business day, in its own
     * transaction (PRIV-A-02): older message pages, audit log pages beyond the first, aggregate reads. Call it from
     * controllers after the read returned.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordDaily(Actor actor, AuditAction action, AuditResource resource, Long patientId, String detail) {
        LocalDate day = LocalDate.now(clock);
        String d = detail == null ? null : (detail.length() > 500 ? detail.substring(0, 500) : detail);
        String key = actor.sub() + "|" + action + "|" + resource + "|" + patientId + "|" + d + "|" + day;
        synchronized (dailySeen) {
            if (dailySeen.get(key) != null) {
                return;
            }
        }
        Instant startOfDay = day.atStartOfDay(clock.getZone()).toInstant();
        String jpql = "select count(e) from AuditEvent e where e.actorSub = :sub and e.action = :action "
                + "and e.resourceType = :resource and e.occurredAt >= :start and "
                + (patientId == null ? "e.patientId is null" : "e.patientId = :pid") + " and "
                + (d == null ? "e.detail is null" : "e.detail = :detail");
        var q = em.createQuery(jpql, Long.class)
                .setParameter("sub", actor.sub())
                .setParameter("action", action)
                .setParameter("resource", resource)
                .setParameter("start", startOfDay);
        if (patientId != null) {
            q.setParameter("pid", patientId);
        }
        if (d != null) {
            q.setParameter("detail", d);
        }
        if (q.getSingleResult() == 0L) {
            append(actor, action, patientId, resource, null, d);
        }
        Runnable remember = () -> {
            synchronized (dailySeen) {
                dailySeen.put(key, Boolean.TRUE);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    remember.run();
                }
            });
        } else {
            remember.run();
        }
    }

    /** Throttle for identical (link, action) rows from patient links: a link scanner must not flood the log. */
    static final java.time.Duration LINK_THROTTLE = java.time.Duration.ofMinutes(5);

    /**
     * A patient-link event (actor {@code patient:link:{linkId}}), in the SAME transaction as the public call it describes
     * (so no second connection is needed). With {@code throttle}, an identical (link, action) row is written at most once
     * per five minutes per instance. Never receives the code or its hash.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordLinkEvent(Long linkId, AuditAction action, Long patientId, AuditResource resource, String detail,
                                boolean throttle) {
        Instant now = Instant.now(clock);
        String key = linkId + "|" + action;
        if (throttle) {
            synchronized (linkSeen) {
                Instant last = linkSeen.get(key);
                if (last != null && now.isBefore(last.plus(LINK_THROTTLE))) {
                    return;
                }
            }
        }
        append(new Actor("patient:link:" + linkId, "Patient"), action, patientId, resource, linkId, detail);
        if (throttle) {
            Runnable remember = () -> {
                synchronized (linkSeen) {
                    linkSeen.put(key, now);
                }
            };
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        remember.run();
                    }
                });
            } else {
                remember.run();
            }
        }
    }

    /**
     * One {@code LINK_LOOKUP_FAILED} row per client key (own transaction, one {@code saveAll}); the map holds the keyed
     * IP prefix and the failure count, never a code or a path.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordLinkLookupFailures(Map<String, Integer> countByIpKey) {
        if (countByIpKey == null || countByIpKey.isEmpty()) {
            return;
        }
        Instant now = Instant.now(clock);
        List<AuditEvent> rows = new ArrayList<>();
        for (Map.Entry<String, Integer> e : countByIpKey.entrySet()) {
            rows.add(new AuditEvent(now, "system:link-failures", "System", AuditAction.LINK_LOOKUP_FAILED, null,
                    AuditResource.ACCESS_LINK, null, "ip=" + e.getKey() + "; count=" + e.getValue(), null));
        }
        repository.saveAll(rows);
    }

    /** One patient's log, newest first, optionally limited to one actor (exact subject). */
    @Transactional(readOnly = true)
    public PageResponse<AuditEventDTO> list(Long patientId, String actorSub, int page, int size) {
        if (!patientRepository.existsById(patientId)) {
            throw new PatientNotFoundException();
        }
        return query(patientId, actorSub, null, null, null, page, size);
    }

    /** The clinic-wide log, newest first. Every filter is optional; {@code from} is inclusive, {@code to} exclusive. */
    @Transactional(readOnly = true)
    public PageResponse<AuditEventDTO> listAll(String actorSub, AuditAction action, Long patientId, Instant from, Instant to,
                                               int page, int size) {
        return query(patientId, actorSub, action, from, to, page, size);
    }

    private PageResponse<AuditEventDTO> query(Long patientId, String actorSub, AuditAction action, Instant from, Instant to,
                                              int page, int size) {
        StringBuilder jpql = new StringBuilder("select e from AuditEvent e where 1 = 1");
        if (patientId != null) jpql.append(" and e.patientId = :patientId");
        if (actorSub != null) jpql.append(" and e.actorSub = :actorSub");
        if (action != null) jpql.append(" and e.action = :action");
        if (from != null) jpql.append(" and e.occurredAt >= :from");
        if (to != null) jpql.append(" and e.occurredAt < :to");
        jpql.append(" order by e.occurredAt desc, e.id desc");
        TypedQuery<AuditEvent> q = em.createQuery(jpql.toString(), AuditEvent.class);
        if (patientId != null) q.setParameter("patientId", patientId);
        if (actorSub != null) q.setParameter("actorSub", actorSub);
        if (action != null) q.setParameter("action", action);
        if (from != null) q.setParameter("from", from);
        if (to != null) q.setParameter("to", to);
        q.setFirstResult(page * size);
        q.setMaxResults(size + 1);
        List<AuditEvent> rows = q.getResultList();
        boolean hasMore = rows.size() > size;
        return new PageResponse<>(rows.stream().limit(size)
                .map(e -> new AuditEventDTO(e.getId(), e.getOccurredAt(), e.getActorName(), e.getActorSub(), e.getAction(),
                        e.getResourceType(), e.getResourceId(), e.getPatientId(), e.getDetail()))
                .toList(), page, size, hasMore);
    }
}
