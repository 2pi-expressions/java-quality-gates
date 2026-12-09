// SPDX-FileCopyrightText: 2026 The Java Quality Gates Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.quality.gates.java;

import java.util.Set;

/**
 * Accepted unconditional analyzer standings shared by every 2π Java consumer.
 *
 * <p>Rules enabled by the shared profiles but absent from the blocking sets are assessment signals. Rules omitted
 * by the profiles are excluded and carry their reason in those profiles.</p>
 */
public final class AnalyzerRuleStandings {

    private static final Set<String> BLOCKING_PMD_RULES = Set.of(
        "CommentDefaultAccessModifier",
        "LocalVariableCouldBeFinal"
    );

    private static final Set<String> BLOCKING_SPOTBUGS_RULES = Set.of();

    private AnalyzerRuleStandings() {
        throw new AssertionError("No instances");
    }

    /**
     * Returns PMD rules whose every finding must fail the build and cannot enter a baseline.
     *
     * @return immutable blocking PMD-rule set
     */
    public static Set<String> getBlockingPmdRules() {
        return BLOCKING_PMD_RULES;
    }

    /**
     * Returns SpotBugs patterns whose every finding must fail the build and cannot enter a baseline.
     *
     * @return immutable blocking SpotBugs-pattern set
     */
    public static Set<String> getBlockingSpotBugsRules() {
        return BLOCKING_SPOTBUGS_RULES;
    }
}
