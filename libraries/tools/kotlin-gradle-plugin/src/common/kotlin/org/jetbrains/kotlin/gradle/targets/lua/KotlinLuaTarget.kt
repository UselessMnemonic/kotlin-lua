/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua

import org.gradle.api.Project
import org.gradle.api.file.FileCollection
import org.jetbrains.kotlin.gradle.dsl.*
import org.jetbrains.kotlin.gradle.internal.attributes.LuaAttributes
import org.jetbrains.kotlin.gradle.plugin.*
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinCompilationFactory
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinOnlyTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinOnlyTargetPreset
import org.jetbrains.kotlin.gradle.utils.newInstance
import org.jetbrains.kotlin.gradle.utils.projectStoredProperty
import javax.inject.Inject

internal abstract class KotlinLuaTarget @Inject constructor(
    project: Project,
) : KotlinOnlyTarget<KotlinLuaCompilation>(project, KotlinPlatformType.lua),
    HasConfigurableKotlinCompilerOptions<KotlinLuaCompilerOptions> {
    val binaries = KotlinLuaBinaryContainer(this)
    val commonMetadata = project.files()
    override val compilerOptions: KotlinLuaCompilerOptions = project.objects.newInstance<KotlinLuaCompilerOptionsDefault>()
    override val publishable: Boolean get() = false
    override val kotlinComponents: Set<KotlinTargetComponent> get() = emptySet()
}

private class KotlinLuaTargetPreset(
    project: Project,
    private val type: KotlinLuaTargetType,
) : KotlinOnlyTargetPreset<KotlinLuaTarget, KotlinLuaCompilation>(project) {
    override val name: String get() = type.targetName
    override val platformType: KotlinPlatformType get() = KotlinPlatformType.lua

    override fun instantiateTarget(name: String): KotlinLuaTarget =
        project.objects.newInstance<KotlinLuaTarget>(project).apply {
            compilerOptions.luaTarget.set(type.defaultCompilerTarget)
            compilerOptions.luaTarget.finalizeValue()
            LuaAttributes.forConsumer(attributes, type)
        }

    override fun createCompilationFactory(forTarget: KotlinLuaTarget): KotlinCompilationFactory<KotlinLuaCompilation> =
        KotlinLuaCompilationFactory(forTarget, forTarget.commonMetadata)

    override fun createKotlinTargetConfigurator(): AbstractKotlinTargetConfigurator<KotlinLuaTarget> =
        object : KotlinOnlyTargetConfigurator<KotlinLuaCompilation, KotlinLuaTarget>(createTestCompilation = true) {}
}

private val Project.luaPresets by projectStoredProperty {
    KotlinLuaTargetType.values().associateWith { KotlinLuaTargetPreset(this, it) }
}

internal fun Project.registerLuaTarget(name: String, type: KotlinLuaTargetType, metadata: FileCollection): KotlinLuaTarget =
    multiplatformExtension.presetFunctions.configureOrCreate(name, luaPresets.getValue(type), this) {
        commonMetadata.from(metadata)
    }
