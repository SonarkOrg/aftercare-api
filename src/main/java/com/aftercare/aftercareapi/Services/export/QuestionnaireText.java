package com.aftercare.aftercareapi.Services.export;

import com.aftercare.aftercareapi.Questionnaires.QuestionnaireParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.Map;

/**
 * PRIV-A-11: question texts, units and choice labels of the EXACT definition version that was answered (its stored Questionnaire
 * JSON). French is the item's own text; English is the standard FHIR translation extension the stored JSON already uses
 * ({@link QuestionnaireParser#englishTranslation}). Anything missing is null, and the caller falls back to the linkId or the code.
 */
final class QuestionnaireText {

    private static final ObjectMapper OM = new ObjectMapper();
    private static final String UNIT_URL = "http://hl7.org/fhir/StructureDefinition/questionnaire-unit";
    static final QuestionnaireText NONE = new QuestionnaireText(null);

    private final JsonNode root;
    private final Map<String, JsonNode> items = new HashMap<>();

    private QuestionnaireText(JsonNode root) {
        this.root = root;
        if (root != null) {
            index(root.path("item"));
        }
    }

    static QuestionnaireText of(String definitionJson) {
        if (definitionJson == null || definitionJson.isBlank()) {
            return NONE;
        }
        try {
            return new QuestionnaireText(OM.readTree(definitionJson));
        } catch (Exception e) {
            return NONE;
        }
    }

    private void index(JsonNode list) {
        for (JsonNode item : list) {
            String id = item.path("linkId").asText(null);
            if (id != null) {
                items.putIfAbsent(id, item);
            }
            index(item.path("item"));
        }
    }

    private static String translated(JsonNode owner, String field, boolean fr) {
        String base = owner.path(field).asText(null);
        if (fr) {
            return base;
        }
        String en = QuestionnaireParser.englishTranslation(owner.get("_" + field));
        return en != null ? en : base;
    }

    String title(boolean fr) {
        return root == null ? null : translated(root, "title", fr);
    }

    /** The question text, or null. */
    String text(String linkId, boolean fr) {
        JsonNode item = items.get(linkId);
        return item == null ? null : translated(item, "text", fr);
    }

    /** The unit shown after a number (e.g. °C), or null. */
    String unit(String linkId) {
        JsonNode item = items.get(linkId);
        if (item == null) {
            return null;
        }
        for (JsonNode ext : item.path("extension")) {
            if (UNIT_URL.equals(ext.path("url").asText())) {
                String d = ext.path("valueCoding").path("display").asText(null);
                return d != null ? d : ext.path("valueCoding").path("code").asText(null);
            }
        }
        return null;
    }

    /** The label of a choice option, or null. */
    String option(String linkId, String code, boolean fr) {
        JsonNode item = items.get(linkId);
        if (item == null) {
            return null;
        }
        for (JsonNode o : item.path("answerOption")) {
            JsonNode vc = o.path("valueCoding");
            if (code.equals(vc.path("code").asText())) {
                return translated(vc, "display", fr);
            }
        }
        return null;
    }
}
