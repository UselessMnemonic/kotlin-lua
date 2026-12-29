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
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaTargetType

/** Variant requirements, independent of the Gradle target name. Only producers can promise portability. */
internal object LuaAttributes {
    val dialect = Attribute.of("org.jetbrains.kotlin.lua.dialect", String::class.java)

    const val PORTABLE = "portable"

    fun setupAttributesMatchingStrategy(schema: AttributesSchema) {
        schema.attribute(dialect).compatibilityRules.add(PortableCompatibility::class.java)
    }

    fun forConsumer(attributes: AttributeContainer, target: KotlinLuaTargetType) {
        attributes.attribute(KotlinPlatformType.attribute, KotlinPlatformType.lua)
        attributes.attribute(dialect, target.targetName)
    }

    private class PortableCompatibility : AttributeCompatibilityRule<String> {
        override fun execute(details: CompatibilityCheckDetails<String>) {
            if (details.producerValue == PORTABLE) details.compatible()
        }
    }
}
