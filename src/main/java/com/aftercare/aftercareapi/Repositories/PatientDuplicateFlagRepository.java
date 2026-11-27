package com.aftercare.aftercareapi.Repositories;

import com.aftercare.aftercareapi.Models.PatientDuplicateFlag;
import com.aftercare.aftercareapi.Models.PatientDuplicateFlag.Status;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

public interface PatientDuplicateFlagRepository extends JpaRepository<PatientDuplicateFlag, Long> {

    @Query("select f from PatientDuplicateFlag f where f.status = :status "
            + "and ((f.patientId = :a and f.otherPatientId = :b) or (f.patientId = :b and f.otherPatientId = :a))")
    Optional<PatientDuplicateFlag> findPairWithStatus(@Param("a") Long a, @Param("b") Long b, @Param("status") Status status);

    /** The OPEN flag of a pair, in either order. */
    default Optional<PatientDuplicateFlag> findOpenPair(Long a, Long b) {
        return findPairWithStatus(a, b, Status.OPEN);
    }

    @Query("select f.patientId from PatientDuplicateFlag f where f.status = :status and f.patientId in :ids")
    List<Long> flaggedByFirst(@Param("ids") Collection<Long> ids, @Param("status") Status status);

    @Query("select f.otherPatientId from PatientDuplicateFlag f where f.status = :status and f.otherPatientId in :ids")
    List<Long> flaggedBySecond(@Param("ids") Collection<Long> ids, @Param("status") Status status);

    /** The ids among {@code ids} named by an OPEN flag in either column (distinct). */
    default List<Long> findPatientIdsWithOpenFlag(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> out = new LinkedHashSet<>(flaggedByFirst(ids, Status.OPEN));
        out.addAll(flaggedBySecond(ids, Status.OPEN));
        return List.copyOf(out);
    }

    List<PatientDuplicateFlag> findByStatusOrderByFlaggedAtDesc(Status status, Pageable pageable);

    @Query("select f from PatientDuplicateFlag f where f.status = :status and (f.patientId = :id or f.otherPatientId = :id) "
            + "order by f.flaggedAt desc, f.id desc")
    List<PatientDuplicateFlag> findOfPatient(@Param("id") Long patientId, @Param("status") Status status, Pageable pageable);

    @Modifying
    @org.springframework.transaction.annotation.Transactional
    @Query("delete from PatientDuplicateFlag f where f.patientId = :id or f.otherPatientId = :id")
    void deleteByPatient(@Param("id") Long id);
}
