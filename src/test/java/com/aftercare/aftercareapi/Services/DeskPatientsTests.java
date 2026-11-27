package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.ContactConsent;
import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Enums.NotificationChannel;
import com.aftercare.aftercareapi.Models.Dto.DeskPatientDTO;
import com.aftercare.aftercareapi.Models.Patient;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class DeskPatientsTests {

    private static Patient.PatientBuilder base() {
        return Patient.builder().id(5L).firstName("Test").lastName("Desk").email("t@example.com");
    }

    @Test
    void ageIsFullYearsAtTheGivenDay() {
        Patient p = base().dateOfBirth(LocalDate.of(1968, 4, 12)).build();
        assertEquals(57, DeskPatients.toDto(p, LocalDate.of(2026, 4, 11)).ageYears());
        assertEquals(58, DeskPatients.toDto(p, LocalDate.of(2026, 4, 12)).ageYears());
        assertEquals(58, DeskPatients.toDto(p, LocalDate.of(2026, 11, 26)).ageYears());
    }

    @Test
    void leapDayBirthdayCountsOnFeb28InCommonYears() {
        Patient p = base().dateOfBirth(LocalDate.of(2000, 2, 29)).build();
        assertEquals(25, DeskPatients.toDto(p, LocalDate.of(2026, 2, 28)).ageYears());
        assertEquals(26, DeskPatients.toDto(p, LocalDate.of(2026, 3, 1)).ageYears());
    }

    @Test
    void noBirthDateGivesNullAge() {
        assertNull(DeskPatients.toDto(base().build(), LocalDate.of(2026, 11, 26)).ageYears());
    }

    @Test
    void contactMissingNeedsBothEmailAndPhoneBlank() {
        LocalDate today = LocalDate.of(2026, 11, 26);
        assertFalse(DeskPatients.toDto(base().build(), today).contactMissing());
        assertFalse(DeskPatients.toDto(base().email(null).phone("514-555-0100").build(), today).contactMissing());
        assertTrue(DeskPatients.toDto(base().email(" ").phone("").build(), today).contactMissing());
        assertTrue(DeskPatients.toDto(base().email(null).phone(null).build(), today).contactMissing());
    }

    @Test
    void copiesTheDeskFieldsAndNeverTheHealthNumber() {
        Patient p = base().dateOfBirth(LocalDate.of(1990, 1, 1)).contactConsent(ContactConsent.GRANTED)
                .preferredChannel(NotificationChannel.SMS).preferredLanguage(Language.FR)
                .healthNumberEnc("v1:SHOULD-NEVER-BE-READ").healthNumberMasked("•••• •••• ••12").build();
        DeskPatientDTO dto = DeskPatients.toDto(p, LocalDate.of(2026, 11, 26));
        assertEquals(5L, dto.id());
        assertEquals("Test", dto.firstName());
        assertEquals(ContactConsent.GRANTED, dto.contactConsent());
        assertEquals(NotificationChannel.SMS, dto.preferredChannel());
        assertEquals(Language.FR, dto.language());
        for (var c : DeskPatientDTO.class.getRecordComponents()) {
            assertFalse(c.getName().toLowerCase().contains("health"), c.getName());
        }
        assertFalse(dto.toString().contains("SHOULD-NEVER-BE-READ"));
    }
}
