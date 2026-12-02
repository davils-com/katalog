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

package com.davils.katalog.local

/**
 * How the local disk treats a symbolic link, a junction or another link of the file system below its root.
 *
 * Whatever the policy, a path is resolved name by name from an open handle of the root, never as a text the
 * operating system resolves, so swapping a directory for a link while an operation runs never redirects it. An error
 * of that resolution denies the operation. Removing, moving and reading a link always act on the link itself, and a
 * write of a whole file never replaces a link.
 *
 * @since 1.0.0
 */
public enum class SymbolicLinkPolicy {
    /**
     * A link is followed when its target lies below the same root; a link that leaves the root denies the operation.
     * Katalog resolves each link itself, at most [LocalLimits.MAX_LINK_HOPS] times per operation, and resolves its
     * target again from the root. The default.
     *
     * @since 1.0.0
     */
    FollowInsideRoot,

    /**
     * A link is never followed: an operation that would pass through a link is denied, and an operation that needs a
     * file or a directory refuses a link at its end.
     *
     * @since 1.0.0
     */
    DoNotFollow,

    /**
     * A link is followed wherever it points, also outside the root. Use it only for a root whose links are trusted,
     * because a link can then reach every file the process may read. Every hop still counts against
     * [LocalLimits.MAX_LINK_HOPS].
     *
     * @since 1.0.0
     */
    Follow,
}
