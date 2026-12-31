/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.backend.common.LoweringContext
import org.jetbrains.kotlin.backend.common.compilationException
import org.jetbrains.kotlin.backend.common.ir.KlibSharedVariablesManager
import org.jetbrains.kotlin.backend.common.ir.PreSerializationKlibSymbols
import org.jetbrains.kotlin.builtins.StandardNames
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.IrDiagnosticReporter
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrFactory
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.util.classId
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.Name

class LuaBackendContext(
    override val configuration: CompilerConfiguration,
    override val symbols: BackendLuaSymbols,
    override val diagnosticReporter: IrDiagnosticReporter,
    dependencies: List<IrModuleFragment>,
    internal val lateinitThrower: IrSimpleFunctionSymbol?,
) : LoweringContext {
    override val irBuiltIns: IrBuiltIns get() = symbols.builtIns
    override val irFactory: IrFactory get() = irBuiltIns.irFactory

    companion object {
        val sharedVariableBoxId: ClassId = ClassId(StandardNames.KOTLIN_INTERNAL_FQ_NAME, Name.identifier("SharedVariableBox"))
    }

    // At final lowering, newly created calls must use the linked constructor and accessors.
    @OptIn(UnsafeDuringIrConstructionAPI::class)
    internal val linkedSymbols = object : PreSerializationKlibSymbols by symbols {
        override val throwUninitializedPropertyAccessException: IrSimpleFunctionSymbol
            get() = lateinitThrower ?: compilationException("Lateinit reads require the Lua runtime KLIB with -libraries", null)

        override val genericSharedVariableBox by lazy {
            val box = dependencies.asSequence().flatMap { it.files }.flatMap { it.declarations }
                .filterIsInstance<IrClass>().singleOrNull { it.classId == sharedVariableBoxId }
                ?: compilationException("Mutable captures in lifted declarations require the Lua runtime KLIB with -libraries", null)
            PreSerializationKlibSymbols.SharedVariableBoxClassInfo(box.symbol)
        }
    }

    override val sharedVariablesManager: KlibSharedVariablesManager = KlibSharedVariablesManager(linkedSymbols)
    override var inVerbosePhase: Boolean = false
}
