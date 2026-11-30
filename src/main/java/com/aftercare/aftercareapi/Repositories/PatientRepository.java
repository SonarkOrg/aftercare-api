package com.aftercare.aftercareapi.Repositories;

import com.aftercare.aftercareapi.Models.Patient;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

public interface PatientRepository extends JpaRepository<Patient, Long>,
        org.springframework.data.jpa.repository.JpaSpecificationExecutor<Patient> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Patient p where p.id = :id")
    Optional<Patient> findByIdForUpdate(@Param("id") Long id);

    Optional<Patient> findByEmail(String email);

    /** Patients holding an ACTIVE-status follow-up (PRIV-A-03: the dashboard's missed-check-in KPIs need them even without a feed item). */
    @Query("select p from Patient p where exists (select 1 from FollowUp f where f.patient = p "
            + "and f.status = com.aftercare.aftercareapi.Enums.FollowUpStatus.ACTIVE)")
    org.springframework.data.domain.Slice<Patient> findWithActiveFollowUp(Pageable pageable);

    // ---- front-desk lookups (phase 1B). Keys are upper-case letters and digits only, so no LIKE escaping is needed.

    /** The files holding a number (keyed blind index, not unique), by id. */
    List<Patient> findByHealthNumberHashOrderByIdAsc(String healthNumberHash, Pageable pageable);

    /** Files with no number whose date of birth is one of {@code dates}: the candidates of a fruitless card lookup. */
    @Query("select p from Patient p where p.healthNumberEnc is null and p.dateOfBirth in :dates order by p.id")
    List<Patient> findWithoutNumberBornOn(@Param("dates") Collection<LocalDate> dates, Pageable pageable);

    @Query("select p from Patient p where p.nameTokens like concat('% ', :t, '%') or p.lastNameKey like concat(:t, '%') "
            + "or p.firstNameKey like concat(:t, '%') order by p.id")
    List<Patient> searchByToken(@Param("t") String token, Pageable pageable);

    @Query("select p from Patient p where p.dateOfBirth = :dob and (p.nameTokens like concat('% ', :t, '%') "
            + "or p.lastNameKey like concat(:t, '%') or p.firstNameKey like concat(:t, '%')) order by p.id")
    List<Patient> searchByTokenAndDob(@Param("t") String token, @Param("dob") LocalDate dob, Pageable pageable);

    List<Patient> findByDateOfBirthOrderByIdAsc(LocalDate dateOfBirth, Pageable pageable);

    @Query("select p from Patient p where p.phoneRev like concat(:rev, '%') order by p.id")
    List<Patient> searchByPhoneRev(@Param("rev") String reversedDigits, Pageable pageable);

    // ---- duplicate guard

    @Query("select p from Patient p where p.dateOfBirth = :dob and (p.lastNameKey = :last or p.firstNameKey = :first) order by p.id")
    List<Patient> findSameBirthDateAndAName(@Param("dob") LocalDate dob, @Param("last") String lastKey,
                                            @Param("first") String firstKey, Pageable pageable);

    @Query("select p from Patient p where p.dateOfBirth = :dob and p.lastNameKey = :last and p.firstNameKey = :first order by p.id")
    List<Patient> findSameBirthDateAndNames(@Param("dob") LocalDate dob, @Param("last") String lastKey,
                                            @Param("first") String firstKey, Pageable pageable);

    List<Patient> findByPhoneRevAndFirstNameKeyOrderByIdAsc(String phoneRev, String firstNameKey, Pageable pageable);

    List<Patient> findByPhoneRevAndDateOfBirthOrderByIdAsc(String phoneRev, LocalDate dateOfBirth, Pageable pageable);

    // ---- backfill (HealthNumberIndexBackfill); keyset paging so a row that cannot be processed is never read twice

    @Query("select p from Patient p where p.id > :after and p.nameTokens is null "
            + "and (p.firstName is not null or p.lastName is not null) order by p.id")
    List<Patient> findWithoutNameKeys(@Param("after") long afterId, Pageable pageable);

    @Query("select p from Patient p where p.id > :after and p.phoneRev is null and p.phone is not null order by p.id")
    List<Patient> findWithoutPhoneKey(@Param("after") long afterId, Pageable pageable);

    @Query("select p from Patient p where p.id > :after and p.healthNumberEnc is not null and p.healthNumberHash is null order by p.id")
    List<Patient> findWithoutHealthNumberHash(@Param("after") long afterId, Pageable pageable);

    /** The hash values held by more than one patient (one entry per value). */
    @Query("select p.healthNumberHash from Patient p where p.healthNumberHash is not null "
            + "group by p.healthNumberHash having count(p) > 1")
    List<String> sharedHashValues();
}
