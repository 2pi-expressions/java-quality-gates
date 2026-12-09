// SPDX-FileCopyrightText: 2026 The Java Quality Gates Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.quality.gates.java;

import java.util.Locale;
import net.sourceforge.pmd.lang.java.ast.ASTAnnotation;
import net.sourceforge.pmd.lang.java.ast.ASTMemberValue;
import net.sourceforge.pmd.lang.java.rule.AbstractJavaRule;

/**
 * Flags short or tautological rationales on the 2π Code Humanizer package-access annotation.
 *
 * <p>Compilation already fails on an absent reason, which has no default, and on a blank one, which the annotations'
 * processor refuses. This rule covers the next, heuristic floor for review: a reason must contain useful detail and
 * must not use known phrases that merely restate the annotation. It deliberately does not attempt to prove that prose
 * is truthful. Review remains responsible for confirming that the text names the package peers or invariant that
 * makes {@code private} too narrow and, when applicable, why {@code protected} is inappropriate.</p>
 */
public final class PackageAccessReasonRule extends AbstractJavaRule {
    /**
     * Qualified identity of the annotation governed by this rule.
     */
    private static final String ANNOTATION_NAME = (
        "com.twopiexpressions.humanizer.java.annotations.PackageAccess"
    );

    /**
     * Smallest rationale that can plausibly contain more than a visibility paraphrase.
     */
    private static final int MINIMUM_REASON_LENGTH = 40;

    /**
     * Checks one resolved annotation application.
     *
     * @param node annotation syntax
     * @param data active PMD rule context
     *
     * @return visitor state returned by the normal Java traversal
     */
    @Override
    public Object visit(final ASTAnnotation node, final Object data) {
        if (ANNOTATION_NAME.equals(node.getTypeMirror().getSymbol().getCanonicalName())) {
            final ASTMemberValue attribute = node.getAttribute("reason");
            final Object constant = attribute == null ? null : attribute.getConstValue();
            if (!(constant instanceof String reason) || invalid(reason)) {
                asCtx(data).addViolation(node);
            }
        }
        return data;
    }

    /**
     * Determines whether one constant reason fails the mechanically checkable rationale floor.
     *
     * @param reason compile-time annotation value
     *
     * @return whether the rationale is absent, too short, or a known visibility paraphrase
     */
    private static boolean invalid(final String reason) {
        final String normalized = reason.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return (
            normalized.length() < MINIMUM_REASON_LENGTH
            || normalized.contains("keeps this implementation detail within its package boundary")
            || normalized.contains("this declaration participates only in the package-owned implementation")
            || normalized.equals("package access is intentional")
            || normalized.equals("this declaration is package-private")
            || normalized.equals("this is an implementation detail")
        );
    }
}
