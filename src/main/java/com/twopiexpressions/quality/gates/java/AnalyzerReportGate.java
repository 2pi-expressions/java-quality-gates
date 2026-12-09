// SPDX-FileCopyrightText: 2026 The Java Quality Gates Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.quality.gates.java;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Parses PMD and SpotBugs XML reports and enforces their accepted rule standings.
 */
public final class AnalyzerReportGate {

    private AnalyzerReportGate() {
        throw new AssertionError("No instances");
    }

    /**
     * Compares current report findings with blocking rules and the exact accepted signal baseline.
     *
     * @param projectDirectory
     *     root used to make analyzer source paths stable
     *
     * @param reports
     *     PMD or SpotBugs XML report files, each of which must exist: the caller passes only the reports that its
     *     analyzer runs were expected to produce
     *
     * @param baseline
     *     signal-baseline file; a missing file represents an empty baseline
     *
     * @param blockingPmdRules
     *     PMD rules whose every finding fails
     *
     * @param blockingSpotBugsRules
     *     SpotBugs patterns whose every finding fails
     *
     * @return
     *     complete immutable comparison result
     *
     * @throws IOException
     *     when a report is missing or unreadable, or the baseline cannot be read
     */
    public static AnalyzerGateResult verify(
        final Path projectDirectory,
        final Collection<Path> reports,
        final Path baseline,
        final Set<String> blockingPmdRules,
        final Set<String> blockingSpotBugsRules
    ) throws IOException {
        return compare(
            readReports(projectDirectory, reports),
            readBaseline(baseline),
            blockingPmdRules,
            blockingSpotBugsRules,
            true
        );
    }

    /**
     * Verifies findings produced by one analyzer task without treating other tasks' baseline entries as stale.
     *
     * <p>This form lets an explicitly invoked report-producing task fail immediately for blocking findings or new
     * unassessed signals. The module aggregate must still call {@link #verify(Path, Collection, Path, Set, Set)} to
     * detect baseline entries whose findings disappeared from the complete report set.</p>
     *
     * @param projectDirectory root used to make analyzer source paths stable
     * @param reports PMD or SpotBugs XML report files produced by the current task, each of which must exist
     * @param baseline module signal-baseline file; a missing file represents an empty baseline
     * @param blockingPmdRules PMD rules whose every finding fails
     * @param blockingSpotBugsRules SpotBugs patterns whose every finding fails
     *
     * @return complete immutable result for the supplied current reports, with no stale-baseline findings
     *
     * @throws IOException when a report is missing or unreadable, or the baseline cannot be read
     */
    public static AnalyzerGateResult verifyCurrent(
        final Path projectDirectory,
        final Collection<Path> reports,
        final Path baseline,
        final Set<String> blockingPmdRules,
        final Set<String> blockingSpotBugsRules
    ) throws IOException {
        return compare(
            readReports(projectDirectory, reports),
            readBaseline(baseline),
            blockingPmdRules,
            blockingSpotBugsRules,
            false
        );
    }

    private static AnalyzerGateResult compare(
        final Reports reports,
        final List<String> baseline,
        final Set<String> blockingPmdRules,
        final Set<String> blockingSpotBugsRules,
        final boolean checkStale
    ) {
        final Map<String, Integer> remaining = countByIdentity(baseline);
        final List<AnalyzerFinding> blocking = new ArrayList<>();
        final List<AnalyzerFinding> newSignals = new ArrayList<>();
        for (final AnalyzerFinding finding : reports.findings().stream().sorted().toList()) {
            if (isBlocking(finding, blockingPmdRules, blockingSpotBugsRules)) {
                blocking.add(finding);
            } else if (
                !consume(remaining, finding.toBaselineLine())
                && !consume(remaining, finding.legacyBaselineLine())
            ) {
                newSignals.add(finding);
            }
        }
        final List<String> stale = new ArrayList<>();
        if (checkStale) {
            for (final Map.Entry<String, Integer> entry : remaining.entrySet()) {
                for (int occurrence = 0; occurrence < entry.getValue(); occurrence++) {
                    stale.add(entry.getKey());
                }
            }
            stale.sort(String::compareTo);
        }
        return new AnalyzerGateResult(blocking, newSignals, stale, reports.errors());
    }

    private static boolean consume(final Map<String, Integer> remaining, final String key) {
        final Integer count = remaining.get(key);
        if (count == null) return false;
        if (count == 1) {
            remaining.remove(key);
        } else {
            remaining.put(key, count - 1);
        }
        return true;
    }

    /**
     * Writes all current non-blocking findings as a sorted exact signal baseline.
     *
     * @param projectDirectory
     *     root used to make analyzer source paths stable
     *
     * @param reports
     *     PMD or SpotBugs XML report files
     *
     * @param destination
     *     baseline file to replace
     *
     * @param blockingPmdRules
     *     PMD rules omitted because they can never be baselined
     *
     * @param blockingSpotBugsRules
     *     SpotBugs rules omitted because they can never be baselined
     *
     * @throws IOException
     *     when a report is missing, unreadable or records analyzer errors, since a baseline written from an incomplete
     *     analysis would accept whatever the analyzer failed to see, or when the destination cannot be written
     */
    public static void writeSignalBaseline(
        final Path projectDirectory,
        final Collection<Path> reports,
        final Path destination,
        final Set<String> blockingPmdRules,
        final Set<String> blockingSpotBugsRules
    ) throws IOException {
        final Reports read = readReports(projectDirectory, reports);
        if (!read.errors().isEmpty()) {
            throw new IOException(
                "Not writing a signal baseline from an incomplete analysis; analyzer errors: " + read.errors()
            );
        }
        final List<String> lines = (
            read.findings().stream()
            .filter(finding -> !isBlocking(finding, blockingPmdRules, blockingSpotBugsRules))
            .map(AnalyzerFinding::toBaselineLine)
            .sorted()
            .toList()
        );
        Files.createDirectories(destination.getParent());
        Files.write(destination, lines, StandardCharsets.UTF_8);
    }

    /**
     * Reads every expected report, collecting findings and the errors that the analyzers recorded.
     *
     * @param projectDirectory root used to make analyzer source paths stable
     * @param reports expected report files
     *
     * @return findings and analyzer errors of all reports
     *
     * @throws IOException when a report is missing, is not a PMD or SpotBugs report, or cannot be parsed
     */
    private static Reports readReports(
        final Path projectDirectory,
        final Collection<Path> reports
    ) throws IOException {
        final List<AnalyzerFinding> findings = new ArrayList<>();
        final List<String> errors = new ArrayList<>();
        for (final Path report : reports.stream().sorted().toList()) {
            if (!Files.isRegularFile(report)) {
                throw new IOException("Expected analyzer report is missing: " + report);
            }
            try {
                final DocumentBuilderFactory factory = secureDocumentBuilderFactory();
                final Element root = factory.newDocumentBuilder().parse(report.toFile()).getDocumentElement();
                if ("pmd".equals(root.getTagName())) {
                    readPmd(projectDirectory, root, findings);
                    readPmdErrors(projectDirectory, root, errors);
                } else if ("BugCollection".equals(root.getTagName())) {
                    readSpotBugs(projectDirectory, root, findings);
                    readSpotBugsErrors(root, errors);
                } else {
                    throw new IOException("Unsupported analyzer report root " + root.getTagName() + " in " + report);
                }
            } catch (final ParserConfigurationException | SAXException failure) {
                throw new IOException("Cannot parse analyzer report " + report, failure);
            }
        }
        errors.sort(String::compareTo);
        return new Reports(List.copyOf(findings), List.copyOf(errors));
    }

    /**
     * Collects the files PMD could not process and the rules it could not configure.
     *
     * @param projectDirectory root used to make analyzer source paths stable
     * @param root PMD report element
     * @param errors receives one description per error
     */
    private static void readPmdErrors(final Path projectDirectory, final Element root, final List<String> errors) {
        final NodeList processing = root.getElementsByTagName("error");
        for (int index = 0; index < processing.getLength(); index++) {
            final Element error = (Element) processing.item(index);
            errors.add(
                "pmd|processing error|" + relativeSource(projectDirectory, error.getAttribute("filename")) + "|"
                + error.getAttribute("msg")
            );
        }
        final NodeList configuration = root.getElementsByTagName("configerror");
        for (int index = 0; index < configuration.getLength(); index++) {
            final Element error = (Element) configuration.item(index);
            errors.add("pmd|configuration error|" + error.getAttribute("rule") + "|" + error.getAttribute("msg"));
        }
    }

    /**
     * Collects the classes SpotBugs could not find and the analysis errors it recorded.
     *
     * @param root SpotBugs report element
     * @param errors receives one description per error
     */
    private static void readSpotBugsErrors(final Element root, final List<String> errors) {
        final NodeList missing = root.getElementsByTagName("MissingClass");
        for (int index = 0; index < missing.getLength(); index++) {
            errors.add("spotbugs|missing class|" + missing.item(index).getTextContent().strip());
        }
        final NodeList analysis = root.getElementsByTagName("AnalysisError");
        for (int index = 0; index < analysis.getLength(); index++) {
            errors.add(
                "spotbugs|analysis error|" + firstText((Element) analysis.item(index), "ErrorMessage", null).strip()
            );
        }
    }

    private static void readPmd(
        final Path projectDirectory,
        final Element root,
        final List<AnalyzerFinding> findings
    ) {
        final NodeList files = root.getElementsByTagName("file");
        for (int fileIndex = 0; fileIndex < files.getLength(); fileIndex++) {
            final Element file = (Element) files.item(fileIndex);
            final String source = relativeSource(projectDirectory, file.getAttribute("name"));
            final NodeList violations = file.getElementsByTagName("violation");
            for (int violationIndex = 0; violationIndex < violations.getLength(); violationIndex++) {
                final Element violation = (Element) violations.item(violationIndex);
                findings.add(new AnalyzerFinding(
                    "pmd",
                    violation.getAttribute("rule"),
                    source,
                    violation.getTextContent(),
                    subject(
                        violation, "package", "class", "method", "variable",
                        "beginline", "begincolumn", "endline", "endcolumn"
                    )
                ));
            }
        }
    }

    private static void readSpotBugs(
        final Path projectDirectory,
        final Element root,
        final List<AnalyzerFinding> findings
    ) {
        final NodeList bugs = root.getElementsByTagName("BugInstance");
        for (int bugIndex = 0; bugIndex < bugs.getLength(); bugIndex++) {
            final Element bug = (Element) bugs.item(bugIndex);
            final Element sourceLine = firstChild(bug, "SourceLine");
            final String source = (
                sourceLine == null
                ? firstText(bug, "Class", "classname")
                : relativeSource(projectDirectory, sourceLine.getAttribute("sourcepath"))
            );
            String message = firstText(bug, "LongMessage", null);
            if (message.isBlank()) {
                message = firstText(bug, "ShortMessage", null);
            }
            final String identity = subject(bug, "instanceHash", "instanceOccurrenceNum");
            final String owner = subject(firstChild(bug, "Class"), "classname");
            final String method = subject(firstChild(bug, "Method"), "classname", "name", "signature");
            final String field = subject(firstChild(bug, "Field"), "classname", "name", "signature");
            findings.add(new AnalyzerFinding(
                "spotbugs",
                bug.getAttribute("type"),
                source,
                message,
                identity + " class[" + owner + "] method[" + method + "] field[" + field + "]"
            ));
        }
    }

    private static String subject(final Element element, final String... attributes) {
        if (element == null) return "unreported";
        final List<String> values = new ArrayList<>();
        for (final String name : attributes) {
            final String value = element.getAttribute(name);
            if (!value.isBlank()) values.add(name + "=" + value);
        }
        return values.isEmpty() ? "unreported" : String.join(" ", values);
    }

    private static Element firstChild(final Element parent, final String tag) {
        final NodeList children = parent.getElementsByTagName(tag);
        return children.getLength() == 0 ? null : (Element) children.item(0);
    }

    private static String firstText(final Element parent, final String tag, final String attribute) {
        final Element child = firstChild(parent, tag);
        if (child == null) {
            return "unknown";
        }
        return attribute == null ? child.getTextContent() : child.getAttribute(attribute);
    }

    private static String relativeSource(final Path projectDirectory, final String source) {
        final Path candidate = Path.of(source);
        if (candidate.isAbsolute() && candidate.startsWith(projectDirectory)) {
            return projectDirectory.relativize(candidate).toString().replace('\\', '/');
        }
        return source.replace('\\', '/');
    }

    private static List<String> readBaseline(final Path baseline) throws IOException {
        if (!Files.isRegularFile(baseline)) {
            return List.of();
        }
        final List<String> lines = new ArrayList<>();
        for (final String line : Files.readAllLines(baseline, StandardCharsets.UTF_8)) {
            if (!line.isBlank() && !line.startsWith("#")) {
                lines.add(AnalyzerFinding.normalizeBaselineLine(line));
            }
        }
        return List.copyOf(lines);
    }

    /**
     * Counts repeated identical findings so an accepted signal cannot silently multiply.
     *
     * @param lines normalized baseline identities, including deliberate repetitions
     *
     * @return mutable count map used only during one comparison
     */
    private static Map<String, Integer> countByIdentity(final Collection<String> lines) {
        final Map<String, Integer> counts = new HashMap<>();
        lines.forEach(line -> counts.merge(line, 1, Integer::sum));
        return counts;
    }

    private static boolean isBlocking(
        final AnalyzerFinding finding,
        final Set<String> blockingPmdRules,
        final Set<String> blockingSpotBugsRules
    ) {
        return (
            "pmd".equals(finding.analyzer())
            ? blockingPmdRules.contains(finding.rule())
            : blockingSpotBugsRules.contains(finding.rule())
        );
    }

    /**
     * Findings and analyzer errors read from a set of reports.
     *
     * @param findings rule violations and bug instances
     * @param errors errors the analyzers recorded
     */
    private record Reports(List<AnalyzerFinding> findings, List<String> errors) {
    }

    private static DocumentBuilderFactory secureDocumentBuilderFactory()
    throws ParserConfigurationException {
        final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        return factory;
    }
}
