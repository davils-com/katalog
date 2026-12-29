# AGENTS.md

Binding rules for every agent and every person working in this repository. Katalog is the file system of Davils
applications: the paths and files of the disk, the storage directories of the operating system, a virtual file system of
mounts and providers, the local disk as a provider, ZIP and JAR archives and the storage of the browser, for Kotlin on
the JVM, on WebAssembly (`wasmJs`) and on Kotlin/Native (`linuxX64`, `macosArm64`, `mingwX64`). It reports through
events on [konfetti](https://github.com/davils-com/konfetti) topics and meters, spans and health in
[kollect](https://github.com/davils-com/kollect), is built on [Knot](https://github.com/davils-com/knot) and
[Kore](https://github.com/davils-com/kore), follows the rules of Kore and is published under the Apache License 2.0,
with security first.

## Repository

| Module | Artifact | Purpose |
|---|---|---|
| `katalog-files` | `com.davils:katalog-files` | The disk of the operating system: `FilePath`, `PathStyle`, `Glob` and the canonical Unicode forms of `com.davils.katalog.files.unicode` on every target, `wasmJs` included; `Disk(context) { }` with the handles `DiskFile`, `DiskDirectory`, `DiskEntry` and `DiskLink`, their option DSLs, `FileException` with `…OrNull` and `attempt { }`, locks, temporary entries and changes on the JVM and Kotlin/Native. Backends: `java.nio` of the JDK, the JDK with the native library `katalog_files` (POSIX on Linux and macOS, the native API of Windows), POSIX on Kotlin/Native for Linux and macOS and the native API of Windows on `mingwX64`. The C++ of the native library lives in `katalog-files/jni/katalog_files` and is published as `katalog-files-<platform>` |
| `katalog-directories` | `com.davils:katalog-directories` | The storage directories of the operating system (XDG, macOS, Windows, a portable root) as `HostPath`s, built on the `FilePath` of `katalog-files`, usable with `java.nio`, `node:fs` or a `Disk` without a file system of Katalog; reads no disk |
| `katalog-core` | `com.davils:katalog-core` | The virtual file system: paths, globs, mounts, the provider SPI, the snapshot, change events, access and ignore rules, limits, telemetry and a provider in memory |
| `katalog-local` | `com.davils:katalog-local` | The provider of the local disk on the JVM and Kotlin/Native (no `wasmJs`), entirely through the public API of `katalog-files`: confinement below its root, which it remembers by its `FileKey`, atomic and durable writes, locks of the operating system and the watchers of `katalog-files` |
| `katalog-archive` | `com.davils:katalog-archive` | ZIP and JAR archives as read-only mounts, read by an own reader and inflater in common code, without staging on a disk |
| `katalog-web` | `com.davils:katalog-web` | The storage of the browser: the origin private file system as a provider and Web Storage as key-value areas with a prefix; on the JVM and Kotlin/Native every binding answers that the browser is unavailable |
| `katalog-testing` | `com.davils:katalog-testing` | Test support: the contract every provider passes, the fixture of the memory provider, a fake of the watch capability, the `FilesContract` and `FilesScratch` every backend of `katalog-files` passes (JVM and Kotlin/Native) and a writer of valid and hostile ZIP archives |
| `katalog-bom` | `com.davils:katalog-bom` | The bill of materials of every module, of its `-jvm` artifact for Maven and of the four `katalog-files-<platform>` artifacts; `katalogBomCheck` compares the POM with the modules |
| `build-logic` | - | One convention plugin per Kreate concern, composed by `katalog.kotlin-library` for a multiplatform module, `katalog.kotlin-jni-library` for `katalog-files`, `katalog.host-library` for `katalog-local`, `katalog.bom` for the BOM and `katalog.root` for the root project; they hold nothing but `plugins { }` and `kreate { }` |

`katalog-files` builds on `kore-core`, `knot-platform`, `kotlinx-coroutines-core` and `kotlinx-io-core` and on no
other module of Katalog. `katalog-directories` builds on `katalog-files`, `knot-platform` and `knot-environment`.
`katalog-core` builds on `kore-core`, `kore-kheck`, `konfetti-core`, `kollect-core`, `kotlinx-coroutines-core`,
`kotlinx-io-bytestring`, `knot-shutdown`, `katalog-directories` and, internally, `katalog-files`,
`kontinuity-bulkhead` and `kontinuity-time-limiter`. `katalog-local` builds on `katalog-core`, `katalog-directories`
and `katalog-files`; `katalog-archive` on `katalog-core` and, internally, `katalog-directories` and `katalog-files`;
`katalog-web` on `katalog-core`, `kore-core` and `kotlinx-coroutines-core`; and `katalog-testing` on `-core`,
`-archive`, `-files` and `kore-testing`. `katalog-core` and `katalog-archive` use `katalog-files` only for paths and
the composition of names, never for the disk.
`katalog-directories` never depends on `katalog-core`, so the directories of the operating system stay usable without
the file system.

The root package of a module is `com.davils.katalog.<module without katalog->`, such as `com.davils.katalog.core`. Its
Java module has the same name. Every multiplatform library module declares it in `src/jvmMain/java/module-info.java`
and exports only packages with public API, never an `internal` package. A new public package goes into the
`module-info.java` of its module in the same change. `katalog-testing` has no `module-info.java`, because
`kore-testing` is an automatic module. The loader of the native library, which Kreate generates into
`com.davils.katalogfiles.jni`, is never exported and is left out of the API dump and of coverage. The published
metadata of `katalog-files` names the native artifact of every platform (`linux-x86_64`, `linux-aarch64`,
`macos-aarch64`, `windows-x86_64`) as a runtime dependency of the JVM, through the
configuration `nativeLibraries` that its published runtime elements extend, so a consumer never declares one;
`katalog-local` has no native code and no native artifact of its own.

Katalog uses Kore and Knot wherever they have the building block: `ValidatingBuilder` and `@DavilsDsl`, validation and
violation codes, `Limits`, `SafeText`, `immutableList()`, `isolated` and `attempted`, `DataSize`, `NativeLibrary`, the
retry delays and `WorkBudget` of Kore, the host and platform of `knot-platform`, the environment of `knot-environment`
and the shutdown of `knot-shutdown`. Never write a second version of something Kore or Knot has; what Katalog needs from
them and they do not offer yet is added there.

Katalog is ported from the `kide-common-filesystem` module of kide by way of `knot-filesystem` of Knot. A module is
ported, not redesigned, but it follows every rule below and fixes every weakness it meets: names lose their `Kide`
prefix, public API gets KDoc, input is bounded, every message escapes what it shows and only the providers touch
storage.

## Targets

Every library module is Kotlin Multiplatform with five targets, `jvm`, `wasmJs`, `linuxX64`, `macosArm64` and
`mingwX64`, like Kore: `katalog.platform` declares the JVM, the three native targets and the shared source set
`jvmAndNative`, and `katalog.web-platform` adds `wasmJs`. The Wasm tests run under Node.js; the published klib runs in
the browser, in web workers, under Deno and under Bun as well. The Kotlin/Native toolchain is resolved and verified by
Kreate through `kreateSettings.nativeToolchainRepository`; the compiler never downloads anything itself. The only
exception is `katalog-local`: built with `katalog.host-library`, it targets the JVM, `linuxX64`, `macosArm64` and
`mingwX64` without `wasmJs`, because the disk of the operating system, its locks and its watchers exist only there. It
reaches the disk through the public API of `katalog-files` alone and has no native code of its own. Its code lives in
`src/commonMain/kotlin`, its tests in `src/commonUnitTest/kotlin`, which runs on the JVM and Kotlin/Native against a
temporary directory, and, where they need a child process, in `src/jvmIntegrationTest/kotlin`, gated on what they
need.

`katalog-files` exists on every target, but only its paths do on `wasmJs`: `FilePath`, `PathStyle`, `Glob`,
`FileLimits` and `UnicodeNormalization` live in `src/commonMain/kotlin`, the disk in `src/jvmAndNativeMain/kotlin`.
`katalog-web` builds for the JVM and the native targets too, where every binding of the browser answers that it is
unavailable.

- Code lives in `src/commonMain/kotlin` unless it needs a platform. Code the JVM and Kotlin/Native share, such as the
  disk of `katalog-files`, its backends of POSIX and Windows and the `FilesContract` of `katalog-testing`, lives in
  `src/jvmAndNativeMain/kotlin`. What only the JVM has, such as `java.nio`, the JNI bindings and `module-info.java`,
  lives in `src/jvmMain`; what every native target shares in `src/nativeMain/kotlin`, what Linux and macOS share in
  `src/posixMain/kotlin`, the source set Kreate's `sharedSourceSets { posix }` adds, and what one operating system
  needs under Kotlin/Native in `src/linuxMain/kotlin`, `src/macosMain/kotlin` or `src/mingwMain/kotlin`.
- `posixMain` of `katalog-files` holds the errors, the input and output, the locks, the listing and the lookups of the
  C library. It sees no declaration whose integer types differ in width between Linux and macOS, such as `mode_t`, or
  whose fields do, such as `stat`; only `assemble` shows it. Such a call goes behind an `internal expect fun` of
  `PlatformCalls.kt`, and the calls relative to a directory stay in `LinuxEntries`, which uses `syscall`, and
  `MacosEntries`.
- A platform difference hides behind an `internal expect fun` in `<Role>.kt` with its `actual` in `<Role>.jvm.kt`,
  `<Role>.wasmJs.kt` and `<Role>.native.kt`, such as `Reentry`. An `expect` of `jvmAndNativeMain` has its `actual` in
  `<Role>.jvm.kt` and `<Role>.native.kt`, such as `Homes`, or, where the operating systems differ, in `<Role>.jvm.kt`,
  `<Role>.linux.kt`, `<Role>.macos.kt` and `<Role>.mingw.kt`, such as `Backends`. Katalog declares no `expect` or
  `actual` class: they are a Beta language feature.
- Kotlin/Native reaches the operating system only through the platform libraries of Kotlin/Native (`platform.posix`,
  `platform.linux`, `platform.osx` and `platform.windows`), never through a `cinterop` definition of its own, in the
  source sets of an operating system and `posixMain` only, and every use of foreign memory behind a file-level
  `@file:OptIn(ExperimentalForeignApi::class)`. `mingwX64` resolves the functions of `ntdll` and `advapi32` it needs
  with `GetProcAddress`, loading `advapi32` from `System32` only.
- JavaScript interop is written with `js("...")` or `@JsFun` in `src/wasmJsMain/kotlin` only, behind a file-level
  `@file:OptIn(ExperimentalWasmJsInterop::class)`. Every access to `navigator`, the origin private file system, Web
  Storage and Web Locks is guarded, so that it gives nothing instead of failing in a runtime that lacks it.

## Verify

```bash
./gradlew check
```

Nothing is done until it is green. `check` compiles with warnings as errors (Kotlin with progressive mode and extra
warnings, javac with `-Xlint:all -Werror`), builds the C++ of `katalog-files` with CMake and Ninja on Linux, macOS and
Windows alike (GCC or Clang on Linux, Clang on macOS, MSVC with clang-tidy on Windows), compiles the klibs of the native
targets, runs Detekt with type resolution, the Kreate rule set and `allRules` over the main and the test sources, the
unit tests on the JVM, on Node.js and on the native target of the host, the integration tests of the local disk, Kover
verification at 97 % of lines, branches and instructions, the API and semver check, the license header check, the
changelog check, every Trivy scan, the standards audit and the Kreate assurance gate, which blocks on every finding. The
gate reads OSV.dev and deps.dev and Trivy downloads its database, so `check` needs the network. The build runs on JDK 25
with Gradle 9.9.4, Kotlin 2.5.0 and Kreate 5.12.2; `gradle/gradle-daemon-jvm.properties` pins the daemon to it and
toolchains are never downloaded. CMake, Ninja and the C++ compiler of the host are installed, not downloaded.

Every configuration is locked strictly, so a local checkout substituted with `--include-build` is refused as
missing from the lock state. A change Katalog needs from Kore, Knot, konfetti, kollect or kontinuity is released there
first, and Katalog moves to that release.

## Code rules

Enforced by Detekt with the Kreate rule set, the `libraries` rule set, `allRules` and warnings as errors, without a
baseline, for main and test sources alike. Build scripts and `build-logic` follow the same rules, although Detekt does
not analyse them.

- **License header first.** Every `.kt`, `.kts`, `.java`, `.properties` and YAML file starts with the Apache 2.0
  header, byte for byte as in the existing files; only the files Gradle generates in `gradle/` are exempt.
  `kreateLicenseHeaderCheck` and Detekt enforce it.
- **No comments.** No `//`, no `/* */` other than the license header. Names, types and tests carry the intent.
- **KDoc on public API only**, with `@param`, `@return`, `@throws` and `@since`, and never on internal or private
  declarations; protected members of public open or abstract classes are API and get KDoc. A new declaration gets
  the version it first ships in; existing `@since` values never change. KDoc states what a caller must know:
  behaviour on invalid input, the limits that apply, thread safety, the targets it exists on and every security
  consideration.
- **No `else`.** Return early; a `when` over a sealed type or an enum is exhaustive without `else ->`. At most two
  `return` statements per function.
- **At most two chained calls.** Name intermediate results and computed conditions.
- **Named arguments** wherever a call passes two or more values of which the meaning is not obvious from the call.
- **One top-level type per file**, named after it; a file of functions is named after its role.
- **No package for a single file.** A subpackage holds at least two files. A file that would stand alone in a
  package lives in the parent package instead. Exceptions are the root package of a module and an `internal` package.
- **No `!!`, no `lateinit`.** Model absence as a type or return early.
- **Explicit API.** Everything is `internal` unless a consumer needs it. A type only Katalog creates, such as a
  snapshot, a report or a registration, has an `internal` constructor.
- **Names.** No type, file, function or property carries the name of the library or of kide as a prefix: `FileSystem`,
  never `KatalogFileSystem` or `KideFileSystem`. The package says where a declaration comes from. The only prefix is
  `Davils` on the annotations of Kore. The ids of the Gradle plugins in `build-logic` keep their `katalog.` prefix.
- **`@DavilsInternal`** API of Kore is used only through a local or file-level `@OptIn(DavilsInternal::class)`, and
  every such use is listed under [Kore internals](#kore-internals).
- **Immutable values.** Public types are immutable; public collections are copied with `immutableList()`,
  `immutableSet()` or `immutableMap()` of Kore, never stored from `toList()` or `+`. `immutableSet()` keeps no order:
  what is shown in order is sorted first.
- **No public `data class`.** It freezes `copy` and `componentN` into the binary API. Write a regular class with
  `equals`, `hashCode` and `toString`, its values declared in the constructor; `value class` stays allowed.
- **Explicit return types** on public functions with an expression body or a result; a block body that returns
  nothing omits `: Unit`, which the compiler rejects as redundant.
- **Kotlin first**, Java only where Kotlin offers no equivalent, and C++ only where the JDK cannot reach the operating
  system. Suspending calls are the primary API and configuration is a DSL of `ValidatingBuilder`s. Experimental Kotlin
  API is allowed only through a local `@OptIn` and never appears in a public signature.
- **Nothing global.** No mutable singletons, no static configuration and no threads or timers of the library's own,
  outside the sanctioned exception, documented in its KDoc: the table of locks of `katalog-files`, one per process,
  because POSIX releases every lock of a file when any channel of the process on that file closes, and the native
  library it loads once. A file system has no effect outside it; its work runs in children of the scope the caller
  hands it, and Katalog never chooses a dispatcher of its own.
- **Logging through kore-kheck only.** A file system logs to the `Logger` of `kore-kheck` set in the `logging`
  setting of its `FileSystemBuilder`, a `FileSystemLogging` that defaults to `FileSystemLogging.None`; a provider of
  the local disk takes the same setting in its `LocalProviderBuilder`. The file system hands its logger to the
  kontinuity environment of its mounts, whose bulkheads and timeouts write to the child `resilience`.
  - `kore-kheck` is the one logging dependency of Katalog. Katalog never depends on `kheck-core` or `kheck-testing`,
    not even in tests: kheck builds on a released Katalog. Tests use the `RecordingLogger` fixture of their module.
  - The classes of `internal/log` are the only callers of the logger. They make their child loggers once per file
    system or provider, never under a lock.
  - Every call goes through the inline functions of `kore-kheck`, so a disabled level never builds a record. Every
    call runs inside `isolated`, through `write`, `writeAbout` or `writeOnce` of the `LogWriter`, which count the
    failures of the logger in `loggingFailures` and skip a record written from inside a logger on the same thread. A
    `VirtualMachineError` or an `InterruptedException` of the logger is not contained, so a path that releases a
    resource, a lock, a permit or a slot releases it before it logs, or in a `finally`.
  - Nothing is logged on the path of an operation that succeeds. Denials, broken limits and refused names are logged
    at the debug level, breaches of the confinement at their occurrences that are a power of two, and a failure of
    foreign code that may repeat, such as a lock that fails to release, once per file system, mount or provider. Such
    once-only state is allocated only while logging is active.
  - The logger never runs under a lock or a mutex. A rotation, a timed flush and a close collect their results under
    the mutex of their appender and log them after it is released.
  - Messages are constant sentences and never interpolated. Field keys come from `LogKeys.kt`; enums are written by
    name. A record names its mount by its scheme; text from elsewhere, such as the type of a failure, appears only as
    a field value and is cut to `FileSystemLogging.MAXIMUM_TEXT_LENGTH`.
  - Paths, names of files, contents and the patterns of access rules are never logged. The ids of principals and the
    messages of failures appear only on opt-in.
  - A new state change or a new failure of foreign code gets its log record and a test of its level, logger and
    fields.
  - `LoggingCostTest` keeps the disabled path free of allocations.

## Security rules

Every path, file name, link target, listing, archive, value of Web Storage and message of another tab may come from an
attacker, as may everything a caller declares. Katalog is built so that a mistake of a caller fails closed.

- **Limits before work.** Every entry point checks its input against `Limits` of Kore or a limit object of its
  module, such as `FileLimits`, `ZipLimits` or `ArchiveLimits`, before it does work that grows with the input. A
  declaration beyond a limit is not kept but reported once; nothing is truncated silently. A new limit goes into the
  limit object of its module, never into a private constant.
- **No input decides the complexity.** Grammars and globs are matched by hand, never by regular expressions. Maps
  keyed by input are bounded by a limit, and every walk of a tree or an archive is bounded in depth and size.
- **Escape untrusted text exactly once, at the sink.** Whatever shows text that may come from input, such as an
  exception message, a report or a `toString`, writes it through `SafeText` of Kore. Events show names, numbers and
  simple type names only.
- **No raw input in exceptions.** Messages are constant text plus escaped, bounded fields; a refused name is reported
  without the name.
- **Only the providers touch storage.** `katalog-files` is the disk API, not a provider: it touches the disk only
  where its caller hands it a path, and holds no root of its own. `katalog-local` is the one module that calls it on
  the disk, and only below the roots the application mounts; `katalog-web` reads and writes only the origin private
  file system and the Web Storage of its origin. Every other module never reads or writes a file, a directory or a
  path: `katalog-directories` only computes paths, `katalog-core` and `katalog-archive` use `katalog-files` only for
  paths and the composition of names, `katalog-archive` reads an archive through the provider it is mounted on and
  never stages it on a disk, and `katalog-testing` touches the disk only in the scratch directories a test hands its
  `FilesContract` through a `FilesScratch`.
- **Storage fails closed.** A path never leaves its mount: every name is checked, `..` never climbs out of a root, and
  `katalog-local` resolves every path component by component from an open handle of its root, so swapping a
  directory for a link never redirects an operation; an error of that check denies the operation. A write of a whole
  file is atomic and, unless the mount says otherwise, durable: staged next to its target, flushed, renamed and the
  directory flushed. `katalog-local` remembers the `FileKey` of its root when it opens it and refuses every operation
  with a breach of the confinement once another directory has taken the place of the root. Locks are keyed by the
  identity of a file and every wait for one is bounded. An archive is
  checked entry by entry against its limits, its central directory against its local headers and every entry against
  its CRC; a hostile entry is skipped and reported, never extracted outside its archive.
- **Appends write only their own bytes, and never more weakly than documented.** An `AppendableProvider` appends one
  call at the end of the file it opened through the same confinement as a write, never by copying the old content;
  a provider that cannot do that does not implement the capability, and the file system never falls back to
  `WriteMode.Append`. An append is bounded by `maxFileSize`, `appendLine` refuses line breaks and other control
  characters, and a rotation renames under the same checks as a move.
- **Foreign code is contained.** Providers, observers, watchers and loggers of the application run inside `isolated`
  or, where they suspend, `attempted` of Kore. What they throw is counted and reported, never rethrown into the file
  system. Fatal errors pass through.
- **Every wait is bounded.** Every call of a provider has a timeout and a bulkhead, and every lock a timeout.
- **Hide what Java must not reach.** Kotlin's `internal` is `public` in the bytecode, so a Java caller on the module
  path reaches every internal class of an exported package. A class whose misuse weakens a guarantee lives in an
  `internal` package that `module-info.java` does not export.
- **Secure randomness only.** No `java.util.Random`, `kotlin.random.Random` or `ThreadLocalRandom`; the tokens of
  staged writes come from Kore.
- **Every sink has an injection test.** A renderer is tested with `HostileFragments` and `isSafeToShow` of
  `kore-testing`; a sensitive value has a property test that it appears nowhere, and every limit has a test at the
  limit and one past it.

## Tests

- Kotest `FunSpec` only, Kotest assertions only, no mocking library. Shared test support lives in `katalog-testing`,
  never in main code. Every provider passes the contract of `katalog-testing`; a fake of an internal seam of a module,
  such as the backend of `katalog-files` or the browser of `katalog-web`, stays in the tests of that module. Every
  backend of `katalog-files` passes the `FilesContract` of `katalog-testing`.
- One `context` per behaviour or function; test names read as sentences.
- Tests live in `src/commonUnitTest/kotlin`, which runs on the JVM, on Wasm and on the native target of the host, in
  the package of the code they test. A test of code in `jvmAndNativeMain` lives in `src/jvmAndNativeUnitTest/kotlin`.
  A test that needs the JVM lives in `src/jvmUnitTest/kotlin`; a test of common code stays common wherever it can.
  `src/test` is rejected by the build. A `fixture` folder holds at least two files.
- The tests of a native target run only on a host of its operating system: `linuxX64` locally on Linux and in CI,
  `mingwX64` on the Windows runner of `develop`, `main` and a tag, and `macosArm64` on the macOS runner of `develop`,
  which is optional and holds nothing up. What only macOS or Windows does is verified there and nowhere else.
- On the JVM the disk suites of `katalog-files` run on every backend the host has, the native library and the JDK it
  falls back to, through `onEveryBackend`.
- Time is virtual: file systems take the clock and the time source of the test scheduler of Kotest
  (`coroutineTestScope = true`).
- Native code and the real disk are tested against a temporary directory, gated on the operating system with
  `enabledIf`, in the tests of `katalog-files` and of `katalog-local`, whose `integrationTest` suite runs what needs a
  child process on the JVM; a binding of the browser or the operating system that only delegates carries
  `@DavilsPlatformBinding`, is excluded from coverage and is proven there or by hand in a browser.
- Property tests with adversarial generators for every parser and every security invariant.
- Every change ships with its tests; a fixed weakness ships with a test that would have caught it.

## Build

- A library module applies exactly one plugin, `id("katalog.kotlin-library")`, `id("katalog.kotlin-jni-library")` for
  the multiplatform module with C++ (`katalog-files`) or `id("katalog.host-library")` for the module of the disk
  without `wasmJs` (`katalog-local`), and
  declares nothing but its description and its dependencies, through the
  configurations of the source sets such as `commonMainApi`; the BOM applies `id("katalog.bom")` and declares a
  constraint for every library module. `kore-testing` reaches every test suite through `katalog.testing`. Detekt,
  Kover, Kotest, Trivy, the compiler and publishing are configured only in `build-logic`, through Kreate.
- `build-logic` holds no Kotlin classes, no tasks of its own and no Gradle API calls beyond reading the version
  catalog. What Kreate cannot express yet is added to Kreate, never programmed here.
- Every plugin in `build-logic` configures one Kreate concern and applies `katalog.base`:

  | Plugin | Configures |
  |---|---|
  | `katalog.base` | The Kreate plugin, the group and the version |
  | `katalog.dependency-locking` | Strict locking of every configuration |
  | `katalog.git-hooks` | The Git hooks |
  | `katalog.trivy` | Every Trivy scan |
  | `katalog.assurance` | The assurance gate, its members and its `ignore` rules |
  | `katalog.standards` | The standards Katalog follows, reviewed in `standards.lock` |
  | `katalog.platform` | The JDK, the Kotlin compiler, the JVM and native targets, the shared source set `jvmAndNative` and the Java module name |
  | `katalog.web-platform` | The `wasmJs` target, for every multiplatform library but `katalog-local` |
  | `katalog.web-tools` | Node.js and Yarn for the Wasm target, from the repositories of the settings |
  | `katalog.testing` | Kotest, the test suites and `kore-testing` |
  | `katalog.detekt` | Detekt and its reports |
  | `katalog.coverage` | Kover and its verification |
  | `katalog.api-validation` | The API dump and the semver check |
  | `katalog.docs` | Dokka |
  | `katalog.publish` | The POM, the release guard and the Davils repository |
  | `katalog.archives` | The legal files and the manifest of every archive |
  | `katalog.tool-classpaths` | The version floors on the class paths of the build tools |
  | `katalog.changelog` | The changelog check |
  | `katalog.license-header` | The license header check |
  | `katalog.bom` | The Java platform of the BOM and its publication |
  | `katalog.integration-testing` | The `integrationTest` suite, which runs on the JVM |
  | `katalog.jni` | The C++ library of the JVM target of a module: CMake, the generated loader, the native jars and their platforms |
  | `katalog.kotlin-jni-library` | `katalog.kotlin-library` with `katalog.jni` |
  | `katalog.host-library` | A module of the disk, composed like `katalog.kotlin-library` without `katalog.web-platform` and `katalog.web-tools` and with `katalog.integration-testing` |

  `katalog.kotlin-library` composes them for a module and adds only the class paths the assurance gate reads;
  `katalog.root` composes them for the root project. A new concern gets a plugin of its own, never a block in a
  composing plugin.
- A new module is added to `settings.gradle.kts`, to the members of `katalog.assurance`, to the constraints of
  `katalog-bom` and to `.github/kotlin-workflow.yml`: its reproducible tasks and artifacts, `publish.tasks`,
  `release.publications.list` and `attest.subjects`. A module missing from the release list is silently left out of
  a release. The four platforms of the native library are listed in four places that change together: `katalog.jni`,
  `nativePlatforms` in `katalog-files/build.gradle.kts`, the constraints of `katalog-bom` and `native.runners` with
  `release.publications.list` of `.github/kotlin-workflow.yml`.
- Dependencies are declared in `gradle/libs.versions.toml`. Libraries of JetBrains, Kore, Knot, konfetti and kollect
  may be added when they are needed, and `kore-kheck` is the one logging dependency; kontinuity is approved only as a
  direct dependency, never as a module of its own; every other dependency needs the approval of a maintainer.
- Only `repo.davils.com` serves `com.davils` and its subgroups, through `exclusiveContent`. Everything else comes
  from Maven Central, except the Gradle plugins `kotlin-dsl`, `kotlinx-benchmark-plugin` and
  `kotest-framework-plugin-gradle`, which only the Gradle Plugin Portal has, and Node.js and Yarn, which come from
  `nodejs.org` and the GitHub releases of Yarn. `gradle/verification-metadata.xml` names the Node.js archive of every
  platform the pipeline runs on. Nothing is ever resolved from `mavenLocal()`; a local build installed by
  `kreateLocalPublish` comes only through the repository the Kreate settings plugin declares, and only while local
  mode is on, never in CI.
- After a dependency changes, refresh the locks and the verification metadata in one run and review what changed:

  ```bash
  ./gradlew kreateResolveAndLockAll :build-logic:dependencies --write-locks --write-verification-metadata pgp,sha256 --export-keys --no-configuration-cache
  ```

- Katalog builds only with released versions of Kreate, Kore, Knot, konfetti, kollect and kontinuity.
  `gradle/verification-metadata.xml` trusts `com.davils` artifacts only by the signature of the Davils release key
  `36F578E8AD2D4391E0FA6C18154C625FAD370063`; a snapshot is never put into the catalog. The one exception for
  unsigned builds is the exact trust rule of Kreate for `-local-SNAPSHOT` builds, which the pipeline removes before
  every CI build; no other trust rule for unsigned or snapshot artifacts is ever added.
- A finding of the assurance gate that is a known, harmless property of a dependency gets an `ignore` rule in
  `build-logic/src/main/kotlin/katalog.assurance.gradle.kts`, with a reason, the exact module and an expiry date no
  more than six months ahead. CRITICAL and HIGH findings can never be ignored.
- Every standard Katalog follows is declared in `build-logic/src/main/kotlin/katalog.standards.gradle.kts` and
  reviewed with `./gradlew kreateStandardsReview --standard=<id> --note="..."`. Only standards with stable,
  structured sources are tracked, such as the HTML standard, RFCs and Unicode.

## Native code

C++ exists only in `katalog-files/jni/katalog_files`, the native library of the JVM, and only where the JDK cannot reach
the operating system: on Linux and macOS the POSIX calls relative to an open directory (`openat`, `fstatat`, `mkdirat`,
`renameat2` or `renameatx_np`, `unlinkat`, `symlinkat`, `linkat`, `readlinkat` and their kin) and the locks of an open
file description, on Linux inotify, on macOS FSEvents, and on Windows the handles of the native API (`NtCreateFile`
relative to an open directory) and `ReadDirectoryChangesW`. Kotlin/Native needs no C++: its backends call the same
functions through the platform libraries, with what Linux and macOS share in `posixMain`, and the backends of POSIX and
Windows are written once in `jvmAndNativeMain`
over the internal seams `PosixApi` and `NtApi`, bound by JNI on the JVM and by the platform libraries on Kotlin/Native.
The C++ is C++20, compiled with every warning as an error and hardened by `jni/<library>/cmake/Hardening.cmake`: with
MSVC, control flow guard, Spectre mitigation, `/sdl` and clang-tidy on Windows; with Clang, `_FORTIFY_SOURCE=2`, the
hardened libc++ and the stack protector on macOS; with GCC or Clang, `_FORTIFY_SOURCE=3` (2 on GCC before 12),
`_GLIBCXX_ASSERTIONS`, the stack protector, control flow protection, full RELRO and a non-executable stack on Linux, and
clang-tidy where it is installed. The Linux libraries are built on Ubuntu 22.04, so that they need no glibc and no
libstdc++ newer than the ones of that release; where the library does not load, the JVM falls back to the JDK. Every
resource is a `final` class that owns what it acquires through RAII, every member function is `noexcept`, and nothing
throws across JNI. Only primitives and direct `ByteBuffer`s cross the boundary: a handle travels as a `jlong` of a
handle table with generations, never as a raw pointer, a result as a `jlong` that is the value or the negated error
code, and C++ never creates a Java object, calls back into Java or keeps a reference to one. A native function performs
one operation of the operating system; decisions, loops, retries, timeouts, validation and the decoding of records stay
in Kotlin behind an internal `<Name>Api` seam with a native binding and a fake. Kotlin owns every handle and closes it
exactly once; cancelling and closing are idempotent. The CMake of the library builds on Linux, macOS and Windows and
returns early on every other system, and each platform compiles only its own sources: `src/posix` on Linux, `src/posix`
and `src/darwin` on macOS, `src/windows` on Windows.

## Kore internals

Katalog opts into these `@DavilsInternal` declarations of Kore; Kore changes them only in a major version:
`SafeText.quoted`, `SafeText.REDACTED`, `immutableList`, `immutableSet`, `immutableMap`, `guard` and the `Guard` it
returns, `OrderedMap`, `DavilsPlatformBinding`, `NativeLibrary` with the `NativeLoader` lambda it takes,
`grownDelay`, `equalJitter` and `WorkBudget`; it uses `SingleFlight`, an `@DavilsExperimental` declaration, internally
only. The native library of `katalog-files` is loaded through `NativeLibrary` and the loader Kreate generates; its
results cross JNI as plain `jlong`s, not as `NativeResult` of Kore. A new use is added here and to the table of
Kore's `AGENTS.md`.

`UnicodeNormalization` of `katalog-files` is itself `@DavilsInternal`: `katalog-core` and `katalog-archive` opt into
it to compose names, and it changes only in a major version of Katalog.

## Public API

The `api/*.api` dumps are the contract. `kreateApiCheck` fails on every unrecorded change and `kreateApiSemverCheck`
on a version that does not match it. A deliberate change is recorded with `./gradlew kreateApiDump` and gets a
`CHANGELOG.md` entry. A breaking change needs a major version and a commit marked as breaking. Deprecate before
removing: `@Deprecated` with a `ReplaceWith`, for at least one minor release. Every module carries the same version.
The event topic, the meter names, the reserved names on storage and the values of the violation codes never change
once released.

## Releases

The version lives in `gradle.properties` and nowhere else; `kreateReleaseGuard`, which runs before every
publication, refuses a build whose resolved version differs from it, so no environment variable can change what is
published. Every build without a release tag is a `-SNAPSHOT`. A release is a tag without a `v`, such as `1.0.0`,
that equals that version, sits on a commit of `main` and is built without any snapshot tooling; the guard refuses
every other combination before anything is published. Snapshots go to `https://repo.davils.com/snapshots`, releases
to `https://repo.davils.com/releases`, and never to Maven Central. The pipeline publishes with
`publishAllPublicationsToDavilsRepository` and `--no-configuration-cache`, with the credentials in
`DAVILS_MAVEN_NAME` and `DAVILS_MAVEN_SECRET`, as kotlin-workflow hands them to Gradle, and the signing key in
`ORG_GRADLE_PROJECT_signingInMemoryKey`, `…KeyId` and `…KeyPassword`; a release without a signing key fails. The
native libraries of `katalog-files` are built by `kreateJniStage` on a runner per platform (`ubuntu-22.04` and
`ubuntu-22.04-arm` for Linux, `macos-latest` for macOS on Apple silicon, `windows-latest` for Windows on x86_64; macOS on
Intel and Windows on ARM are not supported) and published as `katalog-files-<platform>` before the JVM publication of `katalog-files`, which names
them; kotlin-workflow v2.0.3 runs the pipeline. The GitHub release is
titled with a `v`, such as `v1.0.0`, and carries the section of `CHANGELOG.md` as its notes. A release of Katalog
needs released versions of Kore, Knot, konfetti, kollect and kontinuity.

## Git

Work on `develop`, release from `main`. Conventional Commits in English with the module as scope, such as
`feat(core): ...`, `fix(local): ...` or `build: ...`. Small commits, one concern each. Commit only when asked. No
`Co-Authored-By` trailer and no other attribution to tools or AI assistants.
