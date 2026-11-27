package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** relatedAppointmentIds (family arrivals, spec 11.2): same phone, same e-mail, or same last name within 60 minutes. */
class FamilyRowsTests extends DeskTestBase {

    private static List<Long> related(JsonNode row) {
        List<Long> out = new ArrayList<>();
        row.get("relatedAppointmentIds").forEach(n -> out.add(n.asLong()));
        return out;
    }

    @Test
    void twoChildrenWithTheParentsPhoneListEachOtherAndAStrangerWithTheSameLastNameLaterDoesNot() throws Exception {
        String phone = phone();
        String family = "Zzz-Fam-" + uniqueSuffix();
        long childA = patient(family, phone, "parent-" + uniqueSuffix() + "@example.com");
        long childB = patient(family + "-b", phone, "other-" + uniqueSuffix() + "@example.com");
        long stranger = patient(family, phone(), null); // same last name key, another phone, much later
        long a = today(childA, LocalTime.of(10, 15));
        long b = today(childB, LocalTime.of(10, 15));
        long s = today(stranger, LocalTime.of(13, 0));

        JsonNode day = json(arrivals(AccessRole.RECEPTION));
        assertEquals(List.of(b), related(rowIn(day, a)));
        assertEquals(List.of(a), related(rowIn(day, b)));
        assertEquals(List.of(), related(rowIn(day, s)), "a stranger three hours later is not family");
        // the shape never carries a contact value
        assertFalse(rowIn(day, a).toString().contains(phone));
        assertFalse(rowIn(day, a).toString().contains("parent-"));
    }

    @Test
    void sameLastNameWithinAnHourAndSameEmailCaseInsensitively() throws Exception {
        String family = "Zzz-Fam-" + uniqueSuffix();
        long p1 = patient(family, phone(), null);
        long p2 = patient(family, phone(), null);
        long a = today(p1, LocalTime.of(14, 0));
        long near = today(p2, LocalTime.of(14, 45));
        long far = today(patient(family, phone(), null), LocalTime.of(15, 5));
        JsonNode day = json(arrivals(AccessRole.RECEPTION));
        assertEquals(List.of(near), related(rowIn(day, a)), "45 minutes apart is family, 65 is not");
        assertEquals(List.of(near), related(rowIn(day, far)));

        String mail = "Parent-" + uniqueSuffix() + "@Example.com";
        long e1 = today(patient("Zzz-Mail-" + uniqueSuffix(), phone(), mail), LocalTime.of(8, 0));
        long e2 = today(patient("Zzz-Mail-" + uniqueSuffix(), phone(), mail.toLowerCase()), LocalTime.of(17, 0));
        day = json(arrivals(AccessRole.RECEPTION));
        assertEquals(List.of(e2), related(rowIn(day, e1)));
        assertEquals(List.of(e1), related(rowIn(day, e2)));
    }

    @Test
    void onlyOpenNotArrivedRowsAreListedAtMostFourByTime() throws Exception {
        String phone = phone();
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            ids.add(today(patient("Zzz-Fam-" + uniqueSuffix(), phone, null), LocalTime.of(9, 10 + i)));
        }
        long head = ids.get(0);
        // one sibling is already here, one was cancelled: neither is listed
        arrive(ids.get(1));
        jdbc.update("update appointments set status = 'CANCELLED' where id = ?", ids.get(2));
        JsonNode day = json(arrivals(AccessRole.RECEPTION));
        assertEquals(ids.subList(3, 7), related(rowIn(day, head)));
        // the arrived row still lists the ones left to arrive; a cancelled row lists nothing
        assertEquals(List.of(head, ids.get(3), ids.get(4), ids.get(5)), related(rowIn(day, ids.get(1))));
        assertEquals(List.of(), related(rowIn(day, ids.get(2))));
        // the same ids come back on the single-row response of an arrival
        assertEquals(ids.subList(3, 7), related(json(arrive(head))));
    }

    @Test
    void oneFilePerPatientNeverRelatesToItself() throws Exception {
        long p = patient("Zzz-Fam-" + uniqueSuffix(), phone(), null);
        long a = today(p, LocalTime.of(9, 0));
        long b = today(p, LocalTime.of(9, 30));
        JsonNode day = json(arrivals(AccessRole.RECEPTION));
        assertEquals(List.of(), related(rowIn(day, a)));
        assertEquals(List.of(), related(rowIn(day, b)));
    }
}
