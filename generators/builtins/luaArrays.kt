/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.generators.builtins.arrays

import org.jetbrains.kotlin.generators.builtins.PrimitiveType
import org.jetbrains.kotlin.generators.builtins.numbers.primitives.*
import java.io.PrintWriter

// These declarations supply Kotlin signatures. Lua lowers the operations by
// built-in symbol, including calls from separately compiled libraries.
class GenerateLuaArrays(writer: PrintWriter, primitiveArrays: Boolean) : GenerateArrays(writer, primitiveArrays) {
    override fun FileBuilder.modifyGeneratedFile() {
        suppress("UNUSED_PARAMETER")
        suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY")
        suppress("PRIMARY_CONSTRUCTOR_DELEGATION_CALL_EXPECTED")
        suppress("MUST_BE_INITIALIZED_OR_BE_ABSTRACT")
    }

    override fun arrayBuilder(kind: PrimitiveType?) = object : ArrayBuilder(kind, generateOutOfBoundsBehaviorNote = {
        appendDoc("If [index] is out of bounds, the behavior is unspecified unless the program was linked")
        appendDoc("with `-Xlua-enable-array-range-checks`, in which case an [IndexOutOfBoundsException] is thrown.")
    }) {}
}
