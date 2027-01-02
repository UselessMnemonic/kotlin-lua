/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.artifacts

import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.PropertiesProvider.Companion.kotlinPropertiesProvider
import org.jetbrains.kotlin.gradle.plugin.addToAssemble
import org.jetbrains.kotlin.gradle.plugin.mpp.uklibs.consumption.uklibStateAttribute
import org.jetbrains.kotlin.gradle.plugin.mpp.uklibs.consumption.uklibStateDecompressed
import org.jetbrains.kotlin.gradle.plugin.mpp.uklibs.consumption.uklibViewAttribute
import org.jetbrains.kotlin.gradle.plugin.mpp.uklibs.publication.KmpPublicationStrategy
import org.jetbrains.kotlin.gradle.plugin.mpp.uklibs.publication.maybeCreateUklibApiElements
import org.jetbrains.kotlin.gradle.plugin.mpp.uklibs.publication.maybeCreateUklibRuntimeElements
import org.jetbrains.kotlin.gradle.plugin.mpp.uklibs.uklibFragmentPlatformAttribute
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaTarget
import org.jetbrains.kotlin.gradle.utils.registerKlibArtifact

internal val KotlinLuaKlibArtifact = KotlinTargetArtifact { target, apiElements, _ ->
    if (target !is KotlinLuaTarget) return@KotlinTargetArtifact
    val mainCompilation = target.compilations.getByName(KotlinCompilation.MAIN_COMPILATION_NAME)

    // The compiler already produces a packed KLIB.
    val compileTask = mainCompilation.compileTaskProvider
    val klib = compileTask.flatMap { it.outputFile }
    apiElements.outgoing.registerKlibArtifact(klib, target.project.name)
    target.project.addToAssemble(compileTask)

    if (target.project.kotlinPropertiesProvider.kmpPublicationStrategy == KmpPublicationStrategy.UklibPublicationInASingleComponentWithKMPPublication) {
        val attribute = target.uklibFragmentPlatformAttribute.convertToStringForPublicationInUmanifest()
        for (elements in listOf(target.project.maybeCreateUklibApiElements(), target.project.maybeCreateUklibRuntimeElements())) {
            val variant = elements.outgoing.variants.maybeCreate(attribute)
            variant.registerKlibArtifact(klib, mainCompilation.compilationName)
            variant.attributes.attribute(uklibStateAttribute, uklibStateDecompressed)
            variant.attributes.attribute(uklibViewAttribute, attribute)
        }
    }
}
