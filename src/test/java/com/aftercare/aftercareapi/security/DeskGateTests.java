package com.aftercare.aftercareapi.security;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.support.DeskTestData;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.test.web.servlet.MvcResult;

import java.io.File;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.lang.reflect.ParameterizedType;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-40 acceptance 1 to 4: the structural guarantees of the desk phases (no NAM in any desk DTO, POST-only lookups with
 * no-store, request toString redaction, the 120 lookups per hour setting). Fake data only.
 */
class DeskGateTests extends DeskTestData {

    private static final String DTO_PACKAGE = "com.aftercare.aftercareapi.Models.Dto";
    private static final List<String> DESK_PREFIXES = List.of("Desk", "Arrival", "PatientMatch", "TodayAppointment", "Card", "WalkIn",
            "QuickPatientResponse", "PatientSearchResponse", "HealthCardResponse", "DuplicateFlag");
    private static final Pattern FORBIDDEN_COMPONENT = Pattern.compile("(?i).*(healthnumber|nam$|masked|ramq).*");

    /** Every record class of the Dto package (found on the class path, not listed by hand). */
    private static List<Class<?>> dtoRecords() throws Exception {
        URL dir = DeskGateTests.class.getClassLoader().getResource(DTO_PACKAGE.replace('.', '/'));
        assertNotNull(dir);
        List<Class<?>> out = new ArrayList<>();
        try (Stream<Path> files = Files.list(Path.of(dir.toURI()))) {
            for (Path f : (Iterable<Path>) files::iterator) {
                String n = f.getFileName().toString();
                if (n.endsWith(".class") && !n.contains("$")) {
                    Class<?> c = Class.forName(DTO_PACKAGE + "." + n.substring(0, n.length() - 6));
                    if (c.isRecord()) out.add(c);
                }
            }
        }
        return out;
    }

    private static void collect(Class<?> c, Set<Class<?>> seen, List<String> bad) {
        if (!seen.add(c)) return;
        for (RecordComponent rc : c.getRecordComponents()) {
            if (FORBIDDEN_COMPONENT.matcher(rc.getName()).matches()) {
                bad.add(c.getSimpleName() + "." + rc.getName());
            }
            List<Type> types = new ArrayList<>(List.of(rc.getGenericType()));
            while (!types.isEmpty()) {
                Type t = types.remove(0);
                if (t instanceof ParameterizedType p) {
                    types.addAll(List.of(p.getActualTypeArguments()));
                } else if (t instanceof Class<?> k && k.isRecord() && k.getPackageName().equals(DTO_PACKAGE)) {
                    collect(k, seen, bad);
                } else if (t instanceof Class<?> k && k.isArray() && k.getComponentType().isRecord()) {
                    collect(k.getComponentType(), seen, bad);
                }
            }
        }
    }

    @Test
    void noDeskDtoCarriesTheNamInAnyForm() throws Exception {
        List<String> bad = new ArrayList<>();
        Set<Class<?>> seen = new HashSet<>();
        int roots = 0;
        for (Class<?> c : dtoRecords()) {
            if (DESK_PREFIXES.stream().anyMatch(p -> c.getSimpleName().startsWith(p))) {
                roots++;
                collect(c, seen, bad);
            }
        }
        assertTrue(roots >= 10, "the desk record families were found: " + roots);
        assertEquals(List.of(), bad, "no component name matches healthnumber / nam / masked / ramq");
    }

    @Test
    void lookupsArePostOnlyAndTheirAnswersAreNoStore() throws Exception {
        for (AccessRole role : AccessRole.values()) {
            for (String url : List.of("/api/patients/search", "/api/patients/search?healthNumber=ZZZZ00000000")) {
                int status = send(asRole(role), "GET", url, null).getResponse().getStatus();
                assertNotEquals(200, status, role + " GET " + url);
            }
        }
        LocalDate dob = LocalDate.of(1956, 1, 2);
        long id = newPatientWith("Zzz-Test Store", "Store" + letters(), dob.toString(), null);
        String nam = namFor(dob, false);
        List<MvcResult> answers = List.of(
                send(asRole(AccessRole.RECEPTION), "POST", "/api/patients/search", "{\"healthNumber\":\"" + nam + "\"}"),
                send(asRole(AccessRole.RECEPTION), "POST", "/api/patients/quick", "{\"firstName\":\"Zzz-Test Store\",\"lastName\":\"Quick"
                        + letters() + "\",\"dateOfBirth\":\"1957-02-03\",\"confirmNew\":true}"),
                send(asRole(AccessRole.RECEPTION), "PUT", "/api/patients/" + id + "/health-card", "{\"healthNumber\":\"" + nam + "\"}"),
                send(asRole(AccessRole.RECEPTION), "DELETE", "/api/patients/" + id + "/health-card", null));
        for (MvcResult r : answers) {
            assertTrue(r.getResponse().getStatus() < 300, raw(r));
            assertEquals("no-store", r.getResponse().getHeader("Cache-Control"), r.getRequest().getMethod() + " " + r.getRequest().getRequestURI());
        }
    }

    @Test
    void noRequestOrRevealRecordPrintsAHealthNumber() throws Exception {
        String secret = "ZZZZ99999999";
        int checked = 0;
        for (Class<?> c : dtoRecords()) {
            RecordComponent[] comps = c.getRecordComponents();
            for (RecordComponent target : comps) {
                if (target.getType() != String.class || !target.getName().toLowerCase().contains("healthnumber")) continue;
                Object[] args = new Object[comps.length];
                Class<?>[] types = new Class<?>[comps.length];
                for (int i = 0; i < comps.length; i++) {
                    types[i] = comps[i].getType();
                    args[i] = comps[i] == target ? secret : defaultOf(types[i]);
                }
                Object instance = c.getDeclaredConstructor(types).newInstance(args);
                assertFalse(instance.toString().contains(secret), c.getSimpleName() + ".toString() prints the number");
                checked++;
            }
        }
        assertTrue(checked >= 5, "request and reveal records with a health number component: " + checked);
    }

    private static Object defaultOf(Class<?> t) {
        if (t == boolean.class) return false;
        if (t == int.class) return 0;
        if (t == long.class) return 0L;
        if (t == double.class) return 0d;
        return null;
    }

    @Test
    void theCardLookupLimitIs120PerHourInTheMainYaml() throws Exception {
        File yml = new File("src/main/resources/application.yml");
        assertTrue(yml.isFile(), "run from the module root: " + yml.getAbsolutePath());
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load("main-application-yml", new FileSystemResource(yml));
        Object limit = sources.stream().map(s -> s.getProperty("aftercare.desk.card-lookups-per-hour")).filter(v -> v != null).findFirst().orElse(null);
        assertEquals("120", String.valueOf(limit));
    }
}
