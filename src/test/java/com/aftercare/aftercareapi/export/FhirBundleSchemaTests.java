package com.aftercare.aftercareapi.export;

import com.aftercare.aftercareapi.Services.export.FhirExportMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-11 acceptance 2: the Bundle validates against the official FHIR R4 (4.0.1) JSON schema vendored in
 * src/test/resources/fhir (see its README for the source and checksum). The schema is JSON-schema draft-06.
 */
public class FhirBundleSchemaTests {

    private static final ObjectMapper OM = new ObjectMapper();
    private static com.fasterxml.jackson.databind.node.ObjectNode official;

    /**
     * The WHOLE HL7 schema (3.4 MB, 150 resource types) cannot be loaded by this validator (it expands $ref trees eagerly and ran
     * out of memory at 4 GB, with or without pruning, as soon as Bundle.entry.resource may be 12 types). So the Bundle is checked in
     * two official parts: (1) the Bundle definition itself with Bundle.entry.resource relaxed to "an object with a resourceType",
     * and (2) every entry's resource against the official definition of ITS type, with the recursive {@code contained} property
     * removed from the in-memory copy (the export never emits it). Every kept definition is the unmodified HL7 text. The file on
     * disk is untouched; its draft-04 root keyword "id" is renamed to "$id" in memory (the library has no "id" in its draft-06 dialect).
     */
    @BeforeAll
    public static void load() throws Exception {
        try (InputStream in = FhirBundleSchemaTests.class.getResourceAsStream("/fhir/fhir.schema.json")) {
            official = (com.fasterxml.jackson.databind.node.ObjectNode) OM.readTree(in);
        }
    }

    /** Built fresh and NOT cached: each schema keeps a few hundred MB of validator trees, and thirteen of them ran out of memory. */
    private static JsonSchema schemaFor(String definition) {
        return java.util.Optional.of(definition).map(def -> {
            com.fasterxml.jackson.databind.node.ObjectNode root = official.deepCopy();
            root.set("$id", root.remove("id"));
            com.fasterxml.jackson.databind.node.ObjectNode defs = (com.fasterxml.jackson.databind.node.ObjectNode) root.get("definitions");
            defs.set("ResourceList", OM.createObjectNode().put("type", "object").set("required", OM.createArrayNode().add("resourceType")));
            java.util.Set<String> keep = new java.util.LinkedHashSet<>();
            java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(java.util.List.of(def));
            while (!todo.isEmpty()) {
                String d = todo.pop();
                if (keep.add(d)) {
                    refs(defs.get(d), todo);
                }
            }
            for (String k : keep) {
                if (defs.get(k).get("properties") instanceof com.fasterxml.jackson.databind.node.ObjectNode props) {
                    props.remove("contained");
                }
            }
            java.util.List<String> drop = new java.util.ArrayList<>();
            defs.fieldNames().forEachRemaining(n -> { if (!keep.contains(n)) drop.add(n); });
            drop.forEach(defs::remove);
            root.remove("oneOf");
            root.put("$ref", "#/definitions/" + def);
            return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V6).getSchema(root);
        }).orElseThrow();
    }

    /** Messages of the Bundle shell plus every entry's resource, each against its own official definition. */
    public static java.util.List<String> validate(JsonNode bundle) {
        java.util.List<String> out = new java.util.ArrayList<>();
        schemaFor("Bundle").validate(bundle).forEach(m -> out.add("Bundle: " + m.getMessage()));
        java.util.Map<String, java.util.List<JsonNode>> byType = new java.util.TreeMap<>();
        for (JsonNode e : bundle.path("entry")) {
            byType.computeIfAbsent(e.path("resource").path("resourceType").asText(), k -> new java.util.ArrayList<>()).add(e.path("resource"));
        }
        byType.forEach((type, resources) -> {
            JsonSchema schema = schemaFor(type);
            resources.forEach(r -> schema.validate(r).forEach(m -> out.add(type + ": " + m.getMessage())));
        });
        return out;
    }

    private static void refs(JsonNode n, java.util.Deque<String> out) {
        if (n == null) return;
        if (n.isObject()) {
            n.fields().forEachRemaining(f -> {
                if (f.getKey().equals("$ref") && f.getValue().asText().startsWith("#/definitions/")) {
                    out.push(f.getValue().asText().substring("#/definitions/".length()));
                } else {
                    refs(f.getValue(), out);
                }
            });
        } else if (n.isArray()) {
            n.forEach(x -> refs(x, out));
        }
    }

    @Test
    void fullBundleValidatesAgainstTheOfficialSchema() {
        // the superset (document bytes and the health number present); the optional parts add members, never new shapes
        JsonNode b = FhirExportMapper.toBundle(ExportFixtures.full(true, true));
        java.util.List<String> m = validate(b);
        assertTrue(m.isEmpty(), String.join("\n", m.subList(0, Math.min(15, m.size()))));
        assertEquals(16, b.get("entry").size());
    }

    @Test
    void theSchemaReallyRejectsABrokenBundle() throws Exception {
        JsonNode broken = OM.readTree("{\"resourceType\":\"Bundle\",\"type\":\"not-a-type\",\"entry\":[{\"resource\":{\"resourceType\":\"Patient\",\"birthDate\":\"15/01/1990\"}}]}");
        assertTrue(validate(broken).size() >= 2);
        // the official JSON schema does not enforce minimum cardinality (it only rejects wrong types, bad codes and unknown members), so
        // required R4 elements are asserted by FhirExportMapperTests.requiredElementsOfEveryResourceArePresent
        assertFalse(validate(OM.readTree("{\"resourceType\":\"Bundle\",\"type\":\"collection\",\"entry\":[{\"resource\":{\"resourceType\":\"Flag\",\"status\":\"active\",\"notAFhirMember\":1}}]}")).isEmpty(),
                "an unknown member must fail");
    }
}
