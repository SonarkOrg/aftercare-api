package com.aftercare.aftercareapi.Repositories;

import com.aftercare.aftercareapi.Enums.*;
import com.aftercare.aftercareapi.Models.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public interface QuestionnaireDefinitionRepository extends JpaRepository<QuestionnaireDefinition, Long> {
    Optional<QuestionnaireDefinition> findByUrlAndVersion(String url, String version);

    /** (appointment type, specialty or null) pairs of the definitions with this status and purpose; one query, no JSON. */
    @org.springframework.data.jpa.repository.Query("select t, d.specialty from QuestionnaireDefinition d join d.appointmentTypes t "
            + "where d.status = :status and d.purpose = :purpose")
    java.util.List<Object[]> typeSpecialtyPairs(@org.springframework.data.repository.query.Param("status") com.aftercare.aftercareapi.Enums.QuestionnaireStatus status,
                                                @org.springframework.data.repository.query.Param("purpose") com.aftercare.aftercareapi.Enums.QuestionnairePurpose purpose);
}
