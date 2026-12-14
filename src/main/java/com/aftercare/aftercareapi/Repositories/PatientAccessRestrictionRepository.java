package com.aftercare.aftercareapi.Repositories;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Models.PatientAccessRestriction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface PatientAccessRestrictionRepository extends JpaRepository<PatientAccessRestriction, Long> {

    /** Every active restriction that applies to this caller (named, or through the caller's access role), any patient. */
    @Query("select r from PatientAccessRestriction r where r.revokedAt is null and "
            + "((r.targetKind = com.aftercare.aftercareapi.Enums.RestrictionTargetKind.STAFF and r.targetStaffId = :staffId) "
            + "or (r.targetKind = com.aftercare.aftercareapi.Enums.RestrictionTargetKind.ROLE and r.targetRole = :role)) order by r.id")
    List<PatientAccessRestriction> findActiveFor(@Param("staffId") Long staffId, @Param("role") AccessRole role);

    List<PatientAccessRestriction> findByPatientIdOrderByIdDesc(Long patientId);

    Optional<PatientAccessRestriction> findByIdAndPatientId(Long id, Long patientId);

    /** Removes every row of a patient file that is being deleted (no foreign key exists). */
    @Modifying
    @Transactional
    @Query("delete from PatientAccessRestriction r where r.patientId = :patientId")
    int purgeByPatientId(@Param("patientId") Long patientId);
}
