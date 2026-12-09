// SPDX-FileCopyrightText: 2026 The Java Quality Gates Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.quality.gates.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Exercises accepted, new-signal, stale-baseline, and blocking report outcomes.
 */
final class AnalyzerReportGateTest {

    @TempDir
    private Path temporaryDirectory;

    /**
     * Accepts a current signal only when its exact normalized identity is baselined.
     *
     * @throws Exception when fixture files cannot be written or read
     */
    @Test
    void acceptsExactSignalBaseline() throws Exception {
        final Path report = writePmd("SignalRule", "Review this method");
        final Path baseline = temporaryDirectory.resolve("baseline.txt");
        AnalyzerReportGate.writeSignalBaseline(
            temporaryDirectory,
            List.of(report),
            baseline,
            Set.of("BlockingRule"),
            Set.of()
        );

        final AnalyzerGateResult result = AnalyzerReportGate.verify(
            temporaryDirectory,
            List.of(report),
            baseline,
            Set.of("BlockingRule"),
            Set.of()
        );

        assertTrue(result.isPassing(), () -> result.describeFailure(10));
    }

    /**
     * Treats analyzer-owned source coordinates as evidence locations rather than semantic signal identity.
     *
     * @throws Exception when fixture files cannot be written or read
     */
    @Test
    void acceptsAssessedSignalAfterOnlyEmbeddedLineCoordinateMoves() throws Exception {
        final Path accepted = writePmd(
            "AvoidDuplicateLiterals",
            "The String literal \"value\" appears 4 times in this file; the first occurrence is on line 10"
        );
        final Path baseline = temporaryDirectory.resolve("baseline.txt");
        AnalyzerReportGate.writeSignalBaseline(
            temporaryDirectory,
            List.of(accepted),
            baseline,
            Set.of(),
            Set.of()
        );
        final Path moved = writePmd(
            "AvoidDuplicateLiterals",
            "The String literal \"value\" appears 4 times in this file; the first occurrence is on line 2,000"
        );

        final AnalyzerGateResult result = AnalyzerReportGate.verify(
            temporaryDirectory,
            List.of(moved),
            baseline,
            Set.of(),
            Set.of()
        );

        assertTrue(result.isPassing(), () -> result.describeFailure(10));
    }

    /**
     * Rejects an additional occurrence whose normalized rule, source, and message match an accepted signal.
     *
     * @throws Exception when fixture files cannot be written or read
     */
    @Test
    void rejectsGrowthOfRepeatedIdenticalSignal() throws Exception {
        final Path accepted = writePmd("SignalRule", "Review this method");
        final Path baseline = temporaryDirectory.resolve("baseline.txt");
        AnalyzerReportGate.writeSignalBaseline(
            temporaryDirectory,
            List.of(accepted),
            baseline,
            Set.of(),
            Set.of()
        );
        final Path repeated = writePmdWithRepeatedViolation(
            "SignalRule",
            "Review this method",
            "repeated.xml"
        );

        final AnalyzerGateResult result = AnalyzerReportGate.verify(
            temporaryDirectory,
            List.of(repeated),
            baseline,
            Set.of(),
            Set.of()
        );

        assertFalse(result.isPassing());
        assertEquals(1, result.newSignals().size());
    }

    /**
     * Rejects both an unconditional blocking finding and a new signal.
     *
     * @throws Exception when fixture files cannot be written or read
     */
    @Test
    void rejectsBlockingAndNewSignalFindings() throws Exception {
        final Path first = writePmd("BlockingRule", "Must be fixed");
        final Path second = writePmd("SignalRule", "Must be assessed", "signal.xml");

        final AnalyzerGateResult result = AnalyzerReportGate.verify(
            temporaryDirectory,
            List.of(first, second),
            temporaryDirectory.resolve("missing.txt"),
            Set.of("BlockingRule"),
            Set.of()
        );

        assertFalse(result.isPassing());
        assertEquals(1, result.blockingFindings().size());
        assertEquals(1, result.newSignals().size());
    }

    /**
     * Rejects a baseline entry after its finding disappears so migration debt cannot silently remain.
     *
     * @throws Exception when fixture files cannot be written or read
     */
    @Test
    void rejectsStaleSignalBaseline() throws Exception {
        final Path report = writePmd("SignalRule", "Review this method");
        final Path baseline = temporaryDirectory.resolve("baseline.txt");
        AnalyzerReportGate.writeSignalBaseline(
            temporaryDirectory,
            List.of(report),
            baseline,
            Set.of(),
            Set.of()
        );
        final Path clean = writeCleanPmd("clean.xml");

        final AnalyzerGateResult result = AnalyzerReportGate.verify(
            temporaryDirectory,
            List.of(clean),
            baseline,
            Set.of(),
            Set.of()
        );

        assertFalse(result.isPassing());
        assertEquals(
            List.of("pmd|SignalRule|src/main/java/example/Subject.java|Review this method|unreported"),
            result.staleSignals()
        );
    }

    /**
     * Refuses a report that the analyzer was expected to produce but did not, instead of treating it as clean.
     *
     * @throws Exception when fixture files cannot be written or read
     */
    @Test
    void rejectsMissingExpectedReport() throws Exception {
        final Path absent = temporaryDirectory.resolve("absent.xml");
        final Path baseline = temporaryDirectory.resolve("baseline.txt");

        final IOException verify = assertThrows(
            IOException.class,
            () -> AnalyzerReportGate.verify(temporaryDirectory, List.of(absent), baseline, Set.of(), Set.of())
        );
        final IOException current = assertThrows(
            IOException.class,
            () -> AnalyzerReportGate.verifyCurrent(temporaryDirectory, List.of(absent), baseline, Set.of(), Set.of())
        );

        assertTrue(verify.getMessage().contains("absent.xml"), verify::getMessage);
        assertTrue(current.getMessage().contains("absent.xml"), current::getMessage);
        assertFalse(Files.exists(baseline), "nothing is written");
    }

    /**
     * Fails each kind of error an analyzer records in its report, even when the report has no findings, and refuses
     * to write a baseline from such a report.
     *
     * @throws Exception when fixture files cannot be written or read
     */
    @Test
    void rejectsAnalyzerErrorsRecordedInReports() throws Exception {
        final Path pmd = temporaryDirectory.resolve("pmd-errors.xml");
        Files.writeString(pmd, """
            <?xml version="1.0" encoding="UTF-8"?>
            <pmd version="7.0.0">
              <error filename="src/main/java/example/Broken.java" msg="ParseException: unexpected token">detail</error>
              <configerror rule="SomeRule" msg="Cannot set property"/>
            </pmd>
            """);
        final Path spotbugs = temporaryDirectory.resolve("spotbugs-errors.xml");
        Files.writeString(spotbugs, """
            <?xml version="1.0" encoding="UTF-8"?>
            <BugCollection>
              <Errors errors="1" missingClasses="1">
                <AnalysisError><ErrorMessage>Exception analyzing example.Subject</ErrorMessage></AnalysisError>
                <MissingClass>example.Absent</MissingClass>
              </Errors>
            </BugCollection>
            """);
        final Path baseline = temporaryDirectory.resolve("baseline.txt");

        final AnalyzerGateResult result = AnalyzerReportGate.verify(
            temporaryDirectory,
            List.of(pmd, spotbugs),
            baseline,
            Set.of(),
            Set.of()
        );
        final AnalyzerGateResult current = AnalyzerReportGate.verifyCurrent(
            temporaryDirectory,
            List.of(pmd),
            baseline,
            Set.of(),
            Set.of()
        );

        assertFalse(result.isPassing());
        assertEquals(
            List.of(
                "pmd|configuration error|SomeRule|Cannot set property",
                "pmd|processing error|src/main/java/example/Broken.java|ParseException: unexpected token",
                "spotbugs|analysis error|Exception analyzing example.Subject",
                "spotbugs|missing class|example.Absent"
            ),
            result.analyzerErrors()
        );
        assertTrue(result.blockingFindings().isEmpty() && result.newSignals().isEmpty(), "the errors are not findings");
        assertTrue(result.describeFailure(10).contains("analyzer errors"), () -> result.describeFailure(10));
        assertFalse(current.isPassing(), "a single task's verification fails on its own report's errors");
        assertThrows(
            IOException.class,
            () -> AnalyzerReportGate.writeSignalBaseline(temporaryDirectory, List.of(pmd), baseline, Set.of(), Set.of())
        );
        assertFalse(Files.exists(baseline), "no baseline is written from an incomplete analysis");
    }

    /**
     * Passes a clean report with no findings and no errors, the outcome a missing report used to imitate.
     *
     * @throws Exception when fixture files cannot be written or read
     */
    @Test
    void passesCleanReports() throws Exception {
        final Path pmd = writeCleanPmd("clean.xml");
        final Path spotbugs = temporaryDirectory.resolve("spotbugs-clean.xml");
        Files.writeString(spotbugs, """
            <?xml version="1.0" encoding="UTF-8"?>
            <BugCollection>
              <Errors errors="0" missingClasses="0"/>
            </BugCollection>
            """);

        final AnalyzerGateResult result = AnalyzerReportGate.verify(
            temporaryDirectory,
            List.of(pmd, spotbugs),
            temporaryDirectory.resolve("baseline.txt"),
            Set.of(),
            Set.of()
        );

        assertTrue(result.isPassing(), () -> result.describeFailure(10));
    }

    /**
     * Lets a single report task ignore unrelated baseline entries while still rejecting its new findings.
     *
     * @throws Exception when fixture files cannot be written or read
     */
    @Test
    void verifiesOneCurrentReportWithoutClaimingAggregateStaleness() throws Exception {
        final Path first = writePmd("FirstSignal", "Already assessed");
        final Path second = writePmd("SecondSignal", "Produced elsewhere", "second.xml");
        final Path baseline = temporaryDirectory.resolve("baseline.txt");
        AnalyzerReportGate.writeSignalBaseline(
            temporaryDirectory,
            List.of(first, second),
            baseline,
            Set.of(),
            Set.of()
        );

        final AnalyzerGateResult result = AnalyzerReportGate.verifyCurrent(
            temporaryDirectory,
            List.of(first),
            baseline,
            Set.of(),
            Set.of()
        );

        assertTrue(result.isPassing(), () -> result.describeFailure(10));
        assertTrue(result.staleSignals().isEmpty());
    }

    /**
     * Reads SpotBugs reports and rejects an unassessed pattern just as it rejects an unassessed PMD rule.
     *
     * @throws Exception when fixture files cannot be written or read
     */
    @Test
    void rejectsNewSpotBugsSignal() throws Exception {
        final Path report = temporaryDirectory.resolve("spotbugs.xml");
        Files.writeString(report, """
            <?xml version="1.0" encoding="UTF-8"?>
            <BugCollection>
              <BugInstance type="EXAMPLE_PATTERN">
                <LongMessage>Review the observed behavior</LongMessage>
                <SourceLine sourcepath="example/Subject.java"/>
              </BugInstance>
            </BugCollection>
            """);

        final AnalyzerGateResult result = AnalyzerReportGate.verifyCurrent(
            temporaryDirectory,
            List.of(report),
            temporaryDirectory.resolve("missing.txt"),
            Set.of(),
            Set.of()
        );

        assertFalse(result.isPassing());
        assertEquals(1, result.newSignals().size());
        assertEquals("spotbugs", result.newSignals().get(0).analyzer());
        assertEquals("EXAMPLE_PATTERN", result.newSignals().get(0).rule());
    }

    /**
     * Prevents blocking findings from entering a generated signal baseline.
     *
     * @throws Exception when fixture files cannot be written or read
     */
    @Test
    void omitsBlockingFindingsFromGeneratedBaseline() throws Exception {
        final Path blocking = writePmd("BlockingRule", "Must be fixed");
        final Path signal = writePmd("SignalRule", "Must be assessed", "signal.xml");
        final Path baseline = temporaryDirectory.resolve("baseline.txt");

        AnalyzerReportGate.writeSignalBaseline(
            temporaryDirectory,
            List.of(blocking, signal),
            baseline,
            Set.of("BlockingRule"),
            Set.of()
        );

        final List<String> lines = Files.readAllLines(baseline);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).contains("|SignalRule|"));
    }

    @Test
    void pmdApprovalCannotMoveToAnotherMethod() throws IOException {
        final Path baseline = temporaryDirectory.resolve("baseline.txt");
        final String acceptance = (
            "pmd|SignalRule|src/main/java/example/Subject.java|Review this method|class=Subject method=original"
            + " beginline=12 begincolumn=4 endline=12 endcolumn=8"
        );
        Files.writeString(baseline, acceptance + "\n");

        final Path report = temporaryDirectory.resolve("pmd.xml");
        final String xml = """
            <pmd>
              <file name="src/main/java/example/Subject.java">
                <violation rule="SignalRule" class="Subject" method="%s"
                           beginline="12" begincolumn="4" endline="12" endcolumn="8">Review this method</violation>
              </file>
            </pmd>
            """;
        Files.writeString(report, xml.formatted("original"));
        assertTrue(verifyReport(report, baseline).isPassing(), "the exact reported occurrence is accepted");

        Files.writeString(report, xml.formatted("replacement"));
        final AnalyzerGateResult result = verifyReport(report, baseline);
        assertEquals(List.of(acceptance), result.staleSignals(), "the old occurrence no longer appears");
        assertEquals(1, result.newSignals().size(), "the replacement needs a separate assessment");
        assertTrue(result.newSignals().get(0).subject().contains("method=replacement"));
    }

    @Test
    void spotBugsApprovalCannotMoveToAnotherOverload() throws IOException {
        final Path baseline = temporaryDirectory.resolve("baseline.txt");
        Files.writeString(
            baseline,

            "spotbugs|EXAMPLE_PATTERN|example/Subject.java|Check this method|instanceHash=hash instanceOccurrenceNum=0"
            + " class[classname=example.Subject] method[classname=example.Subject name=compute signature=(I)V]"
            + " field[unreported]\n"
        );
        final Path report = temporaryDirectory.resolve("spotbugs.xml");
        final String xml = """
            <BugCollection>
              <BugInstance type="EXAMPLE_PATTERN" instanceHash="hash" instanceOccurrenceNum="0">
                <LongMessage>Check this method</LongMessage>
                <Class classname="example.Subject"/>
                <Method classname="example.Subject" name="compute" signature="%s"/>
                <SourceLine sourcepath="example/Subject.java"/>
              </BugInstance>
            </BugCollection>
            """;
        Files.writeString(report, xml.formatted("(I)V"));
        assertTrue(verifyReport(report, baseline).isPassing(), "the original overload is accepted");

        Files.writeString(report, xml.formatted("(J)V"));
        final AnalyzerGateResult result = verifyReport(report, baseline);
        assertEquals(1, result.staleSignals().size(), "the original overload no longer produces the finding");
        assertEquals(1, result.newSignals().size(), "the new overload needs its own assessment");
        assertTrue(result.newSignals().get(0).subject().contains("signature=(J)V"));
    }

    private AnalyzerGateResult verifyReport(final Path report, final Path baseline) throws IOException {
        return AnalyzerReportGate.verify(temporaryDirectory, List.of(report), baseline, Set.of(), Set.of());
    }

    private Path writePmd(final String rule, final String message) throws Exception {
        return writePmd(rule, message, "pmd.xml");
    }

    private Path writeCleanPmd(final String name) throws Exception {
        final Path report = temporaryDirectory.resolve(name);
        Files.writeString(
            report,
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <pmd version="7.0.0">
              <file name="src/main/java/example/Subject.java"/>
            </pmd>
            """
        );
        return report;
    }

    private Path writePmd(final String rule, final String message, final String name) throws Exception {
        final Path report = temporaryDirectory.resolve(name);
        Files.writeString(
            report,
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <pmd version="7.0.0">
              <file name="src/main/java/example/Subject.java">
                <violation rule="%s">%s</violation>
              </file>
            </pmd>
            """.formatted(rule, message)
        );
        return report;
    }

    private Path writePmdWithRepeatedViolation(
        final String rule,
        final String message,
        final String name
    ) throws Exception {
        final Path report = temporaryDirectory.resolve(name);
        Files.writeString(
            report,
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <pmd version="7.0.0">
              <file name="src/main/java/example/Subject.java">
                <violation rule="%s">%s</violation>
                <violation rule="%s">%s</violation>
              </file>
            </pmd>
            """.formatted(rule, message, rule, message)
        );
        return report;
    }
}
