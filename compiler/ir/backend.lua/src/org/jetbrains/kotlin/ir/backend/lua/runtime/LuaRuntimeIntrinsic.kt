/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.runtime

/** Runtime KLIB entry points used only after linking. */
enum class LuaRuntimeIntrinsic(val functionName: String) {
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
    PARSE_UNSIGNED("parseUnsigned"),
    NARROW_UNSIGNED("narrowUnsigned"),
    FLIP_SIGN("flipLongSign"),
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
    BOX_CHAR("boxChar"),
    UNBOX_CHAR("unboxChar"),
    CHAR_TO_STRING("charToString"),
    BOX_UBYTE("boxUByte"),
    UNBOX_UBYTE("unboxUByte"),
    BOX_USHORT("boxUShort"),
    UNBOX_USHORT("unboxUShort"),
    BOX_UINT("boxUInt"),
    UNBOX_UINT("unboxUInt"),
    UINT_FROM_NUMBER("uintFromNumber"),
    BOX_ULONG("boxULong"),
    UNBOX_ULONG("unboxULong"),
}

internal enum class LuaUnsignedKind(
    val width: Int,
    val box: LuaRuntimeIntrinsic,
    val unbox: LuaRuntimeIntrinsic,
    val array: LuaArrayKind,
) {
    UByte(8, LuaRuntimeIntrinsic.BOX_UBYTE, LuaRuntimeIntrinsic.UNBOX_UBYTE, LuaArrayKind.UBYTE),
    UShort(16, LuaRuntimeIntrinsic.BOX_USHORT, LuaRuntimeIntrinsic.UNBOX_USHORT, LuaArrayKind.USHORT),
    UInt(32, LuaRuntimeIntrinsic.BOX_UINT, LuaRuntimeIntrinsic.UNBOX_UINT, LuaArrayKind.UINT),
    ULong(64, LuaRuntimeIntrinsic.BOX_ULONG, LuaRuntimeIntrinsic.UNBOX_ULONG, LuaArrayKind.ULONG),
}
