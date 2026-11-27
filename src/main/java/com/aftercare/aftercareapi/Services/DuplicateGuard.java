package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.PatientMatchDTO;
import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The "possible duplicate" rule of patient creation (spec 11.3) and the number-in-use rule. Runs before any write and
 * only on the facts that were sent. Candidates are desk shapes (no number, no mask).
 */
@Component
public class DuplicateGuard {

    public static final String POSSIBLE_DUPLICATE = "POSSIBLE_DUPLICATE";
    public static final String HEALTH_NUMBER_IN_USE = "HEALTH_NUMBER_IN_USE";
    private static final Pageable FEW = PageRequest.of(0, PatientSearchService.MAX_CANDIDATES);

    private final PatientRepository patients;
    private final PatientSearchService search;
    private final PhiCrypto crypto;
    private final Clock clock;

    public DuplicateGuard(PatientRepository patients, PatientSearchService search, PhiCrypto crypto, Clock clock) {
        this.patients = patients;
        this.search = search;
        this.crypto = crypto;
        this.clock = clock;
    }

    /**
     * Files that may be the same person, at most 5, by id: (a) same birth date and the same last OR first name key; (b)
     * day and month swapped (both at most 12 and different) and the same last and first name keys; (c) the same reversed
     * phone and (the same first name key or the same birth date). {@code matchedBy}: NAME (both name keys equal, or the
     * swapped date), DOB (one name key and the birth date) or PHONE.
     */
    @Transactional(readOnly = true)
    public List<PatientMatchDTO> possibleDuplicates(String firstName, String lastName, LocalDate dob, String phone) {
        String first = NameKeys.of(firstName);
        String last = NameKeys.of(lastName);
        String phoneRev = PhoneKeys.rev(phone);
        Map<Long, String> hits = new LinkedHashMap<>();
        Map<Long, Patient> byId = new LinkedHashMap<>();
        if (dob != null) {
            for (Patient p : patients.findSameBirthDateAndAName(dob, last == null ? "" : last, first == null ? "" : first, FEW)) {
                boolean both = first != null && first.equals(p.getFirstNameKey()) && last != null && last.equals(p.getLastNameKey());
                add(hits, byId, p, both ? "NAME" : "DOB");
            }
            if (first != null && last != null && dob.getDayOfMonth() <= 12 && dob.getMonthValue() <= 12
                    && dob.getDayOfMonth() != dob.getMonthValue()) {
                LocalDate swapped = LocalDate.of(dob.getYear(), dob.getDayOfMonth(), dob.getMonthValue());
                for (Patient p : patients.findSameBirthDateAndNames(swapped, last, first, FEW)) {
                    add(hits, byId, p, "NAME");
                }
            }
        }
        if (phoneRev != null) {
            if (first != null) {
                for (Patient p : patients.findByPhoneRevAndFirstNameKeyOrderByIdAsc(phoneRev, first, FEW)) {
                    add(hits, byId, p, "PHONE");
                }
            }
            if (dob != null) {
                for (Patient p : patients.findByPhoneRevAndDateOfBirthOrderByIdAsc(phoneRev, dob, FEW)) {
                    add(hits, byId, p, "PHONE");
                }
            }
        }
        List<Patient> ordered = byId.values().stream().sorted(java.util.Comparator.comparing(Patient::getId))
                .limit(PatientSearchService.MAX_CANDIDATES).toList();
        return search.build(ordered, p -> hits.get(p.getId()), LocalDate.now(clock));
    }

    /** 409 POSSIBLE_DUPLICATE with {@code details.candidates} when any file may be the same person. */
    public List<PatientMatchDTO> failOnPossibleDuplicate(String firstName, String lastName, LocalDate dob, String phone) {
        List<PatientMatchDTO> found = possibleDuplicates(firstName, lastName, dob, phone);
        if (!found.isEmpty()) {
            throw conflict(POSSIBLE_DUPLICATE, "A file with the same details may already exist", found);
        }
        return found;
    }

    /** The files (other than {@code exceptId}) holding the number with this blind index, at most 5, by id. */
    @Transactional(readOnly = true)
    public List<Patient> holders(String normalizedNam, Long exceptId) {
        return patients.findByHealthNumberHashOrderByIdAsc(crypto.blindIndex(normalizedNam), PageRequest.of(0, 9)).stream()
                .filter(p -> !p.getId().equals(exceptId)).limit(PatientSearchService.MAX_CANDIDATES).toList();
    }

    /** 409 HEALTH_NUMBER_IN_USE carrying the holders as candidates (matchedBy HEALTH_NUMBER). */
    public ApiException inUse(List<Patient> holders) {
        return conflict(HEALTH_NUMBER_IN_USE, "This health number is already on another file",
                search.build(holders, p -> "HEALTH_NUMBER", LocalDate.now(clock)));
    }

    private static ApiException conflict(String code, String message, List<PatientMatchDTO> candidates) {
        return ApiException.conflict(code, message, Map.of("candidates", candidates));
    }

    private static void add(Map<Long, String> hits, Map<Long, Patient> byId, Patient p, String by) {
        hits.putIfAbsent(p.getId(), by);
        byId.putIfAbsent(p.getId(), p);
    }
}
