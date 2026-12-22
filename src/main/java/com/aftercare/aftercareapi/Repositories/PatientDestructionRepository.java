package com.aftercare.aftercareapi.Repositories;

import com.aftercare.aftercareapi.Models.PatientDestruction;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PatientDestructionRepository extends JpaRepository<PatientDestruction, Long> {

    List<PatientDestruction> findAllByOrderByDestroyedAtDescIdDesc(Pageable pageable);
}
