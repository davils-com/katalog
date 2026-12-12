/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.davils.katalog.files.internal.disk

import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileOperation

private const val CREATE_DIRECTORY_FIRST: String =
    "Create the directory first with ensureExists(), or check it with exists()."
private const val TREE_LIMITS: String =
    "Raise maxWalkDepth or maxWalkEntries in limits { } of the Disk, or work on a smaller part of the tree."
private const val TEXT_TO_WRITE: String = "Remove unpaired surrogates from the text, or write the content as bytes."
private const val LONGER_WAIT: String =
    "Wait longer with withLock(timeout = ...) or a longer timeout in locks { } of the Disk, or use tryWithLock { } " +
        "to skip a file that is held."

internal object Remedies {
    private val general: Map<FileError, String> = mapOf(
        FileError.NotFound to "Check that the entry and every directory on the way to it exist.",
        FileError.AlreadyExists to "Delete the existing entry first, or choose another name.",
        FileError.NotDirectory to
            "The entry is no directory: ask disk.entry(path).resolve() for its type, or use disk.file(path).",
        FileError.IsDirectory to
            "The entry is a directory: use disk.directory(path), deleteRecursively() deletes it with its content.",
        FileError.NotEmpty to "Empty the directory first with clear(), or delete it with deleteRecursively().",
        FileError.NotLink to "The entry is no symbolic link: ask disk.entry(path).resolve() for its type.",
        FileError.AccessDenied to
            "Check the permissions of the entry and of the directories on the way, or run with rights that allow it.",
        FileError.LinkLoop to
            "Changes never follow links: work on the target that disk.link(path).target() names, or remove the circle.",
        FileError.Locked to
            "Another holder keeps a lock on the file: wait for it with withLock(timeout = ...) or try again later.",
        FileError.Busy to "Another program holds the entry open without sharing: close it there and try again.",
        FileError.NoSpace to
            "Free space on the file store or raise the quota; disk.store(path).usable tells what is left.",
        FileError.ReadOnlyStore to
            "The file store is mounted read-only: write to another store; disk.store(path).isReadOnly tells which.",
        FileError.CrossDevice to
            "The target lies on another file store: copy it with copyTo, or move with allowCopy().",
        FileError.NameTooLong to "Use a shorter name or path; most file systems take 255 bytes for one name.",
        FileError.InvalidPath to
            "Use a path of the style of this disk, as disk.file(), disk.directory() and path() build it.",
        FileError.ConfinementBreach to
            "Use a relative path without .. that stays inside the confined directory; links leading out are refused.",
        FileError.MalformedText to
            "The content is no UTF-8 text: read it as bytes with readBytes() or read { }.",
        FileError.LimitExceeded to "Raise the limit in limits { } of the Disk, or work on a smaller part.",
        FileError.Timeout to LONGER_WAIT,
        FileError.Closed to
            "The channel, lock or confined directory was closed: open a new one and use it only inside its block.",
        FileError.Unsupported to
            "This platform or backend does not offer the operation: check disk.capabilities before calling it.",
        FileError.Failed to "The operating system failed for another reason: systemCode holds its error code.",
    )

    private val specific: Map<Pair<FileError, FileOperation>, String> = mapOf(
        FileError.NotFound to FileOperation.Read to
            "Create the file first, or read it with readTextOrNull(), readBytesOrNull() or readTextOr { }.",
        FileError.NotFound to FileOperation.Write to
            "Create the parent directory first, or add createParents() to the write block.",
        FileError.NotFound to FileOperation.Append to
            "Create the parent directory first with disk.directory(path).ensureExists().",
        FileError.NotFound to FileOperation.Update to
            "Create the file first, for example with writeIfAbsent(), before it is updated.",
        FileError.NotFound to FileOperation.Create to
            "Create the parent directory first; create() and ensureExists() of a directory create every parent.",
        FileError.NotFound to FileOperation.Delete to "Use deleteIfExists() where the entry may already be gone.",
        FileError.NotFound to FileOperation.Copy to
            "Check that the source exists, and add createParents() to the copyTo block for a missing target directory.",
        FileError.NotFound to FileOperation.Move to
            "Check that the source exists, and add createParents() to the moveTo block for a missing target directory.",
        FileError.NotFound to FileOperation.Mirror to
            "Check that the source directory exists; a missing mirror is created.",
        FileError.NotFound to FileOperation.Link to
            "Check that the link exists, or create the directory it goes into first.",
        FileError.NotFound to FileOperation.List to CREATE_DIRECTORY_FIRST,
        FileError.NotFound to FileOperation.Walk to CREATE_DIRECTORY_FIRST,
        FileError.NotFound to FileOperation.Watch to CREATE_DIRECTORY_FIRST,
        FileError.NotFound to FileOperation.Inspect to
            "Check with exists() first, or use infoOrNull() where the entry may be missing.",
        FileError.NotFound to FileOperation.Change to "Check with exists() first; only an existing entry is changed.",
        FileError.NotFound to FileOperation.Open to
            "Add create() to the open block to create a missing file, or create its directory first.",
        FileError.NotFound to FileOperation.Lock to
            "Create the directory of the file first; withLock creates a missing file in it.",
        FileError.NotFound to FileOperation.Locate to
            "Set the variable of the environment that names the directory, such as HOME, USERPROFILE or TMPDIR.",
        FileError.AlreadyExists to FileOperation.Write to
            "Use ifExists(Existing.Replace) or ifExists(Existing.Keep) in the write block, or writeIfAbsent().",
        FileError.AlreadyExists to FileOperation.Create to
            "Use ensureExists() to accept an existing directory, or delete the entry in its place first.",
        FileError.AlreadyExists to FileOperation.Copy to
            "Add overwrite() or onConflict { } to the copyTo block to decide what happens to the existing target.",
        FileError.AlreadyExists to FileOperation.Move to
            "Add overwrite() to the moveTo block to replace the existing target.",
        FileError.AlreadyExists to FileOperation.Link to
            "Pass overwrite = true to replace the existing entry, or delete it first.",
        FileError.AlreadyExists to FileOperation.Open to
            "Use create() instead of createNew() in the open block to open an existing file.",
        FileError.NotEmpty to FileOperation.Delete to
            "Use deleteRecursively() to delete the directory with its content, or clear() to keep the directory.",
        FileError.NotEmpty to FileOperation.Move to
            "Only an empty directory is replaced: delete the target with deleteRecursively() first.",
        FileError.LinkLoop to FileOperation.Walk to
            "Set followLinks = false in the walk block, or remove the link that leads back up the tree.",
        FileError.LinkLoop to FileOperation.Inspect to
            "Remove the circle of links, or ask about the link itself with disk.link(path).",
        FileError.Locked to FileOperation.Lock to LONGER_WAIT,
        FileError.CrossDevice to FileOperation.Move to
            "Add allowCopy() to the moveTo block to copy and delete across file stores.",
        FileError.InvalidPath to FileOperation.Copy to
            "Copy to a path of the style of this disk that lies outside the source directory.",
        FileError.InvalidPath to FileOperation.Move to
            "Move to a path of the style of this disk outside the source; renameTo takes a single valid name.",
        FileError.InvalidPath to FileOperation.Create to
            "Use a prefix and a suffix that are parts of a name, each at most 64 characters long.",
        FileError.MalformedText to FileOperation.Write to TEXT_TO_WRITE,
        FileError.MalformedText to FileOperation.Append to TEXT_TO_WRITE,
        FileError.MalformedText to FileOperation.Update to TEXT_TO_WRITE,
        FileError.LimitExceeded to FileOperation.Read to
            "Raise maxReadSize or maxLineLength in limits { } of the Disk, or read the file in parts with read { }.",
        FileError.LimitExceeded to FileOperation.Update to
            "Raise maxReadSize in limits { } of the Disk; update reads the whole file.",
        FileError.LimitExceeded to FileOperation.List to "Raise maxListEntries in limits { } of the Disk.",
        FileError.LimitExceeded to FileOperation.Walk to TREE_LIMITS,
        FileError.LimitExceeded to FileOperation.Copy to TREE_LIMITS,
        FileError.LimitExceeded to FileOperation.Delete to TREE_LIMITS,
        FileError.LimitExceeded to FileOperation.Mirror to TREE_LIMITS,
        FileError.LimitExceeded to FileOperation.Move to TREE_LIMITS,
        FileError.LimitExceeded to FileOperation.Lock to
            "Release the locks no longer needed; one process holds at most 4096 locks.",
        FileError.LimitExceeded to FileOperation.Watch to
            "Raise maxWalkEntries or watchCapacity in limits { } of the Disk, or watch a smaller tree.",
        FileError.Unsupported to FileOperation.Change to
            "Check disk.capabilities: permissions and owners need hasPosixAttributes; setReadOnly works everywhere.",
        FileError.Unsupported to FileOperation.Configure to
            "Use NativeUse.Prefer, which takes the native library where it loads and java.nio elsewhere.",
        FileError.Unsupported to FileOperation.Link to
            "Windows creates symbolic links only in developer mode or with their right; some stores refuse hard links.",
    )

    fun of(error: FileError, operation: FileOperation): String = specific[error to operation] ?: general.getValue(error)
}
