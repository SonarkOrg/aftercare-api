package com.aftercare.aftercareapi.Repositories;

import com.aftercare.aftercareapi.Models.PatientRestrictionOverride;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PatientRestrictionOverrideRepository extends JpaRepository<PatientRestrictionOverride, Long> {

    /** The patients this staff member has an unexpired override on. */
    @Query("select o.patientId from PatientRestrictionOverride o where o.staffId = :staffId and o.expiresAt > :now")
    List<Long> findOverriddenPatientIds(@Param("staffId") Long staffId, @Param("now") Instant now);

    /** (patientId, latest started_at) of the unexpired overrides: an override covers only what was recorded before it began. */
    @Query("select o.patientId, max(o.startedAt) from PatientRestrictionOverride o where o.staffId = :staffId and o.expiresAt > :now group by o.patientId")
    List<Object[]> findOverrideStarts(@Param("staffId") Long staffId, @Param("now") Instant now);

    Optional<PatientRestrictionOverride> findFirstByStaffIdAndPatientIdAndExpiresAtGreaterThanOrderByIdDesc(Long staffId, Long patientId, Instant now);

    @Modifying
    @Transactional
    @Query("delete from PatientRestrictionOverride o where o.patientId = :patientId")
    int purgeByPatientId(@Param("patientId") Long patientId);
}
