# Third-Party Material

No published artifact of Katalog contains third-party code. Katalog is ported from the `kide-common-filesystem` module
of kide, which reached it through `knot-filesystem` of [Knot](https://github.com/davils-com/knot), Copyright Davils, and
builds on [Knot](https://github.com/davils-com/knot), [Kore](https://github.com/davils-com/kore),
[konfetti](https://github.com/davils-com/konfetti), [kollect](https://github.com/davils-com/kollect) and
[kontinuity](https://github.com/davils-com/kontinuity), Copyright 2026 Davils, under the same Apache License 2.0, and
on [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) and [kotlinx-io](https://github.com/Kotlin/kotlinx-io),
Copyright JetBrains s.r.o., under the Apache License 2.0.

The build and the tests depend on libraries under their own licenses; `gradle/verification-metadata.xml` records
each of them, and the Trivy license scan of `./gradlew check` checks them.
