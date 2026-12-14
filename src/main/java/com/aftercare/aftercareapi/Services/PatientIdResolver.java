package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.config.security.RestrictionMap.Scope;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

import java.util.List;

/** The patient behind an appointment, document, note, alert or follow-up id, by one id-only query (null when it does not exist). */
@Component
public class PatientIdResolver {

    @PersistenceContext
    private EntityManager em;

    public Long patientOf(Scope scope, long id) {
        String entity = switch (scope) {
            case APPOINTMENT -> "Appointment";
            case DOCUMENT -> "PatientDocument";
            case NOTE -> "CareNote";
            case ALERT -> "Alert";
            case FOLLOW_UP -> "FollowUp";
            case PATIENT -> null;
        };
        if (entity == null) {
            return id;
        }
        List<Long> found = em.createQuery("select x.patient.id from " + entity + " x where x.id = :id", Long.class)
                .setParameter("id", id).setMaxResults(1).getResultList();
        return found.isEmpty() ? null : found.get(0);
    }
}
