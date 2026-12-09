package example;

import com.twopiexpressions.humanizer.java.annotations.PackageAccess;

@PackageAccess(reason = "Keeps this implementation detail within its package boundary.")
final class Tautological {
    @PackageAccess(
        reason = "This declaration participates only in the package-owned implementation, "
        + "not the supported external API."
    )
    void operate() {
    }
}
