/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.runtime

import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName

/** Runtime classes referenced by generated code even without an explicit constructor call. */
enum class LuaExceptionClass(name: String) {
    ARITHMETIC("ArithmeticException"),
    CLASS_CAST("ClassCastException"),
    NULL_POINTER("NullPointerException"),
    ILLEGAL_ARGUMENT("IllegalArgumentException"),
    ILLEGAL_STATE("IllegalStateException"),
    NO_WHEN_BRANCH_MATCHED("NoWhenBranchMatchedException"),
    INDEX_OUT_OF_BOUNDS("IndexOutOfBoundsException");

    val classId: ClassId = ClassId.topLevel(FqName("kotlin.$name"))
}
