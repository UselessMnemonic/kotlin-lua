/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua

import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.dsl.*
import org.jetbrains.kotlin.gradle.internal.attributes.LuaAttributes
import org.jetbrains.kotlin.gradle.plugin.*
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinCompilationFactory
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinOnlyTargetPreset
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinTargetWithBinaries
import org.jetbrains.kotlin.gradle.plugin.mpp.legacyImplementationConfigurationName
import org.jetbrains.kotlin.gradle.targets.lua.dsl.KotlinLuaTargetDsl
import org.jetbrains.kotlin.gradle.targets.lua.testing.registerTestTasks
import org.jetbrains.kotlin.gradle.tasks.Kotlin2LuaCompile
import org.jetbrains.kotlin.gradle.utils.copyAttributesTo
import org.jetbrains.kotlin.gradle.utils.newInstance
import org.jetbrains.kotlin.gradle.utils.projectStoredProperty
import org.jetbrains.kotlin.gradle.utils.registerKlibArtifact
import javax.inject.Inject

internal abstract class KotlinLuaTarget @Inject constructor(
    project: Project,
) : KotlinTargetWithBinaries<KotlinLuaCompilation, KotlinLuaBinaryContainer>(project, KotlinPlatformType.lua),
    KotlinLuaTargetDsl {
    override val binaries = KotlinLuaBinaryContainer(this)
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
        KotlinLuaCompilationFactory(forTarget)

    override fun createKotlinTargetConfigurator(): AbstractKotlinTargetConfigurator<KotlinLuaTarget> =
        object : KotlinOnlyTargetConfigurator<KotlinLuaCompilation, KotlinLuaTarget>(createTestCompilation = true) {
            override fun configureTarget(target: KotlinLuaTarget) {
                super.configureTarget(target)
                val main = target.compilations.getByName(KotlinCompilation.MAIN_COMPILATION_NAME)
                val compile = target.project.tasks.named(main.compileKotlinTaskName, Kotlin2LuaCompile::class.java)
                val apiElements = target.project.configurations.getByName(target.apiElementsConfigurationName)
                // Like Native, a Lua link consumes the full KLIB graph through the compile configuration.
                apiElements.extendsFrom(target.project.configurations.getByName(main.legacyImplementationConfigurationName))
                // Unpublished targets have no component usages for UserDefinedAttributesSetupAction to visit.
                target.project.launchInStage(KotlinPluginLifecycle.Stage.AfterEvaluateBuildscript) {
                    main.copyAttributesTo(target.project.providers, apiElements)
                    val sources = target.project.configurations.getByName(target.sourcesElementsConfigurationName)
                    main.copyAttributesTo(target.project.providers, sources)
                }
                apiElements.outgoing.registerKlibArtifact(compile.flatMap { it.outputFile }, target.project.name)
                target.registerTestTasks()
            }
        }
}

private val Project.luaPresets by projectStoredProperty {
    KotlinLuaTargetType.values().associateWith { KotlinLuaTargetPreset(this, it) }
}

internal fun Project.registerLuaTarget(
    name: String,
    type: KotlinLuaTargetType,
    configure: KotlinLuaTargetDsl.() -> Unit = {},
): KotlinLuaTarget =
    multiplatformExtension.presetFunctions.configureOrCreate(name, luaPresets.getValue(type), this, configure)
