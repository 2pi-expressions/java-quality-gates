// SPDX-FileCopyrightText: 2026 The Java Quality Gates Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.quality.gates.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import net.sourceforge.pmd.PMDConfiguration;
import net.sourceforge.pmd.PmdAnalysis;
import net.sourceforge.pmd.reporting.Report;
import org.junit.jupiter.api.Test;

/**
 * Retained accept/reject cases for the reusable explicit-package-access PMD profile.
 */
final class PackageAccessProfileTest {
    /**
     * Confirms that the sole accepted annotation makes every package-visible declaration explicit.
     */
    @Test
    void acceptsHumanePackageAccessAnnotation() {
        final Report report = analyze("compliant/Compliant.java");

        assertTrue(report.getConfigurationErrors().isEmpty());
        assertTrue(report.getProcessingErrors().isEmpty());
        assertTrue(report.getViolations().isEmpty());
    }

    /**
     * Confirms that comments and implicit visibility cannot satisfy the reusable profile.
     */
    @Test
    void rejectsUnmarkedPackageAccess() {
        final Report report = analyze("violating/Violating.java");

        assertTrue(report.getConfigurationErrors().isEmpty());
        assertTrue(report.getProcessingErrors().isEmpty());
        assertEquals(2, report.getViolations().size());
        assertTrue(report.getViolations().stream().allMatch(
            violation -> "CommentDefaultAccessModifier".equals(violation.getRule().getName())
        ));
    }

    /**
     * Confirms that visibility paraphrases do not satisfy the mandatory rationale.
     */
    @Test
    void rejectsTautologicalReasons() {
        final Report report = analyze("tautological/Tautological.java");

        assertTrue(report.getConfigurationErrors().isEmpty());
        assertTrue(report.getProcessingErrors().isEmpty());
        assertEquals(2, report.getViolations().size());
        assertTrue(report.getViolations().stream().allMatch(
            violation -> "PackageAccessReason".equals(violation.getRule().getName())
        ));
    }

    /**
     * Runs one fixture through the exact published ruleset.
     *
     * @param relativeSource fixture path below {@code src/test/resources/package-access}
     *
     * @return complete PMD report
     */
    private static Report analyze(final String relativeSource) {
        final Path projectDirectory = Path.of(
            System.getProperty("twopi.qualityGates.projectDir")
        );
        final PMDConfiguration configuration = new PMDConfiguration();
        configuration.setRuleSets(List.of(
            projectDirectory.resolve("config/pmd-package-access.xml").toString()
        ));
        configuration.setInputPathList(List.of(
            projectDirectory.resolve("src/test/resources/package-access").resolve(relativeSource)
        ));
        configuration.setIgnoreIncrementalAnalysis(true);

        try (PmdAnalysis analysis = PmdAnalysis.create(configuration)) {
            return analysis.performAnalysisAndCollectReport();
        }
    }
}
