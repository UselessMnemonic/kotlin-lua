/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.generators.arguments

import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.utils.Printer
import java.io.File

internal fun generateLuaTarget(
    apiDir: File,
    filePrinter: (targetFile: File, Printer.() -> Unit) -> Unit
) {
    val luaTargetFqName = FqName("org.jetbrains.kotlin.gradle.dsl.LuaTarget")
    filePrinter(fileFromFqName(apiDir, luaTargetFqName)) {
        generateDeclaration(
            modifiers = "enum class",
            type = luaTargetFqName,
            afterType = "(val target: String)",
            declarationKDoc = "@param target",
        ) {
            for (luaTarget in LuaTarget.entries) {
                println("/***/")
                println("${luaTarget.name}(\"${luaTarget.description}\"),")
            }
        }
    }
}
