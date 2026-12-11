# 2π Java Quality Gates

[![License](https://img.shields.io/badge/license-Apache--2.0-blue)](LICENSE)
[![Build checks](https://github.com/2pi-expressions/java-quality-gates/actions/workflows/check.yml/badge.svg)](https://github.com/2pi-expressions/java-quality-gates/actions/workflows/check.yml)
[![Maven Central](https://img.shields.io/maven-central/v/com.2pi-expressions.quality.gates/twopi-java-quality-gates)](https://central.sonatype.com/artifact/com.2pi-expressions.quality.gates/twopi-java-quality-gates)

Static analysis is useful when a developer can tell which findings block a change and why. These reusable gates
let Java builds apply that distinction consistently. A build can fail on defects and require explicit review
of other findings. The reports remain available for troubleshooting.

For a Gradle build, apply the [Java quality convention](https://github.com/2pi-expressions/gradle-java-conventions#consumer-setup)
and run `./gradlew check`. It configures the analyzers, adds the verification tasks, and brings in this
library automatically. The library runs on Java 17 or newer and can also verify analyzer reports from other
build tools.

## Review findings from AI-assisted changes

An agent can use the PMD or SpotBugs report to locate a finding, explain the rule that triggered it, and
propose a correction. Reviewers can see which findings are new and which have already been assessed.
That gives an AI-assisted change the same review criteria as a handwritten one.

## Apply the shared rules

This library supplies the reusable Java analyzer profiles and the report-standing verifier. The
verifier reads PMD and SpotBugs XML without executing either analyzer. A consuming build supplies its report files,
the set of accepted blocking rules, and an exact baseline for signal findings.

Java Conventions enables the explicit `@PackageAccess` ruleset when a consumer configures the
annotations artifact. Code Humanizer for Java defines the marker in its
dependency-light `twopi-humanizer-java-annotations` artifact. Java Quality Gates owns the PMD configuration
and standing.

The quality-gate test suite runs retained compliant and violating Java sources through that exact PMD profile. It
therefore exercises the checker configuration that recognizes that marker type.

The verifier enforces three properties:

1. every blocking finding fails;
2. every signal absent from the baseline is a new unassessed signal and fails; and
3. every baseline entry absent from current reports is stale and fails until the baseline is deliberately shrunk.

In the Gradle convention, each PMD and SpotBugs task verifies its own report before it succeeds. Invoking `pmdMain` or
`spotbugsMain` directly cannot bypass blocking findings or new unassessed signals. The module-wide
`verifyAnalyzerStandings` task additionally compares the complete report set and rejects stale baseline entries.
Report generation remains tolerant only long enough to produce the complete XML consumed by those gates.

The explicit `writeAnalyzerSignalBaseline` setup task is the sole exception: it must collect the complete current
signal set before it can write a proposed baseline, while blocking findings remain omitted from that output. Running
the task is not an assessment or approval; review and authorization of the exact resulting baseline remain required.

## Signal baselines

New baseline entries include the analyzer, rule, source, message and reported subject. PMD supplies the class,
member and source range. SpotBugs supplies the class, method signature or field and bug occurrence. An approval
for one reported occurrence does not cover another. If editing a source file moves a PMD range, review the moved
finding before updating its entry.

The verifier accepts a four-field file-level format. Use occurrence-level entries for new assessments so the
approval identifies a specific finding.

## Development setup

Use Gradle with JDK 25. See the [release guide](docs/contributors/releasing.md) for the Javadoc toolchain.
Put the required checkouts in one parent directory under these names.

```text
workspace/
    java-quality-gates/
    gradle-build-identity/
```

Check out the sibling repositories listed in [build-inputs.json](build-inputs.json).
[Gradle Build Identity](https://github.com/2pi-expressions/gradle-build-identity)

Run Gradle from the java-quality-gates checkout.

The Gradle convention consumes the Maven artifact
`com.2pi-expressions.quality.gates:twopi-java-quality-gates`. The library
uses only the JDK at runtime. [License](LICENSE) · [Attribution](NOTICE)

## Behind the project

[How Java Quality Gates came to be](docs/provenance.md)

[Build and release](docs/contributors/releasing.md)
