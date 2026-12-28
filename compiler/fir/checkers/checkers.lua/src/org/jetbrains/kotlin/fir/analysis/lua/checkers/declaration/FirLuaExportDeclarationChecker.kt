/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.analysis.lua.checkers.declaration

import org.jetbrains.kotlin.descriptors.ClassKind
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
import org.jetbrains.kotlin.fir.symbols.impl.FirRegularClassSymbol
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

internal object FirLuaExportDeclarationChecker : FirBasicDeclarationChecker(MppCheckerKind.Platform) {
    private val luaStatic = ClassId.topLevel(FqName("kotlin.lua.LuaStatic"))
    private val luaExport = ClassId.topLevel(FqName("kotlin.lua.LuaExport"))
    private val luaIgnore = luaExport.createNestedClassId(Name.identifier("Ignore"))
    private val luaDefault = luaExport.createNestedClassId(Name.identifier("Default"))

    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: FirDeclaration) {
        if (declaration !is FirNamedFunction && declaration !is FirProperty && declaration !is FirRegularClass) return
        if (declaration is FirCallableDeclaration && declaration.hasAnnotation(luaStatic, context.session)) {
            val owner = context.containingDeclarations.lastOrNull() as? FirRegularClassSymbol
            val external = declaration is FirNamedFunction && declaration.symbol.isEffectivelyExternal(context.session)
            if (declaration.dispatchReceiverType == null || (!external && owner?.isCompanion != true)) {
                reporter.reportOn(declaration.source, FirErrors.UNSUPPORTED, "@LuaStatic requires an external member function or a companion member.")
            }
        }
        val direct = declaration.hasAnnotation(luaDefault, context.session)
        val named = declaration.hasAnnotation(luaExport, context.session)
        val ignored = declaration.hasAnnotation(luaIgnore, context.session)
        val eligible = context.isTopLevel && declaration.visibility == Visibilities.Public && !declaration.isExternal
        if (!named && !direct && (ignored || !eligible || !context.containingFileSymbol.hasAnnotation(luaExport, context.session))) return
        val reason = when {
            ignored -> "Cannot combine '@LuaExport.Ignore' with an explicit export."
            named && direct -> "Choose either '@LuaExport' or '@LuaExport.Default'."
            !eligible ->
                "@LuaExport requires a public, non-external top-level declaration."
            declaration is FirRegularClass && declaration.classKind == ClassKind.ANNOTATION_CLASS ->
                "Exporting annotation classes is not supported yet."
            declaration is FirRegularClass && declaration.isInlineOrValue && declaration.primaryConstructorIfAny(context.session)?.valueParameterSymbols?.size != 1 ->
                "Only single-field value classes can be exported."
            declaration is FirNamedFunction && (declaration.isInline || declaration.isSuspend) ->
                "Exporting inline or suspend functions is not supported yet."
            declaration is FirProperty && (declaration.getter?.isInline == true || declaration.setter?.isInline == true) ->
                "Exporting inline property accessors is not supported yet."
            else -> return
        }
        reporter.reportOn(declaration.source, FirErrors.UNSUPPORTED, reason)
    }
}
