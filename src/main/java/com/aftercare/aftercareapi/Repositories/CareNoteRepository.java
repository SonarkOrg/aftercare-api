package com.aftercare.aftercareapi.Repositories;

import com.aftercare.aftercareapi.Enums.*;
import com.aftercare.aftercareapi.Models.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface CareNoteRepository extends JpaRepository<CareNote, Long> {

    boolean existsByPatientId(Long patientId);

    /** PRIV-A-11: the live notes of a file (soft-deleted ones are not exported), oldest first. */
    List<CareNote> findByPatientIdAndDeletedAtIsNullOrderByNotedAtAscIdAsc(Long patientId);
}
