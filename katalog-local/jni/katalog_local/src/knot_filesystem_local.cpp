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

#include "katalog/native/DirectBuffer.h"
#include "katalog/native/Errors.h"
#include "katalog/native/Guarded.h"
#include "katalog/native/NativeResult.h"
#include "katalog_local_jni.h"

#ifdef _WIN32
#include "katalog/filesystem/local/windows/DirectoryWatch.h"
#include "katalog/filesystem/local/windows/FileCalls.h"
#include "katalog/native/windows/WideText.h"

#include <cstdint>

using katalog::filesystem::local::windows::DirectoryWatch;
using katalog::filesystem::local::windows::FileCalls;
using katalog::filesystem::local::windows::OpenRequest;
using katalog::native::windows::WideText;

namespace {

constexpr std::uint32_t dispositionMask = 0xFFU;
constexpr unsigned objectAttributesShift = 8U;

}
#endif

#ifdef __APPLE__
#include "katalog/filesystem/local/darwin/EventStream.h"

#include <string>

using katalog::filesystem::local::darwin::EventStream;
#endif

using katalog::native::DirectBuffer;
using katalog::native::guarded;
using katalog::native::NativeResult;

namespace errors = katalog::native::errors;

#ifdef _WIN32

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_openRoot(
    JNIEnv* env, [[maybe_unused]] jclass type, jobject path, jint length) {
    return guarded([&]() -> jlong {
        const WideText root(DirectBuffer(env, path), length);
        if (!root.isValid() || root.get().empty()) {
            return NativeResult::error(errors::invalidArgument);
        }
        return FileCalls::openRoot(root.get());
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_openBeneath(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong parent, jobject name, jint nameLength, jint access, jint options,
    jint flags, jobject descriptor, jint descriptorLength) {
    return guarded([&]() -> jlong {
        const WideText child(DirectBuffer(env, name), nameLength);
        const WideText security(DirectBuffer(env, descriptor), descriptorLength);
        if (!child.isValid() || !security.isValid()) {
            return NativeResult::error(errors::invalidArgument);
        }
        const auto packed = static_cast<std::uint32_t>(flags);
        const OpenRequest request{
            .access = access,
            .disposition = static_cast<jint>(packed & dispositionMask),
            .options = options,
            .objectAttributes = static_cast<jint>(packed >> objectAttributesShift),
        };
        return FileCalls::openBeneath(parent, child.get(), request, security.get());
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_closeFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, jlong handle) {
    return FileCalls::close(handle);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_readFile(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jlong position, jobject buffer, jint length) {
    return FileCalls::read(handle, position, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_writeFile(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jlong position, jobject buffer, jint length) {
    return FileCalls::write(handle, position, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_flushFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, jlong handle) {
    return FileCalls::flush(handle);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_statFile(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jobject buffer) {
    return FileCalls::stat(handle, DirectBuffer(env, buffer));
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_identifyFile(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jobject buffer) {
    return FileCalls::identify(handle, DirectBuffer(env, buffer));
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_readDirectory(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jobject buffer, jint length, jboolean restart) {
    return FileCalls::readDirectory(handle, DirectBuffer(env, buffer), length, restart == JNI_TRUE);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_renameFile(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jlong targetParent, jobject name, jint nameLength,
    jboolean replaces) {
    return guarded([&]() -> jlong {
        const WideText target(DirectBuffer(env, name), nameLength);
        if (!target.isValid()) {
            return NativeResult::error(errors::invalidArgument);
        }
        return FileCalls::rename(handle, targetParent, target.get(), replaces == JNI_TRUE);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_disposeFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, jlong handle) {
    return FileCalls::dispose(handle);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_finalPath(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jobject buffer, jint length) {
    return FileCalls::finalPath(handle, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_readReparse(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jobject buffer, jint length) {
    return FileCalls::readReparse(handle, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_writeReparse(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jobject buffer, jint length) {
    return FileCalls::writeReparse(handle, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_lockFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jboolean exclusive) {
    return FileCalls::lock(handle, exclusive == JNI_TRUE);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_unlockFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, jlong handle) {
    return FileCalls::unlock(handle);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_setFileAttributes(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jint attributes) {
    return FileCalls::setAttributes(handle, attributes);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_currentUserSid(
    JNIEnv* env, [[maybe_unused]] jclass type, jobject buffer, jint length) {
    return FileCalls::currentUserSid(DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_ownerSid(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jobject buffer, jint length) {
    return FileCalls::ownerSid(handle, DirectBuffer(env, buffer), length);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_openWatch(
    JNIEnv* env, [[maybe_unused]] jclass type, jobject path, jint length, jint bufferBytes) {
    return guarded([&]() -> jlong {
        const WideText root(DirectBuffer(env, path), length);
        if (!root.isValid() || root.get().empty()) {
            return NativeResult::error(errors::invalidArgument);
        }
        return DirectoryWatch::open(root.get(), bufferBytes);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_readWatch(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jobject buffer, jint length, jint timeoutMillis) {
    const auto watch = DirectoryWatch::table().find(handle);
    if (watch == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    return watch->read(DirectBuffer(env, buffer), length, timeoutMillis);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_cancelWatch(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, jlong handle) {
    const auto watch = DirectoryWatch::table().find(handle);
    if (watch == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    return watch->cancel();
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_closeWatch(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, jlong handle) {
    const auto watch = DirectoryWatch::table().remove(handle);
    if (watch == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    static_cast<void>(watch->cancel());
    return NativeResult::of(0U);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_openStream(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jobject path,
    [[maybe_unused]] jint length, [[maybe_unused]] jint latencyMillis, [[maybe_unused]] jint queueBytes) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_readStream(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jobject buffer, [[maybe_unused]] jint length, [[maybe_unused]] jint timeoutMillis) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_cancelStream(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_closeStream(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle) {
    return NativeResult::error(errors::notSupported);
}

#endif

#ifdef __APPLE__

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_openRoot(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jobject path,
    [[maybe_unused]] jint length) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_openBeneath(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong parent,
    [[maybe_unused]] jobject name, [[maybe_unused]] jint nameLength, [[maybe_unused]] jint access,
    [[maybe_unused]] jint options, [[maybe_unused]] jint flags, [[maybe_unused]] jobject descriptor,
    [[maybe_unused]] jint descriptorLength) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_closeFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_readFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jlong position, [[maybe_unused]] jobject buffer, [[maybe_unused]] jint length) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_writeFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jlong position, [[maybe_unused]] jobject buffer, [[maybe_unused]] jint length) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_flushFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_statFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jobject buffer) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_identifyFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jobject buffer) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_readDirectory(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jobject buffer, [[maybe_unused]] jint length, [[maybe_unused]] jboolean restart) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_renameFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jlong targetParent, [[maybe_unused]] jobject name, [[maybe_unused]] jint nameLength,
    [[maybe_unused]] jboolean replaces) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_disposeFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_finalPath(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jobject buffer, [[maybe_unused]] jint length) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_readReparse(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jobject buffer, [[maybe_unused]] jint length) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_writeReparse(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jobject buffer, [[maybe_unused]] jint length) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_lockFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jboolean exclusive) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_unlockFile(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_setFileAttributes(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jint attributes) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_currentUserSid(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jobject buffer,
    [[maybe_unused]] jint length) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_LocalNative_ownerSid(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jobject buffer, [[maybe_unused]] jint length) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_openWatch(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jobject path,
    [[maybe_unused]] jint length, [[maybe_unused]] jint bufferBytes) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_readWatch(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle,
    [[maybe_unused]] jobject buffer, [[maybe_unused]] jint length, [[maybe_unused]] jint timeoutMillis) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_cancelWatch(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_closeWatch(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, [[maybe_unused]] jlong handle) {
    return NativeResult::error(errors::notSupported);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_openStream(
    JNIEnv* env, [[maybe_unused]] jclass type, jobject path, jint length, jint latencyMillis, jint queueBytes) {
    return guarded([&]() -> jlong {
        const auto bytes = DirectBuffer(env, path).bytes(length);
        if (bytes.data() == nullptr || bytes.empty()) {
            return NativeResult::error(errors::invalidArgument);
        }
        const std::string root(reinterpret_cast<const char*>(bytes.data()), bytes.size());
        if (root.find('\0') != std::string::npos) {
            return NativeResult::error(errors::invalidArgument);
        }
        return EventStream::open(root, latencyMillis, queueBytes);
    });
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_readStream(
    JNIEnv* env, [[maybe_unused]] jclass type, jlong handle, jobject buffer, jint length, jint timeoutMillis) {
    const auto stream = EventStream::table().find(handle);
    if (stream == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    return stream->read(DirectBuffer(env, buffer), length, timeoutMillis);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_cancelStream(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, jlong handle) {
    const auto stream = EventStream::table().find(handle);
    if (stream == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    stream->cancel();
    return NativeResult::of(0U);
}

JNIEXPORT jlong JNICALL Java_com_davils_katalog_local_internal_binding_WatchNative_closeStream(
    [[maybe_unused]] JNIEnv* env, [[maybe_unused]] jclass type, jlong handle) {
    const auto stream = EventStream::table().remove(handle);
    if (stream == nullptr) {
        return NativeResult::error(errors::badHandle);
    }
    stream->cancel();
    return NativeResult::of(0U);
}

#endif
