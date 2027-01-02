# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## Unreleased

### Fixed

- **A recursive watch of `katalog-files`, and with it the watcher of a mount of `katalog-local`, survives a directory that
  is deleted right after it was created**, as Git does in `.git` with every commit. A directory that vanished, or that a
  file replaced, before the watch had registered it ended the watch with `FileError.NotFound` or
  `FileError.NotDirectory`, lost the changes read with it and made the file system restart the watcher. It is now
  skipped and its changes are still reported, by inotify on the JVM and on `linuxX64`, by the watch service of the JDK
  and where the disk is polled. On Windows the watch service of the JDK also skips a directory that is refused with
  `FileError.AccessDenied` or `FileError.Failed` because it is being deleted. A broken limit and a directory that stays
  refused still end the watch.
- **A watch of `katalog-files` ends once its own directory is gone.** When the watched directory, or one above it, was
  deleted or moved away, inotify on the JVM and on `linuxX64` and the watch service of the JDK reported nothing and
  stayed silent for ever, or kept reporting changes of the moved directory under its old path. `changes()` of a directory
  and of a file now emits the changes that are left and fails with `FileError.NotFound`, as it did where the disk is
  polled. The watcher of a mount of `katalog-local` therefore restarts and, unless the directory comes back in time,
  gives up: the mount reports `WatcherState.Failed` with the cause `not_found` and its health is degraded.
- **The watching checks of the `ProviderContract` of `katalog-testing` wait for a hint at the path they change.** They
  took the first hint, so a provider of a disk failed them when the operating system still reported a change from before
  the watch, as FSEvents does on macOS.

## 2.0.2 - 2026-12-29

### Changed

- **Katalog builds on Kore 3.5.0, konfetti 2.1.2, kollect 3.1.0, knot 4.0.1, kontinuity 3.1.0, Kreate
  5.12.2 and the pipeline of kotlin-workflow 2.2.0.** The JVM variants of every module now declare `org.gradle.jvm.version` 25,
  so Gradle refuses Katalog on an older JDK when it resolves the dependencies and not at run time.
- On Kotlin/Native, Linux and macOS run the disk of `katalog-files` through the same code for errors, input and output,
  locks, listings and lookups. What the disk does is unchanged
  ([#5](https://github.com/davils-com/katalog/issues/5)).

### Fixed

- **`katalog-bom` manages the `-jvm` artifact of every module**, such as `com.davils:katalog-core-jvm`, so a Maven build
  that imports it needs no version of its own for them.
- Reading a JAR manifest and the names of a ZIP archive no longer turns a fatal error of the JVM, such as an
  `OutOfMemoryError`, into a corrupt archive or an invalid name; it reaches the caller.

## 2.0.1 - 2026-12-20

Two fixes of `katalog-files`: entries of a directory that may be entered but not listed, and a disk on the JDK that stays
free of native access.

### Fixed

- `katalog-files` reads, inspects, walks and copies an entry of a directory that may be entered but not listed, as
  `java.nio.file.Files` does. It opened the directory for listing before every operation, so a file in a directory of
  mode `0711` of another user, or one a macOS sandbox grants without its directory, failed with
  `FileError.AccessDenied`. Writes, deletions, moves and `confined { }` still need the right to list the directory.
- `access()` of an entry whose parent is missing answers that nothing is allowed, as documented, instead of failing
  with `FileError.NotFound`.
- `access()` answers `false` where the operating system refuses with `EPERM`, such as writing an immutable file on Linux
  or a directory a macOS sandbox withholds, instead of failing with `FileError.AccessDenied`.
- `Disk(context) { native = NativeUse.Never }` no longer loads the native library of `katalog-files`. It ran on the JDK
  but loaded the library first, so the JDK warned of native access on the standard error of every program.

## 2.0.0 - 2026-12-14

The disk as a library, every module on Kotlin/Native, and logging. `katalog-files` is new: the paths of the operating
system on every target and the disk with one API on the JVM, Linux, macOS and Windows, with handles bound to the disk,
safe defaults and a hardened native library for the JVM. Every module but `katalog-local` targets `linuxX64`,
`macosArm64` and `mingwX64` beside the JVM and Wasm, and `katalog-local` runs on `katalog-files` on the JVM and on
those three native targets. A file system and the local disk log to a logger of kore-kheck. This release also carries
everything prepared for 1.2.0, which was never released. Katalog builds on Kore 3.4.1, Knot 4.0.0, konfetti 2.1.1,
kollect 3.0.0 and kontinuity 3.0.0, with Kotlin 2.5.0, Gradle 9.9.4 and Kreate 5.10.1.

### Added

- **Kotlin/Native**: `katalog-files`, `katalog-directories`, `katalog-core`, `katalog-archive`, `katalog-web` and
  `katalog-testing` target `linuxX64`, `macosArm64` and `mingwX64` beside `jvm` and `wasmJs`; `katalog-local` targets
  the JVM and the same three native targets.
- `katalog-files`, a new module. `FilePath` is the path of the operating system on every target, Wasm included:
  absolute and relative paths of POSIX and Windows, drives, shares, drive-relative and rooted Windows paths, names,
  parents, subpaths, `startsWith` and `endsWith`, `resolve`, `resolveSibling`, `normalized()`, `relativeTo`, `/`,
  `stem`, `extension`, `withExtension`, `matches(glob)` and file URIs as RFC 8089 writes them, with the helpers
  `path("a", "b")`, `glob("**/*.kt")` and `String.toFilePath(style)`. The grammar is written by hand and bounded by
  `FileLimits`; it refuses NUL and unpaired surrogates, the device namespace of Windows and the names Windows reads as
  another file or a device, and paths compare by their exact text, also on Windows. The glob matcher runs in linear
  time and never builds a regular expression from its input.
- `katalog-files`: `Disk(context) { limits { }; locks { }; native = NativeUse.Prefer }` opens the local disk on the
  JVM and Kotlin/Native. `disk.file(path)`, `disk.directory(path)`, `disk.link(path)` and `disk.entry(path)` return the
  handles `DiskFile`, `DiskDirectory`, `DiskLink` and `DiskEntry` without I/O; `disk.home`, `disk.temp`,
  `disk.current`, `disk.roots` and `disk.store(path)` locate the disk, and one-off calls such as `disk.readText(path)`
  or `disk.copy(from, to)` are shortcuts on `disk`.
- `katalog-files`: a `DiskFile` reads with `readText`, `readBytes`, `readLines`, `lines()`, `read { source -> }`,
  their `…OrNull` and `readTextOr { }` forms, writes with `write(text) { createParents(); ownerOnly();
  ifExists(Existing.Fail); fast() }`, `write { sink -> }`, `writeLines`, `writeIfAbsent`, `append`, `appendLine`,
  `touch` and `update { old -> new }`, compares with `contentEquals` and `firstDifference`, locks with
  `withLock { }`, `tryWithLock { }` and `open { }` channels, and follows a log with `follow()`. Writes replace a file
  atomically and durably unless `fast()` is asked for, every limit is checked before the work starts and every wait
  for a lock is bounded by `LockPolicy.timeout`. `Source` and `Sink` come from kotlinx-io 0.9.3.
- `katalog-files`: a `DiskDirectory` creates with `create { ownerOnly() }` and `ensureExists()`, lists with `list`,
  `files`, `directories` and the flow `entries()`, walks with `walk { maxDepth; include(); exclude(); followLinks }`
  and `find(glob)`, adds up its `size()`, mirrors with `syncTo(mirror) { delete() }`, clears and deletes trees,
  flushes itself with `sync()`, and works in `confined { root -> }` relative to the opened directory, which never
  follows a link on the way.
- `katalog-files`: every handle copies with `copyTo { overwrite(); keepAttributes(); onConflict { } }`, moves with
  `moveTo { overwrite(); allowCopy() }`, renames with `renameTo`, and reads and changes its `info()`, `access()`,
  permissions (`permissions { owner(read, write) }`), times, owner and attributes of DOS. Changes never follow a
  link at the last name.
- `katalog-files`: `changes()` of a file or a directory emits `Change.Created`, `Modified`, `Deleted`, `Moved` and
  `Overflow`, from inotify on Linux, FSEvents on macOS and `ReadDirectoryChangesW` on Windows on the JVM with the
  native library, from inotify on `linuxX64`, and by polling elsewhere; `Moved` is reported where the backend pairs a
  rename, by the native watch of Windows and the polled watch.
- `katalog-files`: `withTempDirectory { }`, `withTempFile { }` and `tempDirectory().use { }` create temporary entries
  with unpredictable names, for their owner only on POSIX, and delete them afterwards.
- `katalog-files`: a failure throws a `FileException` with its `FileError`, the path escaped, the `FileOperation`, a
  constant English remedy and the code of the operating system; `attempt { }` returns a `FileResult` with
  `onSuccess`, `onFailure`, `getOrNull` and `getOrElse`.
- `katalog-files`: sizes as `DataSize` of Kore (`64.mebibytes`), `Permissions` with `permissions("rw-r-----")`, and
  the value types `FileInfo`, `FileKey`, `Store`, `Access` and `WalkEntry`.
- `katalog-files`: the backends `FilesBackend.Jdk` (`java.nio`), `JdkWithNative` (the JVM on the native library
  `katalog_files`: POSIX `*at` calls and locks of an open file description on Linux and macOS, the native API of
  Windows), `Posix` (Kotlin/Native on Linux and macOS) and `Windows` (`mingwX64`, through `ntdll` and `advapi32`
  from `System32`, taking the error of every call on a file from the status it returns, never from the last error of
  the thread, which Kotlin/Native may lose). `disk.capabilities` tells the backend, whether it confines access
  (`isAccessConfined`) and creation (`isConfined`) inside `confined { }`, has POSIX or DOS attributes and watches
  natively. On the JVM, `NativeUse.Prefer` falls back to the JDK where the library does not load, `NativeUse.Require`
  refuses that and `NativeUse.Never` always runs on the JDK.
- `katalog-files`: the native library is published as `katalog-files-linux-x86_64`, `katalog-files-linux-aarch64`,
  `katalog-files-macos-aarch64` and `katalog-files-windows-x86_64`, so macOS on Intel and Windows on ARM run on the JDK
  backend; the JVM publication of `katalog-files` names all of them as runtime dependencies,
  and the BOM lists them.
- `katalog-directories`: `HostPath.toFilePath()` hands a host path to `katalog-files`.
- `katalog-core`: `FileSystemBuilder.logging` and `logging { }` take a `FileSystemLogging`, built by
  `fileSystemLogging { logger; failures; arePrincipalsLogged; silence(scheme) }`, with `FailureLogging.Type` or
  `Full`. It defaults to `FileSystemLogging.None`, which writes nothing. A file system writes to the children
  `mounts`, `watchers`, `access`, `appends` and `health` of the logger: created and closed, mounts attached, refused
  and detached, watchers watching, failed, recovered, given up and stopped, rotations and failed rotations, the edges
  of its health, and the results it used to drop: a provider, an archive or an appender that fails to close, a lock
  that fails to release, a timed flush that fails and an event bus that throws. A watcher that starts watching or is
  stopped is logged at the info level, one that failed as a warning and one that gave up as an error. Denials, broken
  limits, refused names, the entries an opened archive left out and a hint of a path beyond the limits of the file
  system are logged at the debug level, breaches of the confinement at their occurrences that are a power of two, and
  so is a watcher that lost track of changes, because its provider asked for a resynchronisation or more changes
  arrived than it holds, as a warning with `katalog.watcher.cause` `Provider` or `Backlog`
  ([#1](https://github.com/davils-com/katalog/issues/1)).
- `katalog-core`: the file system hands its logger to the kontinuity environment of its mounts, so their bulkheads and
  timeouts write to the child `resilience`.
- `katalog-core`: `FileSystem.loggingFailures` counts how often the logger threw; a logger that throws, even a
  cancellation, never changes an operation.
- `katalog-local`: `LocalProviderBuilder.logging` takes the same setting. The provider writes to the child `local`:
  the first fallback from the native watcher to polling, watchers opened, refused, failed and ended, the first lock of
  the operating system that fails to release and its close; the fallback carries the watcher kind `Polling`, and the
  field `katalog.host.failure` of a refused or failed watcher and of a lock that fails to release carries the name of
  the `FileError` of `katalog-files`, such as `NotFound` or `AccessDenied`. `LocalProvider.loggingFailures` counts
  the failures of its logger.
- `katalog-testing`: `FilesContract(scratch).checks()` is the essential behaviour of a disk of `katalog-files` as a
  list of checks, run against the directories a `FilesScratch` hands in: writes, reads and appends, atomic
  replacement, creating, deleting, copying and moving, the depth of a walk, the confinement against `..` and links,
  locks, entries for their owner only and the error and remedy of a failure. It exists on the JVM and on
  Kotlin/Native, and `katalog-files` runs it against every backend.
- `katalog-core`: the entries an archive leaves out because their names are unsafe are visible for an archive the
  file system opens itself, for a mount of it or a path with `!/`. `ArchiveProvider` is the provider of an archive
  that tells `skippedEntries`; `Mount.skippedEntries` counts them for a mounted archive, and each opening reports
  their number, never their names, as `FileSystemEvent.EntriesSkipped`, as refusals of the reason `unsafe_entry` on
  `katalog.refusals` and as a debug record of the logger `access`. `ZipProvider` of `katalog-archive` is an
  `ArchiveProvider`.

### Changed

- **`katalog-local` is Kotlin Multiplatform** for the JVM, Linux (`linuxX64`), macOS (`macosArm64`) and Windows
  (`mingwX64`), without `wasmJs`, and works entirely through the public API of `katalog-files`: the root is opened as
  a `DiskDirectory`, every operation runs in `confined { }` below it, writes are staged next to their target, flushed,
  renamed and, under `Durability.Durable`, followed by `DiskDirectory.sync()`, appends open a channel for appending,
  locks are locks of the operating system through the process-wide table of `katalog-files`, and watches come from
  `changes()`. The DSL, the capabilities, the limits, the durability, the policy for links, the watcher preference,
  the violation codes, the reserved names, the events and the meters stay as they were.
- `katalog-local`: the root is opened on the first call, resolved to its real path once and remembered by the
  `FileKey` of its directory; every operation reopens it without following a link at its last name and is refused as
  a breach of the confinement when another directory has taken its place. A link that `SymbolicLinkPolicy.Follow`
  follows out of the root is resolved by the operating system from there on.
- `katalog-local`: `WatcherPreference.Native` watches through `DiskDirectory.changes` of `katalog-files`: inotify on
  Linux, FSEvents on macOS and `ReadDirectoryChangesW` on Windows on the JVM with the native library of
  `katalog-files`, and inotify on `linuxX64`. Where the backend has no watcher of the operating system, on
  `macosArm64`, on `mingwX64` and on macOS under the JDK, the disk is polled and the provider logs that fallback once.
  `WatcherPreference.Jdk` watches through the backend of `katalog-files` on `java.nio` alone and is unavailable on
  Kotlin/Native. A watch waits for its watcher in the coroutine context of the provider for at most 100 milliseconds
  at a time; an overflow of the watcher asks for a resync of the whole root. `LocalLimits.WATCH_BUFFER_BYTES` is no
  longer read, because the watchers of `katalog-files` size their buffers themselves.
- `katalog-local`: `LocalLimits.MAX_READ_LENGTH` no longer bounds a ranged read of the provider, which streams the
  range in chunks of the size the file system asks for and so never holds more than one chunk at a time.
- `katalog-local`: `WriteMode.CreateNew` stages the content and renames it into place without replacing, instead of
  claiming the name with an empty file first, so a reader never sees an empty placeholder.
- **`PathStyle` moves to `com.davils.katalog.files`** in `katalog-files`; `com.davils.katalog.directories.PathStyle`
  remains as a deprecated type alias. `katalog-directories` depends on `katalog-files`, and `HostPath` is built on
  `FilePath`: a Windows text whose first name holds a colon, such as `1:\Data`, is refused as `InvalidCharacter`
  instead of `NotAbsolute`, and a drive letter outside A to Z is no longer accepted where it upper-cases to one, such
  as the dotless i.
- `katalog-core` and `katalog-archive` compose names through `katalog-files` on every target, instead of
  `java.text.Normalizer` on the JVM and `String.normalize` on Wasm, so every target compares names by the same
  Unicode version, that of JDK 25.
- `katalog-directories` reads the home and the temporary directory of a native process from `HOME` and `TMPDIR`, or
  `USERPROFILE` and `TEMP` on Windows, with `/tmp` as the last resort on POSIX.
- `katalog-web` builds for the JVM and the native targets as well, where every binding of the browser answers that it
  is unavailable.
- `katalog-testing` builds on `katalog-files`.
- **Katalog builds on Kore 3.4.1, Knot 4.0.0, konfetti 2.1.1, kollect 3.0.0 and kontinuity 3.0.0**, which log through
  kore-kheck. An application that uses Katalog together with them moves to these versions as well.
- Kore 3.0.0 removed `contained`, so the offer of an event and the decoding of a line run through `isolated`.
- Katalog is built with Kotlin 2.5.0, Gradle 9.9.4 and Kreate 5.10.1 and needs Kotlin 2.5 or newer. Its Wasm tests
  run under Node.js 24.22.1.
- Katalog takes part in local development with Kreate: a build of Kore, Knot, konfetti, kollect or kontinuity
  installed with `kreateLocalPublish` on the same machine replaces the release. The pipeline runs kotlin-workflow
  v2.0.3, which removes the trust rule for local builds before every CI build, builds the native library on a runner
  per platform and runs the whole check on Linux and Windows, and on macOS for `develop`.

### Removed

- `katalog-local`: the native artifacts `katalog-local-macos-aarch64`, `katalog-local-macos-x86_64`,
  `katalog-local-windows-x86_64` and `katalog-local-windows-aarch64`, their constraints in the BOM, the C++ library of
  `katalog-local` and its own bindings of POSIX and Windows. The native code lives in `katalog-files-<platform>`.
- `katalog-directories`: the enum `com.davils.katalog.directories.PathStyle`; the deprecated type alias of the same
  name keeps source code compiling, but compiled code that refers to the old class needs a rebuild.

### Fixed

- A `CancellationException` that an event bus throws while it takes an event no longer ends the operation that
  emits it; it is contained and counted as a rejected event.
- `katalog-local`: a watch of the disk that fails, such as one whose tree passes
  `LocalLimits.MAX_WATCHED_DIRECTORIES`, or that ends no longer leaves the hints of `LocalProvider.watch` open and
  silent. The hints end with the failure, or end, so a file system restarts the watcher with its backoff, lists the
  mount again and, while the tree stays too large, reports the watcher as failed and its health as degraded.
- The documentation matches the behaviour again: the limits of a mount replace those of the file system completely,
  `Mount.isReadOnly` is the declared flag only, a resync of a provider ends in a refresh rather than in
  `FileEvent.Resynchronized`, a direct listing shows ignored entries, a lock of `katalog-files` covers the opened
  file rather than its path, the lengths of archive names and manifests count UTF-16 code units, the new logging API
  is `@since 2.0.0`, and `katalog-web` names Kotlin/Native where the browser is unavailable
  ([#2](https://github.com/davils-com/katalog/issues/2)).

### Security

- The native library `katalog_files` is C++20 with every warning as an error. On Linux it is built with GCC or Clang
  with `_FORTIFY_SOURCE=3`, or 2 on GCC before 12, `_GLIBCXX_ASSERTIONS`, the stack protector, control flow
  protection, full RELRO and a non-executable stack, on Ubuntu 22.04, so that it needs no glibc and no libstdc++ newer
  than the ones of that release; on macOS with Clang, `_FORTIFY_SOURCE=2` and the hardened libc++; on Windows with
  MSVC, control flow guard, Spectre mitigation, `/sdl`, CET or `/guard:signret` and clang-tidy.
- On every native target and on the JVM with the native library, `confined { }` creates entries relative to the open
  directory as well, so a swapped directory never redirects a creation; `FilesCapabilities.isConfined` tells it.
- `katalog-local` refuses every operation once another directory has taken the place of its root.
- Where the native library does not load, the JVM runs on `java.nio` of the JDK, which creates directories and links
  by path and, on Windows, resolves every path as text and reports no identity of a file. `SECURITY.md` lists what
  that weakens; `NativeUse.Require` refuses to run without the library.
- `katalog-local` refuses a disk whose backend does not confine access below its root, as katalog 1.x did: under the
  JDK on Windows without the native library of `katalog-files`, every operation fails with `FileFailure.Unsupported`
  and the provider logs that once at the warn level, instead of resolving every path as text. The new
  `FilesCapabilities.isAccessConfined` tells whether opening, reading, writing, renaming, deleting and inspecting
  inside `confined { }` work relative to the open directory; the JDK has it where it hands out a
  `SecureDirectoryStream`, on Linux and macOS.
- A move without `overwrite()`, `writeIfAbsent`, `Existing.Fail` and `WriteMode.CreateNew` of `katalog-local` never
  replace an entry that appears at their target while they run. Where no rename without replacing exists, on a Linux
  file system that refuses `RENAME_NOREPLACE` and under the JDK on Linux and macOS, a regular file is hard linked at
  its target, which fails atomically on an existing entry, and its old name is removed, instead of checking the target
  before a rename that replaces; a file system without hard links fails with `FileError.Unsupported`, and so do a
  directory and a link on such a Linux file system. Under the JDK, Windows renames every kind of entry with
  `MoveFileEx` without `MOVEFILE_REPLACE_EXISTING`; on Linux and macOS a directory reserves its target with an
  exclusive `mkdir` and is renamed over that empty reservation, which is removed again on failure only while it is
  empty and keeps its `FileKey`, so a concurrent actor can at worst lose an empty directory of their own, and a link is
  created anew at its target before the old one is removed.

### Migration

- Move to the BOM `com.davils:katalog-bom:2.0.0`, and to Kore 3.4.1, Knot 4.0.0, konfetti 2.1.1, kollect 3.0.0 and
  kontinuity 3.0.0 where the application uses them directly. Build with Kotlin 2.5 or newer.
- Drop every `runtimeOnly` line and every constraint for `katalog-local-<platform>`. The native libraries come as
  `katalog-files-<platform>`, transitively through `katalog-files-jvm`, which `katalog-local` depends on; nothing is
  declared for them.
- Replace `import com.davils.katalog.directories.PathStyle` with `import com.davils.katalog.files.PathStyle`. The old
  name still compiles with a deprecation warning, and the IDE offers the replacement; recompile code built against
  1.x.
- Code that tells a refused Windows text by `HostPathProblem.NotAbsolute` also checks `InvalidCharacter` for a first
  name with a colon.
- `katalog-local` keeps its DSL. Expect these differences: it runs on Kotlin/Native as well; `WatcherPreference.Jdk`
  answers unavailable on Kotlin/Native; where no watcher of the operating system exists the disk is polled instead of
  watched by the JDK; a root that another directory replaces is refused with `ConfinementBreach`;
  `LocalLimits.WATCH_BUFFER_BYTES` and `LocalLimits.MAX_READ_LENGTH` have no effect;
  on Windows the JVM needs the native library of `katalog-files`, as 1.x needed its own.
- `katalog-files` is new in 2.0.0; nothing of it was released before, so there is no older API of it to migrate from.

## 1.1.0 - 2026-12-02

Streams for logs: an appender that writes only the appended bytes, rotation, and reading a file line by line or
following it.

### Added

- `katalog-core`: `FileSystem.appender(path) { flush; rotation { maxSize; keep } }` opens an `Appender` with `append`,
  `appendText`, `appendLine`, `flush` and `close`. It writes only the appended bytes, flushes by its `FlushPolicy`
  (`Every`, `EachAppend` or `OnClose`) and rotates `inventory.log` to `inventory.1.log` and so on before it passes
  `maxSize`. `appendLine` refuses a line break or another control character but the tab, so input cannot forge a line.
- `katalog-core`: `FileSystem.lines(path)` reads a file line by line as strict UTF-8, and `FileSystem.follow(path)`
  waits for appended lines like `tail -f` and follows a rotation or a truncation.
- `katalog-core`: the provider SPI `AppendableProvider` with `AppendChannel` and the capability
  `ProviderCapability.Append`; the memory provider implements it.
- `katalog-core`: `FileLimits.maxLineLength` (64 KiB by default) with `FileLimit.LineLength`,
  `FileSystemLimits.HARD_MAX_LINE_LENGTH` and `FileSystemLimits.MAX_ROTATED_FILES`.
- `katalog-core`: the event `FileSystemEvent.Rotated`; appends count in `katalog.bytes` with the direction `append`,
  and `katalog.operations` counts `open_appender`, `append`, `flush` and `rotate`.
- `katalog-local`: appends through the confined handle of the root, with `APPEND` on Linux and macOS and
  `FILE_APPEND_DATA` on Windows.
- `katalog-web`: appends to the origin private file system, committed at the end of the file on every flush under a
  lock of the browser.
- `katalog-testing`: the contract checks every provider that declares `ProviderCapability.Append`.

### Changed

- `katalog-local` brings its native libraries of macOS and Windows to the runtime of its consumers; the
  `runtimeOnly` lines for `katalog-local-<platform>` that 1.0.0 needed can go. The BOM lists those artifacts.
- `katalog-local` is a Java module of its own, `com.davils.katalog.local`, instead of an automatic module, so a modular
  consumer no longer suppresses `requires-automatic`.

## 1.0.0 - 2026-12-02

The first version of Katalog: the file system of Knot 1.4.0, moved out of Knot into a library of its own, for the JVM
and WebAssembly, built on Knot 2.0.0 and Kore 2.5.2 with Kreate 5.6.3.

### Added

- `katalog-directories`: the storage directories of every operating system after XDG on Linux and the BSDs and the
  conventions of macOS and Windows, with a portable root and overrides, as `HostPath`s that need no file system.
- `katalog-core`: the virtual file system of mounts and providers, with paths, archive layers, globs matched in linear
  time, typed `FileResult`s, a provider SPI with capabilities, a snapshot, batches of change events, access and ignore
  rules, limits, telemetry and a provider in memory.
- `katalog-local`: the local disk on the JVM, confined below its root without a race, with atomic and durable writes,
  locks of the operating system and the watchers of Linux, macOS (FSEvents) and Windows through a hardened C++ library
  published per platform.
- `katalog-archive`: ZIP and JAR archives as read-only mounts, read by an own reader and inflater in common code.
- `katalog-web`: the origin private file system of the browser as a provider and Web Storage with a prefix.
- `katalog-testing`: the contract every provider passes, a watch fake and a writer of valid and hostile ZIP archives.

### Changed

- **Everything that was named after Knot is named after Katalog.** Compared with `knot-filesystem-*` 1.4.0 of Knot,
  the artifacts are `katalog-*`, the packages and Java modules `com.davils.katalog.*`, the event topic and the prefix
  of the meters and violation codes `katalog`, the reserved names on storage start with `.katalog-` instead of
  `.knot-`, the default namespace of the origin private file system is `katalog.opfs:` instead of `knot.opfs:` and
  the default owner of the memory provider is `katalog`. An application that moves from Knot renames its imports and
  finds files, staged writes and browser storage that Knot wrote under the old names.
