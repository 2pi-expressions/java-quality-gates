// SPDX-FileCopyrightText: 2026 The Java Quality Gates Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.quality.gates.java;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One normalized analyzer finding with its reported subject and occurrence.
 *
 * @param analyzer analyzer family that produced the finding
 * @param rule analyzer-owned rule or bug-pattern identifier
 * @param source repository- or project-relative source identity
 * @param message analyzer explanation
 * @param subject analyzer declaration and occurrence coordinates
 */
public record AnalyzerFinding(String analyzer, String rule, String source, String message, String subject)
implements Comparable<AnalyzerFinding> {

    /**
     * PMD duplicate-literal suffix whose coordinate changes when unrelated earlier lines move.
     */
    private static final Pattern DUPLICATE_LITERAL_COORDINATE = Pattern.compile(
        "(the first occurrence is on line) \\d[\\d,]*$"
    );

    /**
     * PMD exception-flow prefix whose coordinate changes when unrelated earlier lines move.
     */
    private static final Pattern EXCEPTION_FLOW_COORDINATE = Pattern.compile(
        "(Exception thrown at line) \\d[\\d,]*"
    );

    /**
     * PMD unused-assignment suffix whose one or more coordinates are diagnostic locations, not finding identity.
     */
    private static final Pattern UNUSED_ASSIGNMENT_COORDINATES = Pattern.compile(
        "(overwritten on lines?) \\d[\\d,]*(?: and \\d[\\d,]*)*"
    );

    /**
     * Stable replacement retained in a message where PMD originally embedded source coordinates.
     */
    private static final String SOURCE_COORDINATE = " <source-coordinate>";

    /**
     * Verifies and normalizes the complete finding identity.
     */
    public AnalyzerFinding {
        analyzer = requireField(analyzer, "analyzer");
        rule = requireField(rule, "rule");
        source = requireField(source, "source").replace('\\', '/');
        message = normalizeMessage(analyzer, rule, requireField(message, "message").replaceAll("\\s+", " ").trim());
        subject = requireField(subject, "subject");
    }

    /**
     * Returns the stable line representation used by signal baselines.
     *
     * @return escaped five-field finding identity
     */
    public String toBaselineLine() {
        return legacyBaselineLine() + "|" + escape(subject);
    }

    /**
     * Identifies the legacy file-level signal until its baseline is migrated.
     *
     * @return escaped four-field finding identity
     */
    String legacyBaselineLine() {
        return String.join("|", escape(analyzer), escape(rule), escape(source), escape(message));
    }

    /**
     * Normalizes a current or legacy baseline identity through the same rules used for current findings.
     *
     * @param line escaped four- or five-field baseline identity
     *
     * @return baseline identity with analyzer-owned incidental coordinates removed
     */
    static String normalizeBaselineLine(final String line) {
        final String required = requireField(line, "baseline line");
        final String[] fields = required.split("\\|", -1);
        if (fields.length != 4 && fields.length != 5) {
            throw new IllegalArgumentException("baseline line must contain four or five fields");
        }
        if (fields.length == 5) requireField(fields[4], "baseline subject");
        fields[3] = normalizeMessage(fields[0], fields[1], fields[3]);
        return String.join("|", fields);
    }

    /**
     * Orders findings by their complete normalized identity.
     *
     * @param other finding to compare with this finding
     *
     * @return negative, zero, or positive according to baseline-line ordering
     */
    @Override
    public int compareTo(final AnalyzerFinding other) {
        return toBaselineLine().compareTo(other.toBaselineLine());
    }

    private static String requireField(final String value, final String name) {
        final String required = Objects.requireNonNull(value, name).trim();
        if (required.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return required;
    }

    /**
     * Removes only analyzer-owned source coordinates known to occur inside otherwise semantic PMD messages.
     *
     * <p>Rule-specific normalization avoids changing a quoted literal that happens to contain text such as
     * {@code "line 42"}. Finding multiplicity still distinguishes multiple equal normalized occurrences.</p>
     *
     * @param analyzer analyzer family
     * @param rule analyzer rule
     * @param message normalized message text
     *
     * @return stable semantic message identity
     */
    private static String normalizeMessage(
        final String analyzer,
        final String rule,
        final String message
    ) {
        if (!"pmd".equals(analyzer)) return message;
        return switch (rule) {
            case "AvoidDuplicateLiterals" -> DUPLICATE_LITERAL_COORDINATE.matcher(message).replaceFirst(
                "$1" + SOURCE_COORDINATE
            );
            case "ExceptionAsFlowControl" -> EXCEPTION_FLOW_COORDINATE.matcher(message).replaceFirst(
                "$1" + SOURCE_COORDINATE
            );
            case "UnusedAssignment" -> UNUSED_ASSIGNMENT_COORDINATES.matcher(message).replaceFirst(
                "$1" + SOURCE_COORDINATE
            );
            default -> message;
        };
    }

    private static String escape(final String value) {
        return value.replace("%", "%25").replace("|", "%7C").replace("\n", "%0A");
    }
}
