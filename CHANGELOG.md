# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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
