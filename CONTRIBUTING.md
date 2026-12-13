# Contributing to Katalog

Thank you for helping to build Katalog. This document explains how a change gets in. The binding rules for code,
tests and the build are in [AGENTS.md](AGENTS.md); read it before your first change.

## Code of Conduct

Everyone who takes part follows the [Code of Conduct](CODE_OF_CONDUCT.md).

## How to Contribute

1. Open an issue for anything larger than a small fix, so the approach can be agreed on first. Security problems
   are never reported as an issue; see [SECURITY.md](SECURITY.md).
2. Branch from `develop` and keep the change to one concern.
3. Run `./gradlew check` until it is green. It needs JDK 25, CMake, Ninja, a C++ compiler and network access.
4. Open a pull request against `develop` and describe what changed and why.

## Development Standards

### One command before you push

```bash
./gradlew check
```

It compiles with warnings as errors, builds the native library of `katalog-files` and the klibs of the native
targets, runs Detekt over the main and the test sources, the tests on the JVM, on Wasm and on the native target of
your host, the integration tests of the local disk, coverage, the API check, the license header check, the changelog
check, Trivy, the standards audit and the Kreate assurance gate. The pipeline runs the same check on Linux and
Windows, and on macOS for `develop`; what only macOS or Windows does is tested there. A pull request is only merged
when it is green.

### Security first

Every path, file name, link target, listing, archive and everything a caller declares may come from an attacker. A
change checks its input against `Limits` of Kore or a limit object such as `FileLimits`, `DiskLimits` or `ZipLimits`
before the work grows with it, shows untrusted text only through `SafeText`, never puts a path, a name of a file or
content into a log record and fails closed. It ships with tests that feed hostile input through every new sink.

### The public API is a gate

The `api` folder of every module records its binary API, for the JVM and, in the `.klib.api` file, for the Wasm and
the native targets. A deliberate change is recorded with
`./gradlew kreateApiDump`, gets an entry in [CHANGELOG.md](CHANGELOG.md) and, when it breaks compatibility, waits for
the next major version.

### Documentation

Every public declaration has KDoc with `@since`. Internal and private declarations have none, and there are no
other comments.

## Changing a Dependency

Every dependency, the classpath of `build-logic` included, is locked and verified. After changing
`gradle/libs.versions.toml`, refresh both and review what changed:

```bash
./gradlew kreateResolveAndLockAll :build-logic:dependencies --write-locks --write-verification-metadata pgp,sha256 --export-keys --no-configuration-cache
```

A new dependency other than a library of JetBrains or Davils needs the approval of a maintainer.

## Snapshots and Releases

`gradle.properties` holds the version in development. Every push to `develop` publishes it as a `-SNAPSHOT` to
`https://repo.davils.com/snapshots`. A release is the tag of that version without a `v`, such as `1.0.0`, pushed on a
commit of `main`; the pipeline signs it, publishes it to `https://repo.davils.com/releases` and attests it. A release
needs released versions of Kore, Knot, konfetti, kollect and kontinuity in the catalog, and the pipeline builds the
native libraries of `katalog-files` on a runner per platform before it publishes. `kreateReleaseGuard` refuses a tag
that does not equal the version, a tag on a commit outside `main` and a build with snapshot tooling, such as a Kreate
snapshot. Protect the tags `[0-9]*` with a GitHub tag ruleset so that only maintainers can push them. Before the tag,
the version gets its section in [CHANGELOG.md](CHANGELOG.md).

## Commit Messages

Conventional Commits in English with the module as scope, such as `feat(files): add DiskDirectory.sync` or
`fix(local): refuse a replaced root`. A breaking change is marked with `!` and a `BREAKING CHANGE:` footer.