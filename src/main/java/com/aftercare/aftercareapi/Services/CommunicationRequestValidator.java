package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.CommunicationNature;
import com.aftercare.aftercareapi.Enums.RecipientKind;
import com.aftercare.aftercareapi.Models.Dto.CommunicationRequest;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** Validates a register entry body, reporting every bad field at once (PRIV-A-25). Pure: no I/O. */
public final class CommunicationRequestValidator {

    public static final LocalDate EARLIEST = LocalDate.of(1900, 1, 1);

    private CommunicationRequestValidator() {
    }

    public record Valid(LocalDate communicatedOn, CommunicationNature nature, String natureDetail, RecipientKind recipientKind,
                        String recipientName, String purpose, String justification, Long correctsId) {
    }

    /** @throws com.aftercare.aftercareapi.Exceptions.ApiException 400 VALIDATION_FAILED listing all bad fields */
    public static Valid validate(CommunicationRequest req, LocalDate today) {
        Fields f = new Fields();
        LocalDate date = parseDate(f, req == null ? null : req.communicatedOn(), today);
        CommunicationNature nature = parseEnum(f, "nature", req == null ? null : req.nature(), CommunicationNature.class);
        RecipientKind kind = parseEnum(f, "recipientKind", req == null ? null : req.recipientKind(), RecipientKind.class);
        String detail = f.optional("natureDetail", req == null ? null : req.natureDetail(), 255);
        if (nature == CommunicationNature.OTHER && detail == null) {
            f.error("natureDetail", "is required when nature is OTHER");
        }
        String name = f.required("recipientName", req == null ? null : req.recipientName(), 255);
        String purpose = f.body("purpose", req == null ? null : req.purpose(), 3, 500);
        String justification = f.body("justification", req == null ? null : req.justification(), 3, 500);
        if (req != null) {
            noHealthNumber(f, "recipientName", req.recipientName());
            noHealthNumber(f, "purpose", req.purpose());
            noHealthNumber(f, "justification", req.justification());
            noHealthNumber(f, "natureDetail", req.natureDetail());
        }
        f.check();
        return new Valid(date, nature, detail, kind, name, purpose, justification, req.correctsId());
    }

    private static void noHealthNumber(Fields f, String field, String raw) {
        if (HealthNumbers.containsValidHealthNumber(raw)) {
            f.error(field, "must not contain a health number");
        }
    }

    private static LocalDate parseDate(Fields f, String raw, LocalDate today) {
        if (raw == null || raw.isBlank()) {
            f.error("communicatedOn", "must not be blank");
            return null;
        }
        try {
            LocalDate d = LocalDate.parse(raw.trim());
            if (d.isAfter(today)) {
                f.error("communicatedOn", "must not be in the future");
                return null;
            }
            if (d.isBefore(EARLIEST)) {
                f.error("communicatedOn", "must not be before 1900");
                return null;
            }
            return d;
        } catch (DateTimeParseException e) {
            f.error("communicatedOn", "must be a date (yyyy-mm-dd)");
            return null;
        }
    }

    private static <E extends Enum<E>> E parseEnum(Fields f, String field, String raw, Class<E> type) {
        if (raw == null || raw.isBlank()) {
            f.error(field, "must not be blank");
            return null;
        }
        try {
            return Enum.valueOf(type, raw.trim());
        } catch (IllegalArgumentException e) {
            f.error(field, "unknown value");
            return null;
        }
    }
}
