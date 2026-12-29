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

package com.davils.katalog.files

import com.davils.katalog.files.internal.disk.WatchHandle
import com.davils.katalog.files.internal.disk.WatchLimits
import com.davils.katalog.files.internal.disk.errorOrNull
import com.davils.katalog.files.internal.disk.valueOrNull
import com.davils.knot.platform.Host
import com.davils.knot.platform.HostSystem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainInOrder
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val POLL_MILLIS: Long = 20
private const val PARENT_NAME: String = "parent"
private const val ROOT_NAME: String = "root"
private const val MOVED_NAME: String = "moved"
private const val SUB_NAME: String = "sub"
private const val FILE_NAME: String = "a.txt"
private val PATIENCE = 10.seconds
private val LIMITS = WatchLimits(capacity = 1_000, maxDirectories = 100, maxListEntries = 100)
private val isLinux: Boolean = Host.current.system == HostSystem.Linux
private val isPosixHost: Boolean = Host.current.system != HostSystem.Windows

private fun Disk.watching(directory: DiskDirectory, isRecursive: Boolean = true): WatchHandle {
    val opened = backend.watch(directory.path, isRecursive = isRecursive, limits = LIMITS)
    return checkNotNull(opened.valueOrNull())
}

private suspend fun WatchHandle.ending(meanwhile: suspend () -> Unit = {}): Pair<List<WatchEvent>, FileError?> {
    val events = ArrayList<WatchEvent>()
    val started = TimeSource.Monotonic.markNow()
    var error: FileError? = null
    while (error == null && started.elapsedNow() < PATIENCE) {
        meanwhile()
        val polled = next(POLL_MILLIS)
        events.addAll(polled.valueOrNull().orEmpty())
        error = polled.errorOrNull()
    }
    close()
    return events to error
}

private suspend fun Flow<Change>.endingAfter(action: suspend () -> Unit) = withTimeout(PATIENCE) {
    coroutineScope {
        val collected = async(start = CoroutineStart.UNDISPATCHED) { collect() }
        action()
        collected.await()
    }
}

class LostRootTest : FunSpec({
    onEveryBackend { disk ->
        context("a watch whose directory is gone") {
            listOf(true, false).forEach { isRecursive ->
                test("fails once it is deleted, recursive: $isRecursive").config(enabledIf = { isPosixHost }) {
                    disk.scratch { directory ->
                        val root = directory.created(ROOT_NAME)
                        val watch = watching(root, isRecursive)

                        root.delete()

                        watch.ending().second shouldBe FileError.NotFound
                    }
                }

                test("fails once it is moved away, recursive: $isRecursive").config(enabledIf = { isPosixHost }) {
                    disk.scratch { directory ->
                        val root = directory.created(ROOT_NAME)
                        val watch = watching(root, isRecursive)

                        root.moveTo(directory.directory(MOVED_NAME))

                        watch.ending().second shouldBe FileError.NotFound
                    }
                }
            }

            test("delivers what happened before it fails").config(enabledIf = { isLinux }) {
                disk.scratch { directory ->
                    val root = directory.created(ROOT_NAME)
                    val watch = watching(root)
                    val file = root.written(FILE_NAME)
                    file.delete()
                    root.delete()

                    val [events, error] = watch.ending()

                    error shouldBe FileError.NotFound
                    events shouldContainInOrder
                        listOf(WatchEvent.Created(file.path), WatchEvent.Deleted(file.path))
                }
            }

            test("delivers what happened before a directory below vanished with it").config(enabledIf = { isLinux }) {
                disk.scratch { directory ->
                    val root = directory.created(ROOT_NAME)
                    val watch = watching(root)
                    val sub = root.created(SUB_NAME)
                    sub.delete()
                    root.delete()

                    val [events, error] = watch.ending()

                    error shouldBe FileError.NotFound
                    events shouldContainInOrder
                        listOf(WatchEvent.Created(sub.path), WatchEvent.Deleted(sub.path))
                }
            }

            test("fails once a directory above it is moved away").config(enabledIf = { isPosixHost }) {
                disk.scratch { directory ->
                    val parent = directory.created(PARENT_NAME)
                    val watch = watching(parent.created(ROOT_NAME))

                    parent.moveTo(directory.directory(MOVED_NAME))

                    watch.ending().second shouldBe FileError.NotFound
                }
            }

            test("fails although it is still held open").config(enabledIf = { isPosixHost }) {
                disk.scratch { directory ->
                    val root = directory.created(ROOT_NAME)
                    val held = backend.openDirectory(root.path).valueOrNull()
                    val watch = watching(root)

                    root.delete()
                    val error = watch.ending().second

                    held?.close()
                    error shouldBe FileError.NotFound
                }
            }

            test("fails although another directory took its place").config(enabledIf = { isLinux }) {
                disk.scratch { directory ->
                    val root = directory.created(ROOT_NAME)
                    val watch = watching(root)

                    root.delete()
                    root.create()

                    watch.ending().second shouldBe FileError.NotFound
                }
            }

            test("fails although its files still change where it was moved").config(enabledIf = { isPosixHost }) {
                disk.scratch { directory ->
                    val root = directory.created(ROOT_NAME)
                    val watch = watching(root)
                    val moved = directory.directory(MOVED_NAME)

                    root.moveTo(moved)
                    val ending = watch.ending { moved.file(FILE_NAME).write(CONTENT) { fast() } }

                    ending.second shouldBe FileError.NotFound
                }
            }
        }

        context("the changes of a directory that is gone") {
            test("end with its failure").config(enabledIf = { isPosixHost }) {
                disk.scratch { directory ->
                    val root = directory.created(ROOT_NAME)

                    val failure = failing(FileError.NotFound) { root.changes().endingAfter { root.delete() } }

                    failure.operation shouldBe FileOperation.Watch
                }
            }

            test("end the changes of a file in it").config(enabledIf = { isPosixHost }) {
                disk.scratch { directory ->
                    val root = directory.created(ROOT_NAME)
                    val file = root.file(FILE_NAME)

                    failing(FileError.NotFound) { file.changes().endingAfter { root.delete() } }
                }
            }
        }
    }
})
