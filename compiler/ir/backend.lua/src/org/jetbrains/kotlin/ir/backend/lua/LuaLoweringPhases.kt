/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.backend.common.ModuleLoweringPass
import org.jetbrains.kotlin.backend.common.lower.StripTypeAliasDeclarationsLowering
import org.jetbrains.kotlin.config.CommonConfigurationKeys
import org.jetbrains.kotlin.config.IrVerificationMode
import org.jetbrains.kotlin.config.additionalIrCheckers
import org.jetbrains.kotlin.config.disableIrCheckers
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.validation.IrValidatorConfig
import org.jetbrains.kotlin.ir.validation.checkers.IrNestedOffsetRangeChecker
import org.jetbrains.kotlin.ir.validation.validateIr
import org.jetbrains.kotlin.ir.validation.withBasicChecks

fun LuaBackendContext.lowerIr(module: IrModuleFragment) {
    val phases = listOf<ModuleLoweringPass>(
        StripTypeAliasDeclarationsLowering(this),
    )
    for (phase in phases) {
        phase.lower(module)
        verifyIr(module, phase)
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
