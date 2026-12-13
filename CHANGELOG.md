# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## 2.0.0

The local disk as a library: `katalog-files` reads, writes, copies, watches and locks files on the disk of the
operating system with one API on the JVM, Linux, macOS and Windows, with handles bound to the disk and safe defaults.

### Added

- `katalog-files`: `Disk(context) { limits { }; locks { }; native = NativeUse.Prefer }` opens the local disk.
  `disk.file(path)`, `disk.directory(path)`, `disk.link(path)` and `disk.entry(path)` return the handles `DiskFile`,
  `DiskDirectory`, `DiskLink` and `DiskEntry` without I/O; `disk.home`, `disk.temp`, `disk.current`, `disk.roots` and
  `disk.store(path)` locate the disk, and one-off calls such as `disk.readText(path)` or `disk.copy(from, to)` are
  shortcuts on `disk`.
- `katalog-files`: a `DiskFile` reads with `readText`, `readBytes`, `readLines`, `lines()`, `read { source -> }`,
  their `…OrNull` and `readTextOr { }` forms, writes with `write(text) { createParents(); ownerOnly();
  ifExists(Existing.Fail); fast() }`, `write { sink -> }`, `writeLines`, `writeIfAbsent`, `append`, `appendLine`,
  `touch` and `update { old -> new }`, compares with `contentEquals` and `firstDifference`, locks with
  `withLock { }`, `tryWithLock { }` and `open { }` channels, and follows a log with `follow()`.
- `katalog-files`: a `DiskDirectory` creates with `create { ownerOnly() }` and `ensureExists()`, lists with `list`,
  `files`, `directories` and the flow `entries()`, walks with `walk { maxDepth; include(); exclude(); followLinks }`
  and `find(glob)`, adds up its `size()`, mirrors with `syncTo(mirror) { delete() }`, clears and deletes trees, and
  works in `confined { root -> }` relative to the opened directory, which never follows a link on the way.
- `katalog-files`: every handle copies with `copyTo { overwrite(); keepAttributes(); onConflict { } }`, moves with
  `moveTo { overwrite(); allowCopy() }`, renames with `renameTo`, and reads and changes its `info()`, `access()`,
  permissions (`permissions { owner(read, write) }`), times, owner and attributes of DOS. Changes never follow a
  link at the last name.
- `katalog-files`: `changes()` of a file or a directory emits `Change.Created`, `Modified`, `Deleted`, `Moved` and
  `Overflow`; `Moved` is reported where the backend pairs a rename, by the native watch of Windows and the polled
  watch.
- `katalog-files`: `withTempDirectory { }`, `withTempFile { }` and `tempDirectory().use { }` create private
  temporary entries with unpredictable names and delete them afterwards.
- `katalog-files`: a failure throws a `FileException` with its `FileError`, the path escaped, the `FileOperation`, a
  constant English remedy and the code of the operating system; `attempt { }` returns a `FileResult` with
  `onSuccess`, `onFailure`, `getOrNull` and `getOrElse`.
- `katalog-files`: sizes as `DataSize` of Kore (`64.mebibytes`), `Permissions` with `permissions("rw-r-----")`, and the value types `FileInfo`, `Store`, `Access` and
  `WalkEntry`.
- `katalog-files`: `FilePath` gains `path("a", "b")`, `/`, `stem`, `extension`, `withExtension`, `relativeTo`,
  `normalized()` and `matches glob("**/*.kt")`. The glob matcher runs in linear time and never builds a regular
  expression from its input.
- `katalog-files`: `DiskDirectory.sync()` flushes a directory itself, so that the entries created, renamed or deleted
  in it survive a crash of the operating system; inside `confined { }` it flushes through the open handle, and a
  file store that cannot flush a directory, such as NTFS, is left as it is.
- `katalog-testing`: `FilesContract(scratch).checks()` is the essential behaviour of a disk of `katalog-files` as a
  list of checks, run against the directories a `FilesScratch` hands in: writes, reads and appends, atomic
  replacement, creating, deleting, copying and moving, the depth of a walk, the confinement against `..` and links,
  locks, entries for their owner only and the error and remedy of a failure. It exists on the JVM and on
  Kotlin/Native, and `katalog-files` runs it against every backend.

### Changed

- Writes replace a file atomically and durably unless `fast()` is asked for, every limit is checked before the work
  starts and every wait for a lock is bounded by `LockPolicy.timeout`.
- `katalog-files` builds on kotlinx-io 0.9.3 for `Source` and `Sink`.
- **`katalog-local` is Kotlin Multiplatform** for the JVM, Linux (`linuxX64`), macOS (`macosArm64`) and Windows
  (`mingwX64`), without `wasmJs`, and works entirely through the public API of `katalog-files`: the root is opened as
  a `DiskDirectory`, every operation runs in `confined { }` below it, writes are staged next to their target, flushed,
  renamed and, under `Durability.Durable`, followed by `DiskDirectory.sync()`, appends open a channel for appending,
  locks are locks of the operating system through the process-wide table of `katalog-files`, and watches come from
  `changes()`. The DSL, the capabilities, the limits, the durability, the policy for links, the watcher preference,
  the violation codes, the reserved names, the events and the meters stay as they were. Migration: depend on
  `com.davils:katalog-local` as before; Gradle picks the variant of the target, and a JVM build receives the native
  library of `katalog-files` instead of one of its own.
- `katalog-local`: `WatcherPreference.Native` watches through `katalog-files`: inotify on Linux, FSEvents on macOS
  and `ReadDirectoryChangesW` on Windows, natively and on the JVM with the native library of `katalog-files`; where
  the backend has no watcher of the operating system, the disk is polled and the provider logs that fallback once.
  `WatcherPreference.Jdk` watches through the backend of `katalog-files` on `java.nio` alone and is unavailable on
  Kotlin/Native. A watch waits for its watcher in the coroutine context of the provider for at most 100 milliseconds
  at a time; an overflow of the watcher asks for a resync of the whole root. `LocalLimits.WATCH_BUFFER_BYTES` is no
  longer read, because the watchers of `katalog-files` size their buffers themselves.
- `katalog-local`: the record of the first fallback of the native watcher now reads "The native watcher is not
  available and the disk is polled instead; …" with the watcher kind `Polling`, and the field
  `katalog.host.failure` of a refused or stopped watcher and of a lock that fails to release carries the name of the
  `FileError` of `katalog-files`, such as `NotFound` or `AccessDenied`.
- `katalog-local`: the root is opened on the first call, resolved to its real path once and remembered by the identity
  of its directory; every operation reopens it without following a link and is refused as a breach of the
  confinement when another directory has taken its place. A link that `SymbolicLinkPolicy.Follow` follows out of the
  root is resolved by the operating system from there on.
- `katalog-testing` builds on `katalog-files`.

### Removed

- `katalog-local`: the native artifacts `katalog-local-macos-aarch64`, `katalog-local-macos-x86_64`,
  `katalog-local-windows-x86_64` and `katalog-local-windows-aarch64`, its C++ library and its own bindings of POSIX
  and Windows. The native code lives in `katalog-files-<platform>`, which `katalog-files` names as its runtime
  dependency; a build that declared a `katalog-local-<platform>` artifact or its constraint in the BOM drops it.

## 1.2.0 - 2026-12-07

Logging: a file system and the provider of the local disk write what changes their state to a logger of kore-kheck,
the logging API of Kore. Katalog builds on Kore 3.2.0, Knot 3.0.0, konfetti 2.0.0, kollect 2.0.0 and kontinuity
2.0.0.

### Added

- `katalog-core`: `FileSystemBuilder.logging` and `logging { }` take a `FileSystemLogging`, built by
  `fileSystemLogging { logger; failures; arePrincipalsLogged; silence(scheme) }`, with `FailureLogging.Type` or
  `Full`. It defaults to `FileSystemLogging.None`, which writes nothing. A file system writes to the children
  `mounts`, `watchers`, `access`, `appends` and `health` of the logger: created and closed, mounts attached, refused
  and detached, watchers watching, failed, recovered, given up and stopped, rotations and failed rotations, the edges
  of its health, and the results it used to drop: a provider, an archive or an appender that fails to close, a lock
  that fails to release, a timed flush that fails and an event bus that throws. Denials, broken limits and refused
  names are logged at the debug level, breaches of the confinement at their occurrences that are a power of two.
- `katalog-core`: the file system hands its logger to the kontinuity environment of its mounts, so their bulkheads and
  timeouts write to the child `resilience`.
- `katalog-core`: `FileSystem.loggingFailures` counts how often the logger threw; a logger that throws, even a
  cancellation, never changes an operation.
- `katalog-local`: `LocalProviderBuilder.logging` takes the same setting. The provider writes to the child `local`:
  the first fallback from the native watcher to the watcher of the JDK, watchers opened, refused and stopped, the
  first lock of the operating system that fails to release and its close. `LocalProvider.loggingFailures` counts the
  failures of its logger.

### Changed

- **Katalog builds on Kore 3.2.0, Knot 3.0.0, konfetti 2.0.0, kollect 2.0.0 and kontinuity 2.0.0**, which log through
  kore-kheck. An application that uses Katalog together with them moves to these versions as well.
- Kore 3.0.0 removed `contained`, so the offer of an event and the decoding of a line run through `isolated`.
- Katalog is built with Kotlin 2.5.0 and Kreate 5.7.2 and needs Kotlin 2.5 or newer. Its Wasm tests run under
  Node.js 24.22.1.
- Katalog takes part in local development with Kreate 5.7.2. A build of Kore, Knot, konfetti, kollect or kontinuity
  installed with `kreateLocalPublish` on the same machine replaces the release; the pipeline runs kotlin-workflow
  1.2.3, which removes the trust rule for local builds before every CI build.

### Fixed

- A `CancellationException` that an event bus throws while it takes an event no longer ends the operation that
  emits it; it is contained and counted as a rejected event.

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
