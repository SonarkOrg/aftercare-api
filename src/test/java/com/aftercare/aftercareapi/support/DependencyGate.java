package com.aftercare.aftercareapi.support;

import com.aftercare.aftercareapi.support.DependencyWaivers.Waiver;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * PRIV-A-47 CI gate. Reads the JSON that {@code osv-scanner --format json} writes and fails (exit 1) on every High or
 * Critical advisory that has no active waiver in {@code docs/security/dependency-waivers.md}. Also fails on an
 * expired waiver that still covers a finding and on a stale waiver (advisory no longer reported), so waivers cannot rot.
 * An advisory with no severity at all is treated as High: the gate never lets an unrated finding through.
 * <p>
 * CI runs it from the compiled test classes (the scanner itself is a separate step):
 * {@code java -cp target/test-classes:target/classes:$(cat cp.txt) com.aftercare.aftercareapi.support.DependencyGate osv.json docs/security/dependency-waivers.md}
 * Exit codes: 0 pass, 1 findings, 2 unreadable input or malformed waiver file.
 */
public final class DependencyGate {

    public record Report(List<String> failures, List<String> notes) {
        public boolean passed() {
            return failures.isEmpty();
        }
    }

    private record Finding(String id, Set<String> ids, String pkg, String version, String severity) {
    }

    private DependencyGate() {
    }

    public static Report evaluate(JsonNode osv, List<Waiver> waivers, LocalDate today) {
        List<String> failures = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        Set<Waiver> used = new LinkedHashSet<>();
        for (Finding f : findings(osv)) {
            if (!blocking(f.severity())) {
                notes.add("below threshold: " + f.id() + " (" + f.severity() + ") in " + f.pkg() + " " + f.version());
                continue;
            }
            Waiver match = null;
            for (Waiver w : waivers) {
                if (w.pkg().equals(f.pkg()) && f.ids().contains(w.advisory())) {
                    match = w;
                    break;
                }
            }
            if (match == null) {
                failures.add("NOT WAIVED: " + f.id() + " (" + f.severity() + ") in " + f.pkg() + " " + f.version());
            } else if (!match.activeOn(today)) {
                used.add(match);
                failures.add("waiver expired " + match.expires() + ": " + f.id() + " (" + f.severity() + ") in " + f.pkg()
                        + " " + f.version() + " (owner " + match.owner() + ")");
            } else {
                used.add(match);
                notes.add("waived until " + match.expires() + ": " + f.id() + " (" + f.severity() + ") in " + f.pkg()
                        + " " + f.version() + " (owner " + match.owner() + ")");
            }
        }
        for (Waiver w : waivers) {
            if (!used.contains(w)) {
                failures.add("stale waiver, remove it: " + w.advisory() + " in " + w.pkg() + " is no longer reported");
            }
        }
        return new Report(List.copyOf(failures), List.copyOf(notes));
    }

    /** Prints the report and returns the process exit code. */
    public static int run(Path osv, Path waiverFile, LocalDate today, PrintStream out) {
        try {
            JsonNode scan = new ObjectMapper().readTree(Files.readString(osv));
            List<Waiver> waivers = DependencyWaivers.parse(Files.readString(waiverFile));
            Report report = evaluate(scan, waivers, today);
            report.notes().forEach(n -> out.println("note: " + n));
            report.failures().forEach(f -> out.println("FAIL: " + f));
            out.println(report.passed() ? "dependency gate: pass" : "dependency gate: " + report.failures().size() + " problem(s)");
            return report.passed() ? 0 : 1;
        } catch (IOException | IllegalArgumentException e) {
            out.println("dependency gate error: " + e.getMessage());
            return 2;
        }
    }

    public static void main(String[] args) {
        if (args.length != 2) {
            System.err.println("usage: DependencyGate <osv-scanner.json> <dependency-waivers.md>");
            System.exit(2);
        }
        System.exit(run(Path.of(args[0]), Path.of(args[1]), LocalDate.now(ZoneOffset.UTC), System.out));
    }

    private static boolean blocking(String severity) {
        return severity.equals("CRITICAL") || severity.equals("HIGH") || severity.equals("UNKNOWN");
    }

    private static List<Finding> findings(JsonNode osv) {
        List<Finding> out = new ArrayList<>();
        for (JsonNode result : osv.path("results")) {
            for (JsonNode pkg : result.path("packages")) {
                String name = pkg.path("package").path("name").asText("?");
                String version = pkg.path("package").path("version").asText("?");
                for (JsonNode v : pkg.path("vulnerabilities")) {
                    String id = v.path("id").asText("?");
                    Set<String> ids = new LinkedHashSet<>();
                    ids.add(id);
                    v.path("aliases").forEach(a -> ids.add(a.asText()));
                    out.add(new Finding(id, ids, name, version, severity(pkg, v, id)));
                }
            }
        }
        return out;
    }

    /** CVSS score of the advisory's group, else the database's text severity, else UNKNOWN. */
    private static String severity(JsonNode pkg, JsonNode vuln, String id) {
        for (JsonNode g : pkg.path("groups")) {
            boolean mine = false;
            for (JsonNode gid : g.path("ids")) {
                mine |= gid.asText().equals(id);
            }
            String max = g.path("max_severity").asText("");
            if (mine && !max.isBlank()) {
                try {
                    double score = Double.parseDouble(max);
                    return score >= 9.0 ? "CRITICAL" : score >= 7.0 ? "HIGH" : score >= 4.0 ? "MEDIUM" : "LOW";
                } catch (NumberFormatException ignored) {
                    // fall through to the text severity
                }
            }
        }
        String text = vuln.path("database_specific").path("severity").asText("").toUpperCase(Locale.ROOT);
        return switch (text) {
            case "CRITICAL", "HIGH", "LOW" -> text;
            case "MODERATE", "MEDIUM" -> "MEDIUM";
            default -> "UNKNOWN";
        };
    }
}
