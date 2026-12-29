/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.backend.common.ModuleLoweringPass
import org.jetbrains.kotlin.backend.common.lower.LocalDeclarationPopupLowering
import org.jetbrains.kotlin.backend.common.lower.LocalDeclarationsLowering
import org.jetbrains.kotlin.backend.common.lower.StripTypeAliasDeclarationsLowering
import org.jetbrains.kotlin.backend.common.lower.UpgradeCallableReferences
import org.jetbrains.kotlin.backend.common.lower.inline.InlineCallCycleCheckerLowering
import org.jetbrains.kotlin.config.CommonConfigurationKeys
import org.jetbrains.kotlin.config.IrVerificationMode
import org.jetbrains.kotlin.config.additionalIrCheckers
import org.jetbrains.kotlin.config.disableIrCheckers
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaArrayConstructorLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaLateinitLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaPropertyLazyInitLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaBoxingLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaValueClassLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaReturnableBlockLowering
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaSharedVariablesLowering
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.inline.FunctionInlining
import org.jetbrains.kotlin.ir.inline.InlineFunctionResolverReplacingCoroutineIntrinsics
import org.jetbrains.kotlin.ir.inline.InlineMode
import org.jetbrains.kotlin.ir.validation.IrValidatorConfig
import org.jetbrains.kotlin.ir.validation.checkers.IrNestedOffsetRangeChecker
import org.jetbrains.kotlin.ir.validation.validateIr
import org.jetbrains.kotlin.ir.validation.withBasicChecks
import org.jetbrains.kotlin.lua.config.luaIntegerWidth
import org.jetbrains.kotlin.lua.config.luaLongAsNumber

private class LuaInlineFunctionResolver(context: LuaBackendContext) :
    InlineFunctionResolverReplacingCoroutineIntrinsics<LuaBackendContext>(context, InlineMode.ALL_INLINE_FUNCTIONS)

private class LuaFunctionInlining(context: LuaBackendContext) : FunctionInlining(context, LuaInlineFunctionResolver(context))

fun LuaBackendContext.lowerIr(modules: List<IrModuleFragment>) {
    val phases = listOf<ModuleLoweringPass>(
        StripTypeAliasDeclarationsLowering(this),
        InlineCallCycleCheckerLowering(this),
        UpgradeCallableReferences(this, upgradeSamConversions = false),
        LuaLateinitLowering(this),
        LuaPropertyLazyInitLowering(this),
        LuaArrayConstructorLowering(this),
        LuaFunctionInlining(this),
        LuaReturnableBlockLowering(this),
        LuaSharedVariablesLowering(this),
        LocalDeclarationsLowering(this),
        LocalDeclarationPopupLowering(this),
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
