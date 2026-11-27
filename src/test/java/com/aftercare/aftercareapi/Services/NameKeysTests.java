package com.aftercare.aftercareapi.Services;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NameKeysTests {

    @Test
    void partsSplitOnSpaceHyphenAndApostrophe() {
        assertEquals(List.of("GAGNON", "TREMBLAY"), NameKeys.parts("Gagnon-Tremblay"));
        assertEquals(List.of("DE", "LA", "TOUR"), NameKeys.parts("de la Tour"));
        assertEquals(List.of("O", "BRIEN"), NameKeys.parts("O'Brien"));
        assertEquals(List.of("O", "BRIEN"), NameKeys.parts("O’Brien"));
        assertEquals(List.of(), NameKeys.parts(null));
        assertEquals(List.of(), NameKeys.parts("   "));
        assertEquals(List.of(), NameKeys.parts("--"));
    }

    @Test
    void saintAbbreviationsAreExpanded() {
        assertEquals(List.of("SAINT", "PIERRE"), NameKeys.parts("St-Pierre"));
        assertEquals(List.of("SAINT", "PIERRE"), NameKeys.parts("Saint-Pierre"));
        assertEquals(List.of("SAINTE", "MARIE"), NameKeys.parts("Ste-Marie"));
        assertEquals(NameKeys.of("St-Pierre"), NameKeys.of("Saint-Pierre"));
        assertEquals(List.of("STEPHANE"), NameKeys.parts("Stéphane"), "only a whole ST part is expanded");
    }

    @Test
    void accentsLigaturesAndPunctuationAreFolded() {
        assertEquals("JEANFRANCOIS", NameKeys.of("Jean-François"));
        assertEquals("OBRIEN", NameKeys.of("O'Brien"));
        assertEquals("SAINTPIERRE", NameKeys.of("St-Pierre"));
        assertEquals("COEUR", NameKeys.of("Cœur"));
        assertEquals("AELIE", NameKeys.of("Ælie"));
        assertEquals("EVE", NameKeys.of("Ève."));
        assertNull(NameKeys.of(null));
        assertNull(NameKeys.of(" - "));
    }

    @Test
    void tokensColumnIsLastNameThenFirstNameSpaceDelimited() {
        assertEquals(" GAGNON TREMBLAY MARIE ", NameKeys.tokensColumn("Marie", "Gagnon-Tremblay"));
        assertEquals(" TOUR ", NameKeys.tokensColumn(null, "Tour"));
        assertEquals(" MARIE ", NameKeys.tokensColumn("Marie", ""));
        assertNull(NameKeys.tokensColumn(null, null));
        assertNull(NameKeys.tokensColumn(" ", "-"));
    }

    @Test
    void queryTokensSplitOnCommaToo() {
        assertEquals(List.of("TREMBLAY", "MAR"), NameKeys.queryTokens("tremblay, mar"));
        assertEquals(List.of("DE", "LA", "TOUR"), NameKeys.queryTokens("de la tour"));
        assertEquals(List.of("SAINT", "PIERRE"), NameKeys.queryTokens("st pierre"));
        assertEquals(List.of("JEAN", "FR"), NameKeys.queryTokens("jean-fr"));
        assertEquals(List.of(), NameKeys.queryTokens(null));
        assertEquals(List.of(), NameKeys.queryTokens(" , "));
    }

    @Test
    void matchesIsAPrefixOfAnyKeyOrPart() {
        String first = NameKeys.of("Marie");
        String last = NameKeys.of("Gagnon-Tremblay");
        String tokens = NameKeys.tokensColumn("Marie", "Gagnon-Tremblay");
        assertTrue(NameKeys.matches("TREMBLAY", first, last, tokens), "a later part of the last name");
        assertTrue(NameKeys.matches("TREM", first, last, tokens));
        assertTrue(NameKeys.matches("GAGNONT", first, last, tokens), "prefix of the joined last-name key");
        assertTrue(NameKeys.matches("MAR", first, last, tokens));
        assertFalse(NameKeys.matches("REMBLAY", first, last, tokens), "a prefix, never a substring");
        assertFalse(NameKeys.matches("ZZ", first, last, tokens));
        assertFalse(NameKeys.matches("", first, last, tokens));
        assertFalse(NameKeys.matches("MAR", null, null, null));
    }

    @Test
    void theSpecExamplesFindTheirPatients() {
        // Jean-François by "jean fr" and "jeanfr"; de la Tour by "de la tour"; Saint-Pierre by "st pierre"
        String jf = NameKeys.of("Jean-François");
        String jfTokens = NameKeys.tokensColumn("Jean-François", "Zzz-Test");
        for (String q : List.of("jean fr", "jeanfr")) {
            assertTrue(NameKeys.queryTokens(q).stream().allMatch(t -> NameKeys.matches(t, jf, NameKeys.of("Zzz-Test"), jfTokens)), q);
        }
        String tourTokens = NameKeys.tokensColumn("Zzz", "de la Tour");
        assertTrue(NameKeys.queryTokens("de la tour").stream().allMatch(t -> NameKeys.matches(t, NameKeys.of("Zzz"), NameKeys.of("de la Tour"), tourTokens)));
        String spTokens = NameKeys.tokensColumn("Zzz", "Saint-Pierre");
        assertTrue(NameKeys.queryTokens("st pierre").stream().allMatch(t -> NameKeys.matches(t, NameKeys.of("Zzz"), NameKeys.of("Saint-Pierre"), spTokens)));
    }
}
