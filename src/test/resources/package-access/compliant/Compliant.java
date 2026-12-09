package example;

import com.twopiexpressions.humanizer.java.annotations.PackageAccess;

@PackageAccess(
    reason = "The fixture analyzer and profile test share this type; "
    + "outside-package subclasses must not treat the fixture as an extension contract."
)
final class Compliant {
    @PackageAccess(
        reason = "The fixture analyzer and profile test share this operation; "
        + "outside-package subclasses must not replace its expected syntax."
    )
    void operate() {
    }
}
