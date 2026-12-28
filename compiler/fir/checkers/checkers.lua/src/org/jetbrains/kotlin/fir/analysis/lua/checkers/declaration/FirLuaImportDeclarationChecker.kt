/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.analysis.lua.checkers.declaration

import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.diagnostics.reportOn
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirBasicDeclarationChecker
import org.jetbrains.kotlin.fir.analysis.checkers.isTopLevel
import org.jetbrains.kotlin.fir.analysis.diagnostics.FirErrors
import org.jetbrains.kotlin.fir.declarations.*
import org.jetbrains.kotlin.fir.declarations.utils.isExternal
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

internal object FirLuaImportDeclarationChecker : FirBasicDeclarationChecker(MppCheckerKind.Platform) {
    private val module = ClassId.topLevel(FqName("kotlin.lua.LuaModule"))
    private val qualifier = ClassId.topLevel(FqName("kotlin.lua.LuaQualifier"))

    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: FirDeclaration) {
        if (declaration !is FirFile && declaration !is FirMemberDeclaration) return
        val moduleAnnotation = declaration.getAnnotationByClassId(module, context.session)
        val qualifierAnnotation = declaration.getAnnotationByClassId(qualifier, context.session)
        val annotation = moduleAnnotation ?: qualifierAnnotation ?: return
        val path = qualifierAnnotation?.getStringArgument(Name.identifier("value"))
        val reason = when {
            path != null && path.split('.').any { it.isEmpty() } ->
                "'@LuaQualifier' contains an empty segment."
            declaration !is FirMemberDeclaration -> return
            !context.isTopLevel || !declaration.isExternal ->
                "Native import annotations require a top-level external declaration."
            moduleAnnotation != null && context.containingFileSymbol.hasAnnotation(module, context.session) ->
                "Cannot combine a declaration-level and a file-level '@LuaModule'."
            moduleAnnotation != null && declaration is FirProperty && declaration.isVar ->
                "A mutable property cannot bind a module value directly."
            else -> return
        }
        reporter.reportOn(annotation.source, FirErrors.UNSUPPORTED, reason)
    }
}
