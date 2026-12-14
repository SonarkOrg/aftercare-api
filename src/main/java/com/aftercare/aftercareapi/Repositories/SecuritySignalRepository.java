package com.aftercare.aftercareapi.Repositories;

import com.aftercare.aftercareapi.Enums.SecuritySignalKind;
import com.aftercare.aftercareapi.Models.SecuritySignal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface SecuritySignalRepository extends JpaRepository<SecuritySignal, Long> {

    boolean existsBySignalDayAndKindAndActorSub(LocalDate signalDay, SecuritySignalKind kind, String actorSub);

    java.util.Optional<SecuritySignal> findBySignalDayAndKindAndActorSub(LocalDate signalDay, SecuritySignalKind kind, String actorSub);

    List<SecuritySignal> findBySignalDayBetweenOrderBySignalDayDescIdDesc(LocalDate from, LocalDate to);
}
