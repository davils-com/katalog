# Security Policy

## Supported Versions

Security fixes are released for the latest minor version of the current major release.

| Version | Supported |
|---------|-----------|
| 2.0.x   | Yes       |
| < 2.0   | No        |

1.2.0 was prepared but never released; its changes ship with 2.0.0.

## Reporting a Vulnerability

**Do not open a public issue for a security problem.**

Report it privately through GitHub's
[private vulnerability reporting](https://github.com/davils-com/katalog/security/advisories/new),
or by email to development@davils.com.

Please include:

- the affected Katalog version, module and target (JVM with or without the native library of `katalog-files`, Wasm in
  which runtime, or the native target),
- a description of the impact — what an attacker gains,
- the steps to reproduce it, ideally as a minimal Kotlin snippet or test,
- any mitigation you are already aware of.

We acknowledge a report within three working days and agree on a disclosure date with you.

## Scope

Katalog is a library: it runs with the privileges of the application that uses it. It treats as untrusted every path,
file name, link target, listing, archive, value of Web Storage and message of another tab, every declaration of a mount
and what providers, observers, watchers and loggers of the application do.

The following are **in scope**:

- an operation of the file system that reads, writes, lists or links anything outside the root of its mount, follows
  a link against the policy of its mount, or succeeds after the check of its path failed,
- a write of a whole file that leaves a mix of old and new content after a crash, or a `CreateNew` that replaces a
  file outside the cases named under [Known Limitations](#known-limitations),
- an archive whose entry is read outside the archive, whose limits can be exceeded, whose entry is served without its
  CRC being checked, or that makes Katalog use memory beyond `ZipLimits` and `ArchiveLimits`,
- an operation of `katalog-files` inside `DiskDirectory.confined` that reads, writes, lists or links anything outside
  the confined directory or follows a link on the way, on a backend whose `FilesCapabilities.isConfined` is `true`, a
  change of an entry that follows a link at its last name, a write that is not atomic and durable without `fast()`, a
  temporary entry that another user can read on POSIX, or a disk that runs on another backend than
  `NativeUse.Require` or `NativeUse.Never` asks for,
- an operation of `katalog-local` that succeeds after another directory has taken the place of its root, outside the
  cases named under [Known Limitations](#known-limitations),
- a module other than `katalog-files`, `katalog-local` and `katalog-web` that touches storage, `katalog-files` touching
  a path its caller did not hand it, or a provider that touches storage outside what the application mounted,
- a path, a name or a declaration that makes Katalog use memory or CPU beyond `FileLimits`, `FileSystemLimits`,
  `DirectoriesLimits` or `DiskLimits`, or throw where its KDoc promises a typed result,
- untrusted text that reaches a message, an event or a `toString` unescaped, so it can forge log lines or control a
  terminal, or a line that `appendLine` writes with a line break or another control character in it,
- an append that writes outside the root of its mount, overwrites bytes that were flushed before, grows a file past
  `maxFileSize`, or a rotation that renames or deletes a file the access rules of its mount deny,
- a log record that carries a path, a name of a file, content or the pattern of an access rule, or the id of a
  principal or the message of a failure without its opt-in, and a logger that throws and changes the result of an
  operation, keeps a lock, a permit or a file open, or is called under a lock of Katalog,
- native code of `katalog-files`, the C++ library `katalog_files` or the Kotlin/Native backends, that uses a handle
  after it was closed, reads or writes outside a buffer, or throws across JNI.

The following are **not** vulnerabilities in Katalog:

- a vulnerability in the JDK, Node.js, the browser, the Kotlin standard library, Kore or Knot — report those to the
  respective project,
- a secret that an application keeps in Web Storage, which every script of the origin reads,
- an application that mounts a root it does not trust with `SymbolicLinkPolicy.Follow`,
- a guarantee that the fallback to `java.nio` of the JDK does not give where `FilesCapabilities` says so; an application
  that needs it checks `disk.capabilities` or declares `NativeUse.Require`,
- what a provider, an observer, a watcher or a logger of the application does with what it is handed.

## Native Libraries

On the JVM, `katalog-files` runs on its own C++ library, `katalog_files`, published per platform as
`katalog-files-<platform>` and loaded once per process. It is C++20, compiled with every warning as an error and
hardened by `cmake/Hardening.cmake`:

- **Linux** (GCC or Clang): `_FORTIFY_SOURCE=3`, or 2 on GCC before 12, `_GLIBCXX_ASSERTIONS`,
  `-fstack-protector-strong`, `-fcf-protection=full` on x86_64 and `-mbranch-protection=standard` on aarch64, hidden
  symbols, full RELRO (`-z relro -z now`) and a non-executable stack, and clang-tidy where it is installed. The
  libraries are built on Ubuntu 22.04, so they need no glibc and no libstdc++ newer than the ones of that release.
- **macOS** (Clang): `_FORTIFY_SOURCE=2`, the fast hardening mode of libc++, `-fstack-protector-strong` and
  `-mbranch-protection=standard` on arm64.
- **Windows** (MSVC only): `/sdl`, control flow guard, Spectre mitigation, `/DYNAMICBASE`, `/HIGHENTROPYVA` and
  `/NXCOMPAT`, CET shadow stacks on x64 and `/guard:signret` on arm64, the static runtime and clang-tidy.

Only primitives and direct buffers cross JNI; a handle is an index into a table with generations, never a pointer, and
the C++ never creates a Java object or calls back into Java. Kotlin/Native needs no C++: its backends call the
operating system through the platform libraries of Kotlin/Native.

Where the library does not load, such as on a platform without an artifact or a Linux whose glibc or libstdc++ is
older than the baseline, `NativeUse.Prefer`, the default, falls back to `java.nio` of the JDK without a message;
`disk.capabilities.backend` then reads `Jdk`. `NativeUse.Require` refuses to create the disk instead.

## Confinement

- `katalog-files` confines the operations inside `DiskDirectory.confined` to the open directory: every name is opened
  relative to it, `..`, absolute paths and links on the way fail, and reads do not follow a link at the last name. On
  the JVM with the native library and on every native target this holds for creating entries too: POSIX `*at` calls
  on Linux and macOS, `NtCreateFile` relative to the open directory on Windows (`isConfined` is `true`).
- `katalog-local` runs every operation inside `confined { }` below its root. It resolves the root to its real path
  once, remembers its `FileKey` and refuses every later operation with `ConfinementBreach` when the directory it
  opens is no longer that one, so a root that another process replaces, or whose ancestor it swaps, is never served.
- `katalog-local` runs only on a disk whose backend confines access below the root
  (`FilesCapabilities.isAccessConfined`). Where it does not, under the JDK on Windows without the native library of
  `katalog-files`, every operation fails with `FileFailure.Unsupported` and the provider logs that once, as katalog
  1.x refused to run without a confined disk.

## Known Limitations

- Under the fallback to `java.nio` of the JDK, `isConfined` is `false`. On Linux and macOS the JDK opens, reads,
  writes, renames, deletes and inspects entries relative to the open directory through `SecureDirectoryStream`
  (`isAccessConfined` is `true`), but creates directories and links, reads the target of a link, checks access, reads
  the attributes of an open file and changes an owner by path. On Windows the JDK has no `SecureDirectoryStream` and
  works by path throughout (`isAccessConfined` is `false`), so a concurrent change of the disk can redirect any
  operation inside `confined { }`; `katalog-local` refuses to run there. The native library is a runtime dependency
  of `katalog-files-jvm`; an application that must not run without it declares `NativeUse.Require` on its own disk.
- A move without `overwrite()`, `WriteMode.CreateNew` of `katalog-local` and `writeIfAbsent` of `katalog-files` never
  replace their target: they rename without replacing, atomically through `renameat2` with `RENAME_NOREPLACE` on
  Linux, `renameatx_np` with `RENAME_EXCL` on macOS and the native API on Windows. Where a Linux file system refuses
  that flag, a regular file is hard linked at its target, which fails atomically on an existing entry, and its old
  name is removed; a file system without hard links, a directory and a link fail there with `Unsupported`, instead of
  a check followed by a rename that could replace an entry created in between. Under the JDK fallback every step goes
  by path. On Windows the JDK renames with `MoveFileEx` without `MOVEFILE_REPLACE_EXISTING`, which refuses an existing
  entry atomically, for every kind of entry. On Linux and macOS a regular file is hard linked as above; a directory
  reserves its target with an exclusive `mkdir` and is renamed over that empty reservation, which `rename(2)` can only
  do to an empty directory, so a concurrent actor can at worst have an empty directory of their own replaced that took
  the place of the reservation, never a directory with entries, a file or a link; a failed rename removes the
  reservation only while it is still empty and has the `FileKey` it was created with. A symbolic link is created anew
  at its target, which fails atomically on an existing entry, and the old link is removed; if that fails, the new link
  is removed again while it keeps its `FileKey`.
- Locks of the operating system are advisory on POSIX: a process that does not take them is not stopped. One table of
  locks is kept per process in `katalog-files`, because POSIX drops every lock of a file when any channel of the
  process on it closes.
- Disk calls run in the coroutine context the application gives the `Disk` or the provider; without one they block
  the thread of the caller.
- Watches are polled where the backend has no watcher of the operating system: on Kotlin/Native for macOS and Windows,
  and on macOS under the JDK fallback. A poll can miss a change that is undone before the next look.
- What only macOS or Windows does, their backends, locks and watchers on the JVM and on Kotlin/Native, is tested only
  on the runners of the pipeline: Windows on every push to `develop` and `main` and on every tag, macOS on `develop`
  only, on an optional runner. Linux is tested locally and in CI.
- `katalog-web` writes only where the browser offers `createWritable`; Safari before version 26 has none, so writes
  there are unsupported. Without `FileSystemHandle.move`, a move is a copy and a delete, which is not atomic.
- A part of a deflated entry of an archive is served from one entry inflated in memory per open archive, bounded by
  `ZipLimits.maxInMemorySize`.
- An append is weaker than a write of a whole file: a crash can lose what was not flushed and can cut the last append.
  On the local disk one append is one call with `O_APPEND`, or `FILE_APPEND_DATA` on Windows; through the native
  library on the JVM one call writes at most one mebibyte, so a larger append, like a short write, takes more than one
  call, and the appends of another process can land between them. The origin private file system shows the appends of
  a channel only after a flush and commits them under a lock of the browser; a tab that writes the file without that
  lock can overwrite them.
- `FileSystem.follow` recognises a rotation by a smaller size or a new creation time; on a file system without creation
  times a new file that grew past the read position between two looks is read from that position, not from its start.
  `DiskFile.follow` of `katalog-files` recognises a replaced file by a changed `FileKey` and a truncation by a size
  below the read position; on a backend without a `FileKey`, the JDK on Windows, it notices a replaced file only once
  it is shorter than what was read.
- `@DavilsInternal` is a compile-time opt-in, not an access boundary. Kotlin `internal` is public in JVM bytecode:
  Java code and reflection reach internal declarations through their mangled names. On the module path the
  `module-info` of each module exports only packages with public API; on the class path every class is reachable.

## Verifying a Release

Releases are published to `https://repo.davils.com/releases` and signed with the release key of Davils
(`36F578E8AD2D4391E0FA6C18154C625FAD370063`), so a consumer can pin it as a `trusted-key` in its own
`gradle/verification-metadata.xml`. A release also carries a signed build provenance attestation made by the GitHub
Actions run that built it:

```bash
gh attestation verify katalog-core-jvm-2.0.1.jar --repo davils-com/katalog --signer-repo davils-com/kotlin-workflow
```

Snapshots in `https://repo.davils.com/snapshots` are neither signed nor attested and are not meant for production.
