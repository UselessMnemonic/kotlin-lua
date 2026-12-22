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
import javax.inject.Inject

internal abstract class KotlinLuaTarget @Inject constructor(
    project: Project,
) : KotlinOnlyTarget<KotlinLuaCompilation>(project, KotlinPlatformType.lua),
    HasConfigurableKotlinCompilerOptions<KotlinLuaCompilerOptions> {
    override val compilerOptions: KotlinLuaCompilerOptions = project.objects.newInstance<KotlinLuaCompilerOptionsDefault>()
    override val publishable: Boolean get() = false
    override val kotlinComponents: Set<KotlinTargetComponent> get() = emptySet()
}

private class KotlinLuaTargetPreset(
    project: Project,
    private val dialect: LuaTarget,
    private val metadata: FileCollection,
) : KotlinOnlyTargetPreset<KotlinLuaTarget, KotlinLuaCompilation>(project) {
    override val name: String get() = "lua"
    override val platformType: KotlinPlatformType get() = KotlinPlatformType.lua

    override fun instantiateTarget(name: String): KotlinLuaTarget =
        project.objects.newInstance<KotlinLuaTarget>(project).apply {
            compilerOptions.luaTarget.set(dialect)
            compilerOptions.luaTarget.finalizeValue()
            LuaAttributes.forConsumer(attributes, dialect)
        }

    override fun createCompilationFactory(forTarget: KotlinLuaTarget): KotlinCompilationFactory<KotlinLuaCompilation> =
        KotlinLuaCompilationFactory(forTarget, metadata)

    override fun createKotlinTargetConfigurator(): AbstractKotlinTargetConfigurator<KotlinLuaTarget> =
        object : KotlinOnlyTargetConfigurator<KotlinLuaCompilation, KotlinLuaTarget>(createTestCompilation = true) {}
}

internal fun Project.registerLuaTarget(name: String, dialect: LuaTarget, metadata: FileCollection): KotlinLuaTarget {
    val targets = multiplatformExtension.targets
    require(name !in targets.names) { "Target '$name' already exists" }
    return KotlinLuaTargetPreset(this, dialect, metadata).createTargetInternal(name).also { targets.add(it) }
}
