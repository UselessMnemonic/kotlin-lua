/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.artifacts

import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.addToAssemble
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaTarget
import org.jetbrains.kotlin.gradle.utils.registerKlibArtifact

internal val KotlinLuaKlibArtifact = KotlinTargetArtifact { target, apiElements, _ ->
    if (target !is KotlinLuaTarget) return@KotlinTargetArtifact
    val mainCompilation = target.compilations.getByName(KotlinCompilation.MAIN_COMPILATION_NAME)

    // The compiler already produces a packed KLIB.
    val compileTask = mainCompilation.compileTaskProvider
    apiElements.outgoing.registerKlibArtifact(compileTask.flatMap { it.outputFile }, target.project.name)
    target.project.addToAssemble(compileTask)
}
