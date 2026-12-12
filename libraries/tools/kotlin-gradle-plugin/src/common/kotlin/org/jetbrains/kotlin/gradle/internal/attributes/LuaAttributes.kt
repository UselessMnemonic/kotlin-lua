/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.internal.attributes

import org.gradle.api.attributes.Attribute
import org.gradle.api.attributes.AttributeCompatibilityRule
import org.gradle.api.attributes.AttributeContainer
import org.gradle.api.attributes.AttributesSchema
import org.gradle.api.attributes.CompatibilityCheckDetails
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.lua.config.LuaTarget

/** Variant requirements, independent of the Gradle target name. Only producers can promise portability. */
internal object LuaAttributes {
    val dialect = Attribute.of("org.jetbrains.kotlin.lua.dialect", String::class.java)
    // TODO: Test portable host fallback and exact host precedence before enabling host-specific dependencies.
    val host = Attribute.of("org.jetbrains.kotlin.lua.host", String::class.java)

    const val PORTABLE = "portable"

    fun setupAttributesMatchingStrategy(schema: AttributesSchema) {
        for (attribute in listOf(dialect, host)) {
            schema.attribute(attribute).compatibilityRules.add(PortableCompatibility::class.java)
        }
    }

    fun forConsumer(attributes: AttributeContainer, target: LuaTarget, hostName: String = PORTABLE) {
        attributes.attribute(KotlinPlatformType.attribute, KotlinPlatformType.lua)
        attributes.attribute(dialect, target.description)
        attributes.attribute(host, hostName)
    }

    private class PortableCompatibility : AttributeCompatibilityRule<String> {
        override fun execute(details: CompatibilityCheckDetails<String>) {
            if (details.producerValue == PORTABLE) details.compatible()
        }
    }
}
