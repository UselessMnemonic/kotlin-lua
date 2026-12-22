/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.backend.common.extensions.DeclarationFinder
import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.IrDynamicType
import org.jetbrains.kotlin.ir.types.isInt
import org.jetbrains.kotlin.ir.types.isNullableAny
import org.jetbrains.kotlin.ir.util.functions
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.util.OperatorNameConventions

@OptIn(UnsafeDuringIrConstructionAPI::class)
class BackendLuaSymbols(val builtIns: IrBuiltIns, finder: DeclarationFinder) {
    val printlnSymbols: Set<IrSimpleFunctionSymbol> by lazy {
        finder.findFunctions(CallableId(FqName("kotlin.io"), Name.identifier("println"))).filterTo(mutableSetOf()) {
            val parameters = it.owner.parameters
            parameters.isEmpty() || parameters.singleOrNull()?.type?.isNullableAny() == true
        }
    }

    val appendResults: IrSimpleFunctionSymbol by lazy {
        finder.findFunctions(CallableId(FqName("kotlin.lua.internal"), Name.identifier("appendResults"))).single {
            val parameters = it.owner.parameters
            parameters.size == 3 && parameters[0].type is IrDynamicType && parameters[1].type.isInt() &&
                    parameters[2].varargElementType is IrDynamicType && it.owner.returnType.isInt()
        }
    }

    val intMinus: IrSimpleFunctionSymbol by lazy {
        builtIns.intClass.functions.single {
            it.owner.name == OperatorNameConventions.MINUS && it.owner.parameters[1].type.isInt()
        }
    }

    val intUnaryMinus: IrSimpleFunctionSymbol by lazy {
        builtIns.intClass.functions.single { it.owner.name == OperatorNameConventions.UNARY_MINUS }
    }

    val intInc: IrSimpleFunctionSymbol by lazy {
        builtIns.intClass.functions.single { it.owner.name == OperatorNameConventions.INC }
    }

    val intDec: IrSimpleFunctionSymbol by lazy {
        builtIns.intClass.functions.single { it.owner.name == OperatorNameConventions.DEC }
    }
}
