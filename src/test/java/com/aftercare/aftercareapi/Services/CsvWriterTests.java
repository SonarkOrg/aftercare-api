package com.aftercare.aftercareapi.Services;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CsvWriterTests {

    private static String text(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }

    @Test
    void startsWithABomAndUsesTheSeparatorAndCrlf() {
        byte[] out = CsvWriter.write(List.of("a", "b"), List.of(List.of("1", "2")), ';');
        assertEquals((byte) 0xEF, out[0]);
        assertEquals((byte) 0xBB, out[1]);
        assertEquals((byte) 0xBF, out[2]);
        assertEquals("﻿a;b\r\n1;2\r\n", text(out));
        assertEquals("﻿a,b\r\n1,2\r\n", text(CsvWriter.write(List.of("a", "b"), List.of(List.of("1", "2")), ',')));
    }

    @Test
    void quotesSeparatorsQuotesAndNewlines() {
        String out = text(CsvWriter.write(List.of("x"), List.of(List.of("a;b"), List.of("say \"hi\""), List.of("l1\nl2"), List.of("a,b")), ';'));
        assertEquals("﻿x\r\n\"a;b\"\r\n\"say \"\"hi\"\"\"\r\n\"l1\nl2\"\r\na,b\r\n", out);
    }

    @Test
    void neutralisesSpreadsheetFormulas() {
        String out = text(CsvWriter.write(List.of("x"), List.of(List.of("=1+1"), List.of("+A1"), List.of("-2"), List.of("@SUM(A1)"), List.of("\tcmd"), List.of("2026-10-01")), ';'));
        assertEquals("﻿x\r\n'=1+1\r\n'+A1\r\n'-2\r\n'@SUM(A1)\r\n'\tcmd\r\n2026-10-01\r\n", out);
    }

    @Test
    void nullsAreEmptyAndAFormulaWithASeparatorIsQuotedAfterTheGuard() {
        assertEquals("﻿x;y\r\n;\"'=a;b\"\r\n", text(CsvWriter.write(List.of("x", "y"), List.of(java.util.Arrays.asList(null, "=a;b")), ';')));
    }
}
