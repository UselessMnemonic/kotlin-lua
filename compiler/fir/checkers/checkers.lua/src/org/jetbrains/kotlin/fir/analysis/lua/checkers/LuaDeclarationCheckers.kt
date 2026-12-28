/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.analysis.lua.checkers

import org.jetbrains.kotlin.fir.analysis.checkers.declaration.DeclarationCheckers
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirBasicDeclarationChecker
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirClassChecker
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirNamedFunctionChecker
import org.jetbrains.kotlin.fir.analysis.lua.checkers.declaration.FirLuaExportDeclarationChecker
import org.jetbrains.kotlin.fir.analysis.lua.checkers.declaration.FirLuaExternalFunctionChecker
import org.jetbrains.kotlin.fir.analysis.lua.checkers.declaration.FirLuaInheritanceClassChecker
import org.jetbrains.kotlin.fir.analysis.lua.checkers.declaration.FirLuaImportDeclarationChecker

object LuaDeclarationCheckers : DeclarationCheckers() {
    override val basicDeclarationCheckers: Set<FirBasicDeclarationChecker> = setOf(FirLuaExportDeclarationChecker, FirLuaImportDeclarationChecker)
    override val classCheckers: Set<FirClassChecker> = setOf(FirLuaInheritanceClassChecker)
    override val namedFunctionCheckers: Set<FirNamedFunctionChecker> = setOf(FirLuaExternalFunctionChecker)
}
