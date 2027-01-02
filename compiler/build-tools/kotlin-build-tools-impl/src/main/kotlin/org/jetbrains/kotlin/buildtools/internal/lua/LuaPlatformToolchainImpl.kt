/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.buildtools.internal.lua

import org.jetbrains.kotlin.buildtools.api.lua.LuaPlatformToolchain
import org.jetbrains.kotlin.buildtools.api.lua.operations.LuaKlibCompilationOperation
import org.jetbrains.kotlin.buildtools.api.lua.operations.LuaLinkingOperation
import org.jetbrains.kotlin.buildtools.internal.lua.operations.LuaKlibCompilationOperationImpl
import org.jetbrains.kotlin.buildtools.internal.lua.operations.LuaLinkingOperationImpl
import java.nio.file.Path

internal class LuaPlatformToolchainImpl(private val compilerVersion: String) : LuaPlatformToolchain {
    override fun luaLinkingOperationBuilder(klib: Path, destination: Path): LuaLinkingOperation.Builder =
        LuaLinkingOperationImpl(klib, destination)

    override fun luaKlibCompilationOperationBuilder(sources: List<Path>, destination: Path): LuaKlibCompilationOperation.Builder =
        LuaKlibCompilationOperationImpl(
            sources,
            destination,
            compilerVersion = compilerVersion
        )
}
