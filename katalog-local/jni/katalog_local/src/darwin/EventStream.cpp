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

#include "katalog/filesystem/local/darwin/EventStream.h"

#include "katalog/native/Errors.h"
#include "katalog/native/NativeResult.h"

#include <array>
#include <memory>
#include <span>
#include <string_view>

namespace katalog::filesystem::local::darwin {

using native::DirectBuffer;
using native::HandleTable;
using native::NativeResult;

namespace {

constexpr const char* queueLabel = "com.davils.katalog.fsevents";
constexpr double millisPerSecond = 1000.0;
constexpr FSEventStreamCreateFlags streamFlags =
    kFSEventStreamCreateFlagNoDefer | kFSEventStreamCreateFlagWatchRoot | kFSEventStreamCreateFlagFileEvents;
constexpr jint maxLatencyMillis = 60'000;
constexpr jint minQueueBytes = 64 * 1'024;
constexpr jint maxQueueBytes = 16 * 1'024 * 1'024;

class CoreFoundationRef final {
public:
    explicit CoreFoundationRef(CFTypeRef owned) noexcept : value(owned) {}
    ~CoreFoundationRef() {
        if (value != nullptr) {
            CFRelease(value);
        }
    }
    CoreFoundationRef(const CoreFoundationRef&) = delete;
    CoreFoundationRef& operator=(const CoreFoundationRef&) = delete;
    CoreFoundationRef(CoreFoundationRef&&) = delete;
    CoreFoundationRef& operator=(CoreFoundationRef&&) = delete;

    [[nodiscard]] CFTypeRef get() const noexcept {
        return value;
    }

private:
    CFTypeRef value;
};

}

EventStream::EventStream(std::size_t queueBytes) noexcept : queue(queueBytes) {}

EventStream::~EventStream() {
    if (stream != nullptr) {
        if (started) {
            FSEventStreamStop(stream);
        }
        FSEventStreamInvalidate(stream);
    }
    if (dispatch != nullptr) {
        dispatch_sync_f(dispatch, nullptr, &EventStream::drained);
    }
    if (stream != nullptr) {
        FSEventStreamRelease(stream);
    }
    if (dispatch != nullptr) {
        dispatch_release(dispatch);
    }
}

jlong EventStream::open(const std::string& path, jint latencyMillis, jint queueBytes) noexcept {
    const bool isUsable = !path.empty() && latencyMillis >= 0 && latencyMillis <= maxLatencyMillis &&
                          queueBytes >= minQueueBytes && queueBytes <= maxQueueBytes;
    if (!isUsable) {
        return NativeResult::error(native::errors::invalidArgument);
    }
    try {
        auto created = std::make_shared<EventStream>(static_cast<std::size_t>(queueBytes));
        if (!created->start(path, latencyMillis)) {
            return NativeResult::error(ENODEV);
        }
        const auto id = table().insert(std::move(created));
        if (!id.has_value()) {
            return NativeResult::error(native::errors::tooManyHandles);
        }
        return *id;
    } catch (...) {
        return NativeResult::error(native::errors::outOfMemory);
    }
}

HandleTable<EventStream>& EventStream::table() noexcept {
    static HandleTable<EventStream> streams;
    return streams;
}

jlong EventStream::read(const DirectBuffer& target, jint length, jint timeoutMillis) noexcept {
    if (!target.fits(length) || timeoutMillis < 0) {
        return NativeResult::error(native::errors::invalidArgument);
    }
    return queue.drain(target.bytes(length), timeoutMillis);
}

void EventStream::cancel() noexcept {
    queue.cancel();
}

bool EventStream::start(const std::string& path, jint latencyMillis) noexcept {
    dispatch = dispatch_queue_create(queueLabel, DISPATCH_QUEUE_SERIAL);
    const CoreFoundationRef text(
        CFStringCreateWithBytes(kCFAllocatorDefault, reinterpret_cast<const UInt8*>(path.data()),
                                static_cast<CFIndex>(path.size()), kCFStringEncodingUTF8, false));
    if (dispatch == nullptr || text.get() == nullptr) {
        return false;
    }
    std::array<const void*, 1> values{text.get()};
    const CoreFoundationRef paths(CFArrayCreate(kCFAllocatorDefault, values.data(), 1, &kCFTypeArrayCallBacks));
    if (paths.get() == nullptr) {
        return false;
    }
    FSEventStreamContext context{
        .version = 0, .info = this, .retain = nullptr, .release = nullptr, .copyDescription = nullptr};
    const auto latency = static_cast<CFAbsoluteTime>(latencyMillis) / millisPerSecond;
    stream =
        FSEventStreamCreate(kCFAllocatorDefault, &EventStream::onEvents, &context, static_cast<CFArrayRef>(paths.get()),
                            kFSEventStreamEventIdSinceNow, latency, streamFlags);
    if (stream == nullptr) {
        return false;
    }
    FSEventStreamSetDispatchQueue(stream, dispatch);
    started = FSEventStreamStart(stream) != 0U;
    return started;
}

void EventStream::onEvents([[maybe_unused]] ConstFSEventStreamRef source, void* info, size_t count, void* paths,
                           const FSEventStreamEventFlags* flags, const FSEventStreamEventId* ids) noexcept {
    auto* const self = static_cast<EventStream*>(info);
    const std::span<char* const> pathList(static_cast<char* const*>(paths), count);
    const std::span<const FSEventStreamEventFlags> flagList(flags, count);
    const std::span<const FSEventStreamEventId> idList(ids, count);
    for (std::size_t index = 0; index < count; ++index) {
        self->queue.push(flagList[index], idList[index], std::string_view(pathList[index]));
    }
}

void EventStream::drained([[maybe_unused]] void* context) noexcept {}

}
