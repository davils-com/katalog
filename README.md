# Katalog

Katalog is the file system of Davils applications: the storage directories of the operating system, a virtual file
system of mounts and providers, the local disk, ZIP and JAR archives and the storage of the browser, for Kotlin on the
JVM and on WebAssembly (`wasmJs`). It touches storage only where the application tells it to, reports through events on
[konfetti](https://github.com/davils-com/konfetti) topics and meters, spans and health in
[kollect](https://github.com/davils-com/kollect), is built on [Knot](https://github.com/davils-com/knot) and
[Kore](https://github.com/davils-com/kore) and is published under the [Apache License 2.0](LICENSE).

| Module | Artifact | What it holds |
|---|---|---|
| `katalog-directories` | `com.davils:katalog-directories` | The storage directories of every operating system as host paths, usable without a file system |
| `katalog-core` | `com.davils:katalog-core` | The virtual file system: paths, globs, mounts, providers, a snapshot, change events, access rules, limits and a provider in memory |
| `katalog-local` | `com.davils:katalog-local` | The local disk (JVM): confined without a race, atomic and durable writes, locks and native watchers |
| `katalog-archive` | `com.davils:katalog-archive` | ZIP and JAR archives as read-only mounts, read by an own reader on every target |
| `katalog-web` | `com.davils:katalog-web` | The origin private file system of the browser and Web Storage with a prefix |
| `katalog-testing` | `com.davils:katalog-testing` | The contract every provider passes, a watch fake and a writer of valid and hostile ZIP archives |
| `katalog-bom` | `com.davils:katalog-bom` | The bill of materials of every module |

Every module is a Kotlin Multiplatform library for `jvm` and `wasmJs`, written for Kotlin 2.5 or newer, except
`katalog-local`, a JVM library with native code for macOS and Windows. On the JVM it requires JDK 25 and is a named Java
module, such as `com.davils.katalog.core`. On Wasm it runs in the browser, in web workers, under Node.js, Deno and Bun,
and is tested under Node.js.

## Installation

Katalog is published to the Davils repository, not to Maven Central. Declare it for the `com.davils` group only:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven("https://repo.davils.com/releases") }
            filter { includeGroupAndSubgroups("com.davils") }
        }
        mavenCentral()
    }
}
```

```kotlin
// build.gradle.kts
dependencies {
    implementation(platform("com.davils:katalog-bom:1.2.0"))
    implementation("com.davils:katalog-core")
    implementation("com.davils:katalog-local")
    implementation("com.davils:katalog-archive")
    testImplementation("com.davils:katalog-testing")
}
```

In a multiplatform project, declare it in `commonMain`; Gradle picks the artifact of each target. A Maven build names
the JVM artifacts directly, such as `com.davils:katalog-core-jvm`.

`katalog-local` loads its native library from an artifact per platform, such as
`com.davils:katalog-local-windows-x86_64`. Since 1.1.0 it brings the artifacts of macOS and Windows to the runtime of
its consumers by itself; a build that declared them with `runtimeOnly` in 1.0.0 can drop those lines. Linux needs no
native library.

## Storage directories

```kotlin
val directories = directories { application = "inventory" }
directories.path(StorageArea.Config)        // ~/.config/inventory, ~/Library/Application Support/inventory/config,
                                            // %APPDATA%\inventory\config
directories.systemPaths(StorageArea.Config) // $XDG_CONFIG_DIRS, /etc/xdg/inventory, %PROGRAMDATA%\inventory\config
directories.searchPaths(StorageArea.Data)   // the directory of the user first, then the shared ones

val settingsFile: HostPath = directories.path(StorageArea.Config).resolve("settings.yaml")
java.nio.file.Files.readString(settingsFile.toNioPath())     // no file system of Katalog needed
```

`katalog-directories` only computes paths and depends on nothing of the file system, so an application can use
the directories of the operating system on their own. It follows the XDG Base Directory specification on Linux and the
BSDs, the conventions of macOS and of Windows, takes a portable root or overrides, and has the areas `Config`, `Data`,
`Cache`, `State`, `Logs` and `Runtime`. A variable such as `XDG_CONFIG_HOME` counts only when it is an absolute path;
the runtime directory never falls back to a shared temporary directory. A `HostPath` refuses `..`, control characters,
the names Windows reserves for devices and the namespaces of devices, and reads the drives, shares and long paths of
Windows.

## Mounts and providers

```kotlin
val files = fileSystem(applicationScope) {
    storage(directories)                                   // config://, data://, cache://, state://, logs://, runtime://
    mount(Scheme.of("project")) {
        local { root = HostPath.parse("/srv/project") }
        isReadOnly = false
        timeout = 10.seconds                               // every call of the provider is bounded
        access {
            deny("**/*.key")
            role("auditor") { allow("**", FileOperation.Read, FileOperation.List) }
        }
        limits { maxFileSize = 64L * 1024 * 1024 }
        ignore { name(".git", "build") }
    }
    mount(Scheme.of("scratch")) { memory() }
    opener(zipOpener())                                    // app://lib.zip!/docs/readme.md
}

files.writeText(Path.parse("config://inventory.yaml"), text)             // staged, flushed, renamed, directory flushed
files.readText(Path.parse("project://docs/readme.md"))
files.walk(Path.parse("project://"), Glob.parse("**/*.kt")).collect { entry -> }
files.watch(Path.parse("project://src")).getOrNull()?.collect { batch -> }
files.lock(Path.parse("state://index.lock"), timeout = 5.seconds)
files.readText(Path.parse("project://dist/tool.jar!/META-INF/MANIFEST.MF"))
```

Every operation answers with a `FileResult` that is either the value or a typed `FileFailure`, such as `NotFound`,
`AccessDenied`, `ConfinementBreach`, `LimitExceeded`, `Locked`, `Conflict`, `TimedOut` or `Unavailable`; expected
outcomes never throw. A path never leaves its mount, and access rules, ignore rules and limits are checked before a
provider sees a call. The snapshot keeps what the file system saw, change events arrive in batches and a subscriber that
falls behind gets `Resynchronized`, and every call of a provider runs with a timeout and a bulkhead.

- **Local disk** (`katalog-local`, JVM): every path is resolved name by name from an open handle of the root,
  so replacing a directory with a link never redirects an operation; links are followed only inside the root, or not at
  all. A whole file is written to a staging file created with owner-only permissions, flushed, renamed over its target
  and the directory flushed; `CreateNew` claims its name first. Locks are taken by the identity of a file with a
  timeout. Appends go through the same handle with `APPEND`, or `FILE_APPEND_DATA` on Windows. Changes come from
  inotify on Linux, FSEvents on macOS and `ReadDirectoryChangesW` on Windows, through a small hardened C++ library.
- **Archives** (`katalog-archive`): ZIP and JAR archives are read by an own reader and inflater in common code,
  on every target, through the provider the archive lies on and never staged on a disk. The central directory is
  checked against every local header, every entry against its CRC-32, and entries, sizes, the compression ratio and the
  nesting depth against limits; a hostile entry is skipped and reported.
- **Browser** (`katalog-web`): `opfs()` mounts the origin private file system with atomic writes, Web Locks
  shared between tabs and change hints from other tabs.
- **Memory** (`katalog-core`): `memory()` for tests, caches and runtimes without a disk.

## Logs

```kotlin
val log = files.appender(Path.parse("logs://inventory.log")) {
    flush = FlushPolicy.Every(1.seconds)                   // or FlushPolicy.EachAppend, FlushPolicy.OnClose
    rotation {
        maxSize = 10L * 1024 * 1024                        // rotate before the file passes 10 MiB
        keep = 5                                           // inventory.1.log … inventory.5.log
    }
}.getOrThrow()

log.appendLine("server started on port 8080")              // one line, UTF-8
log.append(bytes)                                          // raw bytes
log.flush()                                                // durable and visible now
log.close()                                                // flushes, then releases the file

files.lines(Path.parse("logs://inventory.log")).collect { line -> }    // line by line, strict UTF-8
files.follow(Path.parse("logs://inventory.log")).collect { line -> }   // like `tail -f`, follows a rotation
```

An appender writes only the bytes it appends, unlike `write` with `WriteMode.Append`, which copies the old content to
stay atomic. One append is one call with the semantics of `O_APPEND`, so appenders of several processes never write
into each other; a crash can lose what was not flushed and can cut the last append, but never touches what was
flushed before. `appendLine` refuses a line break or another control character but the tab, so a value from input
cannot forge a line; a line, a file and the files a rotation keeps are bounded by the limits of the mount. The local
disk and memory append directly; the origin private file system keeps the appends of a channel until a flush commits
them. A mount whose provider cannot append, such as an archive or Web Storage, answers `Unsupported`.

## Logging

Katalog writes what changes the state of a file system as structured records to a `Logger` of
`com.davils:kore-kheck`, the logging API of [Kore](https://github.com/davils-com/kore). `katalog-core` depends on
`kore-kheck` alone; the application takes the logger from its own [kheck](https://github.com/davils-com/kheck) engine.
Without a `logging` setting nothing is logged.

```kotlin
val fileLogs = fileSystemLogging {
    logger = logging.logger("katalog")
    failures = FailureLogging.Type    // Type, or Full for the message and the stack
    arePrincipalsLogged = false       // opt-in: enduser.id of a denied operation
    silence(Scheme.of("logs"))        // never log about the mount the logger writes to
}

val files = fileSystem(applicationScope) {
    logging = fileLogs                                     // the file system and the resilience of its mounts
    storage(directories) { logging = fileLogs }            // every provider of the local disk logs to <logger>.local
    mount(Scheme.of("project")) {
        local {
            root = HostPath.parse("/srv/project")
            logging = fileLogs
        }
    }
}
```

Records go to children of the logger, so each category gets its own level in the configuration of kheck:

| Logger | Records |
|---|---|
| `<logger>.mounts` | File system created and closed, mounts attached and detached (Info), mounts refused, providers that fail to close (Warn), the first archive of the file system and the first lock of a mount that fail to close or release (Warn, once) |
| `<logger>.watchers` | Watching and stopped (Debug), failed and restarted (Warn), recovered (Info), given up (Error) |
| `<logger>.access` | Denied operations, broken limits and refused names (Debug), breaches of the confinement of a mount (Warn, at the 1st, 2nd, 4th, … occurrence) |
| `<logger>.appends` | Rotations (Info), failed rotations (Warn), the first appender of a mount that fails to close and the first failed timed flush (Warn, once) |
| `<logger>.health` | Degraded (Warn) and recovered (Info), the first failure of the event bus (Warn, once), rejected events (Debug, at powers of two) |
| `<logger>.resilience` | The bulkheads and timeouts of kontinuity behind every call of a provider |
| `<logger>.local` | The provider of the local disk: the first fallback to the watcher of the JDK, watchers refused or stopped (Warn), watchers opened and the close of the provider (Debug), the first lock that fails to release (Warn, once) |

Messages are constant sentences; the details are fields. Failures follow OpenTelemetry with `error.type`; the rest start
with `katalog.`, such as `katalog.scheme`, `katalog.operation`, `katalog.failure` and `katalog.watcher.attempt`. A
record names its mount by its scheme: paths, names of files, contents and the patterns of access rules are never
logged, and text from elsewhere is cut to 128 characters.

Nothing is logged on the path of an operation that succeeds, and a disabled level costs one level check and allocates
nothing. The logger never runs under a lock of Katalog: a rotation, a timed flush and a close are logged after the
mutex of their appender is released, and a lock or an archive is released before its failure is logged. A logger that
throws is contained and counted in `loggingFailures` of the file system and of the provider; a record written from
inside a logger on the same thread is skipped, so a logger that writes to a file system of Katalog cannot recurse.

## Testing

```kotlin
ProviderContract(myProviderFixture, setOf(ProviderCapability.Write, ProviderCapability.Move)).checks()
    .forEach { check -> test(check.toString()) { check.run() } }  // every provider passes the same contract
val archive = zipArchive { file("../escape.txt", "x") }     // valid and hostile ZIP archives for tests
```

## Security

Katalog assumes that every path, file name, link target, listing, archive, value of Web Storage and message of another
tab may come from an attacker. Every input is bounded by a limit object before work grows with it, untrusted text is
shown only through `SafeText` of Kore, and foreign code runs contained. The file system fails closed: a path that would
leave its root is refused, a write is atomic and durable, and an archive is never extracted outside itself.
[SECURITY.md](SECURITY.md) describes the scope, the known limitations and how to report a vulnerability.

## Building

```bash
./gradlew check
```

It needs JDK 25, CMake, Ninja and network access: besides compilation with warnings as errors and the native library of
the local disk, Detekt over main and test sources, the tests on the JVM and under Node.js, the integration tests of the
local disk and coverage, it runs Trivy, the standards audit and the Kreate assurance gate. [AGENTS.md](AGENTS.md) holds
the rules every change follows and [CONTRIBUTING.md](CONTRIBUTING.md) how a change gets in.

## License

Copyright 2026 Davils. Licensed under the [Apache License, Version 2.0](LICENSE).
