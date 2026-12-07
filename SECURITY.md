# Security Policy

## Supported Versions

Security fixes are released for the latest minor version of the current major release.

| Version | Supported |
|---------|-----------|
| 1.1.x   | Yes       |
| < 1.1   | No        |

## Reporting a Vulnerability

**Do not open a public issue for a security problem.**

Report it privately through GitHub's
[private vulnerability reporting](https://github.com/davils-com/katalog/security/advisories/new),
or by email to development@davils.com.

Please include:

- the affected Katalog version, module and target (JVM, or Wasm in which runtime),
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
  file,
- an archive whose entry is read outside the archive, whose limits can be exceeded, whose entry is served without its
  CRC being checked, or that makes Katalog use memory beyond `ZipLimits` and `ArchiveLimits`,
- a module other than `katalog-local` and `katalog-web` that touches storage, or a provider that touches it outside
  what the application mounted,
- a path, a name or a declaration that makes Katalog use memory or CPU beyond `FileLimits`, `FileSystemLimits` or
  `DirectoriesLimits`, or throw where its KDoc promises a typed result,
- untrusted text that reaches a message, an event or a `toString` unescaped, so it can forge log lines or control a
  terminal, or a line that `appendLine` writes with a line break or another control character in it,
- an append that writes outside the root of its mount, overwrites bytes that were flushed before, grows a file past
  `maxFileSize`, or a rotation that renames or deletes a file the access rules of its mount deny,
- a log record that carries a path, a name of a file, content or the pattern of an access rule, or the id of a
  principal or the message of a failure without its opt-in, and a logger that throws and changes the result of an
  operation, keeps a lock, a permit or a file open, or is called under a lock of Katalog,
- native code of `katalog-local` that uses a handle after it was closed, reads or writes outside a buffer, or throws
  across JNI.

The following are **not** vulnerabilities in Katalog:

- a vulnerability in the JDK, Node.js, the browser, the Kotlin standard library, Kore or Knot — report those to the
  respective project,
- a secret that an application keeps in Web Storage, which every script of the origin reads,
- an application that mounts a root it does not trust with `SymbolicLinkPolicy.Follow`,
- what a provider, an observer, a watcher or a logger of the application does with what it is handed.

## Known Limitations

- `katalog-local` confines operations without a race on Linux and macOS through `SecureDirectoryStream` and on
  Windows through native handles. A JDK without `SecureDirectoryStream` makes the provider refuse every operation as
  unsupported rather than fall back to paths. Creating a directory or a link on POSIX is staged and moved into place
  through handles; inside the root an empty directory can still be swapped by another process.
- A writer with `WriteMode.Replace` that lands between the claim and the commit of a `CreateNew` of another writer is
  overwritten; readers may see the empty placeholder of a `CreateNew` while it is written.
- Locks of the operating system are advisory on POSIX: a process that does not take them is not stopped. One table of
  locks is kept per process, because POSIX drops every lock of a file when any channel of the process on it closes.
- Disk calls of `katalog-local` run in the coroutine context the application gives the provider; without one they
  block the thread of the caller.
- The C++ of `katalog-local` is built and tested only on macOS and Windows runners; the provider works without it on
  Linux, and falls back to the watcher of the JDK where the native library cannot be loaded.
- `katalog-web` writes only where the browser offers `createWritable`; Safari before version 26 has none, so writes
  there are unsupported. Without `FileSystemHandle.move`, a move is a copy and a delete, which is not atomic.
- A part of a deflated entry of an archive is served from one entry inflated in memory per open archive, bounded by
  `ZipLimits.maxInMemorySize`.
- An append is weaker than a write of a whole file: a crash can lose what was not flushed and can cut the last append.
  On the local disk one append is one call with `O_APPEND`, or `FILE_APPEND_DATA` on Windows, up to one mebibyte per
  call there; appends of several processes never land inside each other. The origin private file system shows the
  appends of a channel only after a flush and commits them under a lock of the browser; a tab that writes the file
  without that lock can overwrite them.
- `follow` recognises a rotation by a smaller size or a new creation time; on a file system without creation times a
  new file that grew past the read position between two looks is read from that position, not from its start.
- `@DavilsInternal` is a compile-time opt-in, not an access boundary. Kotlin `internal` is public in JVM bytecode:
  Java code and reflection reach internal declarations through their mangled names. On the module path the
  `module-info` of each module exports only packages with public API; on the class path every class is reachable.

## Verifying a Release

Releases are published to `https://repo.davils.com/releases` and signed with the release key of Davils
(`36F578E8AD2D4391E0FA6C18154C625FAD370063`), so a consumer can pin it as a `trusted-key` in its own
`gradle/verification-metadata.xml`. A release also carries a signed build provenance attestation made by the GitHub
Actions run that built it:

```bash
gh attestation verify katalog-core-jvm-1.0.0.jar --repo davils-com/katalog --signer-repo davils-com/kotlin-workflow
```

Snapshots in `https://repo.davils.com/snapshots` are neither signed nor attested and are not meant for production.
