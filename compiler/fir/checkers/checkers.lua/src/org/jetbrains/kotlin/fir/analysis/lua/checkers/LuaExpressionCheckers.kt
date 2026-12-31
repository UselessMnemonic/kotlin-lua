/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.analysis.lua.checkers

import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.diagnostics.reportOn
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.expression.*
import org.jetbrains.kotlin.fir.analysis.diagnostics.web.common.FirWebCommonErrors
import org.jetbrains.kotlin.fir.analysis.lua.checkers.declaration.FirLuaExternalFunctionChecker
import org.jetbrains.kotlin.fir.analysis.web.common.checkers.FirAbstractWebCheckerUtils
import org.jetbrains.kotlin.fir.analysis.web.common.checkers.expression.FirAbstractNativeRttiChecker
import org.jetbrains.kotlin.fir.analysis.web.common.checkers.expression.FirAbstractReifiedOnDeclarationWithoutRuntimeChecker
import org.jetbrains.kotlin.fir.declarations.utils.isEffectivelyExternal
import org.jetbrains.kotlin.fir.declarations.utils.isExternal
import org.jetbrains.kotlin.fir.expressions.FirPropertyAccessExpression
import org.jetbrains.kotlin.fir.references.toResolvedPropertySymbol
import org.jetbrains.kotlin.fir.symbols.FirBasedSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirRegularClassSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirValueParameterSymbol

private object LuaCheckerUtils : FirAbstractWebCheckerUtils() {
    override fun isNativeOrExternalInterface(symbol: FirBasedSymbol<*>, session: FirSession): Boolean =
        symbol is FirRegularClassSymbol && symbol.classKind == ClassKind.INTERFACE && symbol.isExternal
}

private object FirLuaDefinedExternallyChecker : FirPropertyAccessExpressionChecker(MppCheckerKind.Platform) {
    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(expression: FirPropertyAccessExpression) {
        val symbol = expression.calleeReference.toResolvedPropertySymbol() ?: return
        if (symbol.callableId != FirLuaExternalFunctionChecker.definedExternally) return
        val parameter = context.containingDeclarations.lastOrNull() as? FirValueParameterSymbol
        if (parameter?.containingDeclarationSymbol?.isEffectivelyExternal(context.session) != true) {
            reporter.reportOn(expression.source, FirWebCommonErrors.CALL_TO_DEFINED_EXTERNALLY_FROM_NON_EXTERNAL_DECLARATION)
        }
    }
}

object LuaExpressionCheckers : ExpressionCheckers() {
    override val propertyAccessExpressionCheckers: Set<FirPropertyAccessExpressionChecker> = setOf(FirLuaDefinedExternallyChecker)

    override val basicExpressionCheckers: Set<FirBasicExpressionChecker> =
        setOf(object : FirAbstractNativeRttiChecker(LuaCheckerUtils) {}, FirLuaReflectionApiCallChecker)

    override val functionCallCheckers: Set<FirFunctionCallChecker> = setOf(
        object : FirAbstractReifiedOnDeclarationWithoutRuntimeChecker(
            LuaCheckerUtils, FirWebCommonErrors.EXTERNAL_INTERFACE_AS_REIFIED_TYPE_ARGUMENT
        ) {}
    )
}
