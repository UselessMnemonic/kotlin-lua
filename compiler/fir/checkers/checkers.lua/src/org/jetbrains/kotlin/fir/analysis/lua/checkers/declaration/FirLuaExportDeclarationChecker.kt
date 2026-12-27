/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.analysis.lua.checkers.declaration

import org.jetbrains.kotlin.descriptors.Visibilities
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.diagnostics.reportOn
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirBasicDeclarationChecker
import org.jetbrains.kotlin.fir.analysis.checkers.isTopLevel
import org.jetbrains.kotlin.fir.analysis.diagnostics.FirErrors
import org.jetbrains.kotlin.fir.declarations.*
import org.jetbrains.kotlin.fir.declarations.utils.*
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName

internal object FirLuaExportDeclarationChecker : FirBasicDeclarationChecker(MppCheckerKind.Platform) {
    private val luaExport = ClassId.topLevel(FqName("kotlin.lua.LuaExport"))

    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: FirDeclaration) {
        if (declaration !is FirCallableDeclaration || !declaration.hasAnnotation(luaExport, context.session)) return
        val reason = when {
            !context.isTopLevel || declaration.visibility != Visibilities.Public || declaration.isExternal ->
                "@LuaExport requires a public, non-external top-level declaration."
            declaration is FirNamedFunction && (declaration.isInline || declaration.isSuspend) ->
                "Exporting inline or suspend functions is not supported yet."
            declaration is FirProperty && (declaration.getter?.isInline == true || declaration.setter?.isInline == true) ->
                "Exporting inline property accessors is not supported yet."
            else -> return
        }
        reporter.reportOn(declaration.source, FirErrors.UNSUPPORTED, reason)
    }
}
