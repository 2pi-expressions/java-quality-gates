// SPDX-FileCopyrightText: 2026 The Java Quality Gates Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.quality.gates.java;

import java.util.List;

/**
 * Immutable comparison between current analyzer findings and their accepted standings.
 *
 * @param blockingFindings
 *     findings whose rules are unconditionally blocking
 *
 * @param newSignals
 *     signal findings absent from the signal baseline or assessment register
 *
 * @param staleSignals
 *     baseline entries no longer produced and therefore requiring deliberate baseline shrinkage
 *
 * @param analyzerErrors
 *     errors that an analyzer recorded in its report, such as a file it could not process, a rule it could not
 *     configure or a class it could not analyze; the analysis is incomplete while any remain
 */
public record AnalyzerGateResult(
    List<AnalyzerFinding> blockingFindings,
    List<AnalyzerFinding> newSignals,
    List<String> staleSignals,
    List<String> analyzerErrors
) {

    /**
     * Defensively owns each result collection.
     */
    public AnalyzerGateResult {
        blockingFindings = List.copyOf(blockingFindings);
        newSignals = List.copyOf(newSignals);
        staleSignals = List.copyOf(staleSignals);
        analyzerErrors = List.copyOf(analyzerErrors);
    }

    /**
     * Reports whether no standing requires the consuming build to fail.
     *
     * @return
     *     {@code true} only when the analysis completed without errors and the blocking, new-signal and stale-baseline
     *     collections are empty
     */
    public boolean isPassing() {
        return (
            analyzerErrors.isEmpty() && blockingFindings.isEmpty() && newSignals.isEmpty() && staleSignals.isEmpty()
        );
    }

    /**
     * Produces a bounded diagnostic suitable for a Gradle failure.
     *
     * @param maximumEntries maximum entries shown from each failing category
     *
     * @return explanatory failure text
     */
    public String describeFailure(final int maximumEntries) {
        final StringBuilder description = new StringBuilder("Analyzer standing gate failed.");
        append(description, "analyzer errors (the analysis is incomplete)", analyzerErrors, maximumEntries);
        append(
            description,
            "blocking findings",

            blockingFindings.stream()
            .map(AnalyzerFinding::toBaselineLine).toList(),

            maximumEntries
        );
        append(
            description,
            "new unassessed signals",

            newSignals.stream()
            .map(AnalyzerFinding::toBaselineLine).toList(),

            maximumEntries
        );
        append(description, "stale signal baseline entries", staleSignals, maximumEntries);
        return description.toString();
    }

    private static void append(
        final StringBuilder target,
        final String heading,
        final List<String> entries,
        final int maximumEntries
    ) {
        if (entries.isEmpty()) {
            return;
        }
        target.append(System.lineSeparator()).append(heading).append(": ").append(entries.size());
        entries.stream().limit(maximumEntries).forEach(
            entry ->
            target.append(System.lineSeparator()).append("  ").append(entry)
        );
        if (entries.size() > maximumEntries) {
            target.append(System.lineSeparator()).append("  ... ")
            .append(entries.size() - maximumEntries).append(" more");
        }
    }
}
