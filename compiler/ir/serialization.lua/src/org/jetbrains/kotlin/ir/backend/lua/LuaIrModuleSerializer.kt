/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.backend.common.serialization.DeclarationTable
import org.jetbrains.kotlin.backend.common.serialization.GlobalDeclarationTable
import org.jetbrains.kotlin.backend.common.serialization.IrFileSerializer
import org.jetbrains.kotlin.backend.common.serialization.IrModuleSerializer
import org.jetbrains.kotlin.backend.common.serialization.IrSerializationSettings
import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.IrDiagnosticReporter

class LuaIrModuleSerializer(
    settings: IrSerializationSettings,
    diagnosticReporter: IrDiagnosticReporter,
    builtIns: IrBuiltIns,
) : IrModuleSerializer<IrFileSerializer>(settings, diagnosticReporter) {
    override val globalDeclarationTable: GlobalDeclarationTable = object : GlobalDeclarationTable(LuaManglerIr) {
        init {
            loadKnownBuiltins(builtIns)
        }
    }

    override fun createFileSerializer(settings: IrSerializationSettings): IrFileSerializer =
        IrFileSerializer(settings, DeclarationTable.Default(globalDeclarationTable))
}
