package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** PRIV-A-17: the sex marker inside a health number (month + 50) is never turned into a gender. */
class HealthNumberNeverDerivesGenderTests extends IntegrationTest {

    @Test
    void aFemaleMarkerInTheNumberLeavesGenderNull() throws Exception {
        jdbc.update("update clinic_settings set collect_gender = true where id = 1");
        String first = "Zzz-Test-" + uniq().replaceAll("[0-9]", "q");
        long id = json(as(asRole(AccessRole.ADMIN), post("/api/patients/register?confirmNew=true").contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"" + first + "\",\"lastName\":\"Marker\",\"dateOfBirth\":\"1990-01-15\"}"))).get("id").asLong();
        String nam = uniqueNam();
        nam = nam.substring(0, 6) + "51" + nam.substring(8); // birth month 01 + 50 = female marker
        assertEquals(200, as(asRole(AccessRole.ADMIN), put("/api/patients/" + id + "/health-number")
                .contentType(MediaType.APPLICATION_JSON).content("{\"healthNumber\":\"" + nam + "\"}")).getResponse().getStatus());
        for (String url : List.of("/api/patients/" + id, "/api/patients?ids=" + id)) {
            JsonNode body = json(as(asRole(AccessRole.ADMIN), get(url)));
            if (body.has("items")) {
                // the list has no gender member at all (PRIV-A-03)
                assertFalse(body.toString().contains("\"gender\""), body.toString());
            } else {
                assertTrue(body.get("gender").isNull(), body.toString());
            }
        }
        assertNull(jdbc.queryForObject("select gender from patients where id = ?", String.class, id));
    }

    /** The only code that reads the month digits of a number is HealthNumbers (structure check, birth-date comparison). */
    @Test
    void onlyHealthNumbersReadsTheMonthDigits() throws IOException {
        Pattern read = Pattern.compile("substring\\(\\s*6\\s*,\\s*8\\s*\\)|(?<![\\w.])[+-]\\s*50(?!\\d)");
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            List<String> hits = files.filter(f -> f.toString().endsWith(".java"))
                    .filter(f -> !f.getFileName().toString().equals("HealthNumbers.java"))
                    .filter(f -> {
                        try {
                            return read.matcher(Files.readString(f)).find();
                        } catch (IOException e) {
                            throw new IllegalStateException(e);
                        }
                    }).map(Path::toString).toList();
            assertEquals(List.of(), hits);
        }
        String hn = Files.readString(Path.of("src/main/java/com/aftercare/aftercareapi/Services/HealthNumbers.java"));
        assertFalse(hn.toLowerCase().contains("setgender") || hn.toLowerCase().contains("gender("), "HealthNumbers must not produce a gender");
    }
}
