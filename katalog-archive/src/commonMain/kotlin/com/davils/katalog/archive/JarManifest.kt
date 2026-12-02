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

package com.davils.katalog.archive

import com.davils.katalog.archive.internal.ManifestParser
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableMap

/**
 * The manifest of a JAR file, `META-INF/MANIFEST.MF`, as [parse] reads it.
 *
 * Attribute names are compared without regard to letter case, as the JAR specification demands: [get] finds
 * `Main-Class` under `main-class` as well. When a section names an attribute twice, the later value wins under the
 * first spelling, as on the JVM; named sections of the same name are merged the same way. Values may come from an
 * untrusted archive and are returned as they are: a caller that shows one escapes it.
 *
 * @since 1.0.0
 */
@OptIn(DavilsInternal::class)
public class JarManifest internal constructor(
    mainAttributes: Map<String, String>,
    sections: Map<String, Map<String, String>>,
) {
    /**
     * The attributes of the main section under the spelling they first appear in, in no particular order.
     *
     * @since 1.0.0
     */
    public val mainAttributes: Map<String, String> = mainAttributes.immutableMap()

    /**
     * The named sections by the value of their `Name` attribute, each with its attributes except `Name`.
     *
     * @since 1.0.0
     */
    public val sections: Map<String, Map<String, String>> =
        sections.mapValues { (_, attributes) -> attributes.immutableMap() }.immutableMap()

    /**
     * The `Main-Class` attribute, or `null`.
     *
     * @since 1.0.0
     */
    public val mainClass: String? get() = get(MAIN_CLASS)

    /**
     * The `Implementation-Title` attribute, or `null`.
     *
     * @since 1.0.0
     */
    public val implementationTitle: String? get() = get(IMPLEMENTATION_TITLE)

    /**
     * The `Implementation-Version` attribute, or `null`.
     *
     * @since 1.0.0
     */
    public val implementationVersion: String? get() = get(IMPLEMENTATION_VERSION)

    /**
     * The `Implementation-Vendor` attribute, or `null`.
     *
     * @since 1.0.0
     */
    public val implementationVendor: String? get() = get(IMPLEMENTATION_VENDOR)

    /**
     * The `Specification-Version` attribute, or `null`.
     *
     * @since 1.0.0
     */
    public val specificationVersion: String? get() = get(SPECIFICATION_VERSION)

    /**
     * The `Automatic-Module-Name` attribute, or `null`.
     *
     * @since 1.0.0
     */
    public val automaticModuleName: String? get() = get(AUTOMATIC_MODULE_NAME)

    /**
     * Whether the `Multi-Release` attribute is `true`, in any letter case.
     *
     * @since 1.0.0
     */
    public val isMultiRelease: Boolean get() = get(MULTI_RELEASE).equals(TRUE, ignoreCase = true)

    /**
     * The paths of the `Class-Path` attribute, split at spaces; empty without the attribute.
     *
     * @since 1.0.0
     */
    public val classPath: List<String>
        get() {
            val declared = get(CLASS_PATH).orEmpty()
            return declared.split(SPACE).filter(String::isNotEmpty)
        }

    private val facts: List<Any> get() = listOf(mainAttributes, sections)

    /**
     * Returns the attribute [name] of the main section, compared without regard to letter case.
     *
     * @param name the name of the attribute.
     * @return the value, or `null` if the main section has no such attribute.
     * @since 1.0.0
     */
    public operator fun get(name: String): String? = valueOf(mainAttributes, name)

    /**
     * Returns the attribute [name] of the named section [section], the name compared without regard to letter case.
     *
     * @param section the value of the `Name` attribute of the section, compared exactly.
     * @param name the name of the attribute.
     * @return the value, or `null` if there is no such section or attribute.
     * @since 1.0.0
     */
    public fun attribute(section: String, name: String): String? = sections[section]?.let { valueOf(it, name) }

    override fun equals(other: Any?): Boolean = other is JarManifest && facts == other.facts

    override fun hashCode(): Int = facts.hashCode()

    override fun toString(): String = "JarManifest(attributes=${mainAttributes.size}, sections=${sections.size})"

    private fun valueOf(attributes: Map<String, String>, name: String): String? =
        attributes.entries.firstOrNull { (key, _) -> key.equals(name, ignoreCase = true) }?.value

    /**
     * The names of the common attributes, the path of the manifest and its parser.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The attribute naming the class whose `main` method starts the JAR.
         *
         * @since 1.0.0
         */
        public const val MAIN_CLASS: String = "Main-Class"

        /**
         * The attribute naming the title of the implementation.
         *
         * @since 1.0.0
         */
        public const val IMPLEMENTATION_TITLE: String = "Implementation-Title"

        /**
         * The attribute naming the version of the implementation.
         *
         * @since 1.0.0
         */
        public const val IMPLEMENTATION_VERSION: String = "Implementation-Version"

        /**
         * The attribute naming the vendor of the implementation.
         *
         * @since 1.0.0
         */
        public const val IMPLEMENTATION_VENDOR: String = "Implementation-Vendor"

        /**
         * The attribute naming the version of the specification.
         *
         * @since 1.0.0
         */
        public const val SPECIFICATION_VERSION: String = "Specification-Version"

        /**
         * The attribute naming the module of a JAR without `module-info.class`.
         *
         * @since 1.0.0
         */
        public const val AUTOMATIC_MODULE_NAME: String = "Automatic-Module-Name"

        /**
         * The attribute that marks a multi-release JAR.
         *
         * @since 1.0.0
         */
        public const val MULTI_RELEASE: String = "Multi-Release"

        /**
         * The attribute listing further JARs of the class path.
         *
         * @since 1.0.0
         */
        public const val CLASS_PATH: String = "Class-Path"

        /**
         * The path of the manifest inside a JAR.
         *
         * @since 1.0.0
         */
        public const val PATH: String = "META-INF/MANIFEST.MF"

        private const val TRUE: String = "true"
        private const val SPACE: Char = ' '

        /**
         * Parses the text of a manifest.
         *
         * Lines end with CR LF, LF or CR; a line that starts with a space continues the previous one; a blank line
         * ends a section. A line without a valid attribute name, which consists of ASCII letters, digits, `-` and `_`
         * and is at most 70 characters long, is ignored, and so is a named section without a `Name` attribute.
         *
         * @param text the text of the manifest, decoded from UTF-8.
         * @param limits the limits of the manifest: [ZipLimits.maxManifestLength],
         * [ZipLimits.maxManifestSections] and [ZipLimits.maxManifestAttributes].
         * @return the manifest.
         * @throws IllegalArgumentException if the text exceeds one of the limits. The message names the limit and
         * never a part of the text.
         * @since 1.0.0
         */
        public fun parse(text: String, limits: ZipLimits = ZipLimits.DEFAULT): JarManifest =
            ManifestParser.parse(text, limits)
    }
}
