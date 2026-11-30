package com.aftercare.aftercareapi.config;

import com.aftercare.aftercareapi.Enums.AlertStatus;
import com.aftercare.aftercareapi.Enums.AppointmentStatus;
import com.aftercare.aftercareapi.Enums.FollowUpStatus;
import com.aftercare.aftercareapi.Repositories.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:localprofile;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class LocalProfileTests {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper om;
    @Autowired PatientRepository patients;
    @Autowired FollowUpRepository followUps;
    @Autowired AppointmentRepository appointments;
    @Autowired AlertRepository alerts;
    @Autowired LocalDataSeeder seeder;
    @Autowired java.time.Clock clock;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired com.aftercare.aftercareapi.Services.PhiCrypto crypto;

    private String token() throws Exception {
        String body = mockMvc.perform(get("/dev/token")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(28800))
                .andReturn().getResponse().getContentAsString();
        return om.readTree(body).get("accessToken").asText();
    }

    @Test
    void devTokenReadsStaffEndpoints() throws Exception {
        String t = token();
        mockMvc.perform(get("/api/patients").header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(3));
        mockMvc.perform(get("/api/patients")).andExpect(status().isUnauthorized());
    }

    @Test
    void foreignSecretIsRejected() throws Exception {
        NimbusJwtEncoder enc = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec("some-other-secret-that-is-long-enough-123".getBytes(), "HmacSHA256")));
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("http://localhost:8080/dev").audience(List.of("aftercare-api-local"))
                .subject("evil").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600)).build();
        String forged = enc.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mockMvc.perform(get("/api/patients").header("Authorization", "Bearer " + forged)).andExpect(status().isUnauthorized());
    }

    @Test
    void seedContents() {
        assertEquals(2, followUps.findByStatus(FollowUpStatus.ACTIVE).size());
        assertEquals(10, appointments.count());
        Set<AppointmentStatus> statuses = appointments.findAll().stream().map(a -> a.getStatus()).collect(Collectors.toSet());
        assertEquals(EnumSet.allOf(AppointmentStatus.class), statuses);
        assertEquals(4, alerts.count());
        assertEquals(1, alerts.findByStatusIn(EnumSet.of(AlertStatus.ACKNOWLEDGED)).size());
    }

    @Test
    void threeOpenAppointmentsTodayAreSeededForTheArrivalsList() throws Exception {
        java.time.LocalDate today = java.time.LocalDate.now(clock);
        var open = appointments.findAll().stream()
                .filter(a -> a.getScheduledAt().atZone(clock.getZone()).toLocalDate().equals(today))
                .filter(a -> a.getStatus() == AppointmentStatus.READY || a.getStatus() == AppointmentStatus.SCHEDULED)
                .sorted(java.util.Comparator.comparing(a -> a.getScheduledAt()))
                .toList();
        assertEquals(3, open.size());
        assertEquals(List.of(patients.findByEmail("marie.tremblay@example.com").orElseThrow().getId(),
                        patients.findByEmail("jean.gagnon@example.com").orElseThrow().getId(),
                        patients.findByEmail("sophie.roy@example.com").orElseThrow().getId()),
                open.stream().map(a -> a.getPatient().getId()).toList());
        assertEquals(List.of(AppointmentStatus.READY, AppointmentStatus.SCHEDULED, AppointmentStatus.SCHEDULED),
                open.stream().map(a -> a.getStatus()).toList());
        assertEquals(List.of(10, 14, 16), open.stream().map(a -> a.getScheduledAt().atZone(clock.getZone()).getHour()).toList());
        assertEquals(43, LocalDataSeeder.JEAN_TODAY_CODE.length());
        // Jean's fixed link opens his questionnaire (still empty)
        mockMvc.perform(get("/api/public/q/" + LocalDataSeeder.JEAN_TODAY_CODE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("APPOINTMENT_INTAKE"))
                .andExpect(jsonPath("$.submitted").value(false));
    }

    @Test
    void seededCodeWorksOnPublicEndpoint() throws Exception {
        mockMvc.perform(get("/api/public/q/" + LocalDataSeeder.MARIE_CODE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("FOLLOW_UP_CHECKIN"))
                .andExpect(jsonPath("$.submitted").value(false));
        mockMvc.perform(get("/api/public/q/" + LocalDataSeeder.JEAN_INTAKE_CODE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("APPOINTMENT_INTAKE"));
    }

    @Test
    void phase1bSeedIsIndexedByTheBackfillAndTheExpiriesAreRight() {
        java.time.LocalDate today = java.time.LocalDate.now(clock);
        var marie = jdbc.queryForMap("select health_number_hash, health_card_expiry_year, health_card_expiry_month, health_card_expiry_source from patients where email = 'marie.tremblay@example.com'");
        var jean = jdbc.queryForMap("select health_number_hash, health_card_expiry_year, health_card_expiry_month, health_card_expiry_source from patients where email = 'jean.gagnon@example.com'");
        var sophie = jdbc.queryForMap("select health_number_enc, health_number_hash, health_card_expiry_year, health_card_expiry_month from patients where email = 'sophie.roy@example.com'");
        // the backfill ran after the seeder: both seeded numbers have their blind index
        assertEquals(crypto.blindIndex("TREM68541212"), marie.get("health_number_hash"));
        assertEquals(crypto.blindIndex("GAGJ59110312"), jean.get("health_number_hash"));
        assertEquals(2, jdbc.queryForObject("select count(*) from patients where email in ('marie.tremblay@example.com','jean.gagnon@example.com') and health_number_enc is not null and health_number_hash is not null", Integer.class));
        for (String[] e : new String[][]{{"marie.tremblay@example.com", "TREM68541212"}, {"jean.gagnon@example.com", "GAGJ59110312"}}) {
            var row = jdbc.queryForMap("select id, health_number_enc from patients where email = ?", e[0]);
            assertEquals(e[1], crypto.decrypt((String) row.get("health_number_enc"), ((Number) row.get("id")).longValue()));
        }
        // no stored mask any more (PRIV-A-01)
        assertEquals(0, jdbc.queryForObject("select count(*) from information_schema.columns where table_name = 'patients' and column_name like '%mask%'", Integer.class));
        // Marie: 24 months from today, valid; Jean: the month before today, expired
        java.time.LocalDate valid = today.plusMonths(24);
        java.time.LocalDate expired = today.minusMonths(1);
        assertEquals(valid.getYear(), ((Number) marie.get("health_card_expiry_year")).intValue());
        assertEquals(valid.getMonthValue(), ((Number) marie.get("health_card_expiry_month")).intValue());
        assertEquals("STAFF", marie.get("health_card_expiry_source"));
        assertEquals(expired.getYear(), ((Number) jean.get("health_card_expiry_year")).intValue());
        assertEquals(expired.getMonthValue(), ((Number) jean.get("health_card_expiry_month")).intValue());
        assertEquals(com.aftercare.aftercareapi.Enums.CardStatus.OK, com.aftercare.aftercareapi.Services.HealthCards.status(true,
                ((Number) marie.get("health_card_expiry_year")).intValue(), ((Number) marie.get("health_card_expiry_month")).intValue(), today));
        assertEquals(com.aftercare.aftercareapi.Enums.CardStatus.EXPIRED, com.aftercare.aftercareapi.Services.HealthCards.status(true,
                ((Number) jean.get("health_card_expiry_year")).intValue(), ((Number) jean.get("health_card_expiry_month")).intValue(), today));
        // Sophie keeps no number and no expiry
        assertNull(sophie.get("health_number_enc"));
        assertNull(sophie.get("health_number_hash"));
        assertNull(sophie.get("health_card_expiry_year"));
        assertNull(sophie.get("health_card_expiry_month"));
        // every patient has name keys and tokens; every phone has its reversed key
        assertEquals(0, jdbc.queryForObject("select count(*) from patients where first_name_key is null or last_name_key is null or name_tokens is null", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from patients where phone is not null and phone_rev is null", Integer.class));
        assertEquals(" TREMBLAY MARIE ", jdbc.queryForObject("select name_tokens from patients where email = 'marie.tremblay@example.com'", String.class));
    }

    @Test
    void rerunningSeederIsNoOp() {
        long p = patients.count();
        long a = appointments.count();
        seeder.run(null);
        assertEquals(p, patients.count());
        assertEquals(a, appointments.count());
        assertEquals(4, alerts.count());
    }

    @Autowired StaffRepository staffRepository;
    @Autowired CareNoteRepository noteRepository;
    @Autowired PatientDocumentRepository documentRepository;
    @Autowired PatientMessageRepository messageRepository;
    @Autowired DocumentBlobRepository blobRepository;

    @Test
    void fileDataSeed() throws Exception {
        String auth = "Bearer " + token();
        assertEquals(7, staffRepository.count()); // 5 seeded + Dev Admin + Dev Reception
        mockMvc.perform(get("/api/staff").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(6));
        mockMvc.perform(get("/api/staff").param("includeInactive", "true").header("Authorization", auth))
                .andExpect(jsonPath("$.length()").value(7));
        long marie = patients.findByEmail("marie.tremblay@example.com").orElseThrow().getId();
        mockMvc.perform(get("/api/patients/" + marie + "/medical").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthNumberOnFile").value(true))
                .andExpect(jsonPath("$.dateOfBirth").value("1968-04-12"))
                .andExpect(jsonPath("$.allergies[0].substance").value("Penicillin"))
                .andExpect(jsonPath("$.medications.length()").value(3))
                .andExpect(jsonPath("$.procedures[0].surgeonName").value("Dr Alain Bouchard"))
                .andExpect(jsonPath("$.diagnoses.length()").value(2));
        mockMvc.perform(get("/api/messages/unread-count").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadMessages").value(1))
                .andExpect(jsonPath("$.conversations").value(1));
        mockMvc.perform(get("/api/patients/" + marie + "/care-team").header("Authorization", auth))
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/public/q/" + LocalDataSeeder.MARIE_CODE + "/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clinicName").value("Clinique Saint-Laurent"))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.unreadCount").value(0));
        var docs = documentRepository.findByPatientIdAndDeletedAtIsNullOrderByUploadedAtDescIdDesc(marie);
        assertEquals(2, docs.size());
        for (var d : docs) {
            byte[] bytes = blobRepository.findById(d.getStorageKey()).orElseThrow().getBytes();
            assertEquals("%PDF", new String(bytes, 0, 4, java.nio.charset.StandardCharsets.ISO_8859_1));
            assertEquals(bytes.length, d.getSizeBytes());
        }
        assertEquals(3, noteRepository.count());
        assertEquals(4, messageRepository.count());
    }

    @Test
    void seededContactPreferencesAndNotificationSettings() throws Exception {
        String auth = "Bearer " + token();
        long marie = patients.findByEmail("marie.tremblay@example.com").orElseThrow().getId();
        long jean = patients.findByEmail("jean.gagnon@example.com").orElseThrow().getId();
        long sophie = patients.findByEmail("sophie.roy@example.com").orElseThrow().getId();
        mockMvc.perform(get("/api/patients/" + marie + "/contact-preferences").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.contactConsent").value("GRANTED"))
                .andExpect(jsonPath("$.preferredChannel").value("SMS")).andExpect(jsonPath("$.language").value("FR"))
                .andExpect(jsonPath("$.consentUpdatedByName").value("Dev Nurse"))
                .andExpect(jsonPath("$.emailAvailable").value(true)).andExpect(jsonPath("$.smsAvailable").value(true));
        mockMvc.perform(get("/api/patients/" + jean + "/contact-preferences").header("Authorization", auth))
                .andExpect(jsonPath("$.contactConsent").value("GRANTED")).andExpect(jsonPath("$.preferredChannel").value("EMAIL"))
                .andExpect(jsonPath("$.language").value("EN")).andExpect(jsonPath("$.consentUpdatedByName").value("Dev Nurse"));
        mockMvc.perform(get("/api/patients/" + sophie + "/contact-preferences").header("Authorization", auth))
                .andExpect(jsonPath("$.contactConsent").value("UNKNOWN")).andExpect(jsonPath("$.preferredChannel").value("EMAIL"))
                .andExpect(jsonPath("$.language").doesNotExist()).andExpect(jsonPath("$.consentUpdatedAt").doesNotExist());
        mockMvc.perform(get("/api/settings/notifications").header("Authorization", auth))
                .andExpect(jsonPath("$.emailEnabled").value(true)).andExpect(jsonPath("$.smsEnabled").value(true))
                .andExpect(jsonPath("$.checkInReminderEnabled").value(true)).andExpect(jsonPath("$.appointmentReminderEnabled").value(true))
                .andExpect(jsonPath("$.checkInReminderTime").value("18:00")).andExpect(jsonPath("$.missedCheckInCutoff").value("20:00"))
                .andExpect(jsonPath("$.appointmentReminderHours").value(48)).andExpect(jsonPath("$.missedCheckInEnabled").value(true));
    }

    @Test
    void sendLinkWorksOnSeedData() throws Exception {
        String auth = "Bearer " + token();
        long marie = patients.findByEmail("marie.tremblay@example.com").orElseThrow().getId();
        long followUp = followUps.findByStatus(FollowUpStatus.ACTIVE).stream().filter(f -> f.getPatient().getId().equals(marie))
                .findFirst().orElseThrow().getId();
        mockMvc.perform(post("/api/follow-ups/" + followUp + "/send-link").header("Authorization", auth))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.channel").value("SMS"))
                .andExpect(jsonPath("$.language").value("FR")).andExpect(jsonPath("$.status").value("PENDING"));
        // Sophie has not consented
        long sophie = patients.findByEmail("sophie.roy@example.com").orElseThrow().getId();
        Long sophieAppt = appointments.findAll().stream().filter(a -> a.getPatient().getId().equals(sophie)
                && a.getStatus() == com.aftercare.aftercareapi.Enums.AppointmentStatus.SCHEDULED).map(a -> a.getId()).findFirst().orElseThrow();
        mockMvc.perform(post("/api/appointments/" + sophieAppt + "/send-link").header("Authorization", auth))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("NO_CONSENT"));
    }

    @Test
    void theSeededStaffHaveOneAccessRoleEach() throws Exception {
        String auth = "Bearer " + token();
        var roles = new java.util.HashMap<String, String>();
        om.readTree(mockMvc.perform(get("/api/staff").param("includeInactive", "true").header("Authorization", auth))
                .andReturn().getResponse().getContentAsString()).forEach(n -> roles.put(n.get("displayName").asText(), n.get("accessRole").asText()));
        assertEquals("ADMIN", roles.get("Dev Admin"));
        assertEquals("RECEPTION", roles.get("Dev Reception"));
        assertEquals("NURSE", roles.get("Dev Nurse"));
        assertEquals("PHYSICIAN", roles.get("Dr Alain Bouchard"));
        assertEquals("PHYSICIAN", roles.get("Dr Nadia Lefebvre"));
        assertEquals("NURSE", roles.get("Isabelle Morin"));
        assertEquals("RECEPTION", roles.get("Marc Pelletier"));
    }

    @Test
    void seedingTwiceIsIdempotent() {
        long staff = staffRepository.count();
        long notes = noteRepository.count();
        long docs = documentRepository.count();
        long messages = messageRepository.count();
        seeder.run(null);
        seeder.run(null);
        assertEquals(staff, staffRepository.count());
        assertEquals(notes, noteRepository.count());
        assertEquals(docs, documentRepository.count());
        assertEquals(messages, messageRepository.count());
    }

    /** PRIV-A-40: the local seed switches both privacy gates on (reference "local seed"), and local is not enforced anyway. */
    @Test
    void theSeedSwitchesBothPrivacyGatesOn() throws Exception {
        assertEquals(2, jdbc.queryForObject("select count(*) from privacy_gates where enabled and decision_ref = 'local seed'", Integer.class));
        String body = mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(om.readTree(body).get("permissions").toString().contains("HEALTH_CARD_CAPTURE"));
    }
}
