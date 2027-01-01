/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.backend.common.ModuleLoweringPass
import org.jetbrains.kotlin.backend.common.lower.LocalDeclarationPopupLowering
import org.jetbrains.kotlin.backend.common.lower.LocalDeclarationsLowering
import org.jetbrains.kotlin.backend.common.lower.StripTypeAliasDeclarationsLowering
import org.jetbrains.kotlin.backend.common.lower.TailrecLowering
import org.jetbrains.kotlin.backend.common.lower.UpgradeCallableReferences
import org.jetbrains.kotlin.backend.common.lower.inline.InlineCallCycleCheckerLowering
import org.jetbrains.kotlin.backend.common.lower.inline.LocalClassesInInlineLambdasLowering
import org.jetbrains.kotlin.config.CommonConfigurationKeys
import org.jetbrains.kotlin.config.IrVerificationMode
import org.jetbrains.kotlin.config.additionalIrCheckers
import org.jetbrains.kotlin.config.disableIrCheckers
import org.jetbrains.kotlin.ir.backend.lua.lower.GenerateLuaTests
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaAnnotationImplementationLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaArrayConstructorLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaConstEvaluationLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaEnumIntrinsicsLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaLateinitLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaLocalDelegatedPropertiesLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaNothingValueExceptionLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaPropertyLazyInitLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaBoxingLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaValueClassLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaReturnableBlockLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaSharedVariablesLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaTailrecCapturesLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaSingleAbstractMethodLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaTypeOfLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.RemoveInlineDeclarationsWithReifiedTypeParametersLowering
import org.jetbrains.kotlin.ir.declarations.IrFunction
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.symbols.IrFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.util.fqNameWhenAvailable
import org.jetbrains.kotlin.ir.util.kotlinFqName
import org.jetbrains.kotlin.ir.inline.FunctionInlining
import org.jetbrains.kotlin.ir.inline.InlineFunctionResolverReplacingCoroutineIntrinsics
import org.jetbrains.kotlin.ir.inline.InlineMode
import org.jetbrains.kotlin.ir.inline.OuterThisInInlineFunctionsSpecialAccessorLowering
import org.jetbrains.kotlin.ir.validation.IrValidatorConfig
import org.jetbrains.kotlin.ir.validation.checkers.IrNestedOffsetRangeChecker
import org.jetbrains.kotlin.ir.validation.validateIr
import org.jetbrains.kotlin.ir.validation.withBasicChecks
import org.jetbrains.kotlin.lua.config.luaIntegerWidth
import org.jetbrains.kotlin.lua.config.luaLongAsNumber

@OptIn(UnsafeDuringIrConstructionAPI::class)
private class LuaInlineFunctionResolver(context: LuaBackendContext, modules: List<IrModuleFragment>, mode: InlineMode) :
    InlineFunctionResolverReplacingCoroutineIntrinsics<LuaBackendContext>(context, mode) {
    // The common resolver selects FIR stubs. Inlining needs the actual linked KLIB bodies.
    private val replacements = modules.flatMap { it.files }.flatMap { it.declarations }
        .filterIsInstance<IrSimpleFunction>().filter { it.isInline && it.kotlinFqName.parent().asString() == "kotlin.lua.internal" }
        .associateBy { it.kotlinFqName }

    override fun getFunctionDeclaration(symbol: IrFunctionSymbol): IrFunction? {
        val resolved = super.getFunctionDeclaration(symbol) ?: return null
        // Linked property symbols differ from the FIR getter seen by the common resolver.
        val property = (resolved as? IrSimpleFunction)?.correspondingPropertySymbol?.owner
        if (property?.fqNameWhenAvailable?.asString() == "kotlin.coroutines.coroutineContext") {
            return replacements.getValue(context.symbols.coroutineGetContext.owner.kotlinFqName)
        }
        if (resolved.body != null) return resolved
        return replacements[resolved.kotlinFqName] ?: resolved
    }
}

private class LuaFunctionInlining(context: LuaBackendContext, modules: List<IrModuleFragment>, mode: InlineMode) :
    FunctionInlining(context, LuaInlineFunctionResolver(context, modules, mode))

fun LuaBackendContext.lowerIr(modules: List<IrModuleFragment>) {
    val phases = listOf<ModuleLoweringPass>(
        StripTypeAliasDeclarationsLowering(this),
        GenerateLuaTests(this, modules),
        LuaAnnotationImplementationLowering(this, modules),
        InlineCallCycleCheckerLowering(this),
        UpgradeCallableReferences(this, upgradeSamConversions = false),
        LuaLateinitLowering(this),
        LuaPropertyLazyInitLowering(this),
        LuaSharedVariablesLowering(this),
        LocalClassesInInlineLambdasLowering(this),
        LuaArrayConstructorLowering(this),
        // As in JS, expose outer receiver reads from private helpers before creating accessors for non-private inline bodies.
        LuaFunctionInlining(this, modules, InlineMode.PRIVATE_INLINE_FUNCTIONS),
        OuterThisInInlineFunctionsSpecialAccessorLowering(this),
        LuaFunctionInlining(this, modules, InlineMode.ALL_INLINE_FUNCTIONS),
        LuaConstEvaluationLowering(this),
        RemoveInlineDeclarationsWithReifiedTypeParametersLowering(),
        LuaEnumIntrinsicsLowering(),
        LuaTypeOfLowering(this, modules),
        LuaReturnableBlockLowering(this),
        // Inlining may introduce new local classes that capture mutable variables from the call site.
        LuaSharedVariablesLowering(this),
        LuaTailrecCapturesLowering(this),
        TailrecLowering(this),
        LuaLocalDelegatedPropertiesLowering(this),
        LocalDeclarationsLowering(this),
        LocalDeclarationPopupLowering(this),
        LuaSingleAbstractMethodLowering(this),
        LuaNothingValueExceptionLowering(this, modules),
        LuaBoxingLowering(symbols, boxLong = configuration.luaIntegerWidth == 64 && !configuration.luaLongAsNumber),
        LuaValueClassLowering(),
    )
    for (phase in phases) {
        // A caller can inline a dependency body. Prepare all modules before advancing.
        for (module in modules) {
            phase.lower(module)
            if (diagnosticReporter.hasErrors) return
            verifyIr(module, phase)
        }
    }
}

private fun LuaBackendContext.verifyIr(module: IrModuleFragment, phase: ModuleLoweringPass) {
    val mode = configuration.get(CommonConfigurationKeys.VERIFY_IR, IrVerificationMode.NONE)
    if (mode == IrVerificationMode.NONE) return

    val checks = IrValidatorConfig(checkTreeConsistency = true, checkUnboundSymbols = true)
        .withBasicChecks()
        .withCheckersByName(configuration.additionalIrCheckers, listOf(IrNestedOffsetRangeChecker))
        .withoutCheckersByName(configuration.disableIrCheckers)
    validateIr(module, irBuiltIns, checks, diagnosticReporter, mode, "after ${phase.javaClass.simpleName}")
}
