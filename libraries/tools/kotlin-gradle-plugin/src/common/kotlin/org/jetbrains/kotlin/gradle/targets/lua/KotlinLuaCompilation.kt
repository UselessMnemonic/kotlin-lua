/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua

import org.gradle.api.Project
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptionsDefault
import org.jetbrains.kotlin.gradle.dsl.LuaTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.tasks.K2MultiplatformStructure
import org.jetbrains.kotlin.gradle.tasks.Kotlin2LuaCompile
import org.jetbrains.kotlin.gradle.utils.lowerCamelCaseName
import org.jetbrains.kotlin.gradle.utils.newInstance
import org.jetbrains.kotlin.utils.topologicalSort

internal fun Project.registerLuaCompilation(
    name: String,
    leaf: KotlinSourceSet,
    target: LuaTarget,
    libraries: FileCollection,
): TaskProvider<Kotlin2LuaCompile> {
    val options = objects.newInstance<KotlinLuaCompilerOptionsDefault>()
    options.luaTarget.convention(target)
    val taskName = lowerCamelCaseName("compile", "kotlin", name)
    val sourceSets = provider { topologicalSort(listOf(leaf)) { dependsOn }.asReversed() }
    val empty = files()
    return tasks.register(taskName, Kotlin2LuaCompile::class.java, options).apply {
        configure { task ->
            task.destinationDirectory.convention(layout.buildDirectory.dir("lua/$name"))
            task.libraries.from(libraries)
            task.source(sourceSets.map { sets -> sets.map { it.kotlin } })
            task.multiplatformStructure.defaultFragmentName.set(leaf.name)
            task.multiplatformStructure.fragments.set(sourceSets.map { sets ->
                sets.map { K2MultiplatformStructure.Fragment(it.name, it.kotlin, empty, empty) }
            })
            task.multiplatformStructure.refinesEdges.set(sourceSets.map { sets ->
                sets.flatMap { sourceSet ->
                    sourceSet.dependsOn.map { K2MultiplatformStructure.RefinesEdge(sourceSet.name, it.name) }
                }
            })
        }
    }
}
