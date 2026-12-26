/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.runtime

/** Runtime KLIB entry points used only after linking. */
enum class LuaLongIntrinsic(val functionName: String) {
    FROM_BITS("longFromBits"),
    EQUALS("longEquals"),
    COMPARE("longCompare"),
    FROM_INT("longFromInt"),
    TO_INT("longToInt"),
    ADD("longAdd"),
    SUBTRACT("longSubtract"),
    NEGATE("longNegate"),
    AND("longAnd"),
    OR("longOr"),
    XOR("longXor"),
    INV("longInv"),
    SHL("longShl"),
    SHR("longShr"),
    USHR("longUshr"),
    MULTIPLY("longMultiply"),
    IS_ZERO("longIsZero"),
    DIV_MOD("longDivMod"),
    FROM_NUMBER("longFromNumber"),
    TO_NUMBER("longToNumber"),
    TO_STRING("longToString"),
    PARSE("longParse"),
    ERASED_EQUALS("erasedEquals"),
    HASH_CODE("longHashCode"),
    ERASED_HASH_CODE("erasedHashCode"),
    RANGE("longRange"),
    STEP("longStep"),
    REVERSED("longReversed"),
    START("longStart"),
    NEXT("longNext"),
    UNSIGNED_DIV_MOD("ulongDivMod"),
    UNSIGNED_FROM_NUMBER("ulongFromNumber"),
    UNSIGNED_TO_NUMBER("ulongToNumber"),
    UNSIGNED_COMPARE("ulongCompare"),
    UNSIGNED_STRING("ulongToString"),
    BOX_UNSIGNED("boxULong"),
    UNBOX_UNSIGNED("unboxULong"),
}
