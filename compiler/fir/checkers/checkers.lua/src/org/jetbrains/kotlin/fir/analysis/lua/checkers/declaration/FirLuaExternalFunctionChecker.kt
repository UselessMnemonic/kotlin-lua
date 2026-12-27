/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.analysis.lua.checkers.declaration

import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.diagnostics.reportOn
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirNamedFunctionChecker
import org.jetbrains.kotlin.fir.analysis.diagnostics.FirErrors
import org.jetbrains.kotlin.fir.analysis.diagnostics.web.common.FirWebCommonErrors
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.declarations.hasAnnotation
import org.jetbrains.kotlin.fir.declarations.utils.isEffectivelyExternal
import org.jetbrains.kotlin.fir.expressions.FirPropertyAccessExpression
import org.jetbrains.kotlin.fir.references.toResolvedPropertySymbol
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

internal object FirLuaExternalFunctionChecker : FirNamedFunctionChecker(MppCheckerKind.Platform) {
    private val luaStatic = ClassId.topLevel(FqName("kotlin.lua.LuaStatic"))
    internal val definedExternally = CallableId(FqName("kotlin.lua"), Name.identifier("definedExternally"))

    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: FirNamedFunction) {
        val external = declaration.symbol.isEffectivelyExternal(context.session)
        if (declaration.hasAnnotation(luaStatic, context.session) && (!external || declaration.dispatchReceiverType == null)) {
            reporter.reportOn(declaration.source, FirErrors.UNSUPPORTED, "@LuaStatic requires an external member function.")
        }
        if (!external) return
        for (parameter in declaration.valueParameters) {
            val default = parameter.defaultValue ?: continue
            val reference = (default as? FirPropertyAccessExpression)?.calleeReference
            if (reference?.toResolvedPropertySymbol()?.callableId != definedExternally) {
                reporter.reportOn(default.source, FirWebCommonErrors.WRONG_DEFAULT_VALUE_FOR_EXTERNAL_FUN_PARAMETER)
            }
        }
    }
}
