# Katalog

Katalog is the file system of Davils applications: the paths and files of the disk, the storage directories of the
operating system, a virtual file system of mounts and providers, the local disk as a provider, ZIP and JAR archives and
the storage of the browser, for Kotlin on the JVM, on WebAssembly (`wasmJs`) and on Kotlin/Native (`linuxX64`,
`macosArm64`, `mingwX64`). It touches storage only where the application tells it to, reports through events on
[konfetti](https://github.com/davils-com/konfetti) topics and meters, spans and health in
[kollect](https://github.com/davils-com/kollect), is built on [Knot](https://github.com/davils-com/knot) and
[Kore](https://github.com/davils-com/kore) and is published under the [Apache License 2.0](LICENSE).

| Module | Artifact | What it holds |
|---|---|---|
| `katalog-files` | `com.davils:katalog-files` | The disk: paths, globs and Unicode forms on every target; files, directories, links, locks, temporary entries and changes on the JVM and Kotlin/Native |
| `katalog-directories` | `com.davils:katalog-directories` | The storage directories of every operating system as host paths, usable without a file system |
| `katalog-core` | `com.davils:katalog-core` | The virtual file system: paths, globs, mounts, providers, a snapshot, change events, access rules, limits and a provider in memory |
| `katalog-local` | `com.davils:katalog-local` | The local disk as a provider (JVM and Kotlin/Native), built on `katalog-files`: confined below its root, atomic and durable writes, locks and watchers |
| `katalog-archive` | `com.davils:katalog-archive` | ZIP and JAR archives as read-only mounts, read by an own reader on every target |
| `katalog-web` | `com.davils:katalog-web` | The origin private file system of the browser and Web Storage with a prefix |
| `katalog-testing` | `com.davils:katalog-testing` | The contract every provider passes, the contract every disk backend passes, a watch fake and a writer of valid and hostile ZIP archives |
| `katalog-bom` | `com.davils:katalog-bom` | The bill of materials of every module and of the native libraries of `katalog-files` |

Every module is a Kotlin Multiplatform library, written for Kotlin 2.5 or newer, for these targets:

| Module | `jvm` | `wasmJs` | `linuxX64` | `macosArm64` | `mingwX64` |
|---|---|---|---|---|---|
| `katalog-files` | paths and disk | paths only | paths and disk | paths and disk | paths and disk |
| `katalog-directories` | yes | yes | yes | yes | yes |
| `katalog-core` | yes | yes | yes | yes | yes |
| `katalog-local` | yes | - | yes | yes | yes |
| `katalog-archive` | yes | yes | yes | yes | yes |
| `katalog-web` | no browser | yes | no browser | no browser | no browser |
| `katalog-testing` | yes | no `FilesContract` | yes | yes | yes |

On the JVM it requires JDK 25 and is a named Java module, such as `com.davils.katalog.core`. On Wasm it runs in the
browser, in web workers, under Node.js, Deno and Bun, and is tested under Node.js. Outside a browser, `katalog-web`
answers that the browser is unavailable. The native targets are tested on a host of their operating system: Linux
locally and in CI, macOS and Windows in CI only.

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
    implementation(platform("com.davils:katalog-bom:2.0.2"))
    implementation("com.davils:katalog-core")
    implementation("com.davils:katalog-local")
    implementation("com.davils:katalog-archive")
    testImplementation("com.davils:katalog-testing")
}
```

In a multiplatform project, declare it in `commonMain`; Gradle picks the artifact of each target. Use
`katalog-files` on its own for the disk without a virtual file system:

```kotlin
dependencies {
    implementation(platform("com.davils:katalog-bom:2.0.2"))
    implementation("com.davils:katalog-files")
}
```

A Maven build imports the same BOM, which manages the JVM artifact of every module:

```xml
<!-- pom.xml -->
<repositories>
    <repository>
        <id>davils</id>
        <url>https://repo.davils.com/releases</url>
    </repository>
</repositories>

<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.davils</groupId>
            <artifactId>katalog-bom</artifactId>
            <version>2.0.2</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>com.davils</groupId>
        <artifactId>katalog-core-jvm</artifactId>
    </dependency>
</dependencies>
```

On the JVM `katalog-files` loads its native library `katalog_files` from an artifact per platform:
`katalog-files-linux-x86_64`, `-linux-aarch64`, `-macos-aarch64` and `-windows-x86_64`; macOS on Intel and Windows on
ARM have no native library and run on the JDK, where `katalog-local` refuses to run on Windows on ARM as on every
Windows without the native library. Gradle brings all of them to the runtime class path with `katalog-files-jvm`, and `katalog-local`
brings them through `katalog-files`; nobody declares them. The `katalog-local-<platform>` artifacts of 1.x are gone: a
build that declared one drops that line.

## The disk

```kotlin
val disk = Disk(Dispatchers.IO) {                          // the calls of the operating system run there
    limits { maxReadSize = 64.mebibytes }                   // DataSize of Kore
    locks { timeout = 30.seconds }
}

val settings = disk.file("/etc/inventory/settings.yaml")   // a handle; nothing is read yet
val text = settings.readTextOrNull() ?: "defaults"
settings.write(text) { createParents(); ownerOnly() }      // staged, flushed, renamed, directory flushed

val logs = disk.directory("/var/log/inventory")
logs.ensureExists { ownerOnly() }
logs.file("events.log").appendLine("event=started")
logs.find("**/*.log").collect { file -> println(file.name) }
logs.changes(recursive = true).collect { change -> }      // Change.Created, Modified, Deleted, Moved, Overflow

disk.directory("/srv/uploads").confined { root ->          // every name below root is opened relative to it
    root.file(name).write(bytes)                           // `..`, absolute paths and links fail
}

attempt { disk.readText(path("/srv", "missing.txt")) }
    .onFailure { failure -> println(failure.error) }       // FileError.NotFound, with failure.remedy

disk.withTempDirectory { scratch -> scratch.file("a.txt").write("x") }  // deleted afterwards
```

`Disk(context) { }` hands out the handles `DiskFile`, `DiskDirectory`, `DiskEntry` and `DiskLink`, and every
operation hangs off the handle; `disk.readText(path)`, `disk.copy(from, to)` and their kin are shortcuts for one-off
calls. A failure throws a `FileException` with its `FileError`, the escaped path, the `FileOperation`, a remedy and the
code of the operating system; the `…OrNull` forms and `attempt { }` cover the expected cases. The defaults are safe:
a write is atomic and durable unless `fast()` asks otherwise, changes never follow a link at the last name, and every
read, listing, walk and wait for a lock is bounded by the limits and the lock policy of the disk.

`FilePath`, `PathStyle`, `Glob` and the helpers `path("a", "b")`, `glob("**/*.kt")` and
`"C:\\data".toFilePath(PathStyle.Windows)` exist on every target, Wasm included; the disk exists on the JVM and
Kotlin/Native. `PathStyle` lives in `com.davils.katalog.files` since 2.0.0; `com.davils.katalog.directories.PathStyle`
is a deprecated alias of it.

### Backends

`disk.capabilities` tells which backend a disk runs on and what it guarantees:

| Where | `capabilities.backend` | `isAccessConfined` | `isConfined` | `isNativeWatch` |
|---|---|---|---|---|
| JVM with the native library | `JdkWithNative` | `true` | `true`: POSIX `*at` calls on Linux and macOS, the native API of Windows | `true`: inotify, FSEvents, `ReadDirectoryChangesW` |
| JVM without it | `Jdk` (`java.nio`) | `true` on Linux and macOS (`SecureDirectoryStream`), `false` on Windows | `false` | `true`, except on macOS, where the JDK polls |
| `linuxX64` | `Posix` | `true` | `true` | `true`: inotify |
| `macosArm64` | `Posix` | `true` | `true` | `false`: polled |
| `mingwX64` | `Windows` | `true` | `true` | `false`: polled |

On the JVM, `native = NativeUse.Prefer`, the default, runs on the native library where it loads and falls back to
`java.nio` of the JDK where it does not, such as on a platform without an artifact or a Linux older than the glibc and
libstdc++ of Ubuntu 22.04, which the Linux libraries are built on. The fallback is silent; read
`disk.capabilities.backend` to see it, or declare `native = NativeUse.Require` to refuse it with a `FileException`
(`FileError.Unsupported`). `NativeUse.Never` runs on the JDK even where the library loads. Under the JDK,
`confined { }` opens entries relative to the open directory through `SecureDirectoryStream` where the JDK has one, on
Linux and macOS (`isAccessConfined`), but creates directories and links by path; on Windows it works by path
throughout. A move without `overwrite()` never replaces its target: it is one rename that refuses an existing entry.
On a Linux file system without `RENAME_NOREPLACE` a regular file is linked into place and its old name removed, while
a directory or a link fails with `FileError.Unsupported`. Under the JDK, Windows renames without replacing for every
kind of entry; on Linux and macOS a file is linked into place, a directory is renamed over an empty directory it
reserved at its target, and a link is created anew there before the old one is removed, so a concurrent actor can at
worst lose an empty directory of their own, never a file, a link or a directory with entries.

## Storage directories

```kotlin
val directories = directories { application = "inventory" }
directories.path(StorageArea.Config)        // ~/.config/inventory, ~/Library/Application Support/inventory/config,
                                            // %APPDATA%\inventory\config
directories.systemPaths(StorageArea.Config) // $XDG_CONFIG_DIRS, /etc/xdg/inventory, %PROGRAMDATA%\inventory\config
directories.searchPaths(StorageArea.Data)   // the directory of the user first, then the shared ones

val settingsFile: HostPath = directories.path(StorageArea.Config).resolve("settings.yaml")
java.nio.file.Files.readString(settingsFile.toNioPath())     // no file system of Katalog needed
disk.file(settingsFile.toFilePath()).readText()              // or through katalog-files
```

`katalog-directories` only computes paths and needs no file system: it builds its `HostPath` on the `FilePath` of
`katalog-files` and reads no disk, so an application can use the directories of the operating system on their own.
It follows the XDG Base Directory specification on Linux and the BSDs, the conventions of macOS and of Windows, takes a
portable root or overrides, and has the areas `Config`, `Data`, `Cache`, `State`, `Logs` and `Runtime`. A variable such as `XDG_CONFIG_HOME` counts only when it is an absolute path;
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

Every operation answers with a `FileResult` of `katalog-core` that is either the value or a typed `FileFailure`, such as `NotFound`,
`AccessDenied`, `ConfinementBreach`, `LimitExceeded`, `Locked`, `Conflict`, `TimedOut` or `Unavailable`; expected
outcomes never throw. A path never leaves its mount, and access rules, ignore rules and limits are checked before a
provider sees a call. The snapshot keeps what the file system saw, change events arrive in batches and a subscriber that
falls behind gets `Resynchronized`, and every call of a provider runs with a timeout and a bulkhead.

- **Local disk** (`katalog-local`, JVM and Kotlin/Native): the provider works through the public API of
  `katalog-files` alone. It opens its root on the first call, resolves it to its real path, remembers it by its
  `FileKey` and refuses every later operation with `ConfinementBreach` once another directory has taken its place.
  Every operation runs in `confined { }` below the root, so replacing a directory with a link never redirects it on
  a confined backend; under the JDK fallback the limits of [Backends](#backends) apply, and on Windows, where the JDK
  resolves every path as text, the provider refuses every operation with `Unsupported` without the native library of
  `katalog-files` and logs that once. Links are followed only inside the root, or not at all. A whole file is
  written to a staging file created with owner-only permissions, flushed, renamed over its target and the directory
  flushed; `CreateNew` puts it into place without replacing, as a move without `overwrite()` does. Locks are locks
  of the operating system, taken by the identity of a file with a timeout. Appends go through a channel opened for
  appending, `O_APPEND` on POSIX and `FILE_APPEND_DATA` on Windows. Changes come from the watchers of
  `katalog-files`: inotify on Linux, FSEvents on macOS and `ReadDirectoryChangesW` on Windows on the JVM with the
  native library, the watch service of the JDK on Linux without it, inotify on `linuxX64`, and polling where the
  backend has no watcher of the operating system: on macOS under the JDK, on `macosArm64` and on `mingwX64`.
- **Archives** (`katalog-archive`): ZIP and JAR archives are read by an own reader and inflater in common code,
  on every target, through the provider the archive lies on and never staged on a disk. The central directory is
  checked against every local header, every entry against its CRC-32, and entries, sizes, the compression ratio and the
  nesting depth against limits; a hostile entry is skipped and reported: `ZipProvider.skipped` lists it, and a file
  system that opens the archive, for a mount or a path with `!/`, counts the entries left out in
  `Mount.skippedEntries` and reports their number, never their names, as `FileSystemEvent.EntriesSkipped`, as
  refusals of the reason `unsafe_entry` and as a debug record of the logger `access`.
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
them. A mount whose provider cannot append, one without `ProviderCapability.Append`, answers `Unsupported`; a path in
an archive and every other read-only mount is refused before that with `AccessDenied` and
`AccessRefusal.ReadOnlyMount`.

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
| `<logger>.watchers` | Watching and stopped (Info), failed and restarted (Warn), recovered (Info), given up (Error), lost track of changes and resynchronized (Warn, at the 1st, 2nd, 4th, … occurrence per mount), a hint of a path beyond the limits of the file system that was dropped (Debug) |
| `<logger>.access` | Denied operations, broken limits, refused names and the number of entries an opened archive left out (Debug), breaches of the confinement of a mount (Warn, at the 1st, 2nd, 4th, … occurrence) |
| `<logger>.appends` | Rotations (Info), failed rotations (Warn), the first appender of a mount that fails to close and the first failed timed flush (Warn, once) |
| `<logger>.health` | Degraded (Warn) and recovered (Info), the first failure of the event bus (Warn, once), rejected events (Debug, at powers of two) |
| `<logger>.resilience` | The bulkheads and timeouts of kontinuity behind every call of a provider |
| `<logger>.local` | The provider of the local disk: the first fallback from the native watcher to polling, watchers refused, failed or ended (Warn; a failed or ended watcher ends the hints of the provider, so the file system restarts it), watchers opened and the close of the provider (Debug), the first lock that fails to release (Warn, once), the first refusal of a disk that does not confine access (Warn, once) |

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
FilesContract { block -> disk.withTempDirectory { directory -> block(directory) } }.checks()
    .forEach { check -> test(check.toString()) { check.run() } }  // every backend of katalog-files, JVM and native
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

It needs JDK 25, CMake, Ninja, a C++ compiler (GCC or Clang on Linux, Clang on macOS, MSVC on Windows) and network
access: besides compilation with warnings as errors, the native library of `katalog-files` and the klibs of the native
targets, Detekt over main and test sources, the tests on the JVM, under Node.js and on the native target of the host,
the integration tests of the local disk and coverage, it runs Trivy, the standards audit and the Kreate assurance gate.
The build uses Gradle 9.9.4, Kotlin 2.5.0, Kreate 5.10.1 and Kore 3.4.1, and the pipeline runs kotlin-workflow v2.0.3.
[AGENTS.md](AGENTS.md) holds the rules every change follows and [CONTRIBUTING.md](CONTRIBUTING.md) how a change gets
in.

## License

Copyright 2026 Davils. Licensed under the [Apache License, Version 2.0](LICENSE).
