package com.aftercare.aftercareapi.Repositories;

import com.aftercare.aftercareapi.Models.CommunicationRegisterEntry;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.aftercare.aftercareapi.Models.Dto.CommunicationReportRowDTO;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Append-only: extends the bare Repository marker (no inherited delete*), save and finders only (PRIV-A-25). The single mutator besides save is {@link #purgeByPatientId}, used when a
 * patient file is deleted; it is deliberately not named delete* (a reflection test pins the surface).
 */
public interface CommunicationRegisterRepository extends Repository<CommunicationRegisterEntry, Long> {

    <S extends CommunicationRegisterEntry> S save(S entry);

    List<CommunicationRegisterEntry> findTop200ByPatientIdOrderByCommunicatedOnDescIdDesc(Long patientId);

    Optional<CommunicationRegisterEntry> findByIdAndPatientId(Long id, Long patientId);

    /** Register rows of a date window with the patient's name and birth date (a left join: a purged file never hides a row). */
    @Query("select new com.aftercare.aftercareapi.Models.Dto.CommunicationReportRowDTO(e.id, e.patientId, p.firstName, p.lastName, "
            + "p.dateOfBirth, e.communicatedOn, e.nature, e.natureDetail, e.recipientKind, e.recipientName, e.purpose, e.justification, "
            + "e.source, e.correctsId, e.recordedAt, e.recordedByName) "
            + "from CommunicationRegisterEntry e left join Patient p on p.id = e.patientId "
            + "where e.communicatedOn between :from and :to order by e.communicatedOn desc, e.id desc")
    List<CommunicationReportRowDTO> report(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Modifying
    @Transactional
    @Query("delete from CommunicationRegisterEntry e where e.patientId = :patientId")
    int purgeByPatientId(@Param("patientId") Long patientId);
}
