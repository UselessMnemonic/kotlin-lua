/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.backend.common.LoweringContext
import org.jetbrains.kotlin.backend.common.ir.KlibSharedVariablesManager
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.IrDiagnosticReporter
import org.jetbrains.kotlin.ir.declarations.IrFactory

class LuaBackendContext(
    override val configuration: CompilerConfiguration,
    override val symbols: BackendLuaSymbols,
    override val diagnosticReporter: IrDiagnosticReporter,
) : LoweringContext {
    override val irBuiltIns: IrBuiltIns get() = symbols.builtIns
    override val irFactory: IrFactory get() = irBuiltIns.irFactory
    override val sharedVariablesManager: KlibSharedVariablesManager = KlibSharedVariablesManager(symbols)
    override var inVerbosePhase: Boolean = false
}
