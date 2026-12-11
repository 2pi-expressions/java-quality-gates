# How Java Quality Gates came to be

I've built and applied quality checks for years, both personally and at work.
I've had to do it more than once because the rules that make sense on one
project don't automatically fit the next. What I kept coming back to was
helping people find a problem while they still had the context to fix it, and
giving a reviewer enough information to make a decision when a warning was
ambiguous.

There are plenty of tools that find issues. What I've put together here comes
from trying to make the decisions about those findings clear and durable as the
code changes. It's worth opening that work up because the same questions come
up for other maintainers. They matter more when more code is arriving faster,
whether a team uses AI or writes it all by hand.
[See how the gates are applied](../README.md#apply-the-shared-rules)

## What I wanted to test with AI

AI helped me rework checks and explanations I'd used before, in the time I
could give them. That made the work useful enough beyond my own builds to be
worth sharing. It also made the old question more pressing. When a patch or a
report looks finished, what can the next person examine to see whether somebody
actually dealt with the problem?

## Checking the checks

I chose to invest time in testing the gates themselves to combat slop and catch
defects in the checks people would rely on. The tests run the analyzer profile
on Java that should pass and Java that should trigger a finding. The report
verifier distinguishes a known finding from a new occurrence and rejects stale
exceptions. That means that replacing one finding with another can't silently
keep the build green just because the report total stayed the same. A reviewer
can then look at the exact finding and decide whether an exception is
warranted. I paid closest attention to those policies and to the paths that
enforce them. I reviewed part of the source line by line.
[How the rules record reviewed findings](../README.md#signal-baselines)

I wrote down how to interpret the output, how to review a proposed baseline,
and how to run the gate checks. Someone adopting them should be able to
understand what a failure means, and an agent helping with it should be able to
point to the same rule and location. The release procedure is designed to stage
the library with its sources and JavaDoc, so adopters can examine the exact
version they are putting into a build.
[Apply the gates](../README.md#apply-the-shared-rules) · [Build and release](contributors/releasing.md)

## Learning from the same reports

A report is most useful when you can follow it to the code and see why the rule
fired. I'd do that in an ordinary review too. If an agent suggests clearing a
warning, it's worth asking it to show how the change addresses what the rule
found. You can try that with one report if you're curious about agents. Teams
that already use them can rely on the same profiles and verifier to make their
decisions about findings easier to explain later. The examples here are in
Java, and I think the same review questions come up in other languages.

## A shared home for the work

I use these gates in my Java work, and I’m likely to adjust them as that work
calls for it.

I’d be grateful for feedback and contributions. The 2π Expressions profile
explains why I wanted a common home for this work.
[About 2π Expressions](https://github.com/2pi-expressions)
