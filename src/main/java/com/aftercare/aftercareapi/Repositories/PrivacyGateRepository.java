package com.aftercare.aftercareapi.Repositories;

import com.aftercare.aftercareapi.Enums.PrivacyGateKey;
import com.aftercare.aftercareapi.Models.PrivacyGate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrivacyGateRepository extends JpaRepository<PrivacyGate, PrivacyGateKey> {
}
